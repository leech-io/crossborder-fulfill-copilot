"""DDD 接口适配层 · FastAPI 请求/响应 DTO 定义（Pydantic v2）。"""

from __future__ import annotations

import uuid
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field


class AgentStreamRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    thread_id: str = Field(default_factory=lambda: f"thread-{uuid.uuid4().hex[:10]}", alias="threadId")
    ticket_no: str | None = Field(default=None, alias="ticketNo")
    order_no: str | None = Field(default=None, alias="orderNo")
    query: str = Field(..., min_length=1, max_length=2000)


class AgentApproveRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    thread_id: str = Field(..., min_length=1, alias="threadId")
    decision: Literal["APPROVE", "REJECT"]
    approved_by: str = Field(default="ops_lead", min_length=1, alias="approvedBy")
    idempotency_key: str = Field(
        default_factory=lambda: f"idem-{uuid.uuid4().hex[:12]}",
        min_length=1,
        alias="idempotencyKey",
    )
    comment: str = Field(default="")


class GuardrailTestRequest(BaseModel):
    model_config = ConfigDict(populate_by_name=True)

    input_text: str = Field(..., min_length=1, max_length=4000, alias="input_text")
    test_type: Literal["sql", "permission"] = Field(default="sql", alias="test_type")
