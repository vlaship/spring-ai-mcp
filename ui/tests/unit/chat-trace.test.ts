import { describe, expect, it, vi } from 'vitest';
import { canDownloadChatTrace, downloadChatTrace } from '../../src/chat-trace.js';

describe('canDownloadChatTrace', () => {
  const base = {
    selectedUserId: 'user-1',
    selectedChatId: 'chat-1',
    isComposingNewChat: false,
    isSending: false,
  };

  it('enables for a saved chat that is idle', () => {
    expect(canDownloadChatTrace(base)).toBe(true);
  });

  it('disables without a user', () => {
    expect(canDownloadChatTrace({ ...base, selectedUserId: null })).toBe(false);
  });

  it('disables without a chat id', () => {
    expect(canDownloadChatTrace({ ...base, selectedChatId: null })).toBe(false);
  });

  it('disables while composing a new chat', () => {
    expect(canDownloadChatTrace({ ...base, isComposingNewChat: true })).toBe(false);
  });

  it('disables while a message is sending', () => {
    expect(canDownloadChatTrace({ ...base, isSending: true })).toBe(false);
  });
});

describe('downloadChatTrace', () => {
  it('builds the download filename and defers revokeObjectURL', () => {
    const createObjectURL = vi.fn().mockReturnValue('blob:trace');
    const revokeObjectURL = vi.fn();
    const clickAnchor = vi.fn();
    const scheduled: Array<() => void> = [];
    const scheduleRevoke = vi.fn((fn: () => void) => {
      scheduled.push(fn);
    });

    const filename = downloadChatTrace(
      'chat-42',
      { chatId: 'chat-42', events: [] },
      { createObjectURL, revokeObjectURL, clickAnchor, scheduleRevoke }
    );

    expect(filename).toBe('chat-trace-chat-42.json');
    expect(createObjectURL).toHaveBeenCalledOnce();
    const blob = createObjectURL.mock.calls[0]![0] as Blob;
    expect(blob.type).toBe('application/json');
    expect(clickAnchor).toHaveBeenCalledOnce();
    const anchor = clickAnchor.mock.calls[0]![0] as HTMLAnchorElement;
    expect(anchor.href).toBe('blob:trace');
    expect(anchor.download).toBe('chat-trace-chat-42.json');
    expect(revokeObjectURL).not.toHaveBeenCalled();
    expect(scheduleRevoke).toHaveBeenCalledOnce();
    scheduled[0]!();
    expect(revokeObjectURL).toHaveBeenCalledWith('blob:trace');
  });
});
