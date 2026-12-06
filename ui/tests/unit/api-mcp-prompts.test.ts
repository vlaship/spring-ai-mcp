import { afterEach, describe, expect, it, vi } from 'vitest';
import { fetchMcpPrompts, renderMcpPrompt } from '../../src/api.js';

describe('MCP prompt API', () => {
  afterEach(() => {
    vi.unstubAllGlobals();
    vi.restoreAllMocks();
  });

  it('lists prompts from assistant', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => [
        {
          name: 'list-all-clients',
          description: 'List clients',
          arguments: [{ name: 'faId', description: 'FA id', required: true }],
        },
      ],
    });
    vi.stubGlobal('fetch', fetchMock);

    const prompts = await fetchMcpPrompts('user-1');

    expect(prompts).toHaveLength(1);
    expect(prompts[0]!.name).toBe('list-all-clients');
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/mcp/prompts'),
      expect.objectContaining({
        headers: expect.objectContaining({ 'X-User-Id': 'user-1' }),
      })
    );
  });

  it('renders a prompt with arguments', async () => {
    const fetchMock = vi.fn().mockResolvedValue({
      ok: true,
      json: async () => ({
        name: 'list-all-clients',
        description: 'List clients',
        messages: ['Get all clients for Financial Advisor ID: FA01'],
      }),
    });
    vi.stubGlobal('fetch', fetchMock);

    const rendered = await renderMcpPrompt('user-1', 'list-all-clients', { faId: 'FA01' });

    expect(rendered.messages[0]).toContain('FA01');
    expect(fetchMock).toHaveBeenCalledWith(
      expect.stringContaining('/mcp/prompts/list-all-clients'),
      expect.objectContaining({
        method: 'POST',
        body: JSON.stringify({ arguments: { faId: 'FA01' } }),
      })
    );
  });
});
