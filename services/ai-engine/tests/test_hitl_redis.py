"""TDD 测试 4：LangGraph HITL interrupt() + Redis Checkpointer 跨实例/模拟重启恢复审批。"""

from __future__ import annotations

from pathlib import Path

import fakeredis

from copilot_ai.application.agent_orchestrator import AgentOrchestrator
from copilot_ai.domain.model import ApprovalDecision, TraceRecord
from copilot_ai.infrastructure.rag.retriever import HybridPolicyRetriever
from copilot_ai.infrastructure.redis_checkpointer import RedisCheckpointSaver

POLICY_DIR = Path(__file__).resolve().parents[3] / "knowledge" / "policies"


class FakeSupplyChainCore:
    """Java Core 防腐层内存桩：追踪改仓写接口是否被调用以及幂等键。"""

    def __init__(self) -> None:
        self.reroute_calls: list[dict] = []

    def list_tickets(self, platform: str | None = None) -> list[dict]:
        return [{"ticketNo": "TTS-88312", "orderNo": "TTS-88312", "platform": "TIKTOK", "ticketType": "SURCHARGE"}]

    def get_order_context(self, order_no: str) -> dict:
        return {
            "order": {
                "orderNo": order_no,
                "platform": "TIKTOK",
                "destinationZone": "US_REMOTE_AK",
                "destinationZip": "99701",
                "assignedWarehouseCode": "US_WEST_LA",
                "carrierCode": "UPS_GROUND",
                "shippingFeeUsd": 68.50,
                "status": "EXCEPTION",
            },
            "items": [
                {
                    "localSku": "HOME-DESK-140",
                    "quantity": 1,
                    "weightKg": 18.5,
                    "lengthCm": 128.0,
                }
            ],
            "warehouseStocks": [
                {"warehouseCode": "US_WEST_LA", "localSku": "HOME-DESK-140", "availableQuantity": 42, "reservedQuantity": 6}
            ],
        }

    def compare_shipping_channels(self, payload: dict) -> dict:
        return {
            "currentFeeUsd": 68.50,
            "recommendedChannel": {
                "carrierCode": "FEDEX_HOME",
                "originWarehouseCode": "US_WEST_LA",
                "totalFeeUsd": 42.20,
                "transitDays": 4,
                "explanation": "基础运费 $42.20（单边≤132cm 免超长费）",
            },
            "estimatedSavingUsd": 26.30,
            "savingPercent": 38.39,
        }

    def compare_split_vs_consolidate(self, payload: dict) -> dict:
        return {"recommendedStrategy": "CONSOLIDATE_REROUTE", "recommendedWarehouseCode": "US_EAST_NJ", "estimatedSavingUsd": 14.80}

    def get_inventory_radar(self) -> dict:
        return {"highRiskOutOfStockCount": 1, "negativeMarginBlockedCount": 1, "agedInventoryCount": 2, "items": []}

    def calculate_replenishment(self, warehouse_code: str, local_sku: str) -> dict:
        return {"warehouseCode": warehouse_code, "localSku": local_sku, "riskLevel": "NEGATIVE_MARGIN_BLOCKED"}

    def get_reconciliation_summary(self) -> dict:
        return {"openVarianceCount": 3, "totalOpenVarianceUsd": -412.80, "totalClaimableUsd": 384.60, "variances": []}

    def reroute_order(self, order_no: str, payload: dict) -> dict:
        self.reroute_calls.append({"order_no": order_no, "payload": payload})
        return {
            "orderNo": order_no,
            "auditId": "AUDIT-TEST-01",
            "idempotentReplay": False,
            "previousStatus": "EXCEPTION",
            "newStatus": "ALLOCATED",
            "newWarehouseCode": payload["targetWarehouseCode"],
            "newCarrierCode": payload["targetCarrierCode"],
            "savedUsd": 26.30,
            "updatedStocks": [
                {"warehouseCode": "US_WEST_LA", "localSku": "HOME-DESK-140", "availableQuantity": 41, "reservedQuantity": 7}
            ],
        }

    def resolve_sku_mapping(self, payload: dict) -> dict:
        return {"orderNo": payload["orderNo"], "newOrderStatus": "ALLOCATED"}

    def trigger_platform_sync(self, simulate_429: bool = True) -> dict:
        return {"totalOrdersProcessed": 21, "totalRateLimit429Handled": 1}

    def get_connector_status(self) -> dict:
        return {"totalOrdersProcessed": 21, "totalRateLimit429Handled": 1}

    def reset_sandbox(self) -> dict:
        return {"success": True}


