import { useState } from 'react';
import { Send, Sparkles } from 'lucide-react';
import type { ExceptionTicket } from '../types';

interface TicketQueueSidebarProps {
  tickets: ExceptionTicket[];
  selectedTicketNo: string | null;
  onSelectTicket: (ticket: ExceptionTicket) => void;
  onFreeQuery: (query: string) => void;
  disabled?: boolean;
}

const PLATFORM_LABELS: Record<string, string> = {
  ALL: '全部平台',
  AMAZON: 'Amazon',
  TIKTOK: 'TikTok Shop',
  MERCADO_LIBRE: '美客多 MX',
};

const QUICK_CHIPS = [
  '查询所有库龄超过180天的超龄库存',
  '对比 UPS 与 FedEx 对 128cm 偏远邮编 99701 的附加费差异',
];

function getStatusBadge(ticket: ExceptionTicket): { label: string; cls: string } {
  if (ticket.approvalStatus === 'EXECUTED') {
    return { label: '已执行', cls: 'bg-[#ecfdf5] text-[#059669]' };
  }
  if (ticket.approvalStatus === 'REJECTED') {
    return { label: '已驳回', cls: 'bg-[#fef2f2] text-[#dc2626]' };
  }
  switch (ticket.ticketType) {
    case 'OUT_OF_STOCK':
      return { label: '缺货拦截', cls: 'bg-[#fffbeb] text-[#d97706]' };
    case 'SURCHARGE':
      return { label: '待审批', cls: 'bg-[#eff6ff] text-[#2563eb]' };
    case 'UNMAPPED_SKU':
      return { label: '未映射 SKU', cls: 'bg-[#f5f3ff] text-[#7c3aed]' };
    case 'RECONCILIATION':
      return { label: '待索赔', cls: 'bg-[#fef2f2] text-[#dc2626]' };
    default:
      return { label: '待巡检', cls: 'bg-[#f1f5f9] text-[#475569]' };
  }
}

export function TicketQueueSidebar({
  tickets,
  selectedTicketNo,
  onSelectTicket,
  onFreeQuery,
  disabled = false,
}: TicketQueueSidebarProps) {
  const [platformFilter, setPlatformFilter] = useState<string>('ALL');
  const [queryText, setQueryText] = useState('');

  const filteredTickets =
    platformFilter === 'ALL'
      ? tickets
      : tickets.filter((t) => t.platform.toUpperCase() === platformFilter);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const trimmed = queryText.trim();
    if (!trimmed || disabled) return;
    onFreeQuery(trimmed);
    setQueryText('');
  };

  return (
    <aside className="flex h-full w-[270px] shrink-0 flex-col justify-between gap-2.5 rounded-xl border border-[#e2e8f0] bg-white p-3 xl:w-[320px] xl:p-3.5">
      {/* Header + Filter */}
      <div className="flex min-h-0 flex-1 flex-col gap-2.5">
        <div className="flex items-center justify-between">
          <h2 className="text-[14px] font-bold text-[#0f172a]">
            待处理异常工单 ({filteredTickets.length})
          </h2>
          <select
            aria-label="按平台筛选"
            value={platformFilter}
            onChange={(e) => setPlatformFilter(e.target.value)}
            className="cursor-pointer rounded-full border border-[#e2e8f0] bg-[#f1f5f9] px-2.5 py-1 text-[11px] font-medium text-[#475569] outline-none"
          >
            {Object.entries(PLATFORM_LABELS).map(([key, label]) => (
              <option key={key} value={key}>
                {label}
              </option>
            ))}
          </select>
        </div>

        {/* Ticket List */}
        <div className="copilot-scroll flex flex-1 flex-col gap-2 overflow-y-auto pr-0.5">
          {filteredTickets.map((ticket) => {
            const isSelected = ticket.ticketNo === selectedTicketNo;
            const badge = getStatusBadge(ticket);
            const platformName = PLATFORM_LABELS[ticket.platform] ?? ticket.platform;
            return (
              <button
                key={ticket.ticketNo}
                type="button"
                onClick={() => onSelectTicket(ticket)}
                className={`flex w-full cursor-pointer flex-col gap-1 rounded-[10px] px-3 py-2.5 text-left transition-colors ${
                  isSelected
                    ? 'border-[1.5px] border-[#2563eb] bg-[#eff6ff]'
                    : 'border border-[#e2e8f0] bg-[#f8fafc] hover:border-[#cbd5e1] hover:bg-white'
                }`}
              >
                <div className="flex w-full items-center justify-between gap-2">
                  <span
                    className={`truncate text-[11px] font-bold ${
                      isSelected ? 'text-[#2563eb]' : 'text-[#64748b]'
                    }`}
                  >
                    #{ticket.ticketNo} · {platformName}
                  </span>
                  <span
                    className={`shrink-0 rounded-full px-2 py-0.5 text-[10.5px] font-medium whitespace-nowrap ${badge.cls}`}
                  >
                    {badge.label}
                  </span>
                </div>
                <span className="text-[12.5px] leading-[17px] font-bold text-[#0f172a]">
                  {ticket.title}
                </span>
                <span className="line-clamp-2 text-[11px] leading-[15px] text-[#475569]">
                  {ticket.summary}
                </span>
              </button>
            );
          })}
          {filteredTickets.length === 0 && (
            <div className="rounded-lg border border-dashed border-[#cbd5e1] p-4 text-center text-[12px] text-[#64748b]">
              当前平台筛选下暂无待处理工单
            </div>
          )}
        </div>
      </div>

      {/* Bottom Free-Query Copilot */}
      <div className="shrink-0 rounded-[10px] border border-[#e2e8f0] bg-[#f8fafc] p-2.5">
        <div className="mb-1.5 flex items-center gap-1.5 text-[11.5px] font-bold text-[#0f172a]">
          <Sparkles className="h-3.5 w-3.5 text-[#2563eb]" />
          AI 供应链助手 · 自由查询
        </div>
        <div className="mb-2 flex flex-col gap-1">
          {QUICK_CHIPS.map((chip) => (
            <button
              key={chip}
              type="button"
              disabled={disabled}
              title={chip}
              onClick={() => onFreeQuery(chip)}
              className="cursor-pointer rounded-md border border-[#e2e8f0] bg-white px-2 py-1.5 text-left text-[10.5px] leading-[15px] text-[#475569] transition-colors hover:border-[#2563eb] hover:text-[#2563eb] disabled:opacity-50"
            >
              {chip}
            </button>
          ))}
        </div>
        <form onSubmit={handleSubmit} className="flex items-center gap-1.5">
          <input
            type="text"
            value={queryText}
            onChange={(e) => setQueryText(e.target.value)}
            placeholder="提问库存/运费/政策或输入 SQL..."
            className="min-w-0 flex-1 rounded-lg border border-[#cbd5e1] bg-white px-2.5 py-1.5 text-[12px] text-[#0f172a] outline-none focus:border-[#2563eb]"
          />
          <button
            type="submit"
            disabled={disabled || !queryText.trim()}
            aria-label="发送查询"
            className="flex h-8 w-8 shrink-0 cursor-pointer items-center justify-center rounded-lg bg-[#2563eb] text-white transition-colors hover:bg-[#1d4ed8] disabled:cursor-not-allowed disabled:opacity-50"
          >
            <Send className="h-3.5 w-3.5" />
          </button>
        </form>
      </div>
    </aside>
  );
}
