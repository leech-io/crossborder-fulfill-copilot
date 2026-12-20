"""DDD 基础设施层 · 配置加载与敏感密钥脱敏。

所有密钥（DeepSeek API Key、MySQL/Redis 密码、SMTP 授权码）均从环境变量或本地 .env 注入，
日志与诊断接口统一调用 safe_summary() 输出脱敏摘要，杜绝明文泄露。
"""

from __future__ import annotations

from pathlib import Path
from typing import Any

from pydantic_settings import BaseSettings, SettingsConfigDict


def mask_secret(value: str | None) -> str:
    """对敏感凭证进行脱敏，仅保留前 3 位与末尾 2 位（短串直接隐藏）。"""
    if not value:
        return "<unset>"
    stripped = value.strip()
    if len(stripped) <= 6:
        return "***"
    return f"{stripped[:3]}***{stripped[-2:]}"


class Settings(BaseSettings):
    """AI 编排引擎运行时配置（支持 .env 与环境变量覆盖）。"""

    model_config = SettingsConfigDict(
        env_file=(Path(__file__).resolve().parents[3] / ".env", ".env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    ai_engine_host: str = "0.0.0.0"
    ai_engine_port: int = 18096
    java_core_base_url: str = "http://127.0.0.1:18095"

    # MySQL 8.4 双账号最小权限配置
    mysql_host: str = "127.0.0.1"
    mysql_port: int = 13306
    mysql_database: str = "crossborder_copilot"
    mysql_readonly_user: str = "cb_readonly"
    mysql_readonly_password: str = "cb_ro_local_pass"
    mysql_app_user: str = "cb_app"
    mysql_app_password: str = "cb_app_local_pass"
    sql_query_timeout_seconds: int = 5

    # Redis 8.4（LangGraph HITL Checkpointer + 单 IP 限流）
    redis_url: str = "redis://127.0.0.1:16379/0"
    rate_limit_per_minute: int = 10

    # 主模型（默认 DeepSeek OpenAI 兼容端点）
    primary_llm_provider: str = "deepseek"
    primary_llm_base_url: str = "https://api.deepseek.com/v1"
    primary_llm_model: str = "deepseek-chat"
    primary_llm_api_key: str = ""
    primary_llm_timeout_seconds: float = 20.0

    # 备用模型（主模型 429 / 超时自动降级）
    fallback_llm_provider: str = "deepseek-fallback"
    fallback_llm_base_url: str = "https://api.deepseek.com/v1"
    fallback_llm_model: str = "deepseek-reasoner"
    fallback_llm_api_key: str = ""
    fallback_llm_timeout_seconds: float = 25.0

    # 云端 Embedding / Rerank（严禁在 2C4G 云服务器安装本地 PyTorch）
    embedding_api_base_url: str = "https://api.siliconflow.cn/v1"
    embedding_model: str = "BAAI/bge-m3"
    embedding_api_key: str = ""
    rerank_api_url: str = ""
    rerank_model: str = "BAAI/bge-reranker-v2-m3"
    rerank_api_key: str = ""

    # 每日美元预算熔断上限与知识库路径
    daily_budget_limit_usd: float = 2.00
    policy_knowledge_dir: str = "../../knowledge/policies"
    eval_report_path: str = "../../eval/latest_report.json"

    # 可选邮件通知闭环
    mail_smtp_enabled: bool = False
    mail_smtp_host: str = "smtp.qq.com"
    mail_smtp_port: int = 465
    mail_smtp_user: str = ""
    mail_smtp_password: str = ""
    mail_ops_recipient: str = ""

    def resolve_policy_dir(self) -> Path:
        configured = Path(self.policy_knowledge_dir)
        if configured.exists():
            return configured
        repo_relative = Path(__file__).resolve().parents[5] / "knowledge" / "policies"
        if repo_relative.exists():
            return repo_relative
        container_path = Path("/app/knowledge/policies")
        if container_path.exists():
            return container_path
        return configured

    def resolve_eval_report_path(self) -> Path:
        configured = Path(self.eval_report_path)
        if configured.exists():
            return configured
        return Path(__file__).resolve().parents[5] / "eval" / "latest_report.json"

    def safe_summary(self) -> dict[str, Any]:
        """返回安全脱敏后的配置快照，可放心写入日志或监控接口。"""
        return {
            "javaCoreBaseUrl": self.java_core_base_url,
            "mysqlHost": f"{self.mysql_host}:{self.mysql_port}/{self.mysql_database}",
            "mysqlReadonlyUser": self.mysql_readonly_user,
            "mysqlReadonlyPassword": mask_secret(self.mysql_readonly_password),
            "mysqlAppUser": self.mysql_app_user,
            "mysqlAppPassword": mask_secret(self.mysql_app_password),
            "redisConfigured": bool(self.redis_url),
            "primaryModel": f"{self.primary_llm_provider}:{self.primary_llm_model}",
            "primaryApiKey": mask_secret(self.primary_llm_api_key),
            "fallbackModel": f"{self.fallback_llm_provider}:{self.fallback_llm_model}",
            "fallbackApiKey": mask_secret(self.fallback_llm_api_key),
            "embeddingModel": self.embedding_model,
            "embeddingApiKey": mask_secret(self.embedding_api_key),
            "dailyBudgetLimitUsd": self.daily_budget_limit_usd,
            "rateLimitPerMinute": self.rate_limit_per_minute,
        }
