import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  ApiError,
  critiqueProposal,
  draftProposal,
  generateProposalRationale,
  postToolCallDecisions,
} from '../../src/api.js';

describe('postToolCallDecisions', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('posts decisions with JSON headers and the user id', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({
      chatId: 'chat-1',
      answer: 'Allowed.',
      pendingToolCalls: null,
    }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);

    const body = {
      chatId: 'chat-1',
      decisions: [{ key: 'call-1', allow: true }],
    };
    const response = await postToolCallDecisions('user-1', body);

    expect(response).toEqual({
      chatId: 'chat-1',
      answer: 'Allowed.',
      pendingToolCalls: null,
    });
    expect(fetchMock).toHaveBeenCalledOnce();
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toMatch(/\/ask\/decisions$/);
    expect(init.method).toBe('POST');
    const headers = new Headers(init.headers);
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(headers.get('X-User-Id')).toBe('user-1');
    expect(JSON.parse(String(init.body))).toEqual(body);
  });

  it('propagates API errors', async () => {
    vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => new Response(JSON.stringify({
      message: 'Decision failed.',
    }), { status: 500, statusText: 'Server Error' })));

    await expect(postToolCallDecisions('user-1', {
      chatId: 'chat-1',
      decisions: [{ key: 'call-1', allow: false, message: 'No' }],
    })).rejects.toMatchObject({
      name: 'ApiError',
      message: 'Decision failed.',
      status: 500,
    });
    await expect(postToolCallDecisions('user-1', {
      chatId: 'chat-1',
      decisions: [{ key: 'call-1', allow: false }],
    })).rejects.toBeInstanceOf(ApiError);
  });
});

describe('draftProposal and critiqueProposal', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('posts a draft note with the user id', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({
      faId: 'FA01',
      amount: 50000,
      rationale: 'Drafted.',
    }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);

    const response = await draftProposal('user-1', 'Draft $50k for FA01');

    expect(response.faId).toBe('FA01');
    expect(fetchMock).toHaveBeenCalledOnce();
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toMatch(/\/proposals\/draft$/);
    expect(init.method).toBe('POST');
    const headers = new Headers(init.headers);
    expect(headers.get('X-User-Id')).toBe('user-1');
    expect(JSON.parse(String(init.body))).toEqual({ note: 'Draft $50k for FA01' });
  });

  it('posts a critique payload with the user id', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({
      strengths: ['Diversified'],
      risks: ['Cash drag'],
      clientQuestions: ['Liquidity?'],
    }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);

    const body = { faId: 'FA01', amount: 50000, note: 'Check this' };
    const response = await critiqueProposal('user-1', body);

    expect(response.strengths).toEqual(['Diversified']);
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toMatch(/\/proposals\/critique$/);
    expect(JSON.parse(String(init.body))).toEqual(body);
  });

  it('propagates draft API errors', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      message: 'Draft failed.',
    }), { status: 502, statusText: 'Bad Gateway' })));

    await expect(draftProposal('user-1', 'note')).rejects.toMatchObject({
      name: 'ApiError',
      message: 'Draft failed.',
      status: 502,
    });
  });
});

describe('generateProposalRationale', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('posts the rationale payload with the user id', async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({
      rationale: 'Suitable moderate allocation.',
      evaluationStatus: 'PASS',
      feedback: null,
      revised: false,
    }), { status: 200 }));
    vi.stubGlobal('fetch', fetchMock);

    const body = { faId: 'FA01', amount: 50000, note: 'Check this' };
    const response = await generateProposalRationale('user-1', body);

    expect(response.rationale).toBe('Suitable moderate allocation.');
    expect(response.evaluationStatus).toBe('PASS');
    expect(response.revised).toBe(false);
    expect(fetchMock).toHaveBeenCalledOnce();
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toMatch(/\/proposals\/rationale$/);
    expect(init.method).toBe('POST');
    const headers = new Headers(init.headers);
    expect(headers.get('Content-Type')).toBe('application/json');
    expect(headers.get('X-User-Id')).toBe('user-1');
    expect(JSON.parse(String(init.body))).toEqual(body);
  });

  it('propagates rationale API errors', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      message: 'Rationale failed.',
    }), { status: 503, statusText: 'Service Unavailable' })));

    await expect(generateProposalRationale('user-1', { faId: 'FA01' })).rejects.toMatchObject({
      name: 'ApiError',
      message: 'Rationale failed.',
      status: 503,
    });
  });
});
