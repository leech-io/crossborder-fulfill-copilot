"""DDD 基础设施层 · AI 全链路审计追踪仓储（实现 domain.ports.TraceRepositoryPort）。

负责将每个 LangGraph 节点的执行耗时、模型/降级状态、SQL AST 校验结果、RAG 引用出处
与 Token 美元成本持久化写入 MySQL ai_agent_trace 表（使用 cb_app 应用账号）。
"""

from __future__ import annotations

import json
import logging
from datetime import date, datetime
from decimal import Decimal
from typing import Any

import pymysql
from pymysql.cursors import DictCursor

from copilot_ai.domain.model import TraceRecord
from copilot_ai.infrastructure.config import Settings

logger = logging.getLogger(__name__)


class MysqlTraceRepository:
    """持久化与查询 ai_agent_trace 表的 MySQL 仓储实现。"""

    def __init__(self, settings: Settings) -> None:
        self._settings = settings

    def _connect(self) -> pymysql.connections.Connection:
        return pymysql.connect(
            host=self._settings.mysql_host,
            port=self._settings.mysql_port,
            user=self._settings.mysql_app_user,
            password=self._settings.mysql_app_password,
            database=self._settings.mysql_database,
            charset="utf8mb4",
            connect_timeout=5,
            read_timeout=5,
            write_timeout=5,
            cursorclass=DictCursor,
            autocommit=True,
        )

    def save(self, trace: TraceRecord) -> None:
        sql = """
            INSERT INTO ai_agent_trace (
                trace_id, thread_id, ticket_no, agent_node, model_used,
                fallback_triggered, tool_calls_json, sql_executed, sql_ast_passed,
                rag_citations_json, prompt_tokens, completion_tokens, cost_usd,
                latency_ms, status
            ) VALUES (
                %s, %s, %s, %s, %s,
                %s, %s, %s, %s,
                %s, %s, %s, %s,
                %s, %s
            )
        """
        params = (
            trace.trace_id,
            trace.thread_id,
            trace.ticket_no,
            trace.agent_node,
            trace.model_used,
            1 if trace.fallback_triggered else 0,
            json.dumps(trace.tool_calls, ensure_ascii=False) if trace.tool_calls else None,
            trace.sql_executed,
            None if trace.sql_ast_passed is None else (1 if trace.sql_ast_passed else 0),
            json.dumps(trace.rag_citations, ensure_ascii=False) if trace.rag_citations else None,
            trace.prompt_tokens,
            trace.completion_tokens,
            round(trace.cost_usd, 6),
            trace.latency_ms,
            trace.status,
        )
        try:
            conn = self._connect()
            try:
                with conn.cursor() as cursor:
                    cursor.execute(sql, params)
            finally:
                conn.close()
        except Exception as exc:  # noqa: BLE001
            # 审计写库异常不能反向中断主业务流程，记录告警供排查
            logger.warning("trace_persist_failed trace_id=%s node=%s err=%s", trace.trace_id, trace.agent_node, exc)

    def list_recent(self, limit: int = 20) -> list[dict[str, Any]]:
        safe_limit = max(1, min(int(limit), 100))
        sql = """
            SELECT id, trace_id, thread_id, ticket_no, agent_node, model_used,
                   fallback_triggered, tool_calls_json, sql_executed, sql_ast_passed,
                   rag_citations_json, prompt_tokens, completion_tokens, cost_usd,
                   latency_ms, status, created_at
            FROM ai_agent_trace
            ORDER BY id DESC
            LIMIT %s
        """
        conn = self._connect()
        try:
            with conn.cursor() as cursor:
                cursor.execute(sql, (safe_limit,))
                rows = cursor.fetchall()
        finally:
            conn.close()

        result: list[dict[str, Any]] = []
        for row in rows:
            result.append(
                {
                    "id": row["id"],
                    "traceId": row["trace_id"],
                    "threadId": row["thread_id"],
                    "ticketNo": row["ticket_no"],
                    "agentNode": row["agent_node"],
                    "modelUsed": row["model_used"],
                    "fallbackTriggered": bool(row["fallback_triggered"]),
                    "toolCalls": json.loads(row["tool_calls_json"]) if row["tool_calls_json"] else [],
                    "sqlExecuted": row["sql_executed"],
                    "sqlAstPassed": None if row["sql_ast_passed"] is None else bool(row["sql_ast_passed"]),
                    "ragCitations": json.loads(row["rag_citations_json"]) if row["rag_citations_json"] else [],
                    "promptTokens": int(row["prompt_tokens"] or 0),
                    "completionTokens": int(row["completion_tokens"] or 0),
                    "costUsd": float(row["cost_usd"]) if isinstance(row["cost_usd"], Decimal) else float(row["cost_usd"] or 0),
                    "latencyMs": int(row["latency_ms"] or 0),
                    "status": row["status"],
                    "createdAt": row["created_at"].isoformat()
                    if isinstance(row["created_at"], (datetime, date))
                    else str(row["created_at"]),
                }
            )
        return result
