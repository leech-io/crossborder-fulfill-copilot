"""DDD 基础设施层 · MySQL 只读查询执行器（实现 domain.ports.ReadOnlySqlPort）。

双重只读防线：
1. 入参强制类型为 ValidatedSql（必须经过 SqlSafetyPolicy 的 sqlglot AST 白名单校验）。
2. 数据库连接强制使用最小权限账号 cb_readonly（MySQL 仅授予 SELECT 权限），
   并在会话层设置只读事务与 5s MAX_EXECUTION_TIME 超时熔断。
"""

from __future__ import annotations

from datetime import date, datetime
from decimal import Decimal
from typing import Any

import pymysql
from pymysql.cursors import DictCursor

from copilot_ai.domain.model import ValidatedSql
from copilot_ai.infrastructure.config import Settings


def _normalize_row(row: dict[str, Any]) -> dict[str, Any]:
    """将 MySQL Decimal / datetime 转为 JSON 友好类型。"""
    normalized: dict[str, Any] = {}
    for key, value in row.items():
        if isinstance(value, Decimal):
            normalized[key] = float(value)
        elif isinstance(value, (datetime, date)):
            normalized[key] = value.isoformat()
        else:
            normalized[key] = value
    return normalized


class MysqlReadOnlyExecutor:
    """基于 cb_readonly 最小权限账号的只读 SQL 执行器。"""

    def __init__(self, settings: Settings) -> None:
        self._settings = settings

    def execute_readonly(self, validated_sql: ValidatedSql) -> list[dict[str, Any]]:
        if not isinstance(validated_sql, ValidatedSql):
            raise TypeError("execute_readonly requires a ValidatedSql value object")

        timeout_sec = max(1, int(self._settings.sql_query_timeout_seconds))
        timeout_ms = timeout_sec * 1000
        conn = pymysql.connect(
            host=self._settings.mysql_host,
            port=self._settings.mysql_port,
            user=self._settings.mysql_readonly_user,
            password=self._settings.mysql_readonly_password,
            database=self._settings.mysql_database,
            charset="utf8mb4",
            connect_timeout=timeout_sec,
            read_timeout=timeout_sec,
            write_timeout=timeout_sec,
            cursorclass=DictCursor,
            autocommit=True,
        )
        try:
            with conn.cursor() as cursor:
                cursor.execute("SET SESSION TRANSACTION READ ONLY")
                cursor.execute(f"SET SESSION MAX_EXECUTION_TIME = {timeout_ms}")
                cursor.execute(validated_sql.sql)
                rows = cursor.fetchall()
            return [_normalize_row(row) for row in rows]
        finally:
            conn.close()
