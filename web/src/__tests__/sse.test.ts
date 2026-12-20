import { describe, expect, it } from 'vitest';
import { parseSseChunk, reduceTraceEvent } from '../lib/sse';
import type { TraceStreamState } from '../types';

const initialState: TraceStreamState = {
  isStreaming: false,
  threadId: '',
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

describe('SSE parser & trace reducer', () => {
  it('parses multi-event SSE chunks while keeping incomplete trailing buffer', () => {
    const raw =
      'event: node_start\ndata: {"node":"router_node","threadId":"t1"}\n\n' +
      'event: rag_citation\ndata: {"sourceFile":"UPS_2026_US_Surcharge_Guide.md","sectionRef":"P14 §3.2"}\n\n' +
      'event: done\ndata: {"stat';

    const { events, rest } = parseSseChunk(raw);
    expect(events).toHaveLength(2);
    expect(events[0].event).toBe('node_start');
    expect(events[0].data.node).toBe('router_node');
    expect(events[1].event).toBe('rag_citation');
    expect(events[1].data.sectionRef).toBe('P14 §3.2');
    expect(rest).toBe('event: done\ndata: {"stat');
  });

  it('transitions state cleanly through node_start -> rag_citation -> hitl_interrupt -> done', () => {
    let state = reduceTraceEvent(initialState, {
      event: 'node_start',
      data: { node: 'router_node', threadId: 'thread-tts-1', traceId: 'tr-1' },
    });
    expect(state.isStreaming).toBe(true);
    expect(state.nodes).toContain('router_node');

    state = reduceTraceEvent(state, {
      event: 'rag_citation',
      data: {
        sourceFile: 'UPS_2026_US_Surcharge_Guide.md',
        sectionRef: 'P14 §3.2',
        citationLabel: '[UPS_2026_US_Surcharge_Guide.md · P14 §3.2]',
        heading: 'Additional Handling – Length',
        excerpt: 'Exceeds 122cm triggers $24.00',
        score: 0.0164,
        retrievalChannel: 'hybrid_rrf',
      },
    });
    expect(state.ragCitations).toHaveLength(1);

    state = reduceTraceEvent(state, {
      event: 'hitl_interrupt',
      data: {
        threadId: 'thread-tts-1',
        status: 'WAITING_APPROVAL',
        diagnosisSummary: '建议改派 FEDEX_HOME 省 $26.30',
        proposal: {
          actionType: 'ORDER_REROUTE',
          orderNo: 'TTS-88312',
          targetCarrierCode: 'FEDEX_HOME',
          estimatedSavingUsd: 26.3,
        },
      },
    });
    expect(state.status).toBe('WAITING_APPROVAL');
    expect(state.proposal?.targetCarrierCode).toBe('FEDEX_HOME');

    state = reduceTraceEvent(state, {
      event: 'done',
      data: {
        status: 'WAITING_APPROVAL',
        modelUsed: 'deepseek-chat',
        fallbackTriggered: false,
      },
    });
    expect(state.isStreaming).toBe(false);
    expect(state.modelUsed).toBe('deepseek-chat');
  });
});
