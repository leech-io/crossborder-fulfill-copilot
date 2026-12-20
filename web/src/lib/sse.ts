import type {
  ApprovalProposal,
  RagCitation,
  ToolEvent,
  TraceStreamState,
} from '../types';

export interface SseEvent {
  event: string;
  data: Record<string, unknown>;
}

export function createInitialTraceState(threadId = ''): TraceStreamState {
  return {
    isStreaming: false,
    threadId,
    traceId: null,
    status: 'IDLE',
    intent: null,
    nodes: [],
    toolEvents: [],
    ragCitations: [],
    sqlGuard: null,
    sqlRows: [],
    diagnosisSummary: '',
    proposal: null,
    executionResult: null,
    modelUsed: null,
    fallbackTriggered: false,
    error: null,
  };
}

export function parseSseChunk(rawBuffer: string): { events: SseEvent[]; rest: string } {
  const normalized = rawBuffer.replace(/\r\n/g, '\n');
  const blocks = normalized.split('\n\n');
  const rest = blocks.pop() ?? '';
  const events: SseEvent[] = [];

  for (const block of blocks) {
    if (!block.trim()) continue;
    let eventName = 'message';
    const dataLines: string[] = [];
    for (const line of block.split('\n')) {
      if (line.startsWith('event:')) {
        eventName = line.slice(6).trim();
      } else if (line.startsWith('data:')) {
        dataLines.push(line.slice(5).trim());
      }
    }
    if (dataLines.length === 0) continue;
    try {
      const parsed = JSON.parse(dataLines.join('\n')) as Record<string, unknown>;
      events.push({ event: eventName, data: parsed });
    } catch {
      events.push({ event: eventName, data: { message: dataLines.join('\n') } });
    }
  }

  return { events, rest };
}

export function reduceTraceEvent(state: TraceStreamState, sse: SseEvent): TraceStreamState {
  const { event, data } = sse;

  switch (event) {
    case 'node_start': {
      const node = String(data.node ?? '');
      const nodes = node && !state.nodes.includes(node) ? [...state.nodes, node] : state.nodes;
      return {
        ...state,
        isStreaming: true,
        status: state.status === 'IDLE' ? 'RUNNING' : state.status,
        threadId: typeof data.threadId === 'string' ? data.threadId : state.threadId,
        traceId: typeof data.traceId === 'string' ? data.traceId : state.traceId,
        intent: typeof data.intent === 'string' ? data.intent : state.intent,
        nodes,
        error: null,
      };
    }

    case 'tool_call':
      return {
        ...state,
        toolEvents: [...state.toolEvents, data as unknown as ToolEvent],
      };

    case 'rag_citation':
      return {
        ...state,
        ragCitations: [...state.ragCitations, data as unknown as RagCitation],
      };

    case 'sql_guard':
      return {
        ...state,
        sqlGuard: {
          sql: String(data.sql ?? ''),
          passed: typeof data.passed === 'boolean' ? data.passed : null,
          rowCount: Number(data.rowCount ?? 0),
        },
      };

    case 'fallback_notice':
      return {
        ...state,
        fallbackTriggered: true,
        modelUsed: typeof data.modelUsed === 'string' ? data.modelUsed : state.modelUsed,
      };

    case 'hitl_interrupt':
      return {
        ...state,
        status: 'WAITING_APPROVAL',
        threadId: typeof data.threadId === 'string' ? data.threadId : state.threadId,
        diagnosisSummary:
          typeof data.diagnosisSummary === 'string' ? data.diagnosisSummary : state.diagnosisSummary,
        proposal: (data.proposal as ApprovalProposal | undefined) ?? state.proposal,
      };

    case 'error':
      return {
        ...state,
        isStreaming: false,
        status: 'ERROR',
        error: String(data.message ?? '未知错误'),
      };

    case 'done': {
      const doneStatus = (data.status as TraceStreamState['status'] | undefined) ?? 'COMPLETED';
      return {
        ...state,
        isStreaming: false,
        status: doneStatus,
        traceId: typeof data.traceId === 'string' ? data.traceId : state.traceId,
        intent: typeof data.intent === 'string' ? data.intent : state.intent,
        diagnosisSummary:
          typeof data.diagnosisSummary === 'string' ? data.diagnosisSummary : state.diagnosisSummary,
        proposal: (data.proposal as ApprovalProposal | undefined) ?? state.proposal,
        sqlRows: Array.isArray(data.sqlRows) ? (data.sqlRows as Record<string, unknown>[]) : state.sqlRows,
        modelUsed: typeof data.modelUsed === 'string' ? data.modelUsed : state.modelUsed,
        fallbackTriggered: Boolean(data.fallbackTriggered ?? state.fallbackTriggered),
      };
    }

    default:
      return state;
  }
}
