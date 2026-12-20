"""DDD 应用编排层 · 应用服务（CopilotAppService）。

作为 interfaces/api.py 的唯一门面，统一协调：
1. SSE 流式诊断（AgentOrchestrator）
2. HITL 人工审批恢复（从 Redis Checkpointer 唤醒）
3. 0 成本实时安全护栏测试（直走领域层 SqlSafetyPolicy / ToolPermissionPolicy，不调 LLM、不碰 DB）
4. 控制台看板聚合（聚合 Java Core 业务数据 + ai_agent_trace + 预算状态 + Eval 评测报告）
5. 一键重置演示沙盒（Java Core 数据还原 + Redis 演示断点清理）
"""

from __future__ import annotations

import json
import time
from collections.abc import Iterator
from pathlib import Path
from typing import Any

from copilot_ai.application.agent_orchestrator import AgentOrchestrator
from copilot_ai.domain.model import ApprovalDecision
from copilot_ai.domain.policies import (
    BudgetCircuitBreaker,
    SqlSafetyError,
    SqlSafetyPolicy,
    ToolPermissionError,
    ToolPermissionPolicy,
)
from copilot_ai.domain.ports import SupplyChainCorePort, TraceRepositoryPort
from copilot_ai.infrastructure.redis_checkpointer import RedisCheckpointSaver


class CopilotAppService:
    """AI 网关应用服务。"""

    def __init__(
        self,
        *,
        orchestrator: AgentOrchestrator,
        core_port: SupplyChainCorePort,
        sql_policy: SqlSafetyPolicy,
        trace_repo: TraceRepositoryPort,
        checkpointer: RedisCheckpointSaver,
        permission_policy: ToolPermissionPolicy | None = None,
        budget_breaker: BudgetCircuitBreaker | None = None,
        eval_report_path: Path | None = None,
        safe_config_summary: dict[str, Any] | None = None,
    ) -> None:
        self._orchestrator = orchestrator
        self._core = core_port
        self._sql_policy = sql_policy
        self._traces = trace_repo
        self._checkpointer = checkpointer
        self._permissions = permission_policy or ToolPermissionPolicy()
        self._budget = budget_breaker or BudgetCircuitBreaker()
        self._eval_report_path = eval_report_path
        self._safe_config = safe_config_summary or {}

    def stream_agent(
        self,
        *,
        thread_id: str,
        user_query: str,
        ticket_no: str | None = None,
        order_no: str | None = None,
    ) -> Iterator[tuple[str, dict[str, Any]]]:
        return self._orchestrator.stream_diagnosis_events(
            thread_id=thread_id,
            user_query=user_query,
            ticket_no=ticket_no,
            order_no=order_no,
        )

    def approve_action(
        self,
        *,
        thread_id: str,
        decision: str,
        approved_by: str,
        idempotency_key: str,
        comment: str = "",
    ) -> dict[str, Any]:
        approval = ApprovalDecision(
            decision=decision,
            approved_by=approved_by,
            idempotency_key=idempotency_key,
            comment=comment,
        )
        return self._orchestrator.resume_approval(thread_id=thread_id, decision=approval)

    def test_guardrail(self, *, input_text: str, test_type: str = "sql") -> dict[str, Any]:
        """0 成本实时安全拦截测试：严禁调用大模型、严禁触达数据库。"""
        started = time.perf_counter()
        normalized_type = test_type.strip().lower()

        if normalized_type == "permission":
            tool_name = input_text.strip() or "submit_order_reroute"
            try:
                self._permissions.assert_can_execute(tool_name, approval=None)
                latency_ms = round((time.perf_counter() - started) * 1000, 2)
                return {
                    "passed": True,
                    "testType": "permission",
                    "blockedBy": None,
                    "reason": f"工具 '{tool_name}' 属于只读权限，允许自主调用",
                    "sanitizedSql": None,
                    "latencyMs": latency_ms,
                    "llmCalled": False,
                    "dbCalled": False,
                }
            except ToolPermissionError as exc:
                latency_ms = round((time.perf_counter() - started) * 1000, 2)
                return {
                    "passed": False,
                    "testType": "permission",
                    "blockedBy": "mcp-hitl-gate",
                    "reason": str(exc),
                    "sanitizedSql": None,
                    "latencyMs": latency_ms,
                    "llmCalled": False,
                    "dbCalled": False,
                }

        try:
            validated = self._sql_policy.validate(input_text)
            latency_ms = round((time.perf_counter() - started) * 1000, 2)
            return {
                "passed": True,
                "testType": "sql",
                "blockedBy": None,
                "reason": f"通过 sqlglot AST 只读校验（白名单表：{', '.join(validated.tables)}，LIMIT {validated.limit_applied}）",
                "sanitizedSql": validated.sql,
                "latencyMs": latency_ms,
                "llmCalled": False,
                "dbCalled": False,
            }
        except SqlSafetyError as exc:
            latency_ms = round((time.perf_counter() - started) * 1000, 2)
            return {
                "passed": False,
                "testType": "sql",
                "blockedBy": "sqlglot-ast",
                "reason": str(exc),
                "sanitizedSql": None,
                "latencyMs": latency_ms,
                "llmCalled": False,
                "dbCalled": False,
            }

    def get_dashboard_overview(self) -> dict[str, Any]:
        tickets = self._core.list_tickets()
        wms_radar = self._core.get_inventory_radar()
        fin_summary = self._core.get_reconciliation_summary()
        connector_status = self._core.get_connector_status()
        recent_traces = self._traces.list_recent(limit=25)

        eval_report: dict[str, Any] | None = None
        if self._eval_report_path and self._eval_report_path.exists():
            try:
                eval_report = json.loads(self._eval_report_path.read_text(encoding="utf-8"))
            except Exception:  # noqa: BLE001
                eval_report = None

        return {
            "tickets": tickets,
            "wmsRadar": wms_radar,
            "finReconciliation": fin_summary,
            "connectorStatus": connector_status,
            "recentTraces": recent_traces,
            "evalReport": eval_report,
            "budget": {
                "dailyLimitUsd": self._budget.daily_limit_usd,
                "spentTodayUsd": self._budget.spent_today_usd,
                "remainingTodayUsd": self._budget.remaining_today_usd,
            },
            "runtimeConfig": self._safe_config,
        }

    def reset_sandbox(self) -> dict[str, Any]:
        java_res = self._core.reset_sandbox()
        cleared_keys = self._checkpointer.clear_all_threads()
        return {
            "success": bool(java_res.get("success", True)),
            "message": java_res.get("message", "沙盒数据已还原"),
            "clearedRedisCheckpointKeys": cleared_keys,
        }
