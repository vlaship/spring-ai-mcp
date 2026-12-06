import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError, streamMultimodalAssistantResponse } from '../../src/api.js';

describe('streamMultimodalAssistantResponse', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn());
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('posts multipart form data to /ask/multimodal', async () => {
    const encoder = new TextEncoder();
    const body = new ReadableStream({
      start(controller) {
        controller.enqueue(encoder.encode('{"chatId":"c1","done":true,"answer":"ok"}\n'));
        controller.close();
      },
    });

    const fetchMock = vi.mocked(fetch);
    fetchMock.mockResolvedValue(
      new Response(body, {
        status: 200,
        headers: { 'Content-Type': 'application/x-ndjson' },
      })
    );

    const file = Object.assign(new Blob(['png'], { type: 'image/png' }), {
      name: 'holdings.png',
    }) as File;
    const signal = new AbortController().signal;
    const events = [];
    for await (const event of streamMultimodalAssistantResponse({
      question: 'Compare with R2-M1',
      userId: 'user-1',
      chatId: 'chat-1',
      files: [file],
      signal,
    })) {
      events.push(event);
    }

    expect(events).toHaveLength(1);
    expect(events[0]?.done).toBe(true);

    expect(fetchMock).toHaveBeenCalledOnce();
    const [url, init] = fetchMock.mock.calls[0]!;
    expect(String(url)).toContain('/ask/multimodal');
    expect(init?.method).toBe('POST');
    expect(init?.signal).toBe(signal);
    expect(init?.headers).toMatchObject({
      Accept: 'application/x-ndjson',
      'X-User-Id': 'user-1',
    });
    expect(init?.body).toBeInstanceOf(FormData);
    const form = init?.body as FormData;
    expect(form.get('question')).toBe('Compare with R2-M1');
    expect(form.get('chatId')).toBe('chat-1');
    expect(form.getAll('files')).toHaveLength(1);
  });

  it('omits chatId when undefined and propagates non-2xx errors', async () => {
    const fetchMock = vi.mocked(fetch);
    fetchMock.mockResolvedValue(
      new Response(JSON.stringify({ message: 'bad upload' }), {
        status: 400,
        statusText: 'Bad Request',
        headers: { 'Content-Type': 'application/json' },
      })
    );

    const file = Object.assign(new Blob(['png'], { type: 'image/png' }), {
      name: 'holdings.png',
    }) as File;

    await expect(async () => {
      for await (const _event of streamMultimodalAssistantResponse({
        question: 'Compare',
        userId: 'user-1',
        files: [file],
      })) {
        // drain
      }
    }).rejects.toBeInstanceOf(ApiError);

    const [, init] = fetchMock.mock.calls[0]!;
    const form = init?.body as FormData;
    expect(form.has('chatId')).toBe(false);
  });
});
