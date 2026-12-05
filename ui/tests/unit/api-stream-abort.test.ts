import { afterEach, describe, expect, it, vi } from 'vitest';
import { isAbortError, streamAssistantResponse } from '../../src/api.js';

describe('streamAssistantResponse abort signal', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
  });

  it('passes AbortSignal to fetch', async () => {
    const controller = new AbortController();
    const encoder = new TextEncoder();
    const stream = new ReadableStream({
      start(streamController) {
        streamController.enqueue(
          encoder.encode(`${JSON.stringify({ chatId: 'chat-1', delta: 'Hi', done: false })}\n`)
        );
        streamController.enqueue(
          encoder.encode(`${JSON.stringify({ chatId: 'chat-1', done: true, answer: 'Hi' })}\n`)
        );
        streamController.close();
      },
    });

    const fetchMock = vi.fn().mockResolvedValue(
      new Response(stream, {
        status: 200,
        headers: { 'Content-Type': 'application/x-ndjson' },
      })
    );
    vi.stubGlobal('fetch', fetchMock);

    const events = [];
    for await (const event of streamAssistantResponse({
      question: 'Hello',
      userId: 'user-1',
      signal: controller.signal,
    })) {
      events.push(event);
    }

    expect(events).toHaveLength(2);
    expect(fetchMock).toHaveBeenCalledOnce();
    const init = fetchMock.mock.calls[0]?.[1] as RequestInit;
    expect(init.signal).toBe(controller.signal);
  });

  it('detects AbortError by name', () => {
    const error = new Error('aborted');
    error.name = 'AbortError';
    expect(isAbortError(error)).toBe(true);
    expect(isAbortError(new Error('other'))).toBe(false);
    expect(isAbortError(null)).toBe(false);
  });
});
