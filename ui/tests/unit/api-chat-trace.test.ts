import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiError, fetchChatTrace } from '../../src/api.js';

describe('fetchChatTrace', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('gets chat trace JSON with the user id header', async () => {
    const body = {
      chatId: 'chat-1',
      events: [
        {
          seq: 1,
          id: 'evt-1',
          timestamp: '2026-12-06T00:00:01Z',
          eventType: 'MESSAGE',
          messageType: 'USER',
          messageContent: 'Hello',
          payload: { role: 'USER' },
          synthetic: false,
          metadata: {},
        },
      ],
    };
    const fetchMock = vi.fn().mockResolvedValue(
      new Response(JSON.stringify(body), { status: 200 })
    );
    vi.stubGlobal('fetch', fetchMock);

    const response = await fetchChatTrace('chat-1', 'user-1');

    expect(response).toEqual(body);
    expect(fetchMock).toHaveBeenCalledOnce();
    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
    expect(url).toMatch(/\/chats\/chat-1\/trace$/);
    const headers = new Headers(init.headers);
    expect(headers.get('X-User-Id')).toBe('user-1');
    expect(headers.get('Accept')).toBe('application/json');
  });

  it('propagates API errors', async () => {
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValue(
        new Response(JSON.stringify({ message: 'Chat missing' }), {
          status: 404,
          statusText: 'Not Found',
        })
      )
    );

    await expect(fetchChatTrace('missing', 'user-1')).rejects.toMatchObject({
      name: 'ApiError',
      message: 'Chat missing',
      status: 404,
    });
    await expect(fetchChatTrace('missing', 'user-1')).rejects.toBeInstanceOf(ApiError);
  });
});
