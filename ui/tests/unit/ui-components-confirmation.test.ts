import { describe, expect, it, vi } from 'vitest';
import { createUIComponents } from '../../src/ui-components.js';
import type { ChartBlock, Message, PendingToolCall } from '../../src/types.js';

const call: PendingToolCall = {
  key: 'call-1',
  name: 'createProposal',
  arguments: '{"amount":50}',
  requiresConfirmation: true,
};

function mount(): { history: HTMLElement; ui: ReturnType<typeof createUIComponents> } {
  const history = document.createElement('div');
  document.body.appendChild(history);
  return {
    history,
    ui: createUIComponents(document.createElement('div'), document.createElement('div'), history),
  };
}

describe('composer Stop visibility', () => {
  it('shows Stop only while streaming, not while merely busy', () => {
    const ui = createUIComponents(
      document.createElement('div'),
      document.createElement('div'),
      document.createElement('div')
    );
    const messageInput = document.createElement('textarea');
    const sendButton = document.createElement('button');
    const stopButton = document.createElement('button');
    messageInput.value = 'hello';
    document.body.append(messageInput, sendButton, stopButton);

    ui.updateComposerState(messageInput, sendButton, true, true, stopButton, true);
    expect(stopButton.hidden).toBe(false);
    expect(stopButton.disabled).toBe(false);
    expect(sendButton.hidden).toBe(true);

    ui.updateComposerState(messageInput, sendButton, true, true, stopButton, false);
    expect(stopButton.hidden).toBe(true);
    expect(stopButton.disabled).toBe(true);
    expect(sendButton.hidden).toBe(false);
    expect(sendButton.disabled).toBe(true);

    ui.updateComposerState(messageInput, sendButton, true, false, stopButton, false);
    expect(stopButton.hidden).toBe(true);
    expect(sendButton.hidden).toBe(false);
    expect(sendButton.disabled).toBe(false);

    messageInput.value = '';
    ui.updateComposerState(messageInput, sendButton, true, false, stopButton, false, true);
    expect(sendButton.disabled).toBe(false);
  });
});

