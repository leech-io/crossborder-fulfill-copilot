"""DDD 基础设施层 · Java 供应链核心防腐层（Anti-Corruption Layer, ACL）。

实现 domain.ports.SupplyChainCorePort：
将 Java Core (:18095) 的 /internal/* REST 协议封装在基础设施层，
隔离 HTTP 状态码、重试与超时细节，使上层应用编排代码只面对干净的业务方法。
"""

from __future__ import annotations

from typing import Any

import httpx


class JavaCoreUpstreamError(RuntimeError):
    """调用 Java Core 内部服务失败时抛出的统一基础设施异常。"""


class JavaCoreAclClient:
    """Java Core REST 防腐层客户端。"""

    def __init__(self, base_url: str, timeout_seconds: float = 10.0) -> None:
        self.base_url = base_url.rstrip("/")
        self.timeout_seconds = timeout_seconds

    def _request(
        self,
        method: str,
        path: str,
        *,
        params: dict[str, Any] | None = None,
        json_body: dict[str, Any] | None = None,
    ) -> Any:
        url = f"{self.base_url}{path}"
        try:
            with httpx.Client(timeout=self.timeout_seconds) as client:
                resp = client.request(method, url, params=params, json=json_body)
            if resp.status_code >= 400:
                raise JavaCoreUpstreamError(
                    f"Java Core {method} {path} failed with HTTP {resp.status_code}: {resp.text}"
                )
            return resp.json()
        except httpx.HTTPError as exc:
            raise JavaCoreUpstreamError(f"Java Core {method} {path} network error: {exc}") from exc

    def list_tickets(self, platform: str | None = None) -> list[dict[str, Any]]:
        params = {"platform": platform} if platform else None
        return self._request("GET", "/internal/oms/tickets", params=params)

    def get_order_context(self, order_no: str) -> dict[str, Any]:
        return self._request("GET", f"/internal/oms/orders/{order_no}")

    def compare_shipping_channels(self, payload: dict[str, Any]) -> dict[str, Any]:
        return self._request("POST", "/internal/tms/rates/compare", json_body=payload)

    def compare_split_vs_consolidate(self, payload: dict[str, Any]) -> dict[str, Any]:
        return self._request("POST", "/internal/tms/rates/split-vs-consolidate", json_body=payload)

    def get_inventory_radar(self) -> dict[str, Any]:
        return self._request("GET", "/internal/wms/inventory/radar")

    def calculate_replenishment(self, warehouse_code: str, local_sku: str) -> dict[str, Any]:
        return self._request(
            "POST",
            "/internal/wms/replenishment/calc",
            json_body={"warehouseCode": warehouse_code, "localSku": local_sku},
        )

    def get_reconciliation_summary(self) -> dict[str, Any]:
        return self._request("GET", "/internal/fin/reconciliation/summary")

    def reroute_order(self, order_no: str, payload: dict[str, Any]) -> dict[str, Any]:
        return self._request("POST", f"/internal/oms/orders/{order_no}/reroute", json_body=payload)

    def resolve_sku_mapping(self, payload: dict[str, Any]) -> dict[str, Any]:
        return self._request("POST", "/internal/oms/mapping/resolve", json_body=payload)

    def trigger_platform_sync(self, simulate_429: bool = True) -> dict[str, Any]:
        return self._request(
            "POST",
            "/internal/connector/sync/trigger",
            params={"simulate429": str(simulate_429).lower()},
        )

    def get_connector_status(self) -> dict[str, Any]:
        return self._request("GET", "/internal/connector/status")

    def reset_sandbox(self) -> dict[str, Any]:
        return self._request("POST", "/internal/sandbox/reset")
