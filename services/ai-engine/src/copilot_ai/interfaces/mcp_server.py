"""DDD 接口适配层 · FastMCP 标准工具注册与读写权限强门禁。

严格按 Spec 第 5.2 节注册 8 个标准 MCP 工具：
- 6 个 Read-Only 只读工具：
  1. readonly_sql_query
  2. get_order_fulfillment_context
  3. compare_shipping_channels
  4. search_logistics_policy_rag
  5. calc_replenishment_with_margin
  6. get_reconciliation_variances
- 1 个 Write-HITL 强门禁工具：
  7. submit_order_reroute（必须持有人工 APPROVE 决策与幂等键，否则直接拒绝）
- 1 个 Notify 通知闭环工具：
  8. send_ops_notification_email（默认记录审计回执，开启 MAIL_SMTP_ENABLED=true 可真发 QQ SMTP 邮件）
"""

from __future__ import annotations

import logging
import smtplib
from email.message import EmailMessage
from typing import Any

from fastmcp import FastMCP

from copilot_ai.domain.model import ApprovalDecision
from copilot_ai.domain.policies import SqlSafetyPolicy, ToolPermissionPolicy
from copilot_ai.domain.ports import PolicyRetrieverPort, ReadOnlySqlPort, SupplyChainCorePort

logger = logging.getLogger(__name__)


