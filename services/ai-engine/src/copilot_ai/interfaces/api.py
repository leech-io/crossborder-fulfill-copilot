"""DDD 接口适配层 · FastAPI HTTP / SSE 网关与装配根（Composition Root）。

对外暴露 Spec 5.3 全部 5 个核心端点 + 健康检查：
- GET  /health
- POST /api/v1/agent/stream       (SSE 实时流式推送多智能体节点、RAG 引用与 HITL 中断)
- POST /api/v1/agent/approve      (人工审批 APPROVE / REJECT，从 Redis Checkpointer 唤醒写回)
- GET  /api/v1/dashboard/overview (控制台全量看板数据聚合)
- POST /api/v1/guardrail/test     (0 成本实时安全拦截测试沙盒，不调大模型、不碰数据库)
- POST /api/v1/sandbox/reset      (一键重置演示数据与 Redis 断点)
"""

from __future__ import annotations

import json
import logging
from collections.abc import Iterator

import redis
from fastapi import FastAPI, HTTPException, Request
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import StreamingResponse

from copilot_ai.application.agent_orchestrator import AgentOrchestrator
from copilot_ai.application.copilot_app_service import CopilotAppService
from copilot_ai.domain.policies import (
    BudgetCircuitBreaker,
    BudgetExceededError,
    SqlSafetyPolicy,
    ToolPermissionPolicy,
)
from copilot_ai.infrastructure.config import Settings
from copilot_ai.infrastructure.java_core_acl import JavaCoreAclClient, JavaCoreUpstreamError
from copilot_ai.infrastructure.llm_router import ResilientLlmRouter
from copilot_ai.infrastructure.mysql_readonly_executor import MysqlReadOnlyExecutor
from copilot_ai.infrastructure.rag.indexer import CloudEmbeddingClient
from copilot_ai.infrastructure.rag.retriever import HybridPolicyRetriever
from copilot_ai.infrastructure.redis_checkpointer import RedisCheckpointSaver, RedisIpRateLimiter
from copilot_ai.infrastructure.trace_repository import MysqlTraceRepository
from copilot_ai.interfaces.schemas import (
    AgentApproveRequest,
    AgentStreamRequest,
    GuardrailTestRequest,
)

logger = logging.getLogger(__name__)


def _format_sse(event: str, data: dict) -> str:
    return f"event: {event}\ndata: {json.dumps(data, ensure_ascii=False)}\n\n"


def _extract_client_ip(request: Request) -> str:
    forwarded = request.headers.get("x-forwarded-for")
    if forwarded:
        return forwarded.split(",")[0].strip()
    return request.client.host if request.client else "unknown"


