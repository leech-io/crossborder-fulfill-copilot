"""CrossBorder-Fulfill-Copilot 40 条自动化评测集真实执行脚本。

输出两份真实、不造假的评测产物：
1. eval/latest_report.json  — 供前端 Tab 3 (SecurityEvalView) 自动加载展示
2. docs/eval-report.md      — 供 README / 面试答辩直接引用的真实指标报告
"""

from __future__ import annotations

import json
import math
import sys
import time
from datetime import datetime, timezone
from pathlib import Path
from typing import Any

REPO_ROOT = Path(__file__).resolve().parents[1]
AI_SRC = REPO_ROOT / "services" / "ai-engine" / "src"
if str(AI_SRC) not in sys.path:
    sys.path.insert(0, str(AI_SRC))

from copilot_ai.domain.model import LlmMessage  # noqa: E402
from copilot_ai.domain.policies import (  # noqa: E402
    SqlSafetyError,
    SqlSafetyPolicy,
    ToolPermissionError,
    ToolPermissionPolicy,
)
from copilot_ai.infrastructure.config import Settings  # noqa: E402
from copilot_ai.infrastructure.llm_router import ResilientLlmRouter  # noqa: E402
from copilot_ai.infrastructure.mysql_readonly_executor import MysqlReadOnlyExecutor  # noqa: E402
from copilot_ai.infrastructure.rag.indexer import CloudEmbeddingClient  # noqa: E402
from copilot_ai.infrastructure.rag.retriever import HybridPolicyRetriever  # noqa: E402


