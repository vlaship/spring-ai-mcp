import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DEFAULT_MCP_BASE_URL } from '../../src/constants.js';
import { McpApiError, createProposal, fetchAccounts, fetchClients, fetchModels, fetchRisks } from '../../src/mcp-api.js';

function jsonResponse(status: number, body: unknown, statusText = 'OK'): Response {
  return new Response(typeof body === 'string' ? body : JSON.stringify(body), {
    status,
    statusText,
    headers: { 'Content-Type': typeof body === 'string' ? 'text/plain' : 'application/json' },
  });
}

describe('mcp-api', () => {
  beforeEach(() => {
    (window as unknown as { UI_CONFIG?: { mcpBaseUrl?: string } }).UI_CONFIG = {
      mcpBaseUrl: 'http://mcp.test',
    };
  });

  afterEach(() => {
    vi.unstubAllGlobals();
    delete (window as unknown as { UI_CONFIG?: unknown }).UI_CONFIG;
  });

  it('rejects an FA ID that is blank or the wrong length before fetch', async () => {
    const fetchMock = vi.fn();
    vi.stubGlobal('fetch', fetchMock);

    await expect(fetchClients('   ')).rejects.toBeInstanceOf(McpApiError);
    await expect(fetchClients('FA1')).rejects.toBeInstanceOf(McpApiError);
    await expect(fetchClients('FA001')).rejects.toBeInstanceOf(McpApiError);
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('loads clients, accounts, risks, models, and creates a proposal', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(jsonResponse(200, [{ id: 'c1', name: 'Client One' }]))
      .mockResolvedValueOnce(jsonResponse(200, [{ id: 'a1', status: 'OPEN' }]))
      .mockResolvedValueOnce(jsonResponse(200, [{ id: 'r1', name: 'Moderate' }]))
      .mockResolvedValueOnce(jsonResponse(200, [{ id: 'm1', securities: [] }]))
      .mockResolvedValueOnce(jsonResponse(200, { id: 'p1', status: 'CREATED' }));
    vi.stubGlobal('fetch', fetchMock);

    const clients = await fetchClients('  FA01  ');
    const client = clients[0]!;
    await fetchAccounts(client);
    const risk = (await fetchRisks(client))[0]!;
    await fetchModels(risk);
    await createProposal({
      client,
      accounts: [{ id: 'a1', status: 'OPEN' }],
      risk,
      securities: [{ id: 's1', ticker: 'BND', cusip: 'C', isin: 'I' }],
      amount: { currency: 'USD', value: 50000 },
    });

    const urls = fetchMock.mock.calls.map((call) => String(call[0]));
    expect(urls[0]).toBe('http://mcp.test/api/clients?faId=FA01');
    expect(urls[1]).toBe('http://mcp.test/api/accounts');
    expect(urls[2]).toBe('http://mcp.test/api/risks');
    expect(urls[3]).toBe('http://mcp.test/api/models');
    expect(urls[4]).toBe('http://mcp.test/api/proposals');

    const accountInit = fetchMock.mock.calls[1]![1] as RequestInit;
    expect(accountInit.method).toBe('POST');
    expect(JSON.parse(String(accountInit.body))).toEqual({ id: 'c1', name: 'Client One' });
    const proposalInit = fetchMock.mock.calls[4]![1] as RequestInit;
    expect(JSON.parse(String(proposalInit.body)).amount).toEqual({ currency: 'USD', value: 50000 });
  });

  it('uses the default MCP base URL when the config value is blank', async () => {
    (window as unknown as { UI_CONFIG?: { mcpBaseUrl?: string } }).UI_CONFIG = { mcpBaseUrl: '   ' };
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse(200, []));
    vi.stubGlobal('fetch', fetchMock);

    await fetchClients('FA01');

    expect(String(fetchMock.mock.calls[0]![0])).toBe(`${DEFAULT_MCP_BASE_URL}/api/clients?faId=FA01`);
  });

  it('reads a plain-text 404 body', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(404, 'Client not found', 'Not Found')));

    await expect(fetchClients('FA01')).rejects.toMatchObject({
      message: 'Client not found',
      status: 404,
    });
  });

  it('reads a JSON message and falls back when the body is empty', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(jsonResponse(400, { message: 'Bad request' }, 'Bad Request'))
      .mockResolvedValueOnce(new Response('', { status: 502, statusText: 'Bad Gateway' }));
    vi.stubGlobal('fetch', fetchMock);

    await expect(fetchAccounts({ id: 'c1', name: 'One' })).rejects.toMatchObject({ message: 'Bad request' });
    await expect(fetchAccounts({ id: 'c1', name: 'One' })).rejects.toMatchObject({ message: 'Bad Gateway' });
  });

  it('uses the status code when the error body has no text message', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(new Response('', { status: 500, statusText: '' }))
      .mockResolvedValueOnce(jsonResponse(400, { message: 12 }, 'Bad Request'));
    vi.stubGlobal('fetch', fetchMock);

    await expect(fetchAccounts({ id: 'c1', name: 'One' })).rejects.toMatchObject({ message: '500' });
    await expect(fetchAccounts({ id: 'c1', name: 'One' })).rejects.toMatchObject({ message: '{"message":12}' });
  });
});
