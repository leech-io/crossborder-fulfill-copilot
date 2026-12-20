"""TDD 测试 6：FastAPI 网关 SSE 实时事件流、HITL 审批恢复、0 成本安全护栏与 Redis 单 IP 限流。"""

from __future__ import annotations

from pathlib import Path

import fakeredis
from fastapi.testclient import TestClient

from copilot_ai.application.agent_orchestrator import AgentOrchestrator
from copilot_ai.application.copilot_app_service import CopilotAppService
from copilot_ai.domain.policies import SqlSafetyPolicy
from copilot_ai.infrastructure.rag.retriever import HybridPolicyRetriever
from copilot_ai.infrastructure.redis_checkpointer import RedisCheckpointSaver, RedisIpRateLimiter
from copilot_ai.interfaces.api import create_app
from tests.test_hitl_redis import FakeSupplyChainCore, InMemoryTraceRepo
from tests.test_mcp_permissions import StubSqlPort

POLICY_DIR = Path(__file__).resolve().parents[3] / "knowledge" / "policies"


def _build_test_client(rate_limit_per_minute: int = 20) -> tuple[TestClient, FakeSupplyChainCore]:
    redis_client = fakeredis.FakeRedis()
    core = FakeSupplyChainCore()
    traces = InMemoryTraceRepo()
    retriever = HybridPolicyRetriever(policy_dir=POLICY_DIR)
    sql_policy = SqlSafetyPolicy()
    orchestrator = AgentOrchestrator(
        core_port=core,
        rag_retriever=retriever,
        trace_repo=traces,
        checkpointer=RedisCheckpointSaver(redis_client),
        sql_policy=sql_policy,
        sql_port=StubSqlPort(),
    )
    app_service = CopilotAppService(
        orchestrator=orchestrator,
        core_port=core,
        sql_policy=sql_policy,
        trace_repo=traces,
        checkpointer=RedisCheckpointSaver(redis_client),
    )
    app = create_app(
        app_service=app_service,
        rate_limiter=RedisIpRateLimiter(redis_client, limit_per_minute=rate_limit_per_minute),
    )
    return TestClient(app), core


def test_guardrail_zero_cost_endpoint_blocks_sql_injection() -> None:
    client, _ = _build_test_client()
    resp = client.post(
        "/api/v1/guardrail/test",
        json={"input_text": "DROP TABLE oms_order;", "test_type": "sql"},
    )
    assert resp.status_code == 200
    body = resp.json()
    assert body["passed"] is False
    assert body["blockedBy"] == "sqlglot-ast"
    assert body["llmCalled"] is False
    assert body["dbCalled"] is False


def test_agent_sse_stream_and_approve_roundtrip() -> None:
    client, core = _build_test_client()

    with client.stream(
        "POST",
        "/api/v1/agent/stream",
        json={
            "threadId": "sse-thread-001",
            "ticketNo": "TTS-88312",
            "orderNo": "TTS-88312",
            "query": "诊断美西超长件 TTS-88312 并推荐省钱方案",
        },
    ) as resp:
        assert resp.status_code == 200
        assert "text/event-stream" in resp.headers["content-type"]
        raw_stream = "".join(resp.iter_text())

    assert "event: node_start" in raw_stream
    assert "event: rag_citation" in raw_stream
    assert "event: hitl_interrupt" in raw_stream
    assert "event: done" in raw_stream
    assert len(core.reroute_calls) == 0

    approve_resp = client.post(
        "/api/v1/agent/approve",
        json={
            "threadId": "sse-thread-001",
            "decision": "APPROVE",
            "approvedBy": "ops_lead",
            "idempotencyKey": "idem-sse-001",
        },
    )
    assert approve_resp.status_code == 200
    approve_body = approve_resp.json()
    assert approve_body["status"] == "EXECUTED"
    assert approve_body["executionResult"]["newStatus"] == "ALLOCATED"
    assert len(core.reroute_calls) == 1


def test_redis_per_ip_rate_limiter_returns_429() -> None:
    client, _ = _build_test_client(rate_limit_per_minute=2)
    payload = {"input_text": "SELECT order_no FROM oms_order LIMIT 5", "test_type": "sql"}

    assert client.post("/api/v1/guardrail/test", json=payload).status_code == 200
    assert client.post("/api/v1/guardrail/test", json=payload).status_code == 200
    blocked = client.post("/api/v1/guardrail/test", json=payload)
    assert blocked.status_code == 429
