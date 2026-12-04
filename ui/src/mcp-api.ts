import type {
  AccountPayload,
  ClientPayload,
  CreateProposalPayload,
  ModelPayload,
  ProposalPayload,
  RiskPayload,
} from './types.js';
import { normalizeBaseUrl, getUIConfig } from './utils.js';
import { DEFAULT_MCP_BASE_URL } from './constants.js';

export class McpApiError extends Error {
  constructor(
    message: string,
    public readonly status?: number
  ) {
    super(message);
    this.name = 'McpApiError';
  }
}

function resolveMcpBaseUrl(): string {
  return normalizeBaseUrl(getUIConfig().mcpBaseUrl?.trim() || DEFAULT_MCP_BASE_URL);
}

async function readErrorMessage(response: Response): Promise<string> {
  let text = '';
  try {
    text = await response.text();
  } catch {
    text = '';
  }

  const trimmed = text.trim();
  if (!trimmed) {
    return response.statusText || `${response.status}`;
  }

  try {
    const body: unknown = JSON.parse(trimmed);
    if (body && typeof body === 'object' && 'message' in body) {
      const message = (body as { message?: unknown }).message;
      if (typeof message === 'string' && message.trim()) {
        return message;
      }
    }
  } catch {
    return trimmed;
  }

  return trimmed;
}

async function mcpFetch<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers: Record<string, string> = {
    Accept: 'application/json',
  };
  if (init.body) {
    headers['Content-Type'] = 'application/json';
  }

  const response = await fetch(`${resolveMcpBaseUrl()}${path}`, {
    ...init,
    headers: {
      ...headers,
      ...(init.headers ?? {}),
    },
  });

  if (!response.ok) {
    throw new McpApiError(await readErrorMessage(response), response.status);
  }

  return response.json() as Promise<T>;
}

export async function fetchClients(faId: string): Promise<readonly ClientPayload[]> {
  const trimmed = faId.trim();
  if (trimmed.length !== 4) {
    throw new McpApiError('FA ID must be 4 characters.');
  }
  const params = new URLSearchParams({ faId: trimmed });
  return mcpFetch<ClientPayload[]>(`/api/clients?${params.toString()}`);
}

export async function fetchAccounts(client: ClientPayload): Promise<readonly AccountPayload[]> {
  return mcpFetch<AccountPayload[]>('/api/accounts', {
    method: 'POST',
    body: JSON.stringify({ id: client.id, name: client.name }),
  });
}

export async function fetchRisks(client: ClientPayload): Promise<readonly RiskPayload[]> {
  return mcpFetch<RiskPayload[]>('/api/risks', {
    method: 'POST',
    body: JSON.stringify({ id: client.id, name: client.name }),
  });
}

export async function fetchModels(risk: RiskPayload): Promise<readonly ModelPayload[]> {
  return mcpFetch<ModelPayload[]>('/api/models', {
    method: 'POST',
    body: JSON.stringify({ id: risk.id, name: risk.name }),
  });
}

export async function createProposal(payload: CreateProposalPayload): Promise<ProposalPayload> {
  return mcpFetch<ProposalPayload>('/api/proposals', {
    method: 'POST',
    body: JSON.stringify(payload),
  });
}
