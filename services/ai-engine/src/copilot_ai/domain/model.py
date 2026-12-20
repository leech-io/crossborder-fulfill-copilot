"""DDD 领域核心层 · 值对象（Value Objects）与聚合根（Aggregate Root）。

设计原则：
1. 本模块零外部框架依赖（不引入 FastAPI / Redis / MySQL / OpenAI SDK）。
2. 值对象全部使用 frozen dataclass 保证不可变性，且自带合法性约束。
3. 聚合根 AgentSession 封装审批状态机不变式，防止越过人工审批直接执行写库。
"""

from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime, timezone
from enum import Enum
from typing import Any


class ToolPermissionLevel(str, Enum):
    """MCP 工具权限分级，严格隔离只读查询与高危写回操作。"""

    READ_ONLY = "READ_ONLY"
    WRITE_HITL = "WRITE_HITL"
    NOTIFY_EXPLICIT = "NOTIFY_EXPLICIT"


class SessionStatus(str, Enum):
    """智能体会话聚合根的合法生命周期状态。"""

    RUNNING = "RUNNING"
    WAITING_APPROVAL = "WAITING_APPROVAL"
    EXECUTED = "EXECUTED"
    REJECTED = "REJECTED"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"


@dataclass(frozen=True, slots=True)
class ValidatedSql:
    """值对象：已通过 sqlglot AST 只读白名单校验的安全 SQL。

    下游只读数据库执行器（ReadOnlySqlPort）只接收 ValidatedSql 类型而不接收裸 str，
    从类型系统层面杜绝未经 AST 校验的 SQL 流入 MySQL。
    """

    sql: str
    tables: tuple[str, ...]
    limit_applied: int


@dataclass(frozen=True, slots=True)
class PolicyChunk:
    """值对象：政策文档切片单元（按 [页码 · 条款号] 切分）。"""

    chunk_id: str
    source_file: str
    section_ref: str
    heading: str
    content: str

    @property
    def citation_label(self) -> str:
        return f"[{self.source_file} · {self.section_ref}]"


@dataclass(frozen=True, slots=True)
class PolicyCitation:
    """值对象：Hybrid RAG 召回的强溯源引用条目。"""

    source_file: str
    section_ref: str
    heading: str
    excerpt: str
    score: float
    retrieval_channel: str = "hybrid_rrf"

    @property
    def citation_label(self) -> str:
        return f"[{self.source_file} · {self.section_ref}]"

    def to_dict(self) -> dict[str, Any]:
        return {
            "sourceFile": self.source_file,
            "sectionRef": self.section_ref,
            "citationLabel": self.citation_label,
            "heading": self.heading,
            "excerpt": self.excerpt,
            "score": round(self.score, 4),
            "retrievalChannel": self.retrieval_channel,
        }


@dataclass(frozen=True, slots=True)
class TokenUsage:
    """值对象：单次大模型调用的 Token 消耗统计。"""

    prompt_tokens: int = 0
    completion_tokens: int = 0

    @property
    def total_tokens(self) -> int:
        return self.prompt_tokens + self.completion_tokens


@dataclass(frozen=True, slots=True)
class LlmMessage:
    """值对象：与具体大模型 SDK 解耦的通用对话消息。"""

    role: str
    content: str


@dataclass(frozen=True, slots=True)
class LlmResponse:
    """值对象：大模型调用结果（含降级标记、模型名与美元成本）。"""

    content: str
    model_used: str
    usage: TokenUsage = field(default_factory=TokenUsage)
    cost_usd: float = 0.0
    fallback_triggered: bool = False


@dataclass(frozen=True, slots=True)
class ApprovalDecision:
    """值对象：人工审批决策（HITL 唤醒凭证）。"""

    decision: str
    approved_by: str
    idempotency_key: str
    comment: str = ""

    def __post_init__(self) -> None:
        normalized = self.decision.strip().upper()
        if normalized not in {"APPROVE", "REJECT"}:
            raise ValueError(f"Unsupported approval decision: {self.decision}")
        if not self.approved_by.strip():
            raise ValueError("approved_by must not be blank")
        if not self.idempotency_key.strip():
            raise ValueError("idempotency_key must not be blank")
        object.__setattr__(self, "decision", normalized)

    @property
    def is_approved(self) -> bool:
        return self.decision == "APPROVE"


@dataclass(frozen=True, slots=True)
class TraceRecord:
    """值对象：与 MySQL ai_agent_trace 16 列严格对齐的全链路审计记录。"""

    trace_id: str
    thread_id: str
    agent_node: str
    model_used: str
    ticket_no: str | None = None
    fallback_triggered: bool = False
    tool_calls: list[dict[str, Any]] = field(default_factory=list)
    sql_executed: str | None = None
    sql_ast_passed: bool | None = None
    rag_citations: list[dict[str, Any]] = field(default_factory=list)
    prompt_tokens: int = 0
    completion_tokens: int = 0
    cost_usd: float = 0.0
    latency_ms: int = 0
    status: str = "OK"
    created_at: str = field(default_factory=lambda: datetime.now(timezone.utc).isoformat())

    def to_dict(self) -> dict[str, Any]:
        return {
            "traceId": self.trace_id,
            "threadId": self.thread_id,
            "ticketNo": self.ticket_no,
            "agentNode": self.agent_node,
            "modelUsed": self.model_used,
            "fallbackTriggered": self.fallback_triggered,
            "toolCalls": self.tool_calls,
            "sqlExecuted": self.sql_executed,
            "sqlAstPassed": self.sql_ast_passed,
            "ragCitations": self.rag_citations,
            "promptTokens": self.prompt_tokens,
            "completionTokens": self.completion_tokens,
            "costUsd": round(self.cost_usd, 6),
            "latencyMs": self.latency_ms,
            "status": self.status,
            "createdAt": self.created_at,
        }


@dataclass
class AgentSession:
    """聚合根：一次异常排查与审批会话的领域状态保护壳。"""

    thread_id: str
    ticket_no: str | None = None
    status: SessionStatus = SessionStatus.RUNNING
    proposal: dict[str, Any] | None = None
    traces: list[TraceRecord] = field(default_factory=list)

    def suspend_for_approval(self, proposal: dict[str, Any]) -> None:
        if self.status != SessionStatus.RUNNING:
            raise ValueError(f"Cannot suspend session from status {self.status.value}")
        self.proposal = proposal
        self.status = SessionStatus.WAITING_APPROVAL

    def apply_approval(self, decision: ApprovalDecision) -> None:
        if self.status != SessionStatus.WAITING_APPROVAL:
            raise ValueError(f"Cannot apply approval when session status is {self.status.value}")
        self.status = SessionStatus.EXECUTED if decision.is_approved else SessionStatus.REJECTED

    def mark_completed(self) -> None:
        if self.status not in {SessionStatus.RUNNING, SessionStatus.EXECUTED, SessionStatus.REJECTED}:
            raise ValueError(f"Cannot mark completed from status {self.status.value}")
        self.status = SessionStatus.COMPLETED
