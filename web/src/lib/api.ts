import type {
  DashboardOverview,
  ExecutionResult,
  GuardrailTestResult,
} from '../types';
import { parseSseChunk, type SseEvent } from './sse';

export async function fetchDashboardOverview(): Promise<DashboardOverview> {
  const resp = await fetch('/api/v1/dashboard/overview');
  if (!resp.ok) {
    throw new Error(`加载指挥台数据失败 (HTTP ${resp.status})`);
  }
  return (await resp.json()) as DashboardOverview;
}

export async function streamAgentDiagnosis(
  payload: {
    threadId: string;
    ticketNo?: string | null;
    orderNo?: string | null;
    query: string;
  },
  onEvent: (event: SseEvent) => void,
  signal?: AbortSignal,
): Promise<void> {
  const resp = await fetch('/api/v1/agent/stream', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
    signal,
  });
  if (!resp.ok || !resp.body) {
    throw new Error(`SSE 诊断请求失败 (HTTP ${resp.status})`);
  }

  const reader = resp.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';

  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    const parsed = parseSseChunk(buffer);
    buffer = parsed.rest;
    for (const evt of parsed.events) {
      onEvent(evt);
    }
  }

  if (buffer.trim()) {
    const tail = parseSseChunk(buffer + '\n\n');
    for (const evt of tail.events) {
      onEvent(evt);
    }
  }
}

export async function submitApprovalDecision(payload: {
  threadId: string;
  decision: 'APPROVE' | 'REJECT';
  approvedBy: string;
  idempotencyKey: string;
  comment?: string;
}): Promise<{
  status: 'EXECUTED' | 'REJECTED' | string;
  executionResult: ExecutionResult | null;
}> {
  const resp = await fetch('/api/v1/agent/approve', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(payload),
  });
  if (!resp.ok) {
    const text = await resp.text();
    throw new Error(`审批提交失败 (HTTP ${resp.status}): ${text}`);
  }
  return (await resp.json()) as {
    status: 'EXECUTED' | 'REJECTED' | string;
    executionResult: ExecutionResult | null;
  };
}

export async function runGuardrailTest(
  inputText: string,
  testType: 'sql' | 'permission',
): Promise<GuardrailTestResult> {
  const resp = await fetch('/api/v1/guardrail/test', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ input_text: inputText, test_type: testType }),
  });
  if (!resp.ok) {
    throw new Error(`安全拦截测试失败 (HTTP ${resp.status})`);
  }
  return (await resp.json()) as GuardrailTestResult;
}

export async function resetSandboxData(): Promise<{
  success: boolean;
  message: string;
  clearedRedisCheckpointKeys: number;
}> {
  const resp = await fetch('/api/v1/sandbox/reset', { method: 'POST' });
  if (!resp.ok) {
    throw new Error(`重置演示数据失败 (HTTP ${resp.status})`);
  }
  return (await resp.json()) as {
    success: boolean;
    message: string;
    clearedRedisCheckpointKeys: number;
  };
}
