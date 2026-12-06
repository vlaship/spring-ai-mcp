import type {
  AskResponse,
  ToolCallDecisionInput,
  User,
  Chat,
  ChatHistoryResponse,
  ChatTraceResponse,
  StreamEvent,
  ProposalDraftResponse,
  ProposalCritiqueRequest,
  ProposalCritiqueResponse,
  ProposalRationaleRequest,
  ProposalRationaleResponse,
  McpPromptSummary,
  McpPromptRenderResponse,
} from './types.js';
import { normalizeBaseUrl, getUIConfig, inferAssistantBaseUrl } from './utils.js';

const API_BASE_URL = normalizeBaseUrl(
  getUIConfig().assistantBaseUrl ?? inferAssistantBaseUrl()
);

export class ApiError extends Error {
  constructor(
    message: string,
    public readonly status?: number,
    public readonly historyKey?: string
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

async function tryReadError(response: Response): Promise<string> {
  try {
    const body = await response.json();
    if (body?.message) {
      return body.message;
    }
  } catch (error) {
    // ignore JSON parsing errors
  }
  return `${response.status} ${response.statusText}`;
}

async function fetchJson<T>(path: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers: {
      Accept: 'application/json',
      ...(options.headers ?? {}),
    },
  });

  if (!response.ok) {
    const message = await tryReadError(response);
    throw new ApiError(message, response.status);
  }

  return response.json();
}

export async function fetchUsers(): Promise<readonly User[]> {
  return fetchJson<User[]>('/users');
}

export async function fetchChats(userId: string): Promise<readonly Chat[]> {
  return fetchJson<Chat[]>('/chats', {
    headers: {
      'X-User-Id': userId,
    },
  });
}

export async function fetchChatHistory(
  chatId: string,
  userId: string
): Promise<readonly ChatHistoryResponse[]> {
  return fetchJson<ChatHistoryResponse[]>(`/chats/${chatId}`, {
    headers: {
      'X-User-Id': userId,
    },
  });
}

export async function fetchChatTrace(
  chatId: string,
  userId: string
): Promise<ChatTraceResponse> {
  return fetchJson<ChatTraceResponse>(`/chats/${chatId}/trace`, {
    headers: {
      'X-User-Id': userId,
    },
  });
}

export interface StreamAssistantOptions {
  readonly question: string;
  readonly userId: string;
  readonly chatId?: string;
  readonly signal?: AbortSignal;
}

export interface StreamMultimodalOptions extends StreamAssistantOptions {
  readonly files: readonly File[];
}

export function isAbortError(error: unknown): boolean {
  if (!error || typeof error !== 'object') {
    return false;
  }
  const name = 'name' in error ? String((error as { name?: unknown }).name) : '';
  return name === 'AbortError';
}

async function* readNdjsonStream(
  response: Response
): AsyncGenerator<StreamEvent, void, unknown> {
  if (!response.body) {
    throw new ApiError('Streaming not supported in this browser.');
  }

  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let buffer = '';

  try {
    while (true) {
      const { value, done } = await reader.read();

      if (value) {
        buffer += decoder.decode(value, { stream: true });
        let newlineIndex;
        while ((newlineIndex = buffer.indexOf('\n')) >= 0) {
          const line = buffer.slice(0, newlineIndex);
          buffer = buffer.slice(newlineIndex + 1);
          const trimmed = line.trim();
          if (!trimmed) {
            continue;
          }

          let event: StreamEvent;
          try {
            event = JSON.parse(trimmed);
          } catch (parseError) {
            console.error('Failed to parse stream chunk', parseError, trimmed);
            continue;
          }

          if (event.error) {
            throw new ApiError(event.error);
          }

          yield event;

          if (event.done) {
            return;
          }
        }
      }

      if (done) {
        const remaining = buffer.trim();
        if (remaining) {
          try {
            const event: StreamEvent = JSON.parse(remaining);
            if (event.error) {
              throw new ApiError(event.error);
            }
            yield event;
          } catch (parseError) {
            if (parseError instanceof ApiError) {
              throw parseError;
            }
            console.error('Failed to parse final stream chunk', parseError, remaining);
          }
        }
        break;
      }
    }
  } finally {
    try {
      reader.releaseLock();
    } catch {
      // ignore release issues
    }
  }
}

export async function postToolCallDecisions(
  userId: string,
  body: { readonly chatId: string; readonly decisions: readonly ToolCallDecisionInput[] }
): Promise<AskResponse> {
  return fetchJson<AskResponse>('/ask/decisions', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-User-Id': userId,
    },
    body: JSON.stringify(body),
  });
}

export async function draftProposal(userId: string, note: string): Promise<ProposalDraftResponse> {
  return fetchJson<ProposalDraftResponse>('/proposals/draft', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-User-Id': userId,
    },
    body: JSON.stringify({ note }),
  });
}

export async function critiqueProposal(
  userId: string,
  body: ProposalCritiqueRequest
): Promise<ProposalCritiqueResponse> {
  return fetchJson<ProposalCritiqueResponse>('/proposals/critique', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-User-Id': userId,
    },
    body: JSON.stringify(body),
  });
}

export async function generateProposalRationale(
  userId: string,
  body: ProposalRationaleRequest
): Promise<ProposalRationaleResponse> {
  return fetchJson<ProposalRationaleResponse>('/proposals/rationale', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-User-Id': userId,
    },
    body: JSON.stringify(body),
  });
}

export async function fetchMcpPrompts(userId: string): Promise<readonly McpPromptSummary[]> {
  return fetchJson<McpPromptSummary[]>('/mcp/prompts', {
    headers: {
      'X-User-Id': userId,
    },
  });
}

export async function renderMcpPrompt(
  userId: string,
  name: string,
  argumentsMap: Record<string, string> = {}
): Promise<McpPromptRenderResponse> {
  return fetchJson<McpPromptRenderResponse>(`/mcp/prompts/${encodeURIComponent(name)}`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      'X-User-Id': userId,
    },
    body: JSON.stringify({ arguments: argumentsMap }),
  });
}

export async function* streamAssistantResponse(
  options: StreamAssistantOptions
): AsyncGenerator<StreamEvent, void, unknown> {
  const { question, userId, chatId, signal } = options;
  
  const params = new URLSearchParams({ question });
  if (chatId) {
    params.append('chatId', chatId);
  }

  const response = await fetch(`${API_BASE_URL}/ask/stream?${params.toString()}`, {
    headers: {
      Accept: 'application/x-ndjson',
      'X-User-Id': userId,
    },
    ...(signal ? { signal } : {}),
  });

  if (!response.ok) {
    const message = await tryReadError(response);
    throw new ApiError(message, response.status);
  }

  yield* readNdjsonStream(response);
}

export async function* streamMultimodalAssistantResponse(
  options: StreamMultimodalOptions
): AsyncGenerator<StreamEvent, void, unknown> {
  const { question, userId, chatId, signal, files } = options;

  const form = new FormData();
  form.append('question', question);
  if (chatId) {
    form.append('chatId', chatId);
  }
  for (const file of files) {
    form.append('files', file, file.name);
  }

  const response = await fetch(`${API_BASE_URL}/ask/multimodal`, {
    method: 'POST',
    headers: {
      Accept: 'application/x-ndjson',
      'X-User-Id': userId,
    },
    body: form,
    ...(signal ? { signal } : {}),
  });

  if (!response.ok) {
    const message = await tryReadError(response);
    throw new ApiError(message, response.status);
  }

  yield* readNdjsonStream(response);
}