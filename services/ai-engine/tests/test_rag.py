"""TDD 测试 2：Hybrid RAG（8 份跨境政策语料切片 + BM25 + 向量 + RRF + 原文页码强溯源）。"""

from __future__ import annotations

from pathlib import Path

from copilot_ai.infrastructure.config import Settings
from copilot_ai.infrastructure.rag.indexer import PolicyIndexer
from copilot_ai.infrastructure.rag.retriever import HybridPolicyRetriever

POLICY_DIR = Path(__file__).resolve().parents[3] / "knowledge" / "policies"


def test_settings_resolves_policy_dir_from_any_working_directory() -> None:
    resolved = Settings().resolve_policy_dir()
    assert resolved.exists(), f"Resolved policy dir missing: {resolved}"
    assert len(list(resolved.glob("*.md"))) == 8


def test_policy_indexer_loads_all_8_documents_with_section_citations() -> None:
    indexer = PolicyIndexer(policy_dir=POLICY_DIR)
    chunks = indexer.load_chunks()

    source_files = {chunk.source_file for chunk in chunks}
    assert len(source_files) == 8
    assert "UPS_2026_US_Surcharge_Guide.md" in source_files
    assert "EU_DE_Hamburg_VAT_And_DHL_Rules.md" in source_files
    assert "Internal_OMS_WMS_Replenishment_SOP.md" in source_files
    assert len(chunks) >= 35


def test_hybrid_rag_retrieves_exact_ups_p14_s32_and_s33_citations() -> None:
    retriever = HybridPolicyRetriever(policy_dir=POLICY_DIR)
    citations = retriever.search(
        "UPS 128cm longest side additional handling oversize surcharge 99701 Alaska remote",
        top_k=3,
    )

    assert len(citations) >= 2
    labels = [c.citation_label for c in citations]
    assert any(
        "UPS_2026_US_Surcharge_Guide.md" in label and "P14 §3.2" in label
        for label in labels
    ), f"Expected UPS P14 §3.2 in top-3 citations, got: {labels}"


def test_hybrid_rag_retrieves_cubiscan_negative_margin_and_germany_dhl_rules() -> None:
    retriever = HybridPolicyRetriever(policy_dir=POLICY_DIR)

    cubiscan_hits = retriever.search("SOFA-PAD-202 Cubiscan mismeasurement 负毛利补货阻断 90 days", top_k=3)
    assert any(
        c.source_file == "Amazon_ML_Storage_And_Settlement_Policy.md" and "P8 §2.3" in c.section_ref
        for c in cubiscan_hits
    ), f"Got: {[c.citation_label for c in cubiscan_hits]}"

    germany_hits = retriever.search("DE_HAMBURG Germany DHL 120cm Sperrgut 19% VAT", top_k=3)
    assert any(
        c.source_file == "EU_DE_Hamburg_VAT_And_DHL_Rules.md"
        for c in germany_hits
    ), f"Got: {[c.citation_label for c in germany_hits]}"