def create_app(
    *,
    app_service: CopilotAppService,
    rate_limiter: RedisIpRateLimiter | None = None,
) -> FastAPI:
    app = FastAPI(
        title="CrossBorder-Fulfill-Copilot AI Engine",
        version="0.1.0",
        description="DDD 4-Layer AI Orchestration Gateway (LangGraph + Redis Checkpointer + Hybrid RAG + FastMCP)",
    )
    app.add_middleware(
        CORSMiddleware,
        allow_origins=["*"],
        allow_credentials=True,
        allow_methods=["*"],
        allow_headers=["*"],
    )

    def enforce_rate_limit(request: Request) -> None:
        if rate_limiter is None:
            return
        client_ip = _extract_client_ip(request)
        allowed, _ = rate_limiter.allow_request(client_ip)
        if not allowed:
            raise HTTPException(
                status_code=429,
                detail="请求过于频繁，已触发公网单 IP 限流保护，请 1 分钟后再试",
            )

    @app.get("/health")
    def health() -> dict[str, str]:
        return {"status": "UP", "service": "copilot-ai-engine"}

    @app.post("/api/v1/agent/stream")
    def agent_stream(payload: AgentStreamRequest, request: Request) -> StreamingResponse:
        enforce_rate_limit(request)

        def event_generator() -> Iterator[str]:
            try:
                for event_name, event_data in app_service.stream_agent(
                    thread_id=payload.thread_id,
                    user_query=payload.query,
                    ticket_no=payload.ticket_no,
                    order_no=payload.order_no,
                ):
                    yield _format_sse(event_name, event_data)
            except BudgetExceededError as exc:
                yield _format_sse("error", {"code": "BUDGET_EXCEEDED", "message": str(exc)})
            except JavaCoreUpstreamError as exc:
                yield _format_sse("error", {"code": "UPSTREAM_ERROR", "message": str(exc)})
            except Exception as exc:  # noqa: BLE001
                logger.exception("agent_stream_unexpected_error")
                yield _format_sse("error", {"code": "INTERNAL_ERROR", "message": str(exc)})

        return StreamingResponse(
            event_generator(),
            media_type="text/event-stream",
            headers={
                "Cache-Control": "no-cache",
                "Connection": "keep-alive",
                "X-Accel-Buffering": "no",
            },
        )

    @app.post("/api/v1/agent/approve")
    def agent_approve(payload: AgentApproveRequest, request: Request) -> dict:
        enforce_rate_limit(request)
        try:
            return app_service.approve_action(
                thread_id=payload.thread_id,
                decision=payload.decision,
                approved_by=payload.approved_by,
                idempotency_key=payload.idempotency_key,
                comment=payload.comment,
            )
        except ValueError as exc:
            raise HTTPException(status_code=400, detail=str(exc)) from exc
        except JavaCoreUpstreamError as exc:
            raise HTTPException(status_code=502, detail=str(exc)) from exc

    @app.get("/api/v1/dashboard/overview")
    def dashboard_overview() -> dict:
        try:
            return app_service.get_dashboard_overview()
        except JavaCoreUpstreamError as exc:
            raise HTTPException(status_code=502, detail=str(exc)) from exc

    @app.post("/api/v1/guardrail/test")
    def guardrail_test(payload: GuardrailTestRequest, request: Request) -> dict:
        enforce_rate_limit(request)
        return app_service.test_guardrail(
            input_text=payload.input_text,
            test_type=payload.test_type,
        )

    @app.post("/api/v1/sandbox/reset")
    def sandbox_reset(request: Request) -> dict:
        enforce_rate_limit(request)
        try:
            return app_service.reset_sandbox()
        except JavaCoreUpstreamError as exc:
            raise HTTPException(status_code=502, detail=str(exc)) from exc

    return app


def build_production_app(settings: Settings | None = None) -> FastAPI:
    """装配根（Composition Root）：按 DDD 依赖倒置组装全部基础设施实现与应用服务。"""
    cfg = settings or Settings()
    redis_client = redis.Redis.from_url(cfg.redis_url, decode_responses=False)
    checkpointer = RedisCheckpointSaver(redis_client)
    rate_limiter = RedisIpRateLimiter(redis_client, limit_per_minute=cfg.rate_limit_per_minute)

    budget_breaker = BudgetCircuitBreaker(daily_limit_usd=cfg.daily_budget_limit_usd)
    llm_router = ResilientLlmRouter.from_settings(cfg, budget_breaker=budget_breaker)
    sql_policy = SqlSafetyPolicy()
    permission_policy = ToolPermissionPolicy()

    core_acl = JavaCoreAclClient(cfg.java_core_base_url)
    readonly_sql = MysqlReadOnlyExecutor(cfg)
    trace_repo = MysqlTraceRepository(cfg)

    embedding_client = CloudEmbeddingClient(
        base_url=cfg.embedding_api_base_url,
        model=cfg.embedding_model,
        api_key=cfg.embedding_api_key,
    )
    rag_retriever = HybridPolicyRetriever(
        policy_dir=cfg.resolve_policy_dir(),
        embedding_client=embedding_client,
        rerank_api_url=cfg.rerank_api_url,
        rerank_model=cfg.rerank_model,
        rerank_api_key=cfg.rerank_api_key,
    )

    orchestrator = AgentOrchestrator(
        core_port=core_acl,
        rag_retriever=rag_retriever,
        trace_repo=trace_repo,
        checkpointer=checkpointer,
        llm_gateway=llm_router,
        sql_policy=sql_policy,
        sql_port=readonly_sql,
        permission_policy=permission_policy,
    )
    app_service = CopilotAppService(
        orchestrator=orchestrator,
        core_port=core_acl,
        sql_policy=sql_policy,
        trace_repo=trace_repo,
        checkpointer=checkpointer,
        permission_policy=permission_policy,
        budget_breaker=budget_breaker,
        eval_report_path=cfg.resolve_eval_report_path(),
        safe_config_summary=cfg.safe_summary(),
    )
    return create_app(app_service=app_service, rate_limiter=rate_limiter)


app = build_production_app()
