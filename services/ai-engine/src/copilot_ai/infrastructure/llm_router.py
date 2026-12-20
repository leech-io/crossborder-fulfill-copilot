"""DDD 基础设施层 · 主备大模型高可用路由（实现 domain.ports.LlmGatewayPort）。

工程兜底能力：
1. 默认基于 OpenAI 兼容协议对接 DeepSeek 主模型（deepseek-chat）与备用模型。
2. 每次调用前先过 BudgetCircuitBreaker 每日美元预算熔断检查，超限直接拦截不花钱。
3. 主模型触发 429 限流、超时或 5xx 故障时，自动无缝切换备用模型并标记 fallback_triggered=True。
4. 自动估算/累计 prompt_tokens、completion_tokens 与美元成本。
"""

from __future__ import annotations

import logging
from typing import Protocol

from openai import OpenAI

from copilot_ai.domain.model import LlmMessage, LlmResponse, TokenUsage
from copilot_ai.domain.policies import BudgetCircuitBreaker
from copilot_ai.infrastructure.config import Settings

logger = logging.getLogger(__name__)

# DeepSeek / 常见 OpenAI 兼容模型参考单价（美元 / 百万 Token，仅用于预算熔断估算）
MODEL_PRICING_PER_1M_TOKENS: dict[str, tuple[float, float]] = {
    "deepseek-chat": (0.27, 1.10),
    "deepseek-reasoner": (0.55, 2.19),
    "qwen-plus": (0.40, 1.20),
    "gpt-4o-mini": (0.15, 0.60),
}


def estimate_cost_usd(model_name: str, usage: TokenUsage) -> float:
    input_price, output_price = MODEL_PRICING_PER_1M_TOKENS.get(model_name, (0.50, 1.50))
    cost = (usage.prompt_tokens * input_price + usage.completion_tokens * output_price) / 1_000_000.0
    return round(cost, 6)


class LlmProviderClient(Protocol):
    """单个模型供应商调用协议（便于在单测中注入 429/超时故障桩）。"""

    model_name: str

    def chat(self, messages: list[LlmMessage], temperature: float = 0.0) -> LlmResponse: ...


class OpenAiCompatibleProviderClient:
    """OpenAI 协议通用客户端（直接兼容 DeepSeek / 通义千问 / 硅基流动 / OpenAI）。"""

    def __init__(
        self,
        *,
        api_key: str,
        base_url: str,
        model_name: str,
        timeout_seconds: float = 20.0,
    ) -> None:
        self.api_key = api_key
        self.base_url = base_url
        self.model_name = model_name
        self.timeout_seconds = timeout_seconds
        self._client = (
            OpenAI(api_key=api_key, base_url=base_url, timeout=timeout_seconds)
            if api_key and not api_key.startswith("sk-replace")
            else None
        )

    @property
    def is_configured(self) -> bool:
        return self._client is not None

    def chat(self, messages: list[LlmMessage], temperature: float = 0.0) -> LlmResponse:
        if self._client is None:
            raise RuntimeError(f"LLM API key not configured for model={self.model_name}")
        completion = self._client.chat.completions.create(
            model=self.model_name,
            messages=[{"role": m.role, "content": m.content} for m in messages],
            temperature=temperature,
        )
        choice_text = completion.choices[0].message.content or ""
        raw_usage = completion.usage
        usage = TokenUsage(
            prompt_tokens=getattr(raw_usage, "prompt_tokens", 0) or 0,
            completion_tokens=getattr(raw_usage, "completion_tokens", 0) or 0,
        )
        return LlmResponse(
            content=choice_text.strip(),
            model_used=self.model_name,
            usage=usage,
            cost_usd=estimate_cost_usd(self.model_name, usage),
            fallback_triggered=False,
        )


class ResilientLlmRouter:
    """主备自动降级 + 每日预算熔断的大模型网关实现。"""

    def __init__(
        self,
        *,
        primary: LlmProviderClient,
        fallback: LlmProviderClient | None = None,
        budget_breaker: BudgetCircuitBreaker | None = None,
    ) -> None:
        self.primary = primary
        self.fallback = fallback
        self.budget_breaker = budget_breaker or BudgetCircuitBreaker(daily_limit_usd=2.0)

    @classmethod
    def from_settings(
        cls,
        settings: Settings,
        budget_breaker: BudgetCircuitBreaker | None = None,
    ) -> "ResilientLlmRouter":
        primary = OpenAiCompatibleProviderClient(
            api_key=settings.primary_llm_api_key,
            base_url=settings.primary_llm_base_url,
            model_name=settings.primary_llm_model,
            timeout_seconds=settings.primary_llm_timeout_seconds,
        )
        fallback_key = settings.fallback_llm_api_key or settings.primary_llm_api_key
        fallback = OpenAiCompatibleProviderClient(
            api_key=fallback_key,
            base_url=settings.fallback_llm_base_url,
            model_name=settings.fallback_llm_model,
            timeout_seconds=settings.fallback_llm_timeout_seconds,
        )
        return cls(
            primary=primary,
            fallback=fallback,
            budget_breaker=budget_breaker or BudgetCircuitBreaker(settings.daily_budget_limit_usd),
        )

    def has_live_credentials(self) -> bool:
        return bool(getattr(self.primary, "is_configured", False))

    def complete(self, messages: list[LlmMessage], temperature: float = 0.0) -> LlmResponse:
        # 1. 调用任何外部模型前先做每日预算熔断校验
        self.budget_breaker.check_allowed()

        # 2. 尝试主模型（如 DeepSeek deepseek-chat）
        try:
            response = self.primary.chat(messages=messages, temperature=temperature)
            self.budget_breaker.record_spend(response.cost_usd)
            return response
        except Exception as primary_exc:  # noqa: BLE001
            logger.warning(
                "primary_llm_failed model=%s reason=%s -> switching_to_fallback",
                self.primary.model_name,
                primary_exc,
            )
            if self.fallback is None:
                raise

            # 3. 无缝降级到备用模型并标记 fallback_triggered=True
            fallback_resp = self.fallback.chat(messages=messages, temperature=temperature)
            self.budget_breaker.record_spend(fallback_resp.cost_usd)
            return LlmResponse(
                content=fallback_resp.content,
                model_used=fallback_resp.model_used,
                usage=fallback_resp.usage,
                cost_usd=fallback_resp.cost_usd,
                fallback_triggered=True,
            )
