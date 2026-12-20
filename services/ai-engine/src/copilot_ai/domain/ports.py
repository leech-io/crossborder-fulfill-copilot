"""DDD 领域核心层 · 端口接口抽象（Ports / Dependency Inversion）。

等价于 Java 的 interface 层：
- 领域层与应用层只依赖这里的 Protocol 接口，绝不直接 import 具体的 HTTP/MySQL/Redis/OpenAI 实现；
- 基础设施层（infrastructure/）负责提供真实实现；
- 单元测试可以无缝注入轻量 Stub/Fake，做到秒级运行、零外网依赖。
"""

from __future__ import annotations

from typing import Any, Protocol

from copilot_ai.domain.model import (
    LlmMessage,
    LlmResponse,
    PolicyCitation,
    TraceRecord,
    ValidatedSql,
)


class LlmGatewayPort(Protocol):
    """大模型网关端口：屏蔽 DeepSeek / Qwen / OpenAI 等厂商差异与主备降级细节。"""

    def complete(self, messages: list[LlmMessage], temperature: float = 0.0) -> LlmResponse: ...


class PolicyRetrieverPort(Protocol):
    """政策知识库混合检索端口（Hybrid RAG）。"""

    def search(self, query: str, top_k: int = 3) -> list[PolicyCitation]: ...


class ReadOnlySqlPort(Protocol):
    """只读 SQL 执行端口：强制入参为 ValidatedSql 值对象，底层绑定 MySQL cb_readonly 账号。"""

    def execute_readonly(self, validated_sql: ValidatedSql) -> list[dict[str, Any]]: ...


class TraceRepositoryPort(Protocol):
    """全链路审计日志仓储端口（对应 MySQL ai_agent_trace 表）。"""

    def save(self, trace: TraceRecord) -> None: ...

    def list_recent(self, limit: int = 20) -> list[dict[str, Any]]: ...


class SupplyChainCorePort(Protocol):
    """Java 供应链核心底座防腐层端口（Anti-Corruption Layer）。"""

    def list_tickets(self, platform: str | None = None) -> list[dict[str, Any]]: ...

    def get_order_context(self, order_no: str) -> dict[str, Any]: ...

    def compare_shipping_channels(self, payload: dict[str, Any]) -> dict[str, Any]: ...

    def compare_split_vs_consolidate(self, payload: dict[str, Any]) -> dict[str, Any]: ...

    def get_inventory_radar(self) -> dict[str, Any]: ...

    def calculate_replenishment(self, warehouse_code: str, local_sku: str) -> dict[str, Any]: ...

    def get_reconciliation_summary(self) -> dict[str, Any]: ...

    def reroute_order(self, order_no: str, payload: dict[str, Any]) -> dict[str, Any]: ...

    def resolve_sku_mapping(self, payload: dict[str, Any]) -> dict[str, Any]: ...

    def trigger_platform_sync(self, simulate_429: bool = True) -> dict[str, Any]: ...

    def get_connector_status(self) -> dict[str, Any]: ...

    def reset_sandbox(self) -> dict[str, Any]: ...
