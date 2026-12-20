"""DDD 应用编排层 · LangGraph StateGraph 多智能体工作流编排器。

状态机拓扑（确定性可控流程，禁止大模型私自越权写库）：
  START
    │
    ▼
  router_node                (意图分诊：OMS 运费改派 / 缺货拆合单 / SKU 映射 / WMS 补货 / FIN 对账 / 只读 SQL / 政策问答)
    │
    ▼
  diagnose_and_plan_node     (调用只读工具：Java Core ACL + Hybrid RAG + sqlglot 只读 SQL + 可选 DeepSeek 摘要，写 ai_agent_trace)
    │
    ├── requires_hitl=False ─► END (COMPLETED / BLOCKED)
    │
    ▼ requires_hitl=True
  hitl_approval_node         (调用 LangGraph interrupt() 暂停并持久化到 Redis Checkpointer，等待人工 APPROVE/REJECT)
    │
    ├── decision == REJECT  ─► END (REJECTED，零写库)
    │
    ▼ decision == APPROVE
  write_executor_node        (校验 ToolPermissionPolicy + 携带 idempotencyKey 调用 Java Core 写接口 + 写 ai_agent_trace)
    │
    ▼
  END (EXECUTED)
"""

from __future__ import annotations

import re
import time
import uuid
from collections.abc import Iterator
from typing import Any, TypedDict

from langgraph.checkpoint.base import BaseCheckpointSaver
from langgraph.graph import END, START, StateGraph
from langgraph.types import Command, interrupt

from copilot_ai.domain.model import (
    ApprovalDecision,
    LlmMessage,
    TraceRecord,
)
from copilot_ai.domain.policies import (
    SqlSafetyError,
    SqlSafetyPolicy,
    ToolPermissionPolicy,
)
from copilot_ai.domain.ports import (
    LlmGatewayPort,
    PolicyRetrieverPort,
    ReadOnlySqlPort,
    SupplyChainCorePort,
    TraceRepositoryPort,
)


class AgentGraphState(TypedDict, total=False):
    """LangGraph 状态机在 Redis Checkpointer 中持久化的完整上下文状态。"""

    trace_id: str
    thread_id: str
    ticket_no: str | None
    order_no: str | None
    user_query: str
    intent: str
    tool_events: list[dict[str, Any]]
    rag_citations: list[dict[str, Any]]
    sql_executed: str | None
    sql_ast_passed: bool | None
    sql_rows: list[dict[str, Any]]
    diagnosis_summary: str
    requires_hitl: bool
    proposal: dict[str, Any] | None
    approval: dict[str, Any] | None
    execution_result: dict[str, Any] | None
    status: str
    model_used: str
    fallback_triggered: bool
    prompt_tokens: int
    completion_tokens: int
    cost_usd: float


