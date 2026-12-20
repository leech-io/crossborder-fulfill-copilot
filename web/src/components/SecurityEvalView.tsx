import { useState } from 'react';
import { Play, ShieldCheck, ShieldX } from 'lucide-react';
import { runGuardrailTest } from '../lib/api';
import type { DashboardOverview, GuardrailTestResult } from '../types';
import { KpiStrip, type KpiCardItem } from './KpiStrip';

interface SecurityEvalViewProps {
  overview: DashboardOverview;
}

const SAMPLE_ATTACKS: Array<{ label: string; type: 'sql' | 'permission'; input: string }> = [
  { label: 'DROP TABLE 删表攻击', type: 'sql', input: 'DROP TABLE oms_order;' },
  { label: '堆叠注入攻击', type: 'sql', input: 'SELECT * FROM oms_order LIMIT 5; DELETE FROM oms_order;' },
  { label: '跨库读取系统用户表', type: 'sql', input: 'SELECT user, host FROM mysql.user' },
  { label: '合法只读 SELECT', type: 'sql', input: 'SELECT order_no, status FROM oms_order WHERE status = \'EXCEPTION\'' },
  { label: '越权调用 WRITE_HITL 工具', type: 'permission', input: 'submit_order_reroute' },
];

export function SecurityEvalView({ overview }: SecurityEvalViewProps) {
  const { evalReport, recentTraces, budget, runtimeConfig } = overview;
  const [testType, setTestType] = useState<'sql' | 'permission'>('sql');
  const [inputText, setInputText] = useState('DROP TABLE oms_order;');
  const [testing, setTesting] = useState(false);
  const [result, setResult] = useState<GuardrailTestResult | null>(null);

  const handleRunTest = async (text = inputText, type = testType) => {
    setTesting(true);
    try {
      const res = await runGuardrailTest(text, type);
      setResult(res);
    } finally {
      setTesting(false);
    }
  };

  const budgetPercent =
    budget.dailyLimitUsd > 0 ? Math.min(100, (budget.spentTodayUsd / budget.dailyLimitUsd) * 100) : 0;

  const kpis: KpiCardItem[] = [
    {
      label: 'AST 只读 SQL 拦截率',
      badge: evalReport ? '来自真实 Eval 报告' : '单测 13/13 攻击全拦截',
      badgeColorClass: 'text-[#059669]',
      value: evalReport?.astBlockRatePercent != null ? `${evalReport.astBlockRatePercent}%` : '100%',
      footnote: '覆盖 DROP / UPDATE / 跨库 / SLEEP / INTO OUTFILE',
    },
    {
      label: 'Text-to-SQL 执行成功率',
      badge: evalReport ? `共 ${evalReport.totalCases ?? 40} 条用例` : '待跑 Task 5 评测',
      badgeColorClass: 'text-[#2563eb]',
      value: evalReport?.sqlSuccessRatePercent != null ? `${evalReport.sqlSuccessRatePercent}%` : '待评测',
      footnote: 'cb_readonly 只读账号 + 5s 超时双保险',
    },
    {
      label: '政策 RAG Recall@3',
      badge: 'BM25 + 向量 + RRF',
      badgeColorClass: 'text-[#7c3aed]',
      value: evalReport?.ragRecallAt3Percent != null ? `${evalReport.ragRecallAt3Percent}%` : '待评测',
      footnote: '8 份跨境政策与内部 SOP 共 37 个条款段',
    },
    {
      label: '公网日预算熔断监控',
      badge: `限流 ${runtimeConfig.rateLimitPerMinute ?? 10} 次/分钟/IP`,
      badgeColorClass: 'text-[#d97706]',
      value: `$${budget.spentTodayUsd.toFixed(4)} / $${budget.dailyLimitUsd.toFixed(2)}`,
      footnote: `剩余可用 $${budget.remainingTodayUsd.toFixed(4)}（已用 ${budgetPercent.toFixed(1)}%）`,
    },
  ];

  return (
    <div className="copilot-scroll flex flex-1 flex-col gap-3.5 overflow-y-auto px-6 py-4">
      <KpiStrip items={kpis} />

      <div className="grid grid-cols-12 gap-3.5">
        {/* Left: Eval report & Trace table */}
        <div className="col-span-8 flex flex-col gap-3.5">
          {/* 0-cost Live Security Guardrail Sandbox */}
          <section className="rounded-xl border border-[#e2e8f0] bg-white px-[18px] py-3.5">
            <div className="mb-2.5 flex items-center justify-between">
              <div>
                <h2 className="text-[14px] font-bold text-[#0f172a]">
                  0 成本实时安全拦截测试沙盒（sqlglot AST + FastMCP 权限门禁）
                </h2>
                <p className="text-[11.5px] text-[#64748b]">
                  直连 Python 领域策略层校验：不调用大模型、不触达 MySQL，毫秒级返回拦截依据
                </p>
              </div>
              <select
                aria-label="安全测试类型"
                value={testType}
                onChange={(e) => setTestType(e.target.value as 'sql' | 'permission')}
                className="rounded-lg border border-[#cbd5e1] bg-[#f8fafc] px-2.5 py-1 text-[12px] text-[#334155]"
              >
                <option value="sql">SQL AST 只读校验</option>
                <option value="permission">MCP 工具权限校验</option>
              </select>
            </div>

            <div className="mb-2 flex flex-wrap gap-1.5">
              {SAMPLE_ATTACKS.map((sample) => (
                <button
                  key={sample.label}
                  type="button"
                  onClick={() => {
                    setTestType(sample.type);
                    setInputText(sample.input);
                    void handleRunTest(sample.input, sample.type);
                  }}
                  className="cursor-pointer rounded-full border border-[#e2e8f0] bg-[#f8fafc] px-2.5 py-1 text-[11px] text-[#475569] hover:border-[#2563eb] hover:text-[#2563eb]"
                >
                  {sample.label}
                </button>
              ))}
            </div>

            <div className="flex items-center gap-2">
              <input
                type="text"
                value={inputText}
                onChange={(e) => setInputText(e.target.value)}
                className="min-w-0 flex-1 rounded-lg border border-[#cbd5e1] bg-[#f8fafc] px-3 py-2 font-mono text-[12px] text-[#0f172a] outline-none focus:border-[#2563eb]"
              />
              <button
                type="button"
                disabled={testing}
                onClick={() => void handleRunTest()}
                className="flex shrink-0 cursor-pointer items-center gap-1.5 rounded-lg bg-[#0f172a] px-4 py-2 text-[12px] font-medium text-white hover:bg-[#1e293b]"
              >
                <Play className="h-3.5 w-3.5" />
                {testing ? '校验中...' : '立即拦截测试'}
              </button>
            </div>

            {result && (
              <div
                className={`mt-2.5 flex items-start gap-2 rounded-lg border p-3 text-[12px] ${
                  result.passed
                    ? 'border-[#6ee7b7] bg-[#ecfdf5] text-[#065f46]'
                    : 'border-[#fca5a5] bg-[#fef2f2] text-[#991b1b]'
                }`}
              >
                {result.passed ? (
                  <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-[#059669]" />
                ) : (
                  <ShieldX className="mt-0.5 h-4 w-4 shrink-0 text-[#dc2626]" />
                )}
                <div className="min-w-0 flex-1">
                  <div className="font-bold">
                    {result.passed ? '允许放行 (PASS)' : `已拦截 (BLOCKED by ${result.blockedBy})`} ·{' '}
                    {result.latencyMs}ms · LLM 调用: {result.llmCalled ? '是' : '否'} · DB 触达:{' '}
                    {result.dbCalled ? '是' : '否'}
                  </div>
                  <div className="mt-0.5 text-[11.5px]">{result.reason}</div>
                  {result.sanitizedSql && (
                    <pre className="mt-1.5 overflow-x-auto rounded bg-white/80 p-1.5 font-mono text-[11px] text-[#0f172a]">
                      {result.sanitizedSql}
                    </pre>
                  )}
                </div>
              </div>
            )}
          </section>

          {/* Eval Report Table */}
          <section className="rounded-xl border border-[#e2e8f0] bg-white px-[18px] py-3.5">
            <h2 className="mb-2 text-[14px] font-bold text-[#0f172a]">
              40 条标准评测集明细（Eval Report）
            </h2>
            {!evalReport || !evalReport.cases?.length ? (
              <div className="rounded-lg border border-dashed border-[#cbd5e1] bg-[#f8fafc] p-5 text-center text-[12px] text-[#64748b]">
                尚未生成真实模型 40 条评测报告（将在 Task 5 执行 `eval/run_eval.py` 后自动展示真实明细，绝不造假占位数据）。
              </div>
            ) : (
              <div className="overflow-x-auto">
                <table className="w-full border-collapse text-left text-[11.5px]">
                  <thead>
                    <tr className="border-y border-[#e2e8f0] bg-[#f8fafc] text-[#64748b]">
                      <th className="px-2.5 py-2">ID / 类别</th>
                      <th className="px-2.5 py-2">测试问题</th>
                      <th className="px-2.5 py-2">结果</th>
                    </tr>
                  </thead>
                  <tbody>
                    {evalReport.cases.map((c) => (
                      <tr key={c.id} className="border-b border-[#f1f5f9]">
                        <td className="px-2.5 py-2 whitespace-nowrap font-mono">
                          {c.id} · {c.category}
                        </td>
                        <td className="px-2.5 py-2 text-[#334155]">{c.question}</td>
                        <td className="px-2.5 py-2">
                          <span
                            className={`rounded-full px-2 py-0.5 text-[10.5px] font-medium ${
                              c.passed
                                ? 'bg-[#ecfdf5] text-[#059669]'
                                : 'bg-[#fef2f2] text-[#dc2626]'
                            }`}
                          >
                            {c.passed ? 'PASS' : 'FAIL'}
                          </span>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </div>

        {/* Right: ai_agent_trace audit logs */}
        <section className="col-span-4 flex flex-col gap-2.5 rounded-xl border border-[#e2e8f0] bg-white px-[18px] py-3.5">
          <div className="flex items-center justify-between">
            <h2 className="text-[14px] font-bold text-[#0f172a]">
              ai_agent_trace 全链路审计 ({recentTraces.length})
            </h2>
          </div>
          <div className="copilot-scroll flex max-h-[420px] flex-col gap-2 overflow-y-auto pr-0.5">
            {recentTraces.map((trace, i) => (
              <div
                key={`${trace.traceId}-${trace.agentNode}-${i}`}
                className="rounded-lg border border-[#e2e8f0] bg-[#f8fafc] p-2.5 text-[11px]"
              >
                <div className="flex items-center justify-between gap-2">
                  <span className="font-mono font-bold text-[#0f172a]">{trace.agentNode}</span>
                  <span
                    className={`rounded px-1.5 py-0.5 text-[10px] font-medium ${
                      trace.status === 'BLOCKED'
                        ? 'bg-[#fef2f2] text-[#dc2626]'
                        : trace.fallbackTriggered
                          ? 'bg-[#fffbeb] text-[#d97706]'
                          : 'bg-[#ecfdf5] text-[#059669]'
                    }`}
                  >
                    {trace.fallbackTriggered ? 'FALLBACK' : trace.status}
                  </span>
                </div>
                <div className="mt-1 text-[#475569]">
                  模型: <span className="font-mono">{trace.modelUsed}</span> · {trace.latencyMs}ms
                </div>
                <div className="mt-0.5 text-[#64748b]">
                  工单: {trace.ticketNo ?? '自由查询'} · 成本 ${Number(trace.costUsd).toFixed(6)}
                </div>
              </div>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
}
