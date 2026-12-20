"""DDD 基础设施层 · Hybrid RAG 混合检索引擎（实现 domain.ports.PolicyRetrieverPort）。

检索流水线：
1. 词法召回（rank_bm25.BM25Okapi）：精准命中邮编（99701）、SKU（SOFA-PAD-202）、尺寸（128cm）与条款编号。
2. 向量召回（余弦相似度）：支持云端 Embedding API（硅基流动/通义/OpenAI）或本地确定性轻量向量。
3. 领域融合排序（domain.policies.HybridRanker RRF）：融合两路排序。
4. 可选云端 Rerank API 精排：配置 RERANK_API_URL + RERANK_API_KEY 时自动启用。
5. 强溯源输出：严格返回 PolicyCitation（含 [文件名 · 页码/条款号] 与原文摘录）。
"""

from __future__ import annotations

import logging
import math
from pathlib import Path

import httpx
from rank_bm25 import BM25Okapi

from copilot_ai.domain.model import PolicyChunk, PolicyCitation
from copilot_ai.domain.policies import HybridRanker
from copilot_ai.infrastructure.rag.indexer import (
    CloudEmbeddingClient,
    PolicyIndexer,
    tokenize_bilingual,
)

logger = logging.getLogger(__name__)


def _cosine_similarity(vec_a: list[float], vec_b: list[float]) -> float:
    if len(vec_a) != len(vec_b) or not vec_a:
        return 0.0
    dot = sum(a * b for a, b in zip(vec_a, vec_b))
    norm_a = math.sqrt(sum(a * a for a in vec_a))
    norm_b = math.sqrt(sum(b * b for b in vec_b))
    if norm_a == 0.0 or norm_b == 0.0:
        return 0.0
    return dot / (norm_a * norm_b)


class HybridPolicyRetriever:
    """BM25 + 向量相似度 + RRF（+ 可选云端 Rerank）的混合检索实现。"""

    def __init__(
        self,
        *,
        policy_dir: Path,
        embedding_client: CloudEmbeddingClient | None = None,
        rerank_api_url: str = "",
        rerank_model: str = "",
        rerank_api_key: str = "",
        ranker: HybridRanker | None = None,
    ) -> None:
        self.policy_dir = Path(policy_dir)
        self.embedding_client = embedding_client or CloudEmbeddingClient(
            base_url="", model="local-hash", api_key=""
        )
        self.rerank_api_url = rerank_api_url
        self.rerank_model = rerank_model
        self.rerank_api_key = rerank_api_key
        self.ranker = ranker or HybridRanker(rrf_k=60)

        self._chunks: list[PolicyChunk] = []
        self._chunk_map: dict[str, PolicyChunk] = {}
        self._bm25: BM25Okapi | None = None
        self._vectors: dict[str, list[float]] = {}
        self.rebuild_index()

    @property
    def chunk_count(self) -> int:
        return len(self._chunks)

    def rebuild_index(self) -> int:
        indexer = PolicyIndexer(self.policy_dir)
        self._chunks = indexer.load_chunks()
        self._chunk_map = {chunk.chunk_id: chunk for chunk in self._chunks}
        if not self._chunks:
            self._bm25 = None
            self._vectors = {}
            return 0

        tokenized_corpus = [
            tokenize_bilingual(f"{chunk.source_file} {chunk.section_ref} {chunk.heading} {chunk.content}")
            for chunk in self._chunks
        ]
        self._bm25 = BM25Okapi(tokenized_corpus)

        embed_inputs = [f"{chunk.heading}\n{chunk.content}" for chunk in self._chunks]
        embeddings = self.embedding_client.embed_texts(embed_inputs)
        self._vectors = {
            chunk.chunk_id: vec
            for chunk, vec in zip(self._chunks, embeddings)
        }
        return len(self._chunks)

    def search(self, query: str, top_k: int = 3) -> list[PolicyCitation]:
        if not self._chunks or self._bm25 is None:
            return []

        # 1. BM25 词法通道
        query_tokens = tokenize_bilingual(query)
        bm25_scores = self._bm25.get_scores(query_tokens)
        lexical_ranked = [
            self._chunks[idx].chunk_id
            for idx in sorted(range(len(self._chunks)), key=lambda i: bm25_scores[i], reverse=True)
        ]

        # 2. 向量语义通道
        query_vec = self.embedding_client.embed_texts([query])[0]
        vector_scores = {
            chunk.chunk_id: _cosine_similarity(query_vec, self._vectors[chunk.chunk_id])
            for chunk in self._chunks
        }
        vector_ranked = [
            cid for cid, _ in sorted(vector_scores.items(), key=lambda item: item[1], reverse=True)
        ]

        # 3. 领域 RRF 融合排序
        fused = self.ranker.fuse(lexical_ranked[:12], vector_ranked[:12])
        candidates = [(self._chunk_map[cid], score) for cid, score in fused[: max(top_k * 2, 6)]]

        # 4. 若配置了云端 Rerank API，则对候选集做精排
        channel = "hybrid_rrf"
        if self.rerank_api_url and self.rerank_api_key:
            reranked = self._try_cloud_rerank(query, [c[0] for c in candidates], top_k=top_k)
            if reranked is not None:
                candidates = reranked
                channel = "hybrid_rrf_cloud_rerank"

        citations: list[PolicyCitation] = []
        for chunk, score in candidates[:top_k]:
            # 保留完整条款正文（上限 900 字符），避免把金额/阈值等关键数字在中间截断
            excerpt = chunk.content.strip()[:900].strip()
            citations.append(
                PolicyCitation(
                    source_file=chunk.source_file,
                    section_ref=chunk.section_ref,
                    heading=chunk.heading,
                    excerpt=excerpt,
                    score=float(score),
                    retrieval_channel=channel,
                )
            )
        return citations

    def _try_cloud_rerank(
        self,
        query: str,
        chunks: list[PolicyChunk],
        *,
        top_k: int,
    ) -> list[tuple[PolicyChunk, float]] | None:
        try:
            with httpx.Client(timeout=10.0) as client:
                resp = client.post(
                    self.rerank_api_url,
                    headers={"Authorization": f"Bearer {self.rerank_api_key}"},
                    json={
                        "model": self.rerank_model,
                        "query": query,
                        "documents": [f"{c.heading}\n{c.content}" for c in chunks],
                        "top_n": top_k,
                    },
                )
                resp.raise_for_status()
                results = resp.json().get("results", [])
                return [(chunks[int(r["index"])], float(r.get("relevance_score", 0.0))) for r in results]
        except Exception as exc:  # noqa: BLE001
            logger.warning("cloud_rerank_failed err=%s -> keep_rrf_order", exc)
            return None