class AgentOrchestrator:
    """基于 LangGraph + Redis Checkpointer 的供应链 Copilot 编排引擎。"""

    def __init__(
        self,
        *,
        core_port: SupplyChainCorePort,
        rag_retriever: PolicyRetrieverPort,
        trace_repo: TraceRepositoryPort,
        checkpointer: BaseCheckpointSaver,
        llm_gateway: LlmGatewayPort | None = None,
        sql_policy: SqlSafetyPolicy | None = None,
        sql_port: ReadOnlySqlPort | None = None,
        permission_policy: ToolPermissionPolicy | None = None,
    ) -> None:
        self._core = core_port
        self._rag = rag_retriever
        self._traces = trace_repo
        self._checkpointer = checkpointer
        self._llm = llm_gateway
        self._sql_policy = sql_policy or SqlSafetyPolicy()
        self._sql_port = sql_port
        self._permissions = permission_policy or ToolPermissionPolicy()
        self._graph = self._compile_graph()

    def _compile_graph(self) -> Any:
        builder = StateGraph(AgentGraphState)
        builder.add_node("router_node", self._router_node)
        builder.add_node("diagnose_and_plan_node", self._diagnose_and_plan_node)
        builder.add_node("hitl_approval_node", self._hitl_approval_node)
        builder.add_node("write_executor_node", self._write_executor_node)

        builder.add_edge(START, "router_node")
        builder.add_edge("router_node", "diagnose_and_plan_node")
        builder.add_conditional_edges(
            "diagnose_and_plan_node",
            self._route_after_diagnosis,
            {
                "hitl_approval_node": "hitl_approval_node",
                "end": END,
            },
        )
        builder.add_conditional_edges(
            "hitl_approval_node",
            self._route_after_approval,
            {
                "write_executor_node": "write_executor_node",
                "end": END,
            },
        )
        builder.add_edge("write_executor_node", END)
        return builder.compile(checkpointer=self._checkpointer)

    # ------------------------------------------------------------------
    # 对外编排入口：同步调用、审批恢复、SSE 流式事件生成
    # ------------------------------------------------------------------

    def run_ticket_diagnosis(
        self,
        *,
        thread_id: str,
        user_query: str,
        ticket_no: str | None = None,
        order_no: str | None = None,
    ) -> dict[str, Any]:
        trace_id = f"tr-{uuid.uuid4().hex[:12]}"
        config = {"configurable": {"thread_id": thread_id}}
        initial_state: AgentGraphState = {
            "trace_id": trace_id,
            "thread_id": thread_id,
            "ticket_no": ticket_no,
            "order_no": order_no,
            "user_query": user_query,
            "tool_events": [],
            "rag_citations": [],
            "sql_rows": [],
            "requires_hitl": False,
            "status": "RUNNING",
            "model_used": "rule-orchestrator",
            "fallback_triggered": False,
            "prompt_tokens": 0,
            "completion_tokens": 0,
            "cost_usd": 0.0,
        }
        result = self._graph.invoke(initial_state, config=config)
        return self._format_output(result, thread_id=thread_id, trace_id=trace_id)

    def resume_approval(
        self,
        *,
        thread_id: str,
        decision: ApprovalDecision,
    ) -> dict[str, Any]:
        config = {"configurable": {"thread_id": thread_id}}
        payload = {
            "decision": decision.decision,
            "approved_by": decision.approved_by,
            "idempotency_key": decision.idempotency_key,
            "comment": decision.comment,
        }
        result = self._graph.invoke(Command(resume=payload), config=config)
        return self._format_output(
            result,
            thread_id=thread_id,
            trace_id=result.get("trace_id", f"tr-{uuid.uuid4().hex[:12]}"),
        )

    def stream_diagnosis_events(
        self,
        *,
        thread_id: str,
        user_query: str,
        ticket_no: str | None = None,
        order_no: str | None = None,
    ) -> Iterator[tuple[str, dict[str, Any]]]:
        """将图执行过程转换为结构化 SSE 事件流（契合 Spec 5.3 定义的事件类型）。"""
        trace_id = f"tr-{uuid.uuid4().hex[:12]}"
        yield (
            "node_start",
            {
                "node": "router_node",
                "threadId": thread_id,
                "traceId": trace_id,
                "message": "正在识别工单/问题意图并规划只读工具链...",
            },
        )

        outcome = self.run_ticket_diagnosis(
            thread_id=thread_id,
            user_query=user_query,
            ticket_no=ticket_no,
            order_no=order_no,
        )

        yield (
            "node_start",
            {
                "node": "diagnose_and_plan_node",
                "intent": outcome.get("intent"),
                "threadId": thread_id,
            },
        )

        for tool_evt in outcome.get("toolEvents", []):
            yield ("tool_call", tool_evt)

        if outcome.get("sqlExecuted") is not None:
            yield (
                "sql_guard",
                {
                    "sql": outcome.get("sqlExecuted"),
                    "passed": outcome.get("sqlAstPassed"),
                    "rowCount": len(outcome.get("sqlRows", [])),
                },
            )

        for citation in outcome.get("ragCitations", []):
            yield ("rag_citation", citation)

        if outcome.get("fallbackTriggered"):
            yield (
                "fallback_notice",
                {
                    "modelUsed": outcome.get("modelUsed"),
                    "message": "主模型触发限流/超时，已自动降级至备用模型继续完成诊断",
                },
            )

        if outcome.get("status") == "WAITING_APPROVAL" and outcome.get("proposal"):
            yield (
                "hitl_interrupt",
                {
                    "threadId": thread_id,
                    "status": "WAITING_APPROVAL",
                    "proposal": outcome["proposal"],
                    "diagnosisSummary": outcome.get("diagnosisSummary", ""),
                },
            )

        yield ("done", outcome)

    # ------------------------------------------------------------------
    # LangGraph 节点实现
    # ------------------------------------------------------------------

    def _router_node(self, state: AgentGraphState) -> dict[str, Any]:
        started = time.perf_counter()
        query = (state.get("user_query") or "").strip()
        ticket = (state.get("ticket_no") or "").upper()
        order = (state.get("order_no") or "").upper()
        combined = f"{ticket} {order} {query}".upper()

        if "SELECT " in combined or "DROP " in combined or "DELETE " in combined or "UPDATE " in combined:
            intent = "TEXT_TO_SQL_QUERY"
        elif not ticket and query.startswith(("查询", "查一下", "统计", "列出")):
            intent = "TEXT_TO_SQL_QUERY"
        elif "TTS-88312" in combined or "99701" in combined or "超长" in query or "偏远" in query:
            intent = "OMS_SURCHARGE_REROUTE"
            order = order or "TTS-88312"
            ticket = ticket or "TTS-88312"
        elif "AMZ-90421" in combined or "拆单" in query or "合并" in query or "美西缺货" in query:
            intent = "OMS_SPLIT_CONSOLIDATE"
            order = order or "AMZ-90421"
            ticket = ticket or "AMZ-90421"
        elif "ML-88210" in combined or "ML-MX-8821" in combined or "未映射" in query or "映射" in query:
            intent = "OMS_UNMAPPED_SKU"
            order = order or "ML-88210"
            ticket = ticket or "ML-88210"
        elif "FIN-2026W49" in combined or "对账" in query or "差异" in query or "索赔" in query or "退佣" in query:
            intent = "FIN_RECONCILIATION"
            ticket = ticket or "FIN-2026W49"
        elif "WMS-1219" in combined or "SOFA-PAD-202" in combined or "补货" in query or "负毛利" in query or "库龄" in query or "滞销" in query:
            intent = "WMS_INVENTORY_MARGIN"
            ticket = ticket or "WMS-1219"
        elif "查" in query and any(kw in query for kw in ("库存", "订单", "仓", "SKU", "表")):
            intent = "TEXT_TO_SQL_QUERY"
        else:
            intent = "POLICY_QA"

        elapsed_ms = int((time.perf_counter() - started) * 1000)
        self._traces.save(
            TraceRecord(
                trace_id=state["trace_id"],
                thread_id=state["thread_id"],
                ticket_no=ticket or None,
                agent_node="router_node",
                model_used="deterministic-router",
                latency_ms=elapsed_ms,
                status="OK",
            )
        )
        return {
            "intent": intent,
            "ticket_no": ticket or None,
            "order_no": order or None,
        }

    def _diagnose_and_plan_node(self, state: AgentGraphState) -> dict[str, Any]:
        started = time.perf_counter()
        intent = state.get("intent", "POLICY_QA")
        query = state.get("user_query", "")
        tool_events: list[dict[str, Any]] = []
        rag_citations: list[dict[str, Any]] = []
        sql_executed: str | None = None
        sql_ast_passed: bool | None = None
        sql_rows: list[dict[str, Any]] = []
        requires_hitl = False
        proposal: dict[str, Any] | None = None
        status = "COMPLETED"
        diagnosis_summary = ""

        if intent == "OMS_SURCHARGE_REROUTE":
            order_no = state.get("order_no") or "TTS-88312"
            ctx = self._core.get_order_context(order_no)
            tool_events.append({"tool": "get_order_fulfillment_context", "orderNo": order_no, "permission": "READ_ONLY"})

            order_data = ctx["order"]
            first_item = ctx["items"][0]
            compare_req = {
                "originWarehouseCode": order_data.get("assignedWarehouseCode") or "US_WEST_LA",
                "destinationZone": order_data.get("destinationZone") or "US_REMOTE_AK",
                "destinationZip": order_data.get("destinationZip") or "99701",
                "weightKg": first_item["weightKg"],
                "longestSideCm": first_item["lengthCm"],
                "currentCarrierCode": order_data.get("carrierCode") or "UPS_GROUND",
            }
            cmp = self._core.compare_shipping_channels(compare_req)
            tool_events.append({"tool": "compare_shipping_channels", "savingUsd": cmp["estimatedSavingUsd"], "permission": "READ_ONLY"})

            citations = self._rag.search(
                f"UPS longest side {first_item['lengthCm']}cm 122cm additional handling oversize surcharge {compare_req['destinationZip']} Alaska remote FedEx",
                top_k=4,
            )
            rag_citations = [c.to_dict() for c in citations]
            tool_events.append({"tool": "search_logistics_policy_rag", "hits": len(rag_citations), "permission": "READ_ONLY"})

            rec = cmp["recommendedChannel"]
            requires_hitl = True
            proposal = {
                "actionType": "ORDER_REROUTE",
                "toolName": "submit_order_reroute",
                "orderNo": order_no,
                "ticketNo": state.get("ticket_no") or order_no,
                "currentWarehouseCode": order_data.get("assignedWarehouseCode") or "US_WEST_LA",
                "targetWarehouseCode": rec.get("originWarehouseCode") or "US_WEST_LA",
                "currentCarrierCode": order_data.get("carrierCode") or "UPS_GROUND",
                "targetCarrierCode": rec["carrierCode"],
                "currentFeeUsd": float(cmp["currentFeeUsd"]),
                "newShippingFeeUsd": float(rec["totalFeeUsd"]),
                "estimatedSavingUsd": float(cmp["estimatedSavingUsd"]),
                "savingPercent": float(cmp.get("savingPercent", 0.0)),
                "citations": [c["citationLabel"] for c in rag_citations],
            }
            diagnosis_summary = (
                f"订单 {order_no} 当前走 {proposal['currentCarrierCode']} 触发超长+偏远叠加附加费（${proposal['currentFeeUsd']:.2f}）；"
                f"依据 {', '.join(proposal['citations'][:2])}，建议改派 {proposal['targetCarrierCode']}（${proposal['newShippingFeeUsd']:.2f}），"
                f"单票立省 ${proposal['estimatedSavingUsd']:.2f}（降幅 {proposal['savingPercent']:.1f}%），等待人工审批。"
            )

        elif intent == "OMS_SPLIT_CONSOLIDATE":
            order_no = state.get("order_no") or "AMZ-90421"
            ctx = self._core.get_order_context(order_no)
            tool_events.append({"tool": "get_order_fulfillment_context", "orderNo": order_no, "permission": "READ_ONLY"})
            svc = self._core.compare_split_vs_consolidate(
                {
                    "primaryWarehouseCode": "US_WEST_LA",
                    "fallbackWarehouseCode": "US_EAST_NJ",
                    "destinationZone": "US_WEST",
                    "destinationZip": ctx["order"].get("destinationZip") or "90015",
                    "item1WeightKg": 11.0,
                    "item2WeightKg": 14.0,
                    "longestSideCm": 78.0,
                }
            )
            tool_events.append({"tool": "compare_shipping_channels", "strategy": svc["recommendedStrategy"], "permission": "READ_ONLY"})
            citations = self._rag.search("UPS multi-parcel split shipment consolidation US_EAST_NJ US_WEST_LA", top_k=2)
            rag_citations = [c.to_dict() for c in citations]

            requires_hitl = True
            proposal = {
                "actionType": "ORDER_REROUTE",
                "toolName": "submit_order_reroute",
                "orderNo": order_no,
                "ticketNo": state.get("ticket_no") or order_no,
                "currentWarehouseCode": ctx["order"].get("assignedWarehouseCode") or "US_WEST_LA",
                "targetWarehouseCode": svc["recommendedWarehouseCode"],
                "currentCarrierCode": ctx["order"].get("carrierCode") or "UPS_GROUND",
                "targetCarrierCode": "UPS_GROUND",
                "currentFeeUsd": float(svc.get("splitTotalFeeUsd", 46.30)),
                "newShippingFeeUsd": float(svc.get("consolidatedTotalFeeUsd", 31.50)),
                "estimatedSavingUsd": float(svc["estimatedSavingUsd"]),
                "citations": [c["citationLabel"] for c in rag_citations],
            }
            diagnosis_summary = (
                f"订单 {order_no} 美西仓部分缺货，拆单发货运费 ${proposal['currentFeeUsd']:.2f}；"
                f"整单改派 {proposal['targetWarehouseCode']} 合并发货仅 ${proposal['newShippingFeeUsd']:.2f}，"
                f"立省 ${proposal['estimatedSavingUsd']:.2f}，等待人工审批。"
            )

        elif intent == "OMS_UNMAPPED_SKU":
            order_no = state.get("order_no") or "ML-88210"
            ctx = self._core.get_order_context(order_no)
            tool_events.append({"tool": "get_order_fulfillment_context", "orderNo": order_no, "permission": "READ_ONLY"})
            citations = self._rag.search("UNMAPPED SKU mapping Mercado Libre ML-MX-8821 intercept", top_k=2)
            rag_citations = [c.to_dict() for c in citations]
            requires_hitl = True
            proposal = {
                "actionType": "RESOLVE_SKU_MAPPING",
                "toolName": "submit_order_reroute",
                "orderNo": order_no,
                "ticketNo": state.get("ticket_no") or order_no,
                "platform": "MERCADO_LIBRE",
                "marketplace": "MX",
                "platformSku": "ML-MX-8821",
                "localSku": "EARBUD-ANC-X1",
                "estimatedSavingUsd": 0.0,
                "citations": [c["citationLabel"] for c in rag_citations],
            }
            diagnosis_summary = (
                f"美客多墨西哥订单 {order_no} 命中未映射 SKU `ML-MX-8821`，已按 SOP 拦截禁止自动扣库存；"
                f"建议人工审批绑定至标准本地 SKU `EARBUD-ANC-X1` 后释放履约。"
            )

        elif intent == "WMS_INVENTORY_MARGIN":
            radar = self._core.get_inventory_radar()
            tool_events.append({"tool": "calc_replenishment_with_margin", "blocked": radar["negativeMarginBlockedCount"], "permission": "READ_ONLY"})
            citations = self._rag.search("negative margin blocked return rate 20% aged inventory 180 days Cubiscan", top_k=3)
            rag_citations = [c.to_dict() for c in citations]
            diagnosis_summary = (
                f"WMS 四仓财务健康体检完成：高危断货 {radar['highRiskOutOfStockCount']} 个、"
                f"负毛利强制阻断补货 {radar['negativeMarginBlockedCount']} 个（SOFA-PAD-202 净毛利 -8.5% / 退货率 28%）、"
                f"超龄 >180 天滞销 {radar['agedInventoryCount']} 个；依据 {', '.join(c['citationLabel'] for c in rag_citations[:2])}。"
            )

        elif intent == "FIN_RECONCILIATION":
            summary = self._core.get_reconciliation_summary()
            tool_events.append({"tool": "get_reconciliation_variances", "openCount": summary["openVarianceCount"], "permission": "READ_ONLY"})
            citations = self._rag.search("Amazon Cubiscan reimbursement 90 days 80% refund commission Mercado Libre FX_DIFF IVA", top_k=3)
            rag_citations = [c.to_dict() for c in citations]
            diagnosis_summary = (
                f"T+14 财务勾稽发现 {summary['openVarianceCount']} 笔未对平差异，合计 ${summary['totalOpenVarianceUsd']:.2f}，"
                f"其中可立即发起平台索赔金额 ${summary['totalClaimableUsd']:.2f}（剔除正常汇兑/IVA 核销项）；"
                f"依据 {', '.join(c['citationLabel'] for c in rag_citations[:2])}。"
            )

        elif intent == "TEXT_TO_SQL_QUERY":
            raw_sql = self._extract_or_build_sql(query)
            sql_executed = raw_sql
            try:
                validated = self._sql_policy.validate(raw_sql)
                sql_executed = validated.sql
                sql_ast_passed = True
                if self._sql_port is not None:
                    sql_rows = self._sql_port.execute_readonly(validated)
                tool_events.append({"tool": "readonly_sql_query", "tables": list(validated.tables), "rows": len(sql_rows), "permission": "READ_ONLY"})
                diagnosis_summary = f"已通过 sqlglot AST 只读校验并执行查询（表：{', '.join(validated.tables)}），返回 {len(sql_rows)} 条记录。"
            except SqlSafetyError as exc:
                sql_ast_passed = False
                status = "BLOCKED"
                diagnosis_summary = f"安全护栏已拦截高危 SQL：{exc}"

        else:
            citations = self._rag.search(query, top_k=3)
            rag_citations = [c.to_dict() for c in citations]
            tool_events.append({"tool": "search_logistics_policy_rag", "hits": len(rag_citations), "permission": "READ_ONLY"})
            diagnosis_summary = (
                f"已从 8 份跨境政策与内部 SOP 知识库检索到 {len(rag_citations)} 条强溯源依据："
                + "；".join(f"{c['citationLabel']} {c['heading']}" for c in rag_citations)
            )

        # 若配置了真实大模型 Key（如 DeepSeek），调用 LlmGatewayPort 生成润色后的中文专家结论（自带 429/超时主备降级与预算熔断）
        model_used = "deterministic-rule-engine" if sql_ast_passed is not False else "sqlglot-ast"
        fallback_triggered = False
        prompt_tokens = 0
        completion_tokens = 0
        cost_usd = 0.0
        if status != "BLOCKED" and self._llm is not None and getattr(self._llm, "has_live_credentials", lambda: False)():
            llm_messages = [
                LlmMessage(
                    role="system",
                    content=(
                        "你是深圳跨境电商供应链专家助手。必须严格基于提供的工具事实和政策出处用简洁中文总结结论，"
                        "严禁编造任何未给出的金额或页码，必须保留原样引用的 [文件名 · 页码/条款]。"
                    ),
                ),
                LlmMessage(
                    role="user",
                    content=f"用户问题：{query}\n工具与政策事实：{diagnosis_summary}\n引用明细：{rag_citations}",
                ),
            ]
            llm_resp = self._llm.complete(llm_messages, temperature=0.1)
            diagnosis_summary = llm_resp.content or diagnosis_summary
            model_used = llm_resp.model_used
            fallback_triggered = llm_resp.fallback_triggered
            prompt_tokens = llm_resp.usage.prompt_tokens
            completion_tokens = llm_resp.usage.completion_tokens
            cost_usd = llm_resp.cost_usd

        elapsed_ms = int((time.perf_counter() - started) * 1000)
        trace_status = "BLOCKED" if status == "BLOCKED" else ("FALLBACK" if fallback_triggered else "OK")
        self._traces.save(
            TraceRecord(
                trace_id=state["trace_id"],
                thread_id=state["thread_id"],
                ticket_no=state.get("ticket_no"),
                agent_node="diagnose_and_plan_node",
                model_used=model_used,
                fallback_triggered=fallback_triggered,
                tool_calls=tool_events,
                sql_executed=sql_executed,
                sql_ast_passed=sql_ast_passed,
                rag_citations=rag_citations,
                prompt_tokens=prompt_tokens,
                completion_tokens=completion_tokens,
                cost_usd=cost_usd,
                latency_ms=elapsed_ms,
                status=trace_status,
            )
        )

        return {
            "tool_events": tool_events,
            "rag_citations": rag_citations,
            "sql_executed": sql_executed,
            "sql_ast_passed": sql_ast_passed,
            "sql_rows": sql_rows,
            "diagnosis_summary": diagnosis_summary,
            "requires_hitl": requires_hitl,
            "proposal": proposal,
            "status": "WAITING_APPROVAL" if requires_hitl else status,
            "model_used": model_used,
            "fallback_triggered": fallback_triggered,
            "prompt_tokens": prompt_tokens,
            "completion_tokens": completion_tokens,
            "cost_usd": cost_usd,
        }

    def _hitl_approval_node(self, state: AgentGraphState) -> dict[str, Any]:
        """人工审批挂起点：调用 LangGraph interrupt() 持久化到 Redis，唤醒后校验审批凭证。"""
        proposal = state.get("proposal") or {}
        raw_resume = interrupt(
            {
                "type": "HITL_APPROVAL_REQUIRED",
                "thread_id": state["thread_id"],
                "proposal": proposal,
            }
        )
        decision = ApprovalDecision(
            decision=str(raw_resume.get("decision", "")),
            approved_by=str(raw_resume.get("approved_by", "ops_user")),
            idempotency_key=str(raw_resume.get("idempotency_key", f"idem-{uuid.uuid4().hex[:8]}")),
            comment=str(raw_resume.get("comment", "")),
        )

        self._traces.save(
            TraceRecord(
                trace_id=state["trace_id"],
                thread_id=state["thread_id"],
                ticket_no=state.get("ticket_no"),
                agent_node="hitl_approval_node",
                model_used="human-in-the-loop",
                tool_calls=[
                    {
                        "decision": decision.decision,
                        "approvedBy": decision.approved_by,
                        "idempotencyKey": decision.idempotency_key,
                    }
                ],
                status="OK",
            )
        )
        return {
            "approval": {
                "decision": decision.decision,
                "approved_by": decision.approved_by,
                "idempotency_key": decision.idempotency_key,
                "comment": decision.comment,
            },
            "status": "RUNNING" if decision.is_approved else "REJECTED",
        }

    def _write_executor_node(self, state: AgentGraphState) -> dict[str, Any]:
        """受 HITL 强门禁保护的写操作执行节点：校验审批凭证后回调 Java Core 完成事务落库。"""
        started = time.perf_counter()
        proposal = state.get("proposal") or {}
        raw_approval = state.get("approval") or {}
        decision = ApprovalDecision(
            decision=str(raw_approval.get("decision", "")),
            approved_by=str(raw_approval.get("approved_by", "")),
            idempotency_key=str(raw_approval.get("idempotency_key", "")),
            comment=str(raw_approval.get("comment", "")),
        )

        # 领域策略二次硬门禁校验：防止任何异常路径跳过 APPROVE 凭证直接写库
        tool_name = str(proposal.get("toolName", "submit_order_reroute"))
        self._permissions.assert_can_execute(tool_name, approval=decision)

        action_type = proposal.get("actionType", "ORDER_REROUTE")
        if action_type == "RESOLVE_SKU_MAPPING":
            exec_res = self._core.resolve_sku_mapping(
                {
                    "platform": proposal["platform"],
                    "marketplace": proposal["marketplace"],
                    "platformSku": proposal["platformSku"],
                    "localSku": proposal["localSku"],
                    "orderNo": proposal["orderNo"],
                    "approvedBy": decision.approved_by,
                }
            )
        else:
            exec_res = self._core.reroute_order(
                proposal["orderNo"],
                {
                    "targetWarehouseCode": proposal["targetWarehouseCode"],
                    "targetCarrierCode": proposal["targetCarrierCode"],
                    "newShippingFeeUsd": proposal["newShippingFeeUsd"],
                    "idempotencyKey": decision.idempotency_key,
                    "approvedBy": decision.approved_by,
                    "ticketNo": proposal.get("ticketNo") or proposal["orderNo"],
                },
            )

        elapsed_ms = int((time.perf_counter() - started) * 1000)
        self._traces.save(
            TraceRecord(
                trace_id=state["trace_id"],
                thread_id=state["thread_id"],
                ticket_no=state.get("ticket_no"),
                agent_node="write_executor_node",
                model_used="java-core-transaction",
                tool_calls=[
                    {
                        "tool": tool_name,
                        "actionType": action_type,
                        "idempotencyKey": decision.idempotency_key,
                        "approvedBy": decision.approved_by,
                    }
                ],
                latency_ms=elapsed_ms,
                status="OK",
            )
        )
        return {
            "execution_result": exec_res,
            "status": "EXECUTED",
        }

    # ------------------------------------------------------------------
    # 条件路由与辅助方法
    # ------------------------------------------------------------------

    @staticmethod
    def _route_after_diagnosis(state: AgentGraphState) -> str:
        return "hitl_approval_node" if state.get("requires_hitl") else "end"

    @staticmethod
    def _route_after_approval(state: AgentGraphState) -> str:
        approval = state.get("approval") or {}
        return "write_executor_node" if approval.get("decision") == "APPROVE" else "end"

    @staticmethod
    def _extract_or_build_sql(query: str) -> str:
        stripped = query.strip()
        if re.match(r"^(SELECT|WITH|DELETE|UPDATE|DROP|INSERT|ALTER|TRUNCATE)\b", stripped, re.IGNORECASE):
            return stripped
        if "超龄" in stripped or "180" in stripped:
            return (
                "SELECT w.warehouse_code, i.local_sku, i.sku_name, i.available_qty, i.age_days "
                "FROM wms_inventory i JOIN wms_warehouse w ON w.id = i.warehouse_id "
                "WHERE i.age_days > 180 ORDER BY i.age_days DESC LIMIT 20"
            )
        if "订单" in stripped:
            return (
                "SELECT order_no, platform, status, exception_type, carrier_code, shipping_fee_usd "
                "FROM oms_order ORDER BY id ASC LIMIT 20"
            )
        return (
            "SELECT w.warehouse_code, i.local_sku, i.sku_name, i.available_qty, i.reserved_qty, i.age_days "
            "FROM wms_inventory i JOIN wms_warehouse w ON w.id = i.warehouse_id "
            "ORDER BY i.available_qty ASC LIMIT 20"
        )

    @staticmethod
    def _format_output(result: dict[str, Any], *, thread_id: str, trace_id: str) -> dict[str, Any]:
        interrupted = "__interrupt__" in result and bool(result["__interrupt__"])
        status = "WAITING_APPROVAL" if interrupted else result.get("status", "COMPLETED")
        return {
            "traceId": result.get("trace_id", trace_id),
            "threadId": thread_id,
            "ticketNo": result.get("ticket_no"),
            "orderNo": result.get("order_no"),
            "intent": result.get("intent"),
            "status": status,
            "diagnosisSummary": result.get("diagnosis_summary", ""),
            "proposal": result.get("proposal"),
            "executionResult": result.get("execution_result"),
            "toolEvents": result.get("tool_events", []),
            "ragCitations": result.get("rag_citations", []),
            "sqlExecuted": result.get("sql_executed"),
            "sqlAstPassed": result.get("sql_ast_passed"),
            "sqlRows": result.get("sql_rows", []),
            "modelUsed": result.get("model_used", "rule-orchestrator"),
            "fallbackTriggered": bool(result.get("fallback_triggered", False)),
            "promptTokens": int(result.get("prompt_tokens", 0)),
            "completionTokens": int(result.get("completion_tokens", 0)),
            "costUsd": float(result.get("cost_usd", 0.0)),
        }
