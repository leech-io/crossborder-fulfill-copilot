import { RotateCcw } from 'lucide-react';
import type { TabId } from '../types';

interface TopNavProps {
  activeTab: TabId;
  onTabChange: (tab: TabId) => void;
  onReset: () => void;
  resetting: boolean;
  fallbackActive: boolean;
  primaryModel?: string;
}

const TABS: Array<{ id: TabId; label: string }> = [
  { id: 'workbench', label: '异常履约指挥台' },
  { id: 'inventory', label: '库存补货与财务对账' },
  { id: 'security', label: '安全护栏与 Eval 评测' },
];

export function TopNav({
  activeTab,
  onTabChange,
  onReset,
  resetting,
  fallbackActive,
  primaryModel,
}: TopNavProps) {
  return (
    <header className="flex min-h-[58px] w-full shrink-0 flex-wrap items-center justify-between gap-2 bg-[#0f172a] px-4 py-2 text-white lg:px-6">
      {/* Brand */}
      <div className="flex shrink-0 items-center gap-2.5">
        <div className="flex h-8 w-8 items-center justify-center rounded-lg bg-[#2563eb] text-[13px] font-bold tracking-tight text-white">
          CF
        </div>
        <div className="flex flex-col leading-tight">
          <span className="text-[14px] font-bold text-white lg:text-[15px]">CrossBorder-Fulfill-Copilot</span>
          <span className="hidden text-[11px] text-[#94a3b8] sm:block">深圳跨境电商 OMS/WMS 多智能体履约指挥台</span>
        </div>
      </div>

      {/* 3 Real Tabs */}
      <nav aria-label="主导航" className="flex items-center gap-1.5 lg:gap-2">
        {TABS.map((tab) => {
          const isActive = tab.id === activeTab;
          return (
            <button
              key={tab.id}
              type="button"
              onClick={() => onTabChange(tab.id)}
              aria-current={isActive ? 'page' : undefined}
              className={`cursor-pointer rounded-lg px-2.5 py-[6px] text-[12px] transition-colors whitespace-nowrap lg:px-3.5 lg:py-[7px] lg:text-[13px] ${
                isActive
                  ? 'bg-[#2563eb] font-medium text-white'
                  : 'bg-[#1e293b] font-normal text-[#cbd5e1] hover:bg-[#334155] hover:text-white'
              }`}
            >
              {tab.label}
            </button>
          );
        })}
      </nav>

      {/* Model Health Pill + Reset Sandbox */}
      <div className="flex shrink-0 items-center gap-2">
        <div
          title={primaryModel ? `当前主模型：${primaryModel}` : '主备大模型自动降级已就绪'}
          className="hidden items-center gap-1.5 rounded-full border border-[#334155] bg-[#1e293b] px-2.5 py-[5px] text-[11px] font-medium text-[#e2e8f0] whitespace-nowrap xl:flex"
        >
          <span
            className={`h-2 w-2 rounded-full ${
              fallbackActive ? 'bg-[#f59e0b]' : 'bg-[#10b981]'
            }`}
          />
          {fallbackActive ? '已切备用模型 · 续跑中' : '主模型正常 · 自动降级就绪'}
        </div>
        <button
          type="button"
          onClick={onReset}
          disabled={resetting}
          className="flex cursor-pointer items-center gap-1.5 rounded-lg bg-[#334155] px-2.5 py-1.5 text-[11.5px] font-medium text-white transition-colors hover:bg-[#475569] disabled:cursor-not-allowed disabled:opacity-60 whitespace-nowrap lg:px-3 lg:text-[12px]"
        >
          <RotateCcw className={`h-3.5 w-3.5 ${resetting ? 'animate-spin' : ''}`} />
          {resetting ? '还原中...' : '重置演示数据'}
        </button>
      </div>
    </header>
  );
}
