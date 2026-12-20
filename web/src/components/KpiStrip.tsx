export interface KpiCardItem {
  label: string;
  badge: string;
  badgeColorClass: string;
  value: string;
  footnote: string;
}

interface KpiStripProps {
  items: KpiCardItem[];
}

export function KpiStrip({ items }: KpiStripProps) {
  return (
    <section className="grid w-full shrink-0 grid-cols-2 gap-3 lg:grid-cols-4 lg:gap-3.5">
      {items.map((item) => (
        <div
          key={item.label}
          className="flex h-[90px] min-w-0 flex-col justify-between rounded-xl border border-[#e2e8f0] bg-white px-3.5 py-3 lg:h-[94px] lg:px-[18px] lg:py-[14px]"
        >
          <div className="flex min-w-0 items-center justify-between gap-2 text-[11.5px] font-medium lg:text-[12px]">
            <span className="truncate text-[#64748b]">{item.label}</span>
            <span className={`shrink-0 text-[10.5px] whitespace-nowrap lg:text-[11px] ${item.badgeColorClass}`}>
              {item.badge}
            </span>
          </div>
          <div className="truncate text-[21px] leading-[28px] font-bold tracking-tight text-[#0f172a] lg:text-[24px] lg:leading-[30px]">
            {item.value}
          </div>
          <div className="truncate text-[11px] text-[#475569]">{item.footnote}</div>
        </div>
      ))}
    </section>
  );
}
