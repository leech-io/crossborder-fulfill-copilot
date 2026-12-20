"""DDD 领域核心层 · 领域服务与核心业务策略（Domain Services / Policies）。

包含 4 个核心纯领域策略（均无网络/数据库副作用，单测零外部依赖）：
1. SqlSafetyPolicy       — sqlglot AST 只读 SQL 白名单校验 + 强制 LIMIT <= 100
2. BudgetCircuitBreaker  — 每日大模型 USD 预算熔断器（防止公网演示被刷爆账单）
3. ToolPermissionPolicy  — MCP 工具读写分权与 HITL 审批强制门禁
4. HybridRanker          — BM25 与向量检索结果的倒数排名融合（RRF）纯算法
"""

from __future__ import annotations

import threading
from datetime import date, datetime, timezone
from typing import Sequence

import sqlglot
from sqlglot import exp

from copilot_ai.domain.model import ApprovalDecision, ToolPermissionLevel, ValidatedSql


class DomainRuleError(Exception):
    """领域层基础异常。"""


class SqlSafetyError(DomainRuleError):
    """SQL 未通过 AST 只读安全校验时抛出的领域异常。"""


class BudgetExceededError(DomainRuleError):
    """超出每日大模型美元预算上限时抛出的熔断异常。"""


class ToolPermissionError(DomainRuleError):
    """越权调用高危写操作工具（未经过人工审批）时抛出的门禁异常。"""


ALLOWED_BUSINESS_TABLES: frozenset[str] = frozenset(
    {
        "platform_sku_mapping",
        "oms_order",
        "oms_order_item",
        "oms_exception_ticket",
        "wms_warehouse",
        "wms_inventory",
        "wms_replenishment_plan",
        "tms_carrier_rate",
        "fin_platform_settlement",
        "ai_agent_trace",
    }
)

FORBIDDEN_FUNCTIONS: frozenset[str] = frozenset(
    {
        "sleep",
        "benchmark",
        "load_file",
        "sys_exec",
        "sys_eval",
        "pg_sleep",
        "get_lock",
        "release_lock",
    }
)

FORBIDDEN_SCHEMAS: frozenset[str] = frozenset(
    {
        "information_schema",
        "mysql",
        "performance_schema",
        "sys",
    }
)

FORBIDDEN_AST_NODE_TYPES: tuple[type[exp.Expression], ...] = (
    exp.Insert,
    exp.Update,
    exp.Delete,
    exp.Drop,
    exp.Create,
    exp.Alter,
    exp.TruncateTable,
    exp.Merge,
    exp.Command,
    exp.Grant,
    exp.Revoke,
    exp.Into,
    exp.Set,
    exp.Transaction,
    exp.Commit,
    exp.Rollback,
    exp.Lock,
)