describe('confirmation card', () => {
  it('renders the card after messages and sends one decision for Allow or Deny', () => {
    const { history, ui } = mount();
    const onDecision = vi.fn();
    const messages: Message[] = [{
      id: 'm1',
      role: 'assistant',
      content: 'Review this proposal.',
      timestamp: null,
      status: 'complete',
    }];

    ui.renderChatHistory(messages, { pendingToolCalls: [call], onDecision });

    expect(history.querySelector('.empty-state')).toBeNull();
    expect(history.querySelector('.chat-bubble')?.textContent).toContain('Review this proposal.');
    expect(history.querySelector('.tool-confirmation__name')?.textContent).toBe('createProposal');
    expect(history.querySelector('.tool-confirmation__arguments')?.textContent).toContain('"amount": 50');

    history.querySelector<HTMLButtonElement>('.tool-confirmation__allow')!.click();
    history.querySelector<HTMLButtonElement>('.tool-confirmation__deny')!.click();
    expect(onDecision).toHaveBeenNthCalledWith(1, true);
    expect(onDecision).toHaveBeenNthCalledWith(2, false);
  });

  it('passes an optional deny note without clearing the card markup contract', () => {
    const { history, ui } = mount();
    const onDecision = vi.fn();
    ui.renderChatHistory([], { pendingToolCalls: [call], onDecision });

    const note = history.querySelector<HTMLTextAreaElement>('.tool-confirmation__note');
    expect(note).not.toBeNull();
    note!.value = 'Check the amount';
    history.querySelector<HTMLButtonElement>('.tool-confirmation__deny')!.click();
    expect(onDecision).toHaveBeenCalledWith(false, 'Check the amount');
  });

  it('shows the card without an empty placeholder and disables the buttons while busy', () => {
    const { history, ui } = mount();
    ui.renderChatHistory([], {
      pendingToolCalls: [{ ...call, arguments: 'not-json' }],
      isBusy: true,
    });

    expect(history.querySelector('.empty-state')).toBeNull();
    expect(history.querySelector('.tool-confirmation__arguments')?.textContent).toBe('not-json');
    expect(history.querySelector<HTMLButtonElement>('.tool-confirmation__allow')!.disabled).toBe(true);
    expect(history.querySelector<HTMLButtonElement>('.tool-confirmation__deny')!.disabled).toBe(true);
  });

  it('omits the buttons when no call requires confirmation', () => {
    const { history, ui } = mount();
    ui.renderChatHistory([], {
      pendingToolCalls: [{ ...call, arguments: null, requiresConfirmation: false }],
    });

    expect(history.querySelector('.tool-confirmation__arguments')?.textContent).toBe('{}');
    expect(history.querySelector('.tool-confirmation__allow')).toBeNull();
  });

  it('renders suggestion chips and hides them while a confirmation card is open', () => {
    const { history, ui } = mount();
    const onSuggestion = vi.fn();
    const messages: Message[] = [{
      id: 'm1',
      role: 'assistant',
      content: 'Here is a plan.',
      timestamp: null,
      status: 'complete',
    }];

    ui.renderChatHistory(messages, {
      suggestions: ['Validate suitability', 'Compare models'],
      onSuggestion,
    });

    expect(history.querySelectorAll('.suggestion-chip')).toHaveLength(2);
    history.querySelectorAll<HTMLButtonElement>('.suggestion-chip')[0]!.click();
    expect(onSuggestion).toHaveBeenCalledWith('Validate suitability');

    ui.renderChatHistory(messages, {
      pendingToolCalls: [call],
      suggestions: ['Validate suitability'],
      onSuggestion,
    });
    expect(history.querySelector('.suggestion-chips')).toBeNull();
  });

  it('renders bar and donut charts and hides them while a confirmation card is open', () => {
    const { history, ui } = mount();
    const messages: Message[] = [{
      id: 'm1',
      role: 'assistant',
      content: 'Here is the mix.',
      timestamp: null,
      status: 'complete',
    }];
    const charts: ChartBlock[] = [
      {
        type: 'bar',
        title: 'Allocation',
        segments: [
          { label: 'Equity', value: 60 },
          { label: 'Bond', value: 40 },
        ],
      },
      {
        type: 'donut',
        title: 'Mix',
        segments: [{ label: 'Cash', value: 10 }],
      },
    ];

    ui.renderChatHistory(messages, { charts });
    expect(history.querySelectorAll('.chart-block')).toHaveLength(2);
    expect(history.querySelector('.chart-block__title')?.textContent).toBe('Allocation');
    expect(history.querySelectorAll('.chart-block__bar-row')).toHaveLength(2);
    expect(history.querySelector('.chart-block__svg')).not.toBeNull();
    expect(history.querySelector('.chart-block__legend-label')?.textContent).toBe('Cash');
    expect(history.querySelector('.chart-block__legend-value')?.textContent).toBe('10');

    ui.renderChatHistory(messages, {
      charts: [
        ...charts,
        { type: 'donut', title: 'Empty', segments: [] },
      ],
    });
    expect(history.querySelectorAll('.chart-block')).toHaveLength(2);

    ui.renderChatHistory(messages, { pendingToolCalls: [call], charts });
    expect(history.querySelector('.chart-blocks')).toBeNull();
  });

  it('renders citation chips with title fallback and hides them while a confirmation card is open', () => {
    const { history, ui } = mount();
    const messages: Message[] = [{
      id: 'm1',
      role: 'assistant',
      content: 'Follow the guide.',
      timestamp: null,
      status: 'complete',
    }];

    ui.renderChatHistory(messages, {
      citations: [
        {
          id: 'doc-1',
          title: 'Conservative Portfolio Guidelines',
          snippet: 'Prioritize capital preservation.'
        },
        {
          id: 'doc-2',
          title: null,
          snippet: null
        }
      ],
    });

    const chips = history.querySelectorAll('.citation-chip');
    expect(chips).toHaveLength(2);
    expect(chips[0]!.tagName).toBe('DETAILS');
    expect(chips[0]!.querySelector('.citation-chip__title')?.textContent)
      .toBe('Conservative Portfolio Guidelines');
    expect(chips[0]!.querySelector('.citation-chip__snippet')?.textContent)
      .toBe('Prioritize capital preservation.');
    expect(chips[1]!.querySelector('.citation-chip__title')?.textContent).toBe('doc-2');
    expect(chips[1]!.querySelector('.citation-chip__snippet')).toBeNull();

    ui.renderChatHistory(messages, {
      pendingToolCalls: [call],
      citations: [{ id: 'doc-1', title: 'Hidden', snippet: 'Nope' }],
    });
    expect(history.querySelector('.citation-chips')).toBeNull();
  });

  it('renders persistent MCP tool pills and safe Markdown in assistant bubbles only', () => {
    const { history, ui } = mount();
    ui.renderChatHistory([
      {
        id: 'u1',
        role: 'user',
        content: '**literal** text',
        timestamp: null,
        status: 'complete',
      },
      {
        id: 'a1',
        role: 'assistant',
        content: '',
        timestamp: null,
        status: 'pending',
      },
    ]);

    const userBody = history.querySelector('[data-message-id="u1"] .chat-bubble__text');
    expect(userBody?.querySelector('strong')).toBeNull();
    expect(userBody?.textContent).toBe('**literal** text');

    expect(
      ui.updateStreamingMessage('a1', '', [{ phase: 'started', name: 'getClients' }])
    ).toBe(true);
    expect(history.querySelector('.tool-pill--running')?.textContent).toBe('Calling getClients…');

    expect(
      ui.updateStreamingMessage('a1', '**Summary** complete', [
        { phase: 'finished', name: 'getClients', durationMs: 14 },
      ])
    ).toBe(true);
    expect(history.querySelector('.tool-pill--done')?.textContent).toBe('getClients · 14 ms');
    expect(history.querySelector('[data-message-id="a1"] strong')?.textContent).toBe('Summary');
  });

  it('humanizes nested tool arguments, preserves deny note across re-renders, and labels multi-call buttons Allow all / Deny all', () => {
    const chatList = document.createElement('div');
    const history = document.createElement('div');
    document.body.appendChild(history);
    const ui = createUIComponents(chatList, document.createElement('div'), history);

    const nestedCall: PendingToolCall = {
      key: 'call-nested',
      name: 'createProposal',
      arguments: JSON.stringify({
        client: { id: 'c1', name: 'Client One' },
        amount: { currency: 'USD', value: 50000 },
        accounts: [{ id: 'a1' }, { id: 'a2' }],
      }),
      requiresConfirmation: true,
    };
    const secondCall: PendingToolCall = {
      key: 'call-2',
      name: 'updateProposal',
      arguments: '{"id":"p-1"}',
      requiresConfirmation: true,
    };

    ui.renderChatHistory([], { pendingToolCalls: [nestedCall, secondCall] });
    const summary = history.querySelector('.tool-confirmation__summary')?.textContent ?? '';
    expect(summary).toContain('client: Client One');
    expect(summary).toContain('amount: USD 50000');
    expect(summary).toContain('accounts: a1, a2');
    expect(history.querySelector('.tool-confirmation__allow')?.textContent).toBe('Allow all');
    expect(history.querySelector('.tool-confirmation__deny')?.textContent).toBe('Deny all');

    const note = history.querySelector<HTMLTextAreaElement>('.tool-confirmation__note')!;
    note.value = 'Needs lower risk';
    note.dispatchEvent(new Event('input', { bubbles: true }));

    history.querySelector<HTMLButtonElement>('.tool-confirmation__deny')!.click();
    ui.renderChatHistory([], { pendingToolCalls: [nestedCall, secondCall], isBusy: false });
    expect(history.querySelector<HTMLTextAreaElement>('.tool-confirmation__note')?.value).toBe('Needs lower risk');

    ui.renderChatHistory([], { pendingToolCalls: [] });
    ui.renderChatHistory([], { pendingToolCalls: [nestedCall] });
    expect(history.querySelector<HTMLTextAreaElement>('.tool-confirmation__note')?.value).toBe('');

    const onRetry = vi.fn();
    ui.renderChatPlaceholder('Failed to load chats: 500', onRetry);
    const retryBtn = chatList.querySelector<HTMLButtonElement>('button')!;
    expect(retryBtn.textContent).toBe('Retry');
    retryBtn.click();
    expect(onRetry).toHaveBeenCalledTimes(1);
  });
});
