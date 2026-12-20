import { useState } from 'react';
import {
  AlertTriangle,
  BookOpen,
  CheckCircle2,
  ChevronDown,
  ChevronUp,
  Cpu,
  Database,
  Loader2,
  ShieldAlert,
  Wrench,
} from 'lucide-react';
import type { TraceStreamState } from '../types';
import { MarkdownText } from './MarkdownText';

interface AgentTraceStreamProps {
  trace: TraceStreamState;
  activeTitle: string;
}

const NODE_LABELS: Record<string, string> = {
  router_node: '1. Router 意图分诊',
  diagnose_and_plan_node: '2. 诊断推理与工具调用',
  hitl_approval_node: '3. HITL 人工审批挂起',
  write_executor_node: '4. Java 底座事务回写',
};

export function AgentTraceStream({ trace, activeTitle }: AgentTraceStreamProps) {
  const [expandedIdx, setExpandedIdx] = useState<number | null>(0);

  return (
    <section className="flex h-full min-w-0 flex-1 flex-col gap-3 overflow-hidden rounded-xl border border-[#e2e8f0] bg-white p-4">
      {/* Header */}
      <div className="flex shrink-0 items-start justify-between gap-3 border-b border-[#e2e8f0] pb-3">
        <div className="min-w-0 flex-1">
          <div className="flex items-start gap-2">
            <Cpu className="mt-0.5 h-4 w-4 shrink-0 text-[#2563eb]" />
            <h2
              title={activeTitle}
              className="text-[14px] leading-[20px] font-bold break-words text-[#0f172a]"
            >
              SSE 多智能体实时推理流 · {activeTitle}
            </h2>
          </div>
          <p className="mt-0.5 text-[11px] text-[#64748b]">
            {trace.traceId ? `Trace: ${trace.traceId}` : '等待选择工单或发起提问'}
            {trace.intent ? ` · 意图: ${trace.intent}` : ''}
            {trace.modelUsed ? ` · 模型: ${trace.modelUsed}` : ''}
          </p>
        </div>
        <div className="flex shrink-0 items-center gap-1.5">
          {trace.isStreaming && (
            <span className="flex items-center gap-1 rounded-full bg-[#eff6ff] px-2.5 py-1 text-[11px] font-medium text-[#2563eb]">
              <Loader2 className="h-3 w-3 animate-spin" />
              推理流推送中
            </span>
          )}
          {trace.status === 'WAITING_APPROVAL' && (
            <span className="rounded-full bg-[#fffbeb] px-2.5 py-1 text-[11px] font-medium text-[#d97706]">
              Redis 断点挂起 · 待审批
            </span>
          )}
          {trace.status === 'EXECUTED' && (
            <span className="rounded-full bg-[#ecfdf5] px-2.5 py-1 text-[11px] font-medium text-[#059669]">
              已批准执行
            </span>
          )}
          {trace.status === 'BLOCKED' && (
            <span className="rounded-full bg-[#fef2f2] px-2.5 py-1 text-[11px] font-medium text-[#dc2626]">
              AST 安全拦截
            </span>
          )}
        </div>
      </div>

      {/* Scrollable Body */}
      <div className="copilot-scroll flex flex-1 flex-col gap-3 overflow-y-auto pr-1">
        {trace.status === 'IDLE' && (
          <div className="flex flex-1 flex-col items-center justify-center rounded-xl border border-dashed border-[#cbd5e1] bg-[#f8fafc] p-8 text-center">
            <Cpu className="mb-2 h-8 w-8 text-[#94a3b8]" />
            <p className="text-[13px] font-medium text-[#334155]">点击左侧任意异常工单启动实时多智能体诊断</p>
            <p className="mt-1 text-[11.5px] text-[#64748b]">
              支持实时查看 LangGraph 节点流转、FastMCP 工具调用、Hybrid RAG 原文页码与 HITL 审批挂起
            </p>
          </div>
        )}

        {/* Fallback notice */}
        {trace.fallbackTriggered && (
          <div className="flex items-center gap-2 rounded-lg border border-[#fcd34d] bg-[#fffbeb] px-3 py-2 text-[12px] text-[#92400e]">
            <AlertTriangle className="h-4 w-4 shrink-0" />
            <span>主模型触发限流/超时，已自动无缝降级至备用模型 {trace.modelUsed} 续跑。</span>
          </div>
        )}

        {/* Error banner */}
        {trace.error && (
          <div className="flex items-center gap-2 rounded-lg border border-[#fca5a5] bg-[#fef2f2] px-3 py-2 text-[12px] text-[#991b1b]">
            <ShieldAlert className="h-4 w-4 shrink-0" />
            <span>{trace.error}</span>
          </div>
        )}

        {/* LangGraph Nodes */}
        {trace.nodes.length > 0 && (
          <div className="flex flex-wrap items-center gap-2">
            {trace.nodes.map((node) => (
              <div
                key={node}
                className="flex items-center gap-1.5 rounded-lg border border-[#e2e8f0] bg-[#f8fafc] px-2.5 py-1.5 text-[11.5px] font-medium text-[#0f172a]"
              >
                <CheckCircle2 className="h-3.5 w-3.5 text-[#059669]" />
                {NODE_LABELS[node] ?? node}
              </div>
            ))}
          </div>
        )}

        {/* Tool Call Events */}
        {trace.toolEvents.length > 0 && (
          <div className="flex flex-col gap-1.5">
            <div className="flex items-center gap-1.5 text-[12px] font-bold text-[#334155]">
              <Wrench className="h-3.5 w-3.5 text-[#2563eb]" />
              FastMCP 工具调用记录（读写分权）
            </div>
            <div className="flex flex-col gap-1.5">
              {trace.toolEvents.map((evt, idx) => (
                <div
                  key={`${evt.tool}-${idx}`}
                  className="flex items-center justify-between rounded-lg border border-[#e2e8f0] bg-[#f8fafc] px-3 py-2 text-[11.5px]"
                >
                  <div className="flex items-center gap-2">
                    <span className="font-mono font-semibold text-[#0f172a]">{evt.tool}</span>
                    {evt.orderNo && <span className="text-[#64748b]">order={evt.orderNo}</span>}
                    {typeof evt.savingUsd === 'number' && (
                      <span className="text-[#059669]">预计省 ${evt.savingUsd.toFixed(2)}</span>
                    )}
                    {evt.tables && (
                      <span className="text-[#64748b]">tables={evt.tables.join(', ')}</span>
                    )}
                    {typeof evt.hits === 'number' && (
                      <span className="text-[#7c3aed]">命中 {evt.hits} 条原文</span>
                    )}
                  </div>
                  <span className="rounded bg-[#ecfdf5] px-1.5 py-0.5 text-[10px] font-medium text-[#059669]">
                    {evt.permission ?? 'READ_ONLY'}
                  </span>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* SQL Guard & Rows */}
        {trace.sqlGuard && (
          <div className="flex flex-col gap-2 rounded-lg border border-[#e2e8f0] bg-[#0f172a] p-3 text-[#e2e8f0]">
            <div className="flex items-center justify-between text-[11.5px]">
              <span className="flex items-center gap-1.5 font-semibold">
                <Database className="h-3.5 w-3.5 text-[#38bdf8]" />
                sqlglot AST 只读校验 + cb_readonly 执行
              </span>
              <span
                className={`rounded-full px-2 py-0.5 text-[10.5px] font-medium ${
                  trace.sqlGuard.passed
                    ? 'bg-[#064e3b] text-[#6ee7b7]'
                    : 'bg-[#7f1d1d] text-[#fca5a5]'
                }`}
              >
                {trace.sqlGuard.passed ? `PASS · ${trace.sqlGuard.rowCount} 行` : 'BLOCKED'}
              </span>
            </div>
            <pre className="overflow-x-auto rounded bg-[#1e293b] p-2 font-mono text-[11px] leading-relaxed text-[#bae6fd]">
              {trace.sqlGuard.sql}
            </pre>
            {trace.sqlRows.length > 0 && (
              <div className="overflow-x-auto rounded border border-[#334155]">
                <table className="w-full border-collapse text-left text-[11px]">
                  <thead className="bg-[#1e293b] text-[#94a3b8]">
                    <tr>
                      {Object.keys(trace.sqlRows[0]).map((col) => (
                        <th key={col} className="px-2 py-1.5 font-medium whitespace-nowrap">
                          {col}
                        </th>
                      ))}
                    </tr>
                  </thead>
                  <tbody>
                    {trace.sqlRows.slice(0, 10).map((row, rIdx) => (
                      <tr key={rIdx} className="border-t border-[#1e293b] text-[#f1f5f9]">
                        {Object.keys(trace.sqlRows[0]).map((col) => (
                          <td key={col} className="px-2 py-1.5 whitespace-nowrap">
                            {String(row[col] ?? '')}
                          </td>
                        ))}
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </div>
        )}

        {/* Diagnosis Summary */}
        {trace.diagnosisSummary && (
          <div className="rounded-lg border border-[#bfdbfe] bg-[#eff6ff] p-3">
            <div className="mb-1.5 text-[11px] font-bold tracking-wide text-[#2563eb]">
              AI 专家诊断结论（强约束于真实库表与政策原文）
            </div>
            <MarkdownText text={trace.diagnosisSummary} />
          </div>
        )}

        {/* HITL Interrupt Banner */}
        {trace.status === 'WAITING_APPROVAL' && (
          <div className="flex items-center justify-between rounded-lg border border-[#f59e0b] bg-[#fffbeb] px-3.5 py-2.5 text-[12px] text-[#92400e]">
            <div className="flex items-center gap-2">
              <AlertTriangle className="h-4 w-4 shrink-0 text-[#d97706]" />
              <span>
                已触发 <strong>HITL 强制门禁</strong>：写操作已在 LangGraph{' '}
                <code className="rounded bg-white px-1">interrupt()</code> 暂停并持久化至 Redis，请在右侧审批。
              </span>
            </div>
          </div>
        )}

        {/* Expandable RAG Citations */}
        {trace.ragCitations.length > 0 && (
          <div className="flex flex-col gap-1.5">
            <div className="flex items-center gap-1.5 text-[12px] font-bold text-[#334155]">
              <BookOpen className="h-3.5 w-3.5 text-[#7c3aed]" />
              Hybrid RAG 政策原文溯源（{trace.ragCitations.length} 条）
            </div>
            {trace.ragCitations.map((citation, idx) => {
              const isOpen = expandedIdx === idx;
              return (
                <div
                  key={`${citation.sourceFile}-${citation.sectionRef}-${idx}`}
                  className="rounded-lg border border-[#e2e8f0] bg-white"
                >
                  <button
                    type="button"
                    onClick={() => setExpandedIdx(isOpen ? null : idx)}
                    className="flex w-full cursor-pointer items-center justify-between gap-2 px-3 py-2 text-left text-[11.5px] hover:bg-[#f8fafc]"
                  >
                    <div className="flex min-w-0 items-center gap-2">
                      <span className="shrink-0 rounded bg-[#f5f3ff] px-1.5 py-0.5 font-mono text-[10.5px] font-semibold text-[#7c3aed]">
                        {citation.citationLabel}
                      </span>
                      <span className="truncate font-medium text-[#334155]">{citation.heading}</span>
                    </div>
                    <div className="flex shrink-0 items-center gap-2 text-[10.5px] text-[#64748b]">
                      <span>RRF {citation.score.toFixed(4)}</span>
                      {isOpen ? (
                        <ChevronUp className="h-3.5 w-3.5" />
                      ) : (
                        <ChevronDown className="h-3.5 w-3.5" />
                      )}
                    </div>
                  </button>
                  {isOpen && (
                    <div className="border-t border-[#f1f5f9] bg-[#f8fafc] px-3 py-2 text-[11.5px] leading-[18px] text-[#475569]">
                      <MarkdownText text={citation.excerpt.replace(/\*\*/g, '')} />
                    </div>
                  )}
                </div>
              );
            })}
          </div>
        )}
      </div>
    </section>
  );
}
