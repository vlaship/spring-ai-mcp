import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, postToolCallDecisions } from '../../src/api.js';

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