class SqlSafetyPolicy:
    """sqlglot AST 只读 SQL 校验策略。

    核心防线：
    - 仅允许单条顶层 SELECT / UNION(只读) 语句（支持只读 CTE WITH ... SELECT）。
    - 严禁任何 DML/DDL/事务/文件导出（INTO OUTFILE / DUMPFILE）。
    - 严禁跨库访问与系统库（information_schema / mysql / performance_schema / sys）。
    - 严禁危险函数（SLEEP / BENCHMARK / LOAD_FILE 等）。
    - 严格校验所引用实体表全部位于 10 张业务表白名单内。
    - 自动注入或截断 LIMIT <= max_limit（默认 100）。
    """

    def __init__(
        self,
        allowed_tables: frozenset[str] = ALLOWED_BUSINESS_TABLES,
        max_limit: int = 100,
    ) -> None:
        self.allowed_tables = allowed_tables
        self.max_limit = max_limit

    def validate(self, raw_sql: str) -> ValidatedSql:
        cleaned = (raw_sql or "").strip()
        if not cleaned:
            raise SqlSafetyError("SQL 语句不能为空")

        lowered = cleaned.lower()
        if "into outfile" in lowered or "into dumpfile" in lowered:
            raise SqlSafetyError("禁止使用 INTO OUTFILE / INTO DUMPFILE 导出文件")

        try:
            statements = [stmt for stmt in sqlglot.parse(cleaned, read="mysql") if stmt is not None]
        except Exception as exc:  # noqa: BLE001
            raise SqlSafetyError(f"SQL 语法解析失败（已拦截）：{exc}") from exc

        if len(statements) != 1:
            raise SqlSafetyError(f"仅允许执行单条 SELECT 查询，检测到 {len(statements)} 条语句（疑似堆叠注入）")

        root = statements[0]
        if not isinstance(root, (exp.Select, exp.Union)):
            raise SqlSafetyError(f"仅允许只读 SELECT 查询，拒绝语句类型：{root.__class__.__name__}")

        # 递归扫描整棵 AST，禁止任何写操作或危险子句嵌套在子查询/CTE 中
        for node in root.walk():
            if isinstance(node, FORBIDDEN_AST_NODE_TYPES):
                raise SqlSafetyError(f"检测到禁止的 SQL AST 节点：{node.__class__.__name__}")

            if isinstance(node, exp.Anonymous):
                fn_name = (node.name or "").lower()
                if fn_name in FORBIDDEN_FUNCTIONS:
                    raise SqlSafetyError(f"检测到禁止调用的危险函数：{fn_name}()")

            if isinstance(node, exp.Func):
                fn_name = (node.sql_name() or "").lower()
                if fn_name in FORBIDDEN_FUNCTIONS:
                    raise SqlSafetyError(f"检测到禁止调用的危险函数：{fn_name}()")

        # 收集所有 CTE 别名，避免把 CTE 临时名误判为非白名单物理表
        cte_names: set[str] = {
            cte.alias_or_name.lower()
            for cte in root.find_all(exp.CTE)
            if cte.alias_or_name
        }

        referenced_tables: list[str] = []
        for table in root.find_all(exp.Table):
            schema_name = (table.db or "").lower()
            table_name = (table.name or "").lower()
            if schema_name:
                if schema_name in FORBIDDEN_SCHEMAS:
                    raise SqlSafetyError(f"禁止访问系统元数据表：{schema_name}.{table_name}")
                if schema_name != "crossborder_copilot":
                    raise SqlSafetyError(f"禁止跨库查询：{schema_name}.{table_name}")
            if table_name in cte_names:
                continue
            if table_name not in self.allowed_tables:
                raise SqlSafetyError(f"表 '{table_name}' 不在只读业务表白名单内")
            if table_name not in referenced_tables:
                referenced_tables.append(table_name)

        if not referenced_tables:
            raise SqlSafetyError("只读查询必须至少引用一张白名单业务表")

        # 强制注入或截断 LIMIT <= max_limit
        applied_limit = self._enforce_limit(root)
        safe_sql = root.sql(dialect="mysql")
        return ValidatedSql(
            sql=safe_sql,
            tables=tuple(referenced_tables),
            limit_applied=applied_limit,
        )

    def _enforce_limit(self, root: exp.Select | exp.Union) -> int:
        existing_limit = root.args.get("limit")
        if existing_limit is None:
            root.set("limit", exp.Limit(expression=exp.Literal.number(self.max_limit)))
            return self.max_limit

        limit_expr = existing_limit.expression
        if isinstance(limit_expr, exp.Literal) and limit_expr.is_int:
            requested = int(limit_expr.this)
            if requested <= 0 or requested > self.max_limit:
                existing_limit.set("expression", exp.Literal.number(self.max_limit))
                return self.max_limit
            return requested

        existing_limit.set("expression", exp.Literal.number(self.max_limit))
        return self.max_limit


