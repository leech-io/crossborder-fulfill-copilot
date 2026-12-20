"""TDD 测试 3：主备大模型 429/超时自动降级 + 每日 USD 预算熔断 + 密钥脱敏。"""

from __future__ import annotations

import pytest

from copilot_ai.domain.model import LlmMessage, LlmResponse, TokenUsage
from copilot_ai.domain.policies import BudgetCircuitBreaker, BudgetExceededError
from copilot_ai.infrastructure.config import Settings
from copilot_ai.infrastructure.llm_router import ResilientLlmRouter


class StubProviderClient:
    """可编程桩客户端：支持模拟 429 限流、超时或正常返回。"""

    def __init__(self, model_name: str, error: Exception | None = None, content: str = "ok") -> None:
        self.model_name = model_name
        self.error = error
        self.content = content
        self.calls = 0

    def chat(self, messages: list[LlmMessage], temperature: float = 0.0) -> LlmResponse:
        self.calls += 1
        if self.error is not None:
            raise self.error
        return LlmResponse(
            content=self.content,
            model_used=self.model_name,
            usage=TokenUsage(prompt_tokens=200, completion_tokens=100),
            cost_usd=0.00045,
            fallback_triggered=False,
        )


def test_router_falls_back_seamlessly_on_primary_429_rate_limit() -> None:
    primary = StubProviderClient("deepseek-chat", error=RuntimeError("HTTP 429 Too Many Requests"))
    fallback = StubProviderClient("deepseek-reasoner", content="fallback-diagnosis-ok")
    breaker = BudgetCircuitBreaker(daily_limit_usd=2.0)

    router = ResilientLlmRouter(primary=primary, fallback=fallback, budget_breaker=breaker)
    response = router.complete([LlmMessage(role="user", content="诊断工单 TTS-88312")])

    assert primary.calls == 1
    assert fallback.calls == 1
    assert response.fallback_triggered is True
    assert response.model_used == "deepseek-reasoner"
    assert response.content == "fallback-diagnosis-ok"
    assert breaker.spent_today_usd > 0


def test_router_falls_back_seamlessly_on_primary_timeout() -> None:
    primary = StubProviderClient("deepseek-chat", error=TimeoutError("Read timed out"))
    fallback = StubProviderClient("deepseek-reasoner", content="recovered-after-timeout")
    breaker = BudgetCircuitBreaker(daily_limit_usd=2.0)

    router = ResilientLlmRouter(primary=primary, fallback=fallback, budget_breaker=breaker)
    response = router.complete([LlmMessage(role="user", content="对比运费渠道")])

    assert response.fallback_triggered is True
    assert response.model_used == "deepseek-reasoner"
    assert response.content == "recovered-after-timeout"


def test_daily_budget_circuit_breaker_blocks_before_calling_llm() -> None:
    primary = StubProviderClient("deepseek-chat", content="should-not-run")
    fallback = StubProviderClient("deepseek-reasoner", content="should-not-run")
    breaker = BudgetCircuitBreaker(daily_limit_usd=0.001)
    breaker.record_spend(0.0015)

    router = ResilientLlmRouter(primary=primary, fallback=fallback, budget_breaker=breaker)
    with pytest.raises(BudgetExceededError):
        router.complete([LlmMessage(role="user", content="任何查询")])

    assert primary.calls == 0
    assert fallback.calls == 0


def test_settings_masks_api_keys_in_safe_summary() -> None:
    settings = Settings(
        primary_llm_api_key="sk-secret-deepseek-1234567890",
        fallback_llm_api_key="sk-secret-fallback-9876543210",
        mysql_app_password="super_secret_password",
    )
    summary = settings.safe_summary()
    rendered = str(summary)
    assert "1234567890" not in rendered
    assert "9876543210" not in rendered
    assert "super_secret_password" not in rendered
    assert "***" in rendered
