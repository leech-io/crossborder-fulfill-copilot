import { RefreshCw, Terminal } from 'lucide-react';
import type { DashboardOverview } from '../types';
import { KpiStrip, type KpiCardItem } from './KpiStrip';

interface InventoryFinanceViewProps {
  overview: DashboardOverview;
  onRefresh: () => void;
  refreshing: boolean;
}

function getRiskBadge(riskLevel: string): { label: string; cls: string } {
  switch (riskLevel) {
    case 'NEGATIVE_MARGIN_BLOCKED':
      return { label: '负毛利阻断', cls: 'bg-[#fef2f2] text-[#dc2626]' };
    case 'OUT_OF_STOCK_HIGH':
      return { label: '高危断货', cls: 'bg-[#fffbeb] text-[#d97706]' };
    case 'AGED':
      return { label: '超龄滞销', cls: 'bg-[#f5f3ff] text-[#7c3aed]' };
    default:
      return { label: '周转健康', cls: 'bg-[#ecfdf5] text-[#059669]' };
  }
}

export function InventoryFinanceView({
  overview,
  onRefresh,
  refreshing,
}: InventoryFinanceViewProps) {
  const { wmsRadar, finReconciliation, connectorStatus } = overview;

  const kpis: KpiCardItem[] = [
    {
      label: '高危断货 / 负毛利拦截',
      badge: `${wmsRadar.highRiskOutOfStockCount} 断货 · ${wmsRadar.negativeMarginBlockedCount} 负毛利阻断`,
      badgeColorClass: 'text-[#dc2626]',
      value: `${wmsRadar.highRiskOutOfStockCount + wmsRadar.negativeMarginBlockedCount} 个 SKU`,
      footnote: '强制联动近 30 天财务结算净毛利校验',
    },
    {
      label: '超龄 >180 天滞销库存',
      badge: `下月预计仓储 $${wmsRadar.nextMonthAgedStorageUsd.toLocaleString()}`,
      badgeColorClass: 'text-[#7c3aed]',
      value: `${wmsRadar.agedInventoryCount} 个 SKU`,
      footnote: '覆盖美东 NJ 仓与德国汉堡仓止损测算',
    },
    {
      label: 'T+14 平台对账差异金额',
      badge: `${finReconciliation.openVarianceCount} 笔异常 · 可索赔 $${finReconciliation.totalClaimableUsd.toFixed(2)}`,
      badgeColorClass: 'text-[#d97706]',
      value: `$${finReconciliation.totalOpenVarianceUsd.toFixed(2)}`,
      footnote: 'Amazon / 美客多 MX 多币种流水自动勾稽',
    },
    {
      label: '上游多平台 SKU 映射覆盖率',
      badge: `已处理 ${connectorStatus.totalRateLimit429Handled} 次 429 退避`,
      badgeColorClass: 'text-[#059669]',
      value: `${connectorStatus.skuMappingCoveragePercent.toFixed(1)}%`,
      footnote: `${connectorStatus.totalUnmappedIntercepted} 条未映射新品编码已自动拦截`,
    },
  ];

  return (
    <div className="copilot-scroll flex flex-1 flex-col gap-3.5 overflow-y-auto px-6 py-4">
      <KpiStrip items={kpis} />

      {/* WMS Financial Health & Replenishment Table */}
      <section className="rounded-xl border border-[#e2e8f0] bg-white px-[18px] py-3.5">
        <div className="mb-3 flex items-center justify-between">
          <div>
            <h2 className="text-[15px] font-bold text-[#0f172a]">
              WMS 4 仓补货财务体检 &amp; 超龄滞销止损清单
            </h2>
            <p className="text-[12px] text-[#475569]">
              联动近 30 天已核销财务净毛利与退货率；卖爆但亏钱的 SKU 自动触发负毛利补货拦截
            </p>
          </div>
          <button
            type="button"
            onClick={onRefresh}
            disabled={refreshing}
            className="flex cursor-pointer items-center gap-1.5 rounded-lg border border-[#e2e8f0] bg-[#f8fafc] px-3 py-1.5 text-[12px] font-medium text-[#334155] hover:bg-[#e2e8f0]/60"
          >
            <RefreshCw className={`h-3.5 w-3.5 ${refreshing ? 'animate-spin' : ''}`} />
            刷新实时快照
          </button>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full border-collapse text-left text-[12px]">
            <thead>
              <tr className="border-y border-[#e2e8f0] bg-[#f8fafc] text-[11px] font-semibold text-[#64748b]">
                <th className="px-3 py-2">海外仓 / SKU</th>
                <th className="px-3 py-2">风险等级</th>
                <th className="px-3 py-2">可售天数 (DOS)</th>
                <th className="px-3 py-2">近30天净毛利 / 退货率</th>
                <th className="px-3 py-2">库龄</th>
                <th className="px-3 py-2">建议补货（空/海）</th>
                <th className="px-3 py-2">策略依据</th>
              </tr>
            </thead>
            <tbody>
              {wmsRadar.items.map((item) => {
                const badge = getRiskBadge(item.riskLevel);
                return (
                  <tr
                    key={`${item.warehouseCode}-${item.localSku}`}
                    className="border-b border-[#f1f5f9] hover:bg-[#f8fafc]"
                  >
                    <td className="px-3 py-2.5 whitespace-nowrap">
                      <div className="font-mono font-bold text-[#0f172a]">{item.localSku}</div>
                      <div className="text-[11px] text-[#64748b]">
                        {item.warehouseCode} · {item.skuName}
                      </div>
                    </td>
                    <td className="px-3 py-2.5 whitespace-nowrap">
                      <span className={`rounded-full px-2 py-0.5 text-[11px] font-medium ${badge.cls}`}>
                        {badge.label}
                      </span>
                    </td>
                    <td className="px-3 py-2.5 font-mono whitespace-nowrap">
                      {Number(item.daysOfSupply).toFixed(1)} 天
                    </td>
                    <td className="px-3 py-2.5 font-mono whitespace-nowrap">
                      <span
                        className={
                          Number(item.netMarginPercent) < 0 ? 'font-bold text-[#dc2626]' : 'text-[#059669]'
                        }
                      >
                        {Number(item.netMarginPercent).toFixed(1)}%
                      </span>{' '}
                      / {Number(item.returnRatePercent).toFixed(1)}%
                    </td>
                    <td className="px-3 py-2.5 font-mono whitespace-nowrap">{item.ageDays} 天</td>
                    <td className="px-3 py-2.5 font-mono whitespace-nowrap">
                      空 {item.suggestedAirQuantity} / 海 {item.suggestedSeaQuantity}
                    </td>
                    <td className="max-w-[360px] px-3 py-2.5 text-[11.5px] leading-[17px] text-[#475569]">
                      {item.rationale}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      </section>

      {/* Bottom 2-column: T+14 Finance + Upstream Connector */}
      <div className="grid grid-cols-12 gap-3.5">
        <section className="col-span-7 rounded-xl border border-[#e2e8f0] bg-white px-[18px] py-3.5">
          <div className="mb-2.5 flex items-center justify-between">
            <h2 className="text-[14px] font-bold text-[#0f172a]">
              T+14 平台结算账实差异明细（可申诉 ${finReconciliation.totalClaimableUsd.toFixed(2)}）
            </h2>
            <span className="font-mono text-[12px] font-bold text-[#dc2626]">
              合计 ${finReconciliation.totalOpenVarianceUsd.toFixed(2)}
            </span>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full border-collapse text-left text-[11.5px]">
              <thead>
                <tr className="border-y border-[#e2e8f0] bg-[#f8fafc] text-[11px] text-[#64748b]">
                  <th className="px-2.5 py-2">批次 / 平台</th>
                  <th className="px-2.5 py-2">SKU / 费用项</th>
                  <th className="px-2.5 py-2">差异金额</th>
                  <th className="px-2.5 py-2">处置建议</th>
                </tr>
              </thead>
              <tbody>
                {finReconciliation.variances.map((v) => (
                  <tr key={`${v.settlementId}-${v.transactionId}`} className="border-b border-[#f1f5f9]">
                    <td className="px-2.5 py-2 whitespace-nowrap">
                      <div className="font-mono font-semibold text-[#0f172a]">{v.settlementId}</div>
                      <div className="text-[10.5px] text-[#64748b]">
                        {v.platform} · {v.marketplace}
                      </div>
                    </td>
                    <td className="px-2.5 py-2 whitespace-nowrap">
                      <div className="font-mono text-[#0f172a]">{v.localSku}</div>
                      <div className="text-[10.5px] text-[#64748b]">{v.feeType}</div>
                    </td>
                    <td className="px-2.5 py-2 font-mono font-bold text-[#dc2626] whitespace-nowrap">
                      ${Number(v.varianceUsd).toFixed(2)}
                    </td>
                    <td className="px-2.5 py-2 text-[11px] text-[#475569]">{v.recommendedAction}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </section>

        <section className="col-span-5 flex flex-col gap-2.5 rounded-xl border border-[#e2e8f0] bg-white px-[18px] py-3.5">
          <div className="flex items-center justify-between">
            <h2 className="flex items-center gap-1.5 text-[14px] font-bold text-[#0f172a]">
              <Terminal className="h-4 w-4 text-[#2563eb]" />
              上游多平台同步适配监控
            </h2>
            <span className="rounded-full bg-[#ecfdf5] px-2 py-0.5 text-[10.5px] font-medium text-[#059669]">
              已处理 {connectorStatus.totalOrdersProcessed} 单
            </span>
          </div>
          <div className="grid grid-cols-3 gap-2">
            {connectorStatus.platformResults.map((p) => (
              <div key={p.platform} className="rounded-lg border border-[#e2e8f0] bg-[#f8fafc] p-2 text-[11px]">
                <div className="font-bold text-[#0f172a]">{p.platform}</div>
                <div className="mt-0.5 text-[#475569]">同步 {p.ordersSynced} 单</div>
                <div className="text-[#64748b]">
                  429: {p.rateLimit429Count} · 未映射: {p.unmappedSkuIntercepted}
                </div>
              </div>
            ))}
          </div>
          <div className="copilot-scroll flex max-h-[155px] flex-col gap-1 overflow-y-auto rounded-lg bg-[#0f172a] p-2.5 font-mono text-[10.5px] leading-[17px] text-[#cbd5e1]">
            {connectorStatus.recentLogs.map((line, i) => (
              <div key={i}>{line}</div>
            ))}
          </div>
        </section>
      </div>
    </div>
  );
}
