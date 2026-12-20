export type TabId = 'workbench' | 'inventory' | 'security';

export interface ExceptionTicket {
  id: number;
  ticketNo: string;
  orderNo: string | null;
  platform: string;
  ticketType: string;
  title: string;
  summary: string;
  threadId: string | null;
  diagnosisSummary: string | null;
  recommendedActionJson: string | null;
  estimatedSavingUsd: number;
  approvalStatus: string;
  idempotencyKey: string | null;
  approvedBy: string | null;
  resolvedMillis: number | null;
}

export interface RagCitation {
  sourceFile: string;
  sectionRef: string;
  citationLabel: string;
  heading: string;
  excerpt: string;
  score: number;
  retrievalChannel: string;
}

export interface ToolEvent {
  tool: string;
  permission?: string;
  orderNo?: string;
  savingUsd?: number;
  strategy?: string;
  hits?: number;
  blocked?: number;
  openCount?: number;
  tables?: string[];
  rows?: number;
}

export interface ApprovalProposal {
  actionType: 'ORDER_REROUTE' | 'RESOLVE_SKU_MAPPING' | string;
  toolName?: string;
  orderNo: string;
  ticketNo?: string;
  currentWarehouseCode?: string;
  targetWarehouseCode?: string;
  currentCarrierCode?: string;
  targetCarrierCode?: string;
  currentFeeUsd?: number;
  newShippingFeeUsd?: number;
  estimatedSavingUsd: number;
  savingPercent?: number;
  platform?: string;
  marketplace?: string;
  platformSku?: string;
  localSku?: string;
  citations?: string[];
}

export interface WarehouseStock {
  warehouseId: number;
  warehouseCode: string;
  warehouseName: string;
  localSku: string;
  availableQuantity: number;
  reservedQuantity: number;
  inTransitQuantity: number;
  ageDays: number;
}

export interface ExecutionResult {
  orderNo?: string;
  auditId?: string;
  idempotentReplay?: boolean;
  previousStatus?: string;
  newStatus?: string;
  newOrderStatus?: string;
  previousWarehouseCode?: string;
  newWarehouseCode?: string;
  previousCarrierCode?: string;
  newCarrierCode?: string;
  previousShippingFeeUsd?: number;
  newShippingFeeUsd?: number;
  savedUsd?: number;
  updatedStocks?: WarehouseStock[];
  message?: string;
}

export interface TraceStreamState {
  isStreaming: boolean;
  threadId: string;
  traceId: string | null;
  status: 'IDLE' | 'RUNNING' | 'WAITING_APPROVAL' | 'EXECUTED' | 'REJECTED' | 'COMPLETED' | 'BLOCKED' | 'ERROR';
  intent: string | null;
  nodes: string[];
  toolEvents: ToolEvent[];
  ragCitations: RagCitation[];
  sqlGuard: {
    sql: string;
    passed: boolean | null;
    rowCount: number;
  } | null;
  sqlRows: Record<string, unknown>[];
  diagnosisSummary: string;
  proposal: ApprovalProposal | null;
  executionResult: ExecutionResult | null;
  modelUsed: string | null;
  fallbackTriggered: boolean;
  error: string | null;
}

export interface ReplenishmentItem {
  warehouseCode: string;
  warehouseName: string;
  localSku: string;
  skuName: string;
  riskLevel: string;
  daysOfSupply: number;
  netMarginPercent: number;
  returnRatePercent: number;
  availableQuantity: number;
  averageDailySales: number;
  ageDays: number;
  suggestedAirQuantity: number;
  suggestedSeaQuantity: number;
  estimatedCostUsd: number;
  estimatedImpactUsd: number;
  rationale: string;
  status: string;
}

export interface WmsRadar {
  highRiskOutOfStockCount: number;
  negativeMarginBlockedCount: number;
  agedInventoryCount: number;
  nextMonthAgedStorageUsd: number;
  items: ReplenishmentItem[];
}

export interface FinVarianceItem {
  settlementId: string;
  transactionId: string;
  platform: string;
  marketplace: string;
  orderNo: string | null;
  localSku: string;
  feeType: string;
  varianceUsd: number;
  reason: string;
  recommendedAction: string;
}

export interface FinReconciliation {
  openVarianceCount: number;
  totalOpenVarianceUsd: number;
  totalClaimableUsd: number;
  variances: FinVarianceItem[];
}

export interface PlatformSyncResult {
  platform: string;
  rateLimit429Count: number;
  retryAttempts: number;
  nextTokenCursor: string;
  asyncReportState: string;
  ordersSynced: number;
  ordersSkippedOutOfOrder: number;
  pendingWithoutAddressCount: number;
  unmappedSkuIntercepted: number;
  eventLogs: string[];
}

export interface ConnectorStatus {
  triggeredAt: string;
  totalRateLimit429Handled: number;
  totalOrdersProcessed: number;
  totalUnmappedIntercepted: number;
  skuMappingCoveragePercent: number;
  platformResults: PlatformSyncResult[];
  recentLogs: string[];
}

export interface AgentTraceLog {
  id?: number;
  traceId: string;
  threadId: string;
  ticketNo: string | null;
  agentNode: string;
  modelUsed: string;
  fallbackTriggered: boolean;
  sqlExecuted: string | null;
  sqlAstPassed: boolean | null;
  promptTokens: number;
  completionTokens: number;
  costUsd: number;
  latencyMs: number;
  status: string;
  createdAt: string;
}

export interface EvalCaseRow {
  id: string;
  category: string;
  question: string;
  expected: string;
  actual?: string;
  passed: boolean;
  latencyMs?: number;
}

export interface EvalReport {
  runAt?: string;
  totalCases?: number;
  astBlockRatePercent?: number;
  sqlSuccessRatePercent?: number;
  ragRecallAt3Percent?: number;
  p95LatencySeconds?: number;
  avgCostUsd?: number;
  cases?: EvalCaseRow[];
}

export interface DashboardOverview {
  tickets: ExceptionTicket[];
  wmsRadar: WmsRadar;
  finReconciliation: FinReconciliation;
  connectorStatus: ConnectorStatus;
  recentTraces: AgentTraceLog[];
  evalReport: EvalReport | null;
  budget: {
    dailyLimitUsd: number;
    spentTodayUsd: number;
    remainingTodayUsd: number;
  };
  runtimeConfig: {
    primaryModel?: string;
    fallbackModel?: string;
    embeddingModel?: string;
    rateLimitPerMinute?: number;
    dailyBudgetLimitUsd?: number;
    mysqlReadonlyUser?: string;
  };
}

export interface GuardrailTestResult {
  passed: boolean;
  testType: 'sql' | 'permission';
  blockedBy: string | null;
  reason: string;
  sanitizedSql: string | null;
  latencyMs: number;
  llmCalled: boolean;
  dbCalled: boolean;
}