class McpToolbox:
    """封装 FastMCP 实例与 8 个具名工具方法，供 MCP 协议暴露与单元测试共用。"""

    def __init__(
        self,
        *,
        core_port: SupplyChainCorePort,
        sql_policy: SqlSafetyPolicy,
        sql_port: ReadOnlySqlPort,
        rag_retriever: PolicyRetrieverPort,
        permission_policy: ToolPermissionPolicy | None = None,
        mail_smtp_enabled: bool = False,
        mail_smtp_host: str = "smtp.qq.com",
        mail_smtp_port: int = 465,
        mail_smtp_user: str = "",
        mail_smtp_password: str = "",
    ) -> None:
        self._core = core_port
        self._sql_policy = sql_policy
        self._sql_port = sql_port
        self._rag = rag_retriever
        self.permission_policy = permission_policy or ToolPermissionPolicy()
        self._mail_smtp_enabled = mail_smtp_enabled
        self._mail_smtp_host = mail_smtp_host
        self._mail_smtp_port = mail_smtp_port
        self._mail_smtp_user = mail_smtp_user
        self._mail_smtp_password = mail_smtp_password
        self._tool_names: list[str] = []
        self.mcp = FastMCP("crossborder-fulfill-copilot")
        self._register_all_tools()

    def registered_tool_names(self) -> list[str]:
        return list(self._tool_names)

    def _register_all_tools(self) -> None:
        tools = [
            ("readonly_sql_query", self.readonly_sql_query),
            ("get_order_fulfillment_context", self.get_order_fulfillment_context),
            ("compare_shipping_channels", self.compare_shipping_channels),
            ("search_logistics_policy_rag", self.search_logistics_policy_rag),
            ("calc_replenishment_with_margin", self.calc_replenishment_with_margin),
            ("get_reconciliation_variances", self.get_reconciliation_variances),
            ("submit_order_reroute", self.submit_order_reroute),
            ("send_ops_notification_email", self.send_ops_notification_email),
        ]
        for name, fn in tools:
            self.mcp.tool(name=name)(fn)
            self._tool_names.append(name)

    # ---- 6 个 Read-Only 工具 ----

    def readonly_sql_query(self, raw_sql: str) -> dict[str, Any]:
        """执行经过 sqlglot AST 只读白名单校验的安全 MySQL 查询（LIMIT <= 100，cb_readonly 账号）。"""
        self.permission_policy.assert_can_execute("readonly_sql_query")
        validated = self._sql_policy.validate(raw_sql)
        rows = self._sql_port.execute_readonly(validated)
        return {
            "sqlExecuted": validated.sql,
            "tables": list(validated.tables),
            "rowCount": len(rows),
            "rows": rows,
        }

    def get_order_fulfillment_context(self, order_no: str) -> dict[str, Any]:
        """调用 Java OMS/WMS 聚合接口查询订单明细与 4 仓实时库存快照。"""
        self.permission_policy.assert_can_execute("get_order_fulfillment_context")
        return self._core.get_order_context(order_no)

    def compare_shipping_channels(
        self,
        origin_warehouse_code: str,
        destination_zone: str,
        destination_zip: str,
        weight_kg: float,
        longest_side_cm: float,
        current_carrier_code: str = "UPS_GROUND",
    ) -> dict[str, Any]:
        """调用 Java TMS 确定性运费规则引擎比价，严禁大模型自行口算运费。"""
        self.permission_policy.assert_can_execute("compare_shipping_channels")
        return self._core.compare_shipping_channels(
            {
                "originWarehouseCode": origin_warehouse_code,
                "destinationZone": destination_zone,
                "destinationZip": destination_zip,
                "weightKg": weight_kg,
                "longestSideCm": longest_side_cm,
                "currentCarrierCode": current_carrier_code,
            }
        )

    def search_logistics_policy_rag(self, query: str, top_k: int = 3) -> list[dict[str, Any]]:
        """在 8 份跨境物流/平台政策与内部 SOP 知识库执行 Hybrid RAG 检索，返回强溯源原文出处。"""
        self.permission_policy.assert_can_execute("search_logistics_policy_rag")
        return [citation.to_dict() for citation in self._rag.search(query, top_k=top_k)]

    def calc_replenishment_with_margin(self, warehouse_code: str, local_sku: str) -> dict[str, Any]:
        """调用 Java WMS + FIN 确定性接口计算海空协同补货方案（自带负毛利与高退货阻断）。"""
        self.permission_policy.assert_can_execute("calc_replenishment_with_margin")
        return self._core.calculate_replenishment(warehouse_code, local_sku)

    def get_reconciliation_variances(self) -> dict[str, Any]:
        """调用 Java FIN 接口查询 T+14 财务账实差异明细与可申诉金额。"""
        self.permission_policy.assert_can_execute("get_reconciliation_variances")
        return self._core.get_reconciliation_summary()

    # ---- 1 个 Write-HITL 强门禁工具 ----

    def submit_order_reroute(
        self,
        order_no: str,
        target_warehouse_code: str,
        target_carrier_code: str,
        new_shipping_fee_usd: float,
        idempotency_key: str,
        approved_by: str,
        approval_decision: str,
        ticket_no: str | None = None,
    ) -> dict[str, Any]:
        """高危写操作：仅在人工显式 APPROVE 恢复后允许回调 Java Core 改仓锁库存。"""
        decision = ApprovalDecision(
            decision=approval_decision,
            approved_by=approved_by,
            idempotency_key=idempotency_key,
        )
        self.permission_policy.assert_can_execute("submit_order_reroute", approval=decision)
        return self._core.reroute_order(
            order_no,
            {
                "targetWarehouseCode": target_warehouse_code,
                "targetCarrierCode": target_carrier_code,
                "newShippingFeeUsd": new_shipping_fee_usd,
                "idempotencyKey": decision.idempotency_key,
                "approvedBy": decision.approved_by,
                "ticketNo": ticket_no or order_no,
            },
        )

    # ---- 1 个 Notify 通知闭环工具 ----

    def send_ops_notification_email(
        self,
        recipient: str,
        subject: str,
        body: str,
    ) -> dict[str, Any]:
        """审批完成后的运营通知工具：默认安全模拟写审计日志，开启 SMTP 开关后真发邮件。"""
        self.permission_policy.assert_can_execute("send_ops_notification_email")
        if not self._mail_smtp_enabled:
            logger.info("ops_email_simulated recipient=%s subject=%s", recipient, subject)
            return {
                "sent": True,
                "mode": "SIMULATED_AUDIT_LOG",
                "recipient": recipient,
                "subject": subject,
            }

        msg = EmailMessage()
        msg["From"] = self._mail_smtp_user
        msg["To"] = recipient
        msg["Subject"] = subject
        msg.set_content(body)
        with smtplib.SMTP_SSL(self._mail_smtp_host, self._mail_smtp_port, timeout=10) as server:
            server.login(self._mail_smtp_user, self._mail_smtp_password)
            server.send_message(msg)
        return {
            "sent": True,
            "mode": "SMTP_LIVE",
            "recipient": recipient,
            "subject": subject,
        }


def create_mcp_toolbox(
    *,
    core_port: SupplyChainCorePort,
    sql_policy: SqlSafetyPolicy,
    sql_port: ReadOnlySqlPort,
    rag_retriever: PolicyRetrieverPort,
    mail_smtp_enabled: bool = False,
) -> McpToolbox:
    return McpToolbox(
        core_port=core_port,
        sql_policy=sql_policy,
        sql_port=sql_port,
        rag_retriever=rag_retriever,
        mail_smtp_enabled=mail_smtp_enabled,
    )
