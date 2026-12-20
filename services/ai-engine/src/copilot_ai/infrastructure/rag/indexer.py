"""DDD 基础设施层 · Hybrid RAG 政策语料解析器与轻量化向量索引。

设计亮点（适配 2C4G 云服务器，严禁引入 PyTorch / 本地大模型权重）：
1. 按 Markdown 的 `## [Pxx §x.x] 标题` 结构化切分 `knowledge/policies/` 下全部 8 份政策文档，
   保留精确的文件名与页码/条款号元数据（自动跳过底部“文档中文说明”避免污染英文原文溯源，
   同时把条款内的中英双语关键词一并纳入索引）。
2. 当配置了 `EMBEDDING_API_KEY` 时，自动通过 OpenAI 兼容 HTTP 协议调用云端 Embedding API；
   未配置 Key 或离线单测时，自动使用零依赖的确定性双语哈希词向量，保证 100% 稳定可复现。
"""

from __future__ import annotations

import hashlib
import logging
import math
import re
from pathlib import Path
from typing import Sequence

import httpx

from copilot_ai.domain.model import PolicyChunk

logger = logging.getLogger(__name__)

SECTION_HEADER_RE = re.compile(r"^##\s+\[(?P<ref>P\d+\s+§[\d.]+)\]\s+(?P<heading>.+?)\s*$")
TOKEN_RE = re.compile(r"[a-z0-9_§.%-]+|[\u4e00-\u9fff]{1,2}", re.IGNORECASE)


def tokenize_bilingual(text: str) -> list[str]:
    """中英双语混合分词器：同时保留英文 SKU/邮编/数字（如 99701、128cm、P14）与中文单字/双字。"""
    lowered = text.lower()
    raw_tokens = TOKEN_RE.findall(lowered)
    tokens: list[str] = []
    for token in raw_tokens:
        tokens.append(token)
        # 对中文双字词同时拆分单字，提高中文提问对条款中短语的召回率
        if len(token) == 2 and all("\u4e00" <= ch <= "\u9fff" for ch in token):
            tokens.append(token[0])
            tokens.append(token[1])
    return tokens


def compute_local_hash_vector(text: str, dim: int = 256) -> list[float]:
    """轻量级确定性词袋哈希向量（零 PyTorch 依赖，用于离线测试或未配云端 Embedding 时的兜底）。"""
    vec = [0.0] * dim
    tokens = tokenize_bilingual(text)
    if not tokens:
        return vec
    for token in tokens:
        digest = hashlib.blake2b(token.encode("utf-8"), digest_size=8).digest()
        bucket = int.from_bytes(digest[:4], "big") % dim
        sign = 1.0 if (digest[4] & 1) == 0 else -1.0
        vec[bucket] += sign
    norm = math.sqrt(sum(v * v for v in vec))
    if norm > 0:
        vec = [v / norm for v in vec]
    return vec


class CloudEmbeddingClient:
    """OpenAI 兼容云端 Embedding 客户端（适配硅基流动 BGE-M3 / 通义 DashScope / OpenAI）。"""

    def __init__(
        self,
        *,
        base_url: str,
        model: str,
        api_key: str,
        timeout_seconds: float = 15.0,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.model = model
        self.api_key = api_key
        self.timeout_seconds = timeout_seconds

    @property
    def is_configured(self) -> bool:
        return bool(self.api_key and not self.api_key.startswith("sk-replace"))

    def embed_texts(self, texts: Sequence[str]) -> list[list[float]]:
        if not self.is_configured:
            return [compute_local_hash_vector(t) for t in texts]
        try:
            with httpx.Client(timeout=self.timeout_seconds) as client:
                resp = client.post(
                    f"{self.base_url}/embeddings",
                    headers={"Authorization": f"Bearer {self.api_key}"},
                    json={"model": self.model, "input": list(texts)},
                )
                resp.raise_for_status()
                data = resp.json()["data"]
                ordered = sorted(data, key=lambda item: item["index"])
                return [list(map(float, item["embedding"])) for item in ordered]
        except Exception as exc:  # noqa: BLE001
            logger.warning("cloud_embedding_failed model=%s err=%s -> fallback_local_vector", self.model, exc)
            return [compute_local_hash_vector(t) for t in texts]


class PolicyIndexer:
    """扫描 knowledge/policies/*.md 并按 [Pxx §x.x] 条款结构化切片。"""

    def __init__(self, policy_dir: Path) -> None:
        self.policy_dir = Path(policy_dir)

    def load_chunks(self) -> list[PolicyChunk]:
        if not self.policy_dir.exists():
            return []

        chunks: list[PolicyChunk] = []
        for md_path in sorted(self.policy_dir.glob("*.md")):
            chunks.extend(self._parse_markdown_file(md_path))
        return chunks

    def _parse_markdown_file(self, md_path: Path) -> list[PolicyChunk]:
        raw = md_path.read_text(encoding="utf-8")
        lines = raw.splitlines()
        file_chunks: list[PolicyChunk] = []

        current_ref: str | None = None
        current_heading: str = ""
        buffer: list[str] = []

        def flush() -> None:
            if current_ref is None:
                return
            body = "\n".join(line for line in buffer if line.strip() != "---").strip()
            if not body:
                return
            chunk_id = f"{md_path.name}::{current_ref}"
            file_chunks.append(
                PolicyChunk(
                    chunk_id=chunk_id,
                    source_file=md_path.name,
                    section_ref=current_ref,
                    heading=current_heading,
                    content=body,
                )
            )

        for line in lines:
            if line.startswith("## 文档中文说明"):
                # 底部中文速览仅供工程师阅读，不作为独立英文条款切片
                flush()
                current_ref = None
                buffer = []
                break
            match = SECTION_HEADER_RE.match(line.strip())
            if match:
                flush()
                current_ref = match.group("ref").strip()
                current_heading = match.group("heading").strip()
                buffer = [f"{current_ref} {current_heading}"]
            elif current_ref is not None:
                buffer.append(line)

        flush()
        return file_chunks
