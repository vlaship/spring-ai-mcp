import { describe, expect, it, vi } from 'vitest';
import {
  createUIComponents,
  defaultMcpPromptArguments,
  joinMcpPromptMessages,
} from '../../src/ui-components.js';
import type { McpPromptSummary, PendingToolCall } from '../../src/types.js';
import { CSS_CLASSES } from '../../src/constants.js';

function mount(): {
  host: HTMLElement;
  history: HTMLElement;
  ui: ReturnType<typeof createUIComponents>;
} {
  const history = document.createElement('div');
  const host = document.createElement('div');
  host.id = 'mcpPromptChips';
  host.className = CSS_CLASSES.mcpPromptChips;
  host.hidden = true;
  return {
    host,
    history,
    ui: createUIComponents(document.createElement('div'), document.createElement('div'), history),
  };
}

const samplePrompts: readonly McpPromptSummary[] = [
  {
    name: 'list-all-clients',
    description: 'List clients for an FA',
    arguments: [{ name: 'faId', description: 'FA id', required: true }],
  },
  {
    name: 'create-investment-proposal',
    description: 'Create a proposal',
    arguments: [
      { name: 'faId', required: true },
      { name: 'clientName', required: true },
      { name: 'investmentAmount', required: true },
      { name: 'unknownArg', required: false },
    ],
  },
];

describe('MCP prompt chips', () => {
  it('maps default arguments for known prompt fields only', () => {
    expect(defaultMcpPromptArguments(samplePrompts[0]!)).toEqual({ faId: 'FA01' });
    expect(defaultMcpPromptArguments(samplePrompts[1]!)).toEqual({
      faId: 'FA01',
      clientName: 'Client One',
      investmentAmount: '50000',
    });
    expect(
      defaultMcpPromptArguments(samplePrompts[1]!, {
        faId: 'FA02',
        clientName: 'Client Two',
        investmentAmount: '125000',
      })
    ).toEqual({
      faId: 'FA02',
      clientName: 'Client Two',
      investmentAmount: '125000',
    });
  });

  it('joins rendered prompt messages', () => {
    expect(joinMcpPromptMessages(['  hello  ', '', 'world'])).toBe('hello\n\nworld');
    expect(joinMcpPromptMessages(null)).toBe('');
  });

  it('renders chips and forwards clicks', () => {
    const { host, ui } = mount();
    const onSelect = vi.fn();

    ui.renderMcpPromptChips(host, samplePrompts, { disabled: false, onSelect });

    expect(host.hidden).toBe(false);
    const buttons = host.querySelectorAll<HTMLButtonElement>(`.${CSS_CLASSES.mcpPromptChip}`);
    expect(buttons).toHaveLength(2);
    expect(buttons[0]!.textContent).toBe('List all clients');
    expect(buttons[0]!.dataset.promptName).toBe('list-all-clients');
    expect(buttons[0]!.disabled).toBe(false);

    buttons[1]!.click();
    expect(onSelect).toHaveBeenCalledWith(samplePrompts[1]);
  });

  it('disables chips while busy and clears the host', () => {
    const { host, ui } = mount();
    ui.renderMcpPromptChips(host, samplePrompts, { disabled: true, onSelect: vi.fn() });

    const buttons = host.querySelectorAll<HTMLButtonElement>(`.${CSS_CLASSES.mcpPromptChip}`);
    expect([...buttons].every((button) => button.disabled)).toBe(true);

    ui.clearMcpPromptChips(host);
    expect(host.hidden).toBe(true);
    expect(host.childElementCount).toBe(0);
  });

  it('keeps an open confirmation card when chips are rendered', () => {
    const { host, history, ui } = mount();
    const pending: PendingToolCall = {
      key: 'call-1',
      name: 'createProposal',
      arguments: '{"client":"Client One"}',
      requiresConfirmation: true,
    };

    ui.renderChatHistory([], {
      pendingToolCalls: [pending],
      onDecision: vi.fn(),
    });
    ui.renderMcpPromptChips(host, samplePrompts, { disabled: false, onSelect: vi.fn() });

    expect(history.querySelector(`.${CSS_CLASSES.toolConfirmation}`)).not.toBeNull();
    expect(host.querySelectorAll(`.${CSS_CLASSES.mcpPromptChip}`)).toHaveLength(2);
  });
});
