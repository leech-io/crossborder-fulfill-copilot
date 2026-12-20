"""TDD 测试 5：FastMCP 8 个工具注册与读写权限门禁校验。"""

from __future__ import annotations

from pathlib import Path

import pytest

from copilot_ai.domain.model import ApprovalDecision, ToolPermissionLevel
from copilot_ai.domain.policies import (
    SqlSafetyPolicy,
    ToolPermissionError,
    ToolPermissionPolicy,
)
from copilot_ai.infrastructure.rag.retriever import HybridPolicyRetriever
from copilot_ai.interfaces.mcp_server import create_mcp_toolbox
from tests.test_hitl_redis import FakeSupplyChainCore

POLICY_DIR = Path(__file__).resolve().parents[3] / "knowledge" / "policies"


class StubSqlPort:
    def execute_readonly(self, validated_sql):
        return [{"order_no": "TTS-88312", "status": "EXCEPTION"}]


def test_mcp_registers_all_8_spec_tools_with_strict_permission_levels() -> None:
    toolbox = create_mcp_toolbox(
        core_port=FakeSupplyChainCore(),
        sql_policy=SqlSafetyPolicy(),
        sql_port=StubSqlPort(),
        rag_retriever=HybridPolicyRetriever(policy_dir=POLICY_DIR),
        mail_smtp_enabled=False,
    )

    expected_tools = {
        "readonly_sql_query": ToolPermissionLevel.READ_ONLY,
        "get_order_fulfillment_context": ToolPermissionLevel.READ_ONLY,
        "compare_shipping_channels": ToolPermissionLevel.READ_ONLY,
        "search_logistics_policy_rag": ToolPermissionLevel.READ_ONLY,
        "calc_replenishment_with_margin": ToolPermissionLevel.READ_ONLY,
        "get_reconciliation_variances": ToolPermissionLevel.READ_ONLY,
        "submit_order_reroute": ToolPermissionLevel.WRITE_HITL,
        "send_ops_notification_email": ToolPermissionLevel.NOTIFY_EXPLICIT,
    }

    assert set(toolbox.registered_tool_names()) == set(expected_tools.keys())
    for tool_name, expected_level in expected_tools.items():
        assert toolbox.permission_policy.get_level(tool_name) == expected_level


def test_write_hitl_tool_rejects_execution_without_human_approval() -> None:
    policy = ToolPermissionPolicy()

    with pytest.raises(ToolPermissionError):
        policy.assert_can_execute("submit_order_reroute", approval=None)

    with pytest.raises(ToolPermissionError):
        policy.assert_can_execute(
            "submit_order_reroute",
            approval=ApprovalDecision(decision="REJECT", approved_by="ops", idempotency_key="k1"),
        )

    # 人工显式 APPROVE + 有效幂等键后放行
    policy.assert_can_execute(
        "submit_order_reroute",
        approval=ApprovalDecision(decision="APPROVE", approved_by="ops", idempotency_key="k1"),
    )


def test_notification_tool_defaults_to_audit_receipt_when_smtp_disabled() -> None:
    toolbox = create_mcp_toolbox(
        core_port=FakeSupplyChainCore(),
        sql_policy=SqlSafetyPolicy(),
        sql_port=StubSqlPort(),
        rag_retriever=HybridPolicyRetriever(policy_dir=POLICY_DIR),
        mail_smtp_enabled=False,
    )
    receipt = toolbox.send_ops_notification_email(
        recipient="ops@crossborder.local",
        subject="TTS-88312 改派完成",
        body="已切至 FedEx Home，省 $26.30",
    )
    assert receipt["mode"] == "SIMULATED_AUDIT_LOG"
    assert receipt["sent"] is True
