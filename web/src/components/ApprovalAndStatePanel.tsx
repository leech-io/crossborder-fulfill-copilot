import { ArrowRight, CheckCircle2, Lock, ShieldCheck, XCircle } from 'lucide-react';
import type { TraceStreamState } from '../types';

interface ApprovalAndStatePanelProps {
  trace: TraceStreamState;
  approving: boolean;
  onApprove: () => void;
  onReject: () => void;
}

export function ApprovalAndStatePanel({
  trace,
  approving,
  onApprove,
  onReject,
}: ApprovalAndStatePanelProps) {
  const proposal = trace.proposal;
  const exec = trace.executionResult;

  return (
    <aside className="flex h-full w-[280px] shrink-0 flex-col gap-3 rounded-xl border border-[#e2e8f0] bg-white p-3.5 xl:w-[340px] xl:p-4">
      <div className="flex items-center justify-between border-b border-[#e2e8f0] pb-3">
        <div className="flex items-center gap-2">
          <ShieldCheck className="h-4 w-4 text-[#2563eb]" />
          <h2 className="text-[14px] font-bold text-[#0f172a]">待审批决策与状态回写</h2>
        </div>
        <span className="flex items-center gap-1 rounded-full bg-[#f1f5f9] px-2 py-0.5 text-[10.5px] font-medium text-[#475569]">
          <Lock className="h-3 w-3" />
          HITL 门禁
        </span>
      </div>

      {!proposal && (
        <div className="flex flex-1 flex-col items-center justify-center rounded-xl border border-dashed border-[#cbd5e1] bg-[#f8fafc] p-6 text-center">
          <ShieldCheck className="mb-2 h-8 w-8 text-[#94a3b8]" />
          <p className="text-[12.5px] font-medium text-[#334155]">当前无待审批高危写操作</p>
          <p className="mt-1 text-[11px] leading-[17px] text-[#64748b]">
            只读查询（SQL / RAG / 补货测算 / 财务对账）自动放行；改仓、换渠或 SKU 绑定将在此挂起等待人工批准。
          </p>
        </div>
      )}

      {proposal && (
        <div className="copilot-scroll flex flex-1 flex-col gap-3 overflow-y-auto">
          {/* Decision Comparison Card */}
          <div className="rounded-xl border border-[#e2e8f0] bg-[#f8fafc] p-3">
            <div className="mb-2 flex items-center justify-between">
              <span className="text-[11.5px] font-bold text-[#0f172a]">
                {proposal.actionType === 'RESOLVE_SKU_MAPPING' ? 'SKU 映射绑定提案' : '订单改派与运费比价'}
              </span>
              <span className="rounded bg-[#eff6ff] px-2 py-0.5 font-mono text-[10.5px] font-semibold text-[#2563eb]">
                #{proposal.orderNo}
              </span>
            </div>

            {proposal.actionType === 'ORDER_REROUTE' ? (
              <div className="flex flex-col gap-2">
                <div className="grid grid-cols-2 gap-2">
                  <div className="rounded-lg border border-[#e2e8f0] bg-white p-2.5">
                    <div className="text-[10px] text-[#64748b]">当前方案（异常）</div>
                    <div className="mt-0.5 text-[12px] font-bold text-[#dc2626]">
                      {proposal.currentCarrierCode}
                    </div>
                    <div className="text-[11px] text-[#475569]">
                      {proposal.currentWarehouseCode} · ${(proposal.currentFeeUsd ?? 0).toFixed(2)}
                    </div>
                  </div>
                  <div className="rounded-lg border border-[#10b981] bg-[#ecfdf5] p-2.5">
                    <div className="text-[10px] text-[#059669]">AI 推荐方案</div>
                    <div className="mt-0.5 text-[12px] font-bold text-[#065f46]">
                      {proposal.targetCarrierCode}
                    </div>
                    <div className="text-[11px] text-[#047857]">
                      {proposal.targetWarehouseCode} · ${(proposal.newShippingFeeUsd ?? 0).toFixed(2)}
                    </div>
                  </div>
                </div>
                <div className="flex items-center justify-between rounded-lg bg-[#0f172a] px-3 py-2 text-white">
                  <span className="text-[11.5px] text-[#cbd5e1]">单票预计立省</span>
                  <span className="text-[16px] font-bold text-[#34d399]">
                    ${proposal.estimatedSavingUsd.toFixed(2)}
                    {proposal.savingPercent ? ` (-${proposal.savingPercent.toFixed(1)}%)` : ''}
                  </span>
                </div>
              </div>
            ) : (
              <div className="flex flex-col gap-1.5 rounded-lg border border-[#e2e8f0] bg-white p-2.5 text-[12px]">
                <div className="flex items-center justify-between">
                  <span className="text-[#64748b]">平台编码 ({proposal.marketplace})</span>
                  <span className="font-mono font-bold text-[#7c3aed]">{proposal.platformSku}</span>
                </div>
                <div className="flex items-center justify-center text-[#94a3b8]">
                  <ArrowRight className="h-3.5 w-3.5" />
                </div>
                <div className="flex items-center justify-between">
                  <span className="text-[#64748b]">标准本地 SKU</span>
                  <span className="font-mono font-bold text-[#059669]">{proposal.localSku}</span>
                </div>
              </div>
            )}

            {proposal.citations && proposal.citations.length > 0 && (
              <div className="mt-2.5 flex flex-wrap gap-1">
                {proposal.citations.map((c) => (
                  <span
                    key={c}
                    className="rounded bg-[#f5f3ff] px-1.5 py-0.5 font-mono text-[10px] text-[#7c3aed]"
                  >
                    {c}
                  </span>
                ))}
              </div>
            )}
          </div>

          {/* Approve / Reject Controls */}
          {trace.status === 'WAITING_APPROVAL' && (
            <div className="flex flex-col gap-2">
              <button
                type="button"
                disabled={approving}
                onClick={onApprove}
                className="flex w-full cursor-pointer items-center justify-center gap-1.5 rounded-lg bg-[#2563eb] px-4 py-2.5 text-[13px] font-bold text-white transition-colors hover:bg-[#1d4ed8] disabled:opacity-60"
              >
                <CheckCircle2 className="h-4 w-4" />
                {approving ? '正在回调 Java Core...' : '批准执行并写入 ERP'}
              </button>
              <button
                type="button"
                disabled={approving}
                onClick={onReject}
                className="flex w-full cursor-pointer items-center justify-center gap-1.5 rounded-lg border border-[#cbd5e1] bg-white px-4 py-2 text-[12.5px] font-medium text-[#475569] transition-colors hover:border-[#dc2626] hover:text-[#dc2626] disabled:opacity-60"
              >
                <XCircle className="h-4 w-4" />
                驳回本次建议（零写库）
              </button>
            </div>
          )}

          {/* Rejected State */}
          {trace.status === 'REJECTED' && (
            <div className="rounded-lg border border-[#fca5a5] bg-[#fef2f2] p-3 text-[12px] text-[#991b1b]">
              已驳回本次 AI 提案。MySQL 订单与库存状态保持原样，未执行任何写操作。
            </div>
          )}

          {/* Before / After Live DB State Diff */}
          {trace.status === 'EXECUTED' && exec && (
            <div className="flex flex-col gap-2 rounded-xl border border-[#10b981] bg-[#ecfdf5] p-3">
              <div className="flex items-center justify-between text-[12px] font-bold text-[#065f46]">
                <span className="flex items-center gap-1.5">
                  <CheckCircle2 className="h-4 w-4 text-[#059669]" />
                  MySQL / Redis 状态已实时更新
                </span>
                {exec.auditId && (
                  <span className="font-mono text-[10px] text-[#047857]">{exec.auditId}</span>
                )}
              </div>

              <div className="grid grid-cols-2 gap-2 text-[11px]">
                <div className="rounded bg-white p-2">
                  <div className="text-[#64748b]">订单状态跳变</div>
                  <div className="mt-0.5 font-mono font-bold text-[#0f172a]">
                    {exec.previousStatus ?? 'EXCEPTION'} →{' '}
                    <span className="text-[#059669]">
                      {exec.newStatus ?? exec.newOrderStatus ?? 'ALLOCATED'}
                    </span>
                  </div>
                </div>
                {typeof exec.savedUsd === 'number' && (
                  <div className="rounded bg-white p-2">
                    <div className="text-[#64748b]">实际节省运费</div>
                    <div className="mt-0.5 font-mono font-bold text-[#059669]">
                      +${exec.savedUsd.toFixed(2)}
                    </div>
                  </div>
                )}
              </div>

              {exec.updatedStocks && exec.updatedStocks.length > 0 && (
                <div className="rounded bg-white p-2 text-[11px]">
                  <div className="mb-1 font-medium text-[#334155]">最新多仓库存快照</div>
                  {exec.updatedStocks.map((stock) => (
                    <div
                      key={`${stock.warehouseCode}-${stock.localSku}`}
                      className="flex items-center justify-between border-t border-[#f1f5f9] py-1 first:border-t-0"
                    >
                      <span className="font-mono text-[#475569]">
                        {stock.warehouseCode} · {stock.localSku}
                      </span>
                      <span className="font-mono font-bold text-[#0f172a]">
                        可用 {stock.availableQuantity} / 预占 {stock.reservedQuantity}
                      </span>
                    </div>
                  ))}
                </div>
              )}
            </div>
          )}
        </div>
      )}
    </aside>
  );
}