class InMemoryTraceRepo:
    def __init__(self) -> None:
        self.records: list[TraceRecord] = []

    def save(self, trace: TraceRecord) -> None:
        self.records.append(trace)

    def list_recent(self, limit: int = 20) -> list[dict]:
        return [r.to_dict() for r in self.records[-limit:]]


def test_hitl_interrupt_persists_in_redis_and_resumes_on_brand_new_graph_instance() -> None:
    shared_redis = fakeredis.FakeRedis()
    core = FakeSupplyChainCore()
    traces = InMemoryTraceRepo()
    retriever = HybridPolicyRetriever(policy_dir=POLICY_DIR)

    # 1. 实例 1 启动诊断并在高危写操作前挂起（interrupt）
    orchestrator_1 = AgentOrchestrator(
        core_port=core,
        rag_retriever=retriever,
        trace_repo=traces,
        checkpointer=RedisCheckpointSaver(shared_redis),
    )
    first_result = orchestrator_1.run_ticket_diagnosis(
        thread_id="thread-tts-restart-test",
        ticket_no="TTS-88312",
        order_no="TTS-88312",
        user_query="诊断工单 TTS-88312 并给出改派方案",
    )

    assert first_result["status"] == "WAITING_APPROVAL"
    assert first_result["proposal"]["targetCarrierCode"] == "FEDEX_HOME"
    assert first_result["proposal"]["estimatedSavingUsd"] == 26.30
    assert len(core.reroute_calls) == 0, "Write action MUST NOT execute before human approval!"

    # 2. 销毁实例 1，新建完全独立的实例 2（模拟 Python 进程重启），仅共享 Redis
    del orchestrator_1
    orchestrator_2 = AgentOrchestrator(
        core_port=core,
        rag_retriever=retriever,
        trace_repo=traces,
        checkpointer=RedisCheckpointSaver(shared_redis),
    )
    resumed = orchestrator_2.resume_approval(
        thread_id="thread-tts-restart-test",
        decision=ApprovalDecision(
            decision="APPROVE",
            approved_by="ops_director",
            idempotency_key="idem-restart-001",
            comment="确认改派 FedEx 省 $26.30",
        ),
    )

    assert resumed["status"] == "EXECUTED"
    assert len(core.reroute_calls) == 1
    assert core.reroute_calls[0]["payload"]["idempotencyKey"] == "idem-restart-001"
    assert core.reroute_calls[0]["payload"]["targetCarrierCode"] == "FEDEX_HOME"
    assert len(traces.records) >= 3


def test_hitl_reject_never_mutates_java_core() -> None:
    shared_redis = fakeredis.FakeRedis()
    core = FakeSupplyChainCore()
    traces = InMemoryTraceRepo()
    retriever = HybridPolicyRetriever(policy_dir=POLICY_DIR)

    orchestrator = AgentOrchestrator(
        core_port=core,
        rag_retriever=retriever,
        trace_repo=traces,
        checkpointer=RedisCheckpointSaver(shared_redis),
    )
    paused = orchestrator.run_ticket_diagnosis(
        thread_id="thread-tts-reject-test",
        ticket_no="TTS-88312",
        order_no="TTS-88312",
        user_query="诊断工单 TTS-88312",
    )
    assert paused["status"] == "WAITING_APPROVAL"

    rejected = orchestrator.resume_approval(
        thread_id="thread-tts-reject-test",
        decision=ApprovalDecision(
            decision="REJECT",
            approved_by="ops_director",
            idempotency_key="idem-reject-001",
            comment="暂缓改派，待客户确认地址",
        ),
    )
    assert rejected["status"] == "REJECTED"
    assert len(core.reroute_calls) == 0