class BudgetCircuitBreaker:
    """每日大模型美元预算熔断器（线程安全，按 UTC 日期自动重置）。"""

    def __init__(self, daily_limit_usd: float = 2.0) -> None:
        if daily_limit_usd <= 0:
            raise ValueError("daily_limit_usd must be positive")
        self.daily_limit_usd = daily_limit_usd
        self._lock = threading.Lock()
        self._current_day: date = datetime.now(timezone.utc).date()
        self._spent_today_usd: float = 0.0

    def _rollover_if_new_day(self) -> None:
        today = datetime.now(timezone.utc).date()
        if today != self._current_day:
            self._current_day = today
            self._spent_today_usd = 0.0

    @property
    def spent_today_usd(self) -> float:
        with self._lock:
            self._rollover_if_new_day()
            return round(self._spent_today_usd, 6)

    @property
    def remaining_today_usd(self) -> float:
        with self._lock:
            self._rollover_if_new_day()
            return round(max(0.0, self.daily_limit_usd - self._spent_today_usd), 6)

    def check_allowed(self) -> None:
        with self._lock:
            self._rollover_if_new_day()
            if self._spent_today_usd >= self.daily_limit_usd:
                raise BudgetExceededError(
                    f"已触发每日预算熔断：今日累计消耗 ${self._spent_today_usd:.4f} "
                    f"已达上限 ${self.daily_limit_usd:.2f}"
                )

    def record_spend(self, cost_usd: float) -> float:
        with self._lock:
            self._rollover_if_new_day()
            self._spent_today_usd += max(0.0, cost_usd)
            return round(self._spent_today_usd, 6)


DEFAULT_TOOL_PERMISSIONS: dict[str, ToolPermissionLevel] = {
    "readonly_sql_query": ToolPermissionLevel.READ_ONLY,
    "get_order_fulfillment_context": ToolPermissionLevel.READ_ONLY,
    "compare_shipping_channels": ToolPermissionLevel.READ_ONLY,
    "search_logistics_policy_rag": ToolPermissionLevel.READ_ONLY,
    "calc_replenishment_with_margin": ToolPermissionLevel.READ_ONLY,
    "get_reconciliation_variances": ToolPermissionLevel.READ_ONLY,
    "submit_order_reroute": ToolPermissionLevel.WRITE_HITL,
    "send_ops_notification_email": ToolPermissionLevel.NOTIFY_EXPLICIT,
}


class ToolPermissionPolicy:
    """MCP 工具读写权限策略：只读直放，高危写操作必须持有人工 APPROVE 凭证。"""

    def __init__(self, permission_map: dict[str, ToolPermissionLevel] | None = None) -> None:
        self._permissions = dict(permission_map or DEFAULT_TOOL_PERMISSIONS)

    def get_level(self, tool_name: str) -> ToolPermissionLevel:
        if tool_name not in self._permissions:
            raise ToolPermissionError(f"未注册的未知工具禁止执行：{tool_name}")
        return self._permissions[tool_name]

    def assert_can_execute(self, tool_name: str, approval: ApprovalDecision | None = None) -> None:
        level = self.get_level(tool_name)
        if level == ToolPermissionLevel.READ_ONLY:
            return
        if level == ToolPermissionLevel.WRITE_HITL:
            if approval is None or not approval.is_approved:
                raise ToolPermissionError(
                    f"高危写工具 '{tool_name}' 受 HITL 强门禁保护，必须经人工显式 APPROVE 后才能执行"
                )
            return
        # NOTIFY_EXPLICIT 允许在审批流后或用户显式触发时调用


class HybridRanker:
    """倒数排名融合算法（Reciprocal Rank Fusion, RRF）纯领域服务。

    将 BM25（精准匹配邮编/SKU/条款编号）与 Embedding 向量（语义匹配）两路排序融合，
    避免单一召回通道在专业术语或语义泛化上的盲区。
    """

    def __init__(self, rrf_k: int = 60) -> None:
        self.rrf_k = rrf_k

    def fuse(
        self,
        lexical_ranked_ids: Sequence[str],
        vector_ranked_ids: Sequence[str],
        lexical_weight: float = 0.55,
        vector_weight: float = 0.45,
    ) -> list[tuple[str, float]]:
        scores: dict[str, float] = {}
        for rank, chunk_id in enumerate(lexical_ranked_ids, start=1):
            scores[chunk_id] = scores.get(chunk_id, 0.0) + lexical_weight / (self.rrf_k + rank)
        for rank, chunk_id in enumerate(vector_ranked_ids, start=1):
            scores[chunk_id] = scores.get(chunk_id, 0.0) + vector_weight / (self.rrf_k + rank)
        return sorted(scores.items(), key=lambda item: item[1], reverse=True)