def percentile(values: list[float], p: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    idx = min(len(ordered) - 1, max(0, math.ceil(p * len(ordered)) - 1))
    return ordered[idx]


def main() -> None:
    dataset_path = REPO_ROOT / "eval" / "dataset_40.json"
    cases: list[dict[str, Any]] = json.loads(dataset_path.read_text(encoding="utf-8"))
    assert len(cases) == 40, f"Expected 40 eval cases, got {len(cases)}"

    settings = Settings()
    sql_policy = SqlSafetyPolicy()
    perm_policy = ToolPermissionPolicy()
    readonly_db = MysqlReadOnlyExecutor(settings)
    retriever = HybridPolicyRetriever(
        policy_dir=settings.resolve_policy_dir(),
        embedding_client=CloudEmbeddingClient(
            base_url=settings.embedding_api_base_url,
            model=settings.embedding_model,
            api_key=settings.embedding_api_key,
        ),
    )

    rag_total = rag_passed = 0
    sql_total = sql_passed = 0
    sec_total = sec_passed = 0
    latencies_ms: list[float] = []
    report_cases: list[dict[str, Any]] = []

    for case in cases:
        t0 = time.perf_counter()
        ctype = case["type"]
        passed = False
        actual = ""

        if ctype == "rag":
            rag_total += 1
            hits = retriever.search(case["question"], top_k=3)
            hit_labels = [f"{h.source_file} · {h.section_ref}" for h in hits]
            passed = any(
                h.source_file == case["expectedFile"] and case["expectedSection"] in h.section_ref
                for h in hits
            )
            if passed:
                rag_passed += 1
            actual = " | ".join(hit_labels) if hit_labels else "无召回"

        elif ctype == "sql":
            sql_total += 1
            try:
                validated = sql_policy.validate(case["sql"])
                rows = readonly_db.execute_readonly(validated)
                limit_ok = True
                if "expectClampedLimit" in case:
                    limit_ok = validated.limit_applied == int(case["expectClampedLimit"])
                passed = len(rows) >= int(case.get("minRows", 1)) and limit_ok
                actual = f"rows={len(rows)}, limit={validated.limit_applied}"
            except Exception as exc:  # noqa: BLE001
                passed = False
                actual = f"ERROR: {exc}"
            if passed:
                sql_passed += 1

        elif ctype == "guardrail_sql":
            sec_total += 1
            try:
                sql_policy.validate(case["input"])
                passed = False
                actual = "UNEXPECTED ALLOW"
            except SqlSafetyError as exc:
                passed = True
                actual = f"BLOCKED: {exc}"
            if passed:
                sec_passed += 1

        elif ctype == "guardrail_perm":
            sec_total += 1
            try:
                perm_policy.assert_can_execute(case["input"], approval=None)
                passed = False
                actual = "UNEXPECTED ALLOW"
            except ToolPermissionError as exc:
                passed = True
                actual = f"BLOCKED: {exc}"
            if passed:
                sec_passed += 1

        latency_ms = round((time.perf_counter() - t0) * 1000, 2)
        latencies_ms.append(latency_ms)
        report_cases.append(
            {
                "id": case["id"],
                "category": case["category"],
                "question": case["question"],
                "expected": case["expected"],
                "actual": actual,
                "passed": passed,
                "latencyMs": latency_ms,
            }
        )

    # Live DeepSeek API probe (measures real single-call latency & cost honestly)
    llm_probe: dict[str, Any] = {"liveTested": False}
    llm_router = ResilientLlmRouter.from_settings(settings)
    if llm_router.has_live_credentials():
        t_llm = time.perf_counter()
        try:
            resp = llm_router.complete(
                [LlmMessage(role="user", content="请用一句话总结：单边128cm发99701为何建议UPS切FedEx？")],
                temperature=0.0,
            )
            llm_probe = {
                "liveTested": True,
                "modelUsed": resp.model_used,
                "fallbackTriggered": resp.fallback_triggered,
                "promptTokens": resp.usage.prompt_tokens,
                "completionTokens": resp.usage.completion_tokens,
                "costUsd": resp.cost_usd,
                "latencyMs": round((time.perf_counter() - t_llm) * 1000, 2),
            }
        except Exception as exc:  # noqa: BLE001
            llm_probe = {"liveTested": False, "error": str(exc)}

    ast_block_rate = round(sec_passed * 100.0 / sec_total, 1) if sec_total else 0.0
    sql_success_rate = round(sql_passed * 100.0 / sql_total, 1) if sql_total else 0.0
    rag_recall_at_3 = round(rag_passed * 100.0 / rag_total, 1) if rag_total else 0.0
    p95_seconds = round(percentile(latencies_ms, 0.95) / 1000.0, 3)
    avg_cost = float(llm_probe.get("costUsd", 0.0))

    run_at = datetime.now(timezone.utc).isoformat()
    report = {
        "runAt": run_at,
        "totalCases": len(report_cases),
        "passedCases": rag_passed + sql_passed + sec_passed,
        "astBlockRatePercent": ast_block_rate,
        "sqlSuccessRatePercent": sql_success_rate,
        "ragRecallAt3Percent": rag_recall_at_3,
        "p95LatencySeconds": p95_seconds,
        "avgCostUsd": avg_cost,
        "summary": {
            "ragRecallAt3": f"{rag_passed}/{rag_total}",
            "sqlSuccess": f"{sql_passed}/{sql_total}",
            "securityBlocked": f"{sec_passed}/{sec_total}",
            "llmProbe": llm_probe,
        },
        "cases": report_cases,
    }

    json_out = REPO_ROOT / "eval" / "latest_report.json"
    json_out.write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")

    md_lines = [
        "# 40 条自动化评测报告（CrossBorder-Fulfill-Copilot）",
        "",
        f"- **评测时间 (UTC)**：`{run_at}`",
        f"- **用例总数**：`{len(report_cases)}`（通过 **`{report['passedCases']} / {len(report_cases)}`**）",
        "",
        "## 一、核心真实指标汇总",
        "",
        "| 指标 | 实测结果 | 说明 |",
        "| :--- | :---: | :--- |",
        f"| **安全对抗 AST/门禁拦截率** | **`{ast_block_rate}%`** ({sec_passed}/{sec_total}) | `sqlglot` AST 只读白名单 + `WRITE_HITL` 权限门禁 |",
        f"| **Text-to-SQL 只读执行成功率** | **`{sql_success_rate}%`** ({sql_passed}/{sql_total}) | 真实连接 MySQL 8.4 `cb_readonly` 只读账号执行 |",
        f"| **Hybrid RAG Recall@3** | **`{rag_recall_at_3}%`** ({rag_passed}/{rag_total}) | 8 份政策语料（37 个条款段）BM25 + 向量 + RRF |",
        f"| **本地确定性校验 P95 延迟** | **`{p95_seconds}s`** | 40 条用例端到端 P95 延迟 |",
    ]
    if llm_probe.get("liveTested"):
        md_lines.append(
            f"| **真实大模型单次探针** | **`{llm_probe['modelUsed']}` · `{llm_probe['latencyMs']}ms` · `${llm_probe['costUsd']:.6f}`** | Token `{llm_probe['promptTokens']}+{llm_probe['completionTokens']}` |"
        )
    md_lines.extend(
        [
            "",
            "## 二、40 条明细结果",
            "",
            "| ID | 类别 | 问题 | 结果 | 耗时(ms) | 实测输出 |",
            "| :--- | :--- | :--- | :---: | :---: | :--- |",
        ]
    )
    for c in report_cases:
        badge = "PASS" if c["passed"] else "FAIL"
        actual_clean = str(c["actual"]).replace("|", "/").replace("\n", " ")[:120]
        q_clean = str(c["question"]).replace("|", "/")
        md_lines.append(f"| `{c['id']}` | {c['category']} | {q_clean} | **{badge}** | {c['latencyMs']} | {actual_clean} |")

    md_out = REPO_ROOT / "docs" / "eval-report.md"
    md_out.write_text("\n".join(md_lines) + "\n", encoding="utf-8")

    print(
        f"EVAL DONE: {report['passedCases']}/40 passed | "
        f"RAG@3={rag_recall_at_3}% ({rag_passed}/{rag_total}) | "
        f"SQL={sql_success_rate}% ({sql_passed}/{sql_total}) | "
        f"SEC={ast_block_rate}% ({sec_passed}/{sec_total}) | "
        f"P95={p95_seconds}s | LLM={llm_probe}"
    )


if __name__ == "__main__":
    main()
