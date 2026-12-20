import { useCallback, useEffect, useRef, useState } from 'react';
import { AgentTraceStream } from './components/AgentTraceStream';
import { ApprovalAndStatePanel } from './components/ApprovalAndStatePanel';
import { InventoryFinanceView } from './components/InventoryFinanceView';
import { KpiStrip, type KpiCardItem } from './components/KpiStrip';
import { SecurityEvalView } from './components/SecurityEvalView';
import { TicketQueueSidebar } from './components/TicketQueueSidebar';
import { TopNav } from './components/TopNav';
import {
  fetchDashboardOverview,
  resetSandboxData,
  streamAgentDiagnosis,
  submitApprovalDecision,
} from './lib/api';
import { createInitialTraceState, reduceTraceEvent } from './lib/sse';
import type { DashboardOverview, ExceptionTicket, TabId, TraceStreamState } from './types';

export function App() {
  const [activeTab, setActiveTab] = useState<TabId>('workbench');
  const [overview, setOverview] = useState<DashboardOverview | null>(null);
  const [loading, setLoading] = useState(true);
  const [refreshing, setRefreshing] = useState(false);
  const [resetting, setResetting] = useState(false);
  const [approving, setApproving] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [selectedTicketNo, setSelectedTicketNo] = useState<string | null>(null);
  const [activeTitle, setActiveTitle] = useState<string>('待选择');
  const [trace, setTrace] = useState<TraceStreamState>(createInitialTraceState());
  const streamAbortRef = useRef<AbortController | null>(null);

  const loadOverview = useCallback(async (isRefresh = false) => {
    if (isRefresh) setRefreshing(true);
    else setLoading(true);
    setErrorMsg(null);
    try {
      const data = await fetchDashboardOverview();
      setOverview(data);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : '加载后端数据失败');
    } finally {
      setLoading(false);
      setRefreshing(false);
    }
  }, []);

  useEffect(() => {
    void loadOverview(false);
  }, [loadOverview]);

  const startDiagnosisStream = useCallback(
    async (params: { threadId: string; ticketNo?: string | null; orderNo?: string | null; query: string; title: string }) => {
      streamAbortRef.current?.abort();
      const abortController = new AbortController();
      streamAbortRef.current = abortController;

      setActiveTitle(params.title);
      setTrace(createInitialTraceState(params.threadId));

      try {
        await streamAgentDiagnosis(
          {
            threadId: params.threadId,
            ticketNo: params.ticketNo,
            orderNo: params.orderNo,
            query: params.query,
          },
          (evt) => {
            setTrace((prev) => reduceTraceEvent(prev, evt));
          },
          abortController.signal,
        );
        void loadOverview(true);
      } catch (err) {
        if (abortController.signal.aborted) return;
        setTrace((prev) => ({
          ...prev,
          isStreaming: false,
          status: 'ERROR',
          error: err instanceof Error ? err.message : 'SSE 流式连接异常',
        }));
      }
    },
    [loadOverview],
  );

  const handleSelectTicket = (ticket: ExceptionTicket) => {
    setSelectedTicketNo(ticket.ticketNo);
    const threadId = `ui-${ticket.ticketNo}-${Date.now()}`;
    void startDiagnosisStream({
      threadId,
      ticketNo: ticket.ticketNo,
      orderNo: ticket.orderNo,
      query: `诊断异常工单 #${ticket.ticketNo}（${ticket.title}）：${ticket.summary}`,
      title: `#${ticket.ticketNo} · ${ticket.title}`,
    });
  };

  const handleFreeQuery = (query: string) => {
    setSelectedTicketNo(null);
    const threadId = `ui-free-${Date.now()}`;
    void startDiagnosisStream({
      threadId,
      query,
      title: query,
    });
  };

  const handleDecision = async (decision: 'APPROVE' | 'REJECT') => {
    if (!trace.threadId) return;
    setApproving(true);
    try {
      const idempotencyKey = `ui-${decision.toLowerCase()}-${trace.threadId}`;
      const resp = await submitApprovalDecision({
        threadId: trace.threadId,
        decision,
        approvedBy: 'ops_director',
        idempotencyKey,
        comment: decision === 'APPROVE' ? '前端指挥台人工批准执行' : '前端指挥台人工驳回',
      });
      setTrace((prev) => ({
        ...prev,
        status: resp.status === 'EXECUTED' ? 'EXECUTED' : 'REJECTED',
        executionResult: resp.executionResult,
      }));
      void loadOverview(true);
    } catch (err) {
      setTrace((prev) => ({
        ...prev,
        error: err instanceof Error ? err.message : '审批提交失败',
      }));
    } finally {
      setApproving(false);
    }
  };

  const handleReset = async () => {
    setResetting(true);
    try {
      await resetSandboxData();
      setSelectedTicketNo(null);
      setActiveTitle('待选择');
      setTrace(createInitialTraceState());
      await loadOverview(true);
    } catch (err) {
      setErrorMsg(err instanceof Error ? err.message : '重置演示数据失败');
    } finally {
      setResetting(false);
    }
  };

  const workbenchKpis: KpiCardItem[] = overview
    ? [
        {
          label: '待处理异常工单',
          badge: `已执行 ${overview.tickets.filter((t) => t.approvalStatus === 'EXECUTED').length} 单`,
          badgeColorClass: 'text-[#059669]',
          value: `${overview.tickets.length} 单`,
          footnote: '覆盖缺货 / 超长偏远附加费 / 未映射 SKU / 对账',
        },
        {
          label: 'T+14 可申诉与运费止损',
          badge: trace.proposal ? `+$${trace.proposal.estimatedSavingUsd.toFixed(2)} 本单预计` : '含 3 笔待索赔',
          badgeColorClass: 'text-[#2563eb]',
          value: `$${overview.finReconciliation.totalClaimableUsd.toFixed(2)}`,
          footnote: '自动剔除正常汇兑与增值税核销项',
        },
        {
          label: '海外仓高危预警 SKU',
          badge: `${overview.wmsRadar.highRiskOutOfStockCount} 断货 · ${overview.wmsRadar.negativeMarginBlockedCount} 负毛利`,
          badgeColorClass: 'text-[#d97706]',
          value: `${overview.wmsRadar.highRiskOutOfStockCount + overview.wmsRadar.negativeMarginBlockedCount + overview.wmsRadar.agedInventoryCount} 个`,
          footnote: '已阻断负毛利 SKU 盲目补货',
        },
        {
          label: 'AI 今日预算与安全率',
          badge: 'AST 拦截 100%',
          badgeColorClass: 'text-[#7c3aed]',
          value: `$${overview.budget.spentTodayUsd.toFixed(4)}`,
          footnote: `日上限 $${overview.budget.dailyLimitUsd.toFixed(2)} · SP-API 同步 ${overview.connectorStatus.skuMappingCoveragePercent.toFixed(1)}%`,
        },
      ]
    : [];

  return (
    <div className="flex h-screen w-full flex-col overflow-hidden bg-[#f4f6fa]">
      <TopNav
        activeTab={activeTab}
        onTabChange={setActiveTab}
        onReset={() => void handleReset()}
        resetting={resetting}
        fallbackActive={trace.fallbackTriggered}
        primaryModel={overview?.runtimeConfig.primaryModel}
      />

      {errorMsg && (
        <div className="mx-6 mt-3 rounded-lg border border-[#fca5a5] bg-[#fef2f2] px-4 py-2 text-[12.5px] text-[#991b1b]">
          连接后端失败：{errorMsg}（请确认本地 Java Core `:18095` 与 Python AI Engine `:18096` 已启动）
        </div>
      )}

      {loading && !overview && (
        <div className="flex flex-1 items-center justify-center text-[13px] text-[#64748b]">
          正在连接 CrossBorder-Fulfill-Copilot 后端服务...
        </div>
      )}

      {overview && activeTab === 'workbench' && (
        <main className="flex min-h-0 flex-1 flex-col gap-3 px-4 py-3 lg:gap-3.5 lg:px-6 lg:py-4">
          <KpiStrip items={workbenchKpis} />
          <div className="flex min-h-0 flex-1 gap-3 lg:gap-3.5">
            <TicketQueueSidebar
              tickets={overview.tickets}
              selectedTicketNo={selectedTicketNo}
              onSelectTicket={handleSelectTicket}
              onFreeQuery={handleFreeQuery}
              disabled={trace.isStreaming}
            />
            <AgentTraceStream trace={trace} activeTitle={activeTitle} />
            <ApprovalAndStatePanel
              trace={trace}
              approving={approving}
              onApprove={() => void handleDecision('APPROVE')}
              onReject={() => void handleDecision('REJECT')}
            />
          </div>
        </main>
      )}

      {overview && activeTab === 'inventory' && (
        <InventoryFinanceView
          overview={overview}
          onRefresh={() => void loadOverview(true)}
          refreshing={refreshing}
        />
      )}

      {overview && activeTab === 'security' && <SecurityEvalView overview={overview} />}
    </div>
  );
}

export default App;
