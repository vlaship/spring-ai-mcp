export interface ChatTraceGateState {
  readonly selectedUserId: string | null;
  readonly selectedChatId: string | null;
  readonly isComposingNewChat: boolean;
  readonly isSending: boolean;
}

export interface ChatTraceDownloadDeps {
  readonly createObjectURL: (obj: Blob) => string;
  readonly revokeObjectURL: (url: string) => void;
  readonly clickAnchor: (anchor: HTMLAnchorElement) => void;
  readonly scheduleRevoke: (fn: () => void) => void;
}

const defaultDeps: ChatTraceDownloadDeps = {
  createObjectURL: (obj) => URL.createObjectURL(obj),
  revokeObjectURL: (url) => URL.revokeObjectURL(url),
  clickAnchor: (anchor) => {
    anchor.click();
  },
  scheduleRevoke: (fn) => {
    setTimeout(fn, 0);
  },
};

/** Trace download is allowed only for a saved chat that is not mid-send. */
export function canDownloadChatTrace(state: ChatTraceGateState): boolean {
  return Boolean(
    state.selectedUserId &&
      state.selectedChatId &&
      !state.isComposingNewChat &&
      !state.isSending
  );
}

/**
 * Build a JSON blob download for a chat trace. Revokes the object URL after click
 * so the browser can finish reading the blob.
 */
export function downloadChatTrace(
  chatId: string,
  trace: unknown,
  deps: ChatTraceDownloadDeps = defaultDeps
): string {
  const blob = new Blob([JSON.stringify(trace, null, 2)], { type: 'application/json' });
  const url = deps.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = `chat-trace-${chatId}.json`;
  deps.clickAnchor(anchor);
  deps.scheduleRevoke(() => {
    deps.revokeObjectURL(url);
  });
  return anchor.download;
}
