import type {
  ChartBlock,
  PendingToolCall,
  RagCitation,
  User,
  Chat,
  Message,
  RenderOptions,
  McpPromptSummary,
} from './types.js';
import { CSS_CLASSES, MAX_HISTORY_MESSAGES, ANIMATION_INTERVAL_MS, PENDING_DOTS_MAX } from './constants.js';
import { formatTimestamp, formatBubbleTimestamp, formatRole } from './utils.js';
import { scrollToBottom } from './dom.js';

export class UIComponents {
  constructor(
    private readonly chatList: HTMLElement,
    private readonly chatCount: HTMLElement,
    private readonly chatHistory: HTMLElement
  ) {}

  populateUserSelect(userSelect: HTMLSelectElement, users: readonly User[]): void {
    userSelect.innerHTML = '';

    if (!users.length) {
      const option = document.createElement('option');
      option.textContent = 'No users found';
      option.disabled = true;
      userSelect.appendChild(option);
      userSelect.disabled = true;
      return;
    }

    const placeholder = document.createElement('option');
    placeholder.value = '';
    placeholder.textContent = 'Select a user';
    placeholder.selected = true;
    placeholder.disabled = true;
    userSelect.appendChild(placeholder);

    users.forEach((user) => {
      const option = document.createElement('option');
      option.value = user.userId;
      option.textContent = user.name;
      userSelect.appendChild(option);
    });

    userSelect.disabled = false;
  }

  setUserSelectLoading(userSelect: HTMLSelectElement): void {
    userSelect.innerHTML = '';
    const option = document.createElement('option');
    option.textContent = 'Loading users…';
    option.disabled = true;
    option.selected = true;
    userSelect.appendChild(option);
    userSelect.disabled = true;
  }

  setUserSelectError(userSelect: HTMLSelectElement, message: string): void {
    userSelect.innerHTML = '';
    const option = document.createElement('option');
    option.textContent = `Failed to load users (${message})`;
    option.disabled = true;
    option.selected = true;
    userSelect.appendChild(option);
    userSelect.disabled = true;
  }

  renderChats(chats: readonly Chat[], activeChatId: string | null): void {
    this.chatList.innerHTML = '';
    this.chatCount.textContent = chats.length.toString();

    if (!chats.length) {
      this.renderChatPlaceholder('No chats yet. Start one to begin the conversation!');
      return;
    }

    const fragment = document.createDocumentFragment();

    chats
      .slice()
      .sort((a, b) => new Date(b.createdAt).getTime() - new Date(a.createdAt).getTime())
      .forEach((chat) => {
        const card = this.createChatCard(chat, activeChatId === chat.chatId);
        fragment.appendChild(card);
      });

    this.chatList.appendChild(fragment);
  }

  private createChatCard(chat: Chat, isActive: boolean): HTMLElement {
    const card = document.createElement('article');
    card.className = CSS_CLASSES.chatCard;
    card.dataset.chatId = chat.chatId;
    
    if (isActive) {
      card.classList.add(CSS_CLASSES.chatCardActive);
    }

    const title = document.createElement('h3');
    title.className = 'chat-card__title';
    title.textContent = chat.title || 'Untitled chat';

    const timestamp = document.createElement('span');
    timestamp.className = 'chat-card__timestamp';
    timestamp.textContent = formatTimestamp(chat.createdAt);

    card.appendChild(title);
    card.appendChild(timestamp);

    return card;
  }

  renderChatPlaceholder(message: string): void {
    this.chatList.innerHTML = '';
    const placeholder = document.createElement('div');
    placeholder.className = CSS_CLASSES.emptyState;
    placeholder.textContent = message;
    this.chatList.appendChild(placeholder);
  }

  renderChatHistory(messages: readonly Message[], options: RenderOptions = {}): void {
    this.chatHistory.innerHTML = '';
    const pendingToolCalls = options.pendingToolCalls ?? [];
    const hasPending = pendingToolCalls.length > 0;

    if (!messages.length && !hasPending) {
      const placeholder = document.createElement('div');
      placeholder.className = `${CSS_CLASSES.emptyState} ${CSS_CLASSES.emptyStateLight}`;
      placeholder.textContent = options.placeholder || 'No messages yet. Start the conversation!';
      this.chatHistory.appendChild(placeholder);
      return;
    }

    const visibleMessages = messages.slice(-MAX_HISTORY_MESSAGES);
    const fragment = document.createDocumentFragment();

    visibleMessages.forEach((message) => {
      const bubble = this.createChatBubble(message);
      fragment.appendChild(bubble);
    });

    if (hasPending) {
      fragment.appendChild(this.createConfirmationCard(pendingToolCalls, options));
    }

    const suggestions = options.suggestions ?? [];
    if (suggestions.length > 0 && !hasPending) {
      fragment.appendChild(this.createSuggestionChips(suggestions, options));
    }

    const citations = options.citations ?? [];
    if (citations.length > 0 && !hasPending) {
      fragment.appendChild(this.createCitationChips(citations));
    }

    const charts = options.charts ?? [];
    if (charts.length > 0 && !hasPending) {
      fragment.appendChild(this.createChartBlocks(charts));
    }

    this.chatHistory.appendChild(fragment);
    scrollToBottom(this.chatHistory);
  }

  private createSuggestionChips(
    suggestions: readonly string[],
    options: RenderOptions
  ): HTMLElement {
    const row = document.createElement('div');
    row.className = CSS_CLASSES.suggestionChips;

    suggestions.forEach((suggestion) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = CSS_CLASSES.suggestionChip;
      button.textContent = suggestion;
      button.disabled = Boolean(options.isBusy);
      button.addEventListener('click', () => {
        options.onSuggestion?.(suggestion);
      });
      row.appendChild(button);
    });

    return row;
  }

  private createCitationChips(citations: readonly RagCitation[]): HTMLElement {
    const row = document.createElement('div');
    row.className = CSS_CLASSES.citationChips;
    row.setAttribute('aria-label', 'Sources');

    citations.forEach((citation) => {
      const chip = document.createElement('div');
      chip.className = CSS_CLASSES.citationChip;
      chip.title = citation.snippet?.trim() || citation.id;

      const title = document.createElement('span');
      title.className = CSS_CLASSES.citationChipTitle;
      title.textContent = citation.title?.trim() || citation.id;
      chip.appendChild(title);

      const snippet = citation.snippet?.trim();
      if (snippet) {
        const body = document.createElement('span');
        body.className = CSS_CLASSES.citationChipSnippet;
        body.textContent = snippet;
        chip.appendChild(body);
      }

      row.appendChild(chip);
    });

    return row;
  }

  private createChartBlocks(charts: readonly ChartBlock[]): HTMLElement {
    const row = document.createElement('div');
    row.className = CSS_CLASSES.chartBlocks;
    row.setAttribute('aria-label', 'Charts');

    charts.forEach((chart) => {
      if (!chart.segments?.length) {
        return;
      }

      const block = document.createElement('div');
      block.className = CSS_CLASSES.chartBlock;

      const titleText = chart.title?.trim();
      if (titleText) {
        const title = document.createElement('div');
        title.className = CSS_CLASSES.chartBlockTitle;
        title.textContent = titleText;
        block.appendChild(title);
      }

      if (chart.type === 'donut') {
        block.appendChild(this.createDonutChart(chart));
      } else {
        block.appendChild(this.createBarChart(chart));
      }

      row.appendChild(block);
    });

    return row;
  }

  private createBarChart(chart: ChartBlock): HTMLElement {
    const list = document.createElement('div');
    list.className = CSS_CLASSES.chartBlockBars;
    const max = Math.max(...chart.segments.map((segment) => segment.value), 0);

    chart.segments.forEach((segment) => {
      const row = document.createElement('div');
      row.className = CSS_CLASSES.chartBlockBarRow;

      const label = document.createElement('span');
      label.className = CSS_CLASSES.chartBlockBarLabel;
      label.textContent = segment.label;
      row.appendChild(label);

      const track = document.createElement('div');
      track.className = CSS_CLASSES.chartBlockBarTrack;
      const fill = document.createElement('div');
      fill.className = CSS_CLASSES.chartBlockBarFill;
      const width = max > 0 ? Math.max(2, (segment.value / max) * 100) : 0;
      fill.style.width = `${width}%`;
      if (segment.color?.trim()) {
        fill.style.backgroundColor = segment.color.trim();
      }
      track.appendChild(fill);
      row.appendChild(track);

      const value = document.createElement('span');
      value.className = CSS_CLASSES.chartBlockBarValue;
      value.textContent = String(segment.value);
      row.appendChild(value);

      list.appendChild(row);
    });

    return list;
  }

  private createDonutChart(chart: ChartBlock): HTMLElement {
    const wrap = document.createElement('div');
    wrap.className = CSS_CLASSES.chartBlockDonut;

    const colors = ['#f97316', '#0ea5e9', '#22c55e', '#a855f7', '#eab308', '#64748b'];
    wrap.appendChild(this.createDonutSvg(chart, colors));
    wrap.appendChild(this.createDonutLegend(chart, colors));
    return wrap;
  }

  private createDonutSvg(chart: ChartBlock, colors: readonly string[]): SVGSVGElement {
    const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
    svg.setAttribute('viewBox', '0 0 120 120');
    svg.setAttribute('class', CSS_CLASSES.chartBlockSvg);
    svg.setAttribute('role', 'img');
    svg.setAttribute('aria-label', chart.title?.trim() || 'Donut chart');

    const total = chart.segments.reduce((sum, segment) => sum + segment.value, 0);
    const radius = 40;
    const circumference = 2 * Math.PI * radius;
    let offset = 0;

    chart.segments.forEach((segment, index) => {
      const circle = document.createElementNS('http://www.w3.org/2000/svg', 'circle');
      circle.setAttribute('cx', '60');
      circle.setAttribute('cy', '60');
      circle.setAttribute('r', String(radius));
      circle.setAttribute('fill', 'none');
      circle.setAttribute('stroke-width', '18');
      const color = segment.color?.trim() || colors[index % colors.length]!;
      circle.setAttribute('stroke', color);
      const length = total > 0 ? (segment.value / total) * circumference : 0;
      circle.setAttribute('stroke-dasharray', `${length} ${circumference - length}`);
      circle.setAttribute('stroke-dashoffset', String(-offset));
      circle.setAttribute('transform', 'rotate(-90 60 60)');
      svg.appendChild(circle);
      offset += length;
    });

    return svg;
  }

  private createDonutLegend(chart: ChartBlock, colors: readonly string[]): HTMLElement {
    const legend = document.createElement('ul');
    legend.className = CSS_CLASSES.chartBlockLegend;
    legend.setAttribute('aria-label', 'Chart legend');

    chart.segments.forEach((segment, index) => {
      const item = document.createElement('li');
      item.className = CSS_CLASSES.chartBlockLegendItem;

      const swatch = document.createElement('span');
      swatch.className = CSS_CLASSES.chartBlockLegendSwatch;
      swatch.style.backgroundColor = segment.color?.trim() || colors[index % colors.length]!;
      item.appendChild(swatch);

      const label = document.createElement('span');
      label.className = CSS_CLASSES.chartBlockLegendLabel;
      label.textContent = segment.label;
      item.appendChild(label);

      const value = document.createElement('span');
      value.className = CSS_CLASSES.chartBlockLegendValue;
      value.textContent = String(segment.value);
      item.appendChild(value);

      legend.appendChild(item);
    });

    return legend;
  }

  private createConfirmationCard(
    calls: readonly PendingToolCall[],
    options: RenderOptions
  ): HTMLElement {
    const card = document.createElement('section');
    card.className = CSS_CLASSES.toolConfirmation;

    const title = document.createElement('h3');
    title.textContent = 'Confirm tool call';
    card.appendChild(title);

    calls.forEach((call) => {
      const block = document.createElement('article');
      const name = document.createElement('p');
      name.className = CSS_CLASSES.toolConfirmationName;
      name.textContent = call.name;

      const args = document.createElement('pre');
      args.className = CSS_CLASSES.toolConfirmationArguments;
      args.textContent = formatToolArguments(call.arguments);

      block.appendChild(name);
      block.appendChild(args);
      card.appendChild(block);
    });

    if (calls.some((call) => call.requiresConfirmation)) {
      const note = document.createElement('textarea');
      note.className = CSS_CLASSES.toolConfirmationNote;
      note.rows = 2;
      note.maxLength = 500;
      note.placeholder = 'Optional deny note (saved to advisor memory)';
      note.disabled = Boolean(options.isBusy);
      card.appendChild(note);

      const actions = document.createElement('div');
      actions.className = CSS_CLASSES.toolConfirmationActions;

      const allow = document.createElement('button');
      allow.type = 'button';
      allow.className = `button button--primary ${CSS_CLASSES.toolConfirmationAllow}`;
      allow.textContent = 'Allow';
      allow.disabled = Boolean(options.isBusy);
      allow.addEventListener('click', () => {
        options.onDecision?.(true);
      });

      const deny = document.createElement('button');
      deny.type = 'button';
      deny.className = `button ${CSS_CLASSES.toolConfirmationDeny}`;
      deny.textContent = 'Deny';
      deny.disabled = Boolean(options.isBusy);
      deny.addEventListener('click', () => {
        const message = note.value.trim();
        if (message) {
          options.onDecision?.(false, message);
        } else {
          options.onDecision?.(false);
        }
      });

      actions.appendChild(allow);
      actions.appendChild(deny);
      card.appendChild(actions);
    }

    return card;
  }

  private createChatBubble(message: Message): HTMLElement {
    const bubble = document.createElement('article');
    bubble.className = `${CSS_CLASSES.chatBubble} ${CSS_CLASSES.chatBubble}--${message.role}`;
    bubble.dataset.messageId = message.id;

    const roleLabel = document.createElement('header');
    roleLabel.className = CSS_CLASSES.chatBubbleRole;
    roleLabel.textContent = formatRole(message.role);

    const body = document.createElement('p');
    body.className = CSS_CLASSES.chatBubbleText;
    
    if (message.status === 'pending' || (message.status === 'streaming' && !message.content)) {
      body.textContent = 'Thinking';
      body.style.minHeight = '20px';
    } else {
      body.textContent = message.content;
    }

    bubble.appendChild(roleLabel);
    bubble.appendChild(body);

    if (message.timestamp) {
      const time = document.createElement('time');
      time.className = CSS_CLASSES.chatBubbleTimestamp;
      time.dateTime = message.timestamp;
      time.textContent = formatBubbleTimestamp(message.timestamp);
      bubble.appendChild(time);
    }

    return bubble;
  }

  startPendingStatusAnimation(messageId: string): number {
    let frame = 0;
    const updateText = () => {
      const messageElement = Array.from(
        this.chatHistory.querySelectorAll<HTMLElement>('[data-message-id]')
      ).find((el) => el.dataset.messageId === messageId);
      const messageBody = messageElement?.querySelector(`.${CSS_CLASSES.chatBubbleText}`) ?? null;
      if (!messageBody) {
        return;
      }
      if (messageBody.textContent?.startsWith('Thinking')) {
        const dots = '.'.repeat((frame % PENDING_DOTS_MAX) + 1);
        messageBody.textContent = `Thinking${dots}`;
        frame += 1;
      }
    };
    
    updateText();
    return window.setInterval(updateText, ANIMATION_INTERVAL_MS);
  }

  updateComposerState(
    messageInput: HTMLTextAreaElement,
    sendButton: HTMLButtonElement,
    canSend: boolean,
    isSending: boolean,
    stopButton?: HTMLButtonElement | null,
    isStreaming = false,
    hasAttachments = false
  ): void {
    const hasText = Boolean(messageInput.value.trim());
    const enabled = canSend && (hasText || hasAttachments) && !isSending;
    
    messageInput.disabled = !canSend || isSending;
    sendButton.disabled = !enabled;
    // Hide Send only while an AbortController stream is active (not during decideToolCalls).
    sendButton.hidden = isStreaming;

    if (stopButton) {
      stopButton.hidden = !isStreaming;
      stopButton.disabled = !isStreaming;
    }
  }

  clearMcpPromptChips(host: HTMLElement | null): void {
    if (!host) {
      return;
    }
    host.replaceChildren();
    host.hidden = true;
  }

  renderMcpPromptChips(
    host: HTMLElement | null,
    prompts: readonly McpPromptSummary[],
    options: {
      disabled: boolean;
      onSelect: (prompt: McpPromptSummary) => void;
    }
  ): void {
    if (!host) {
      return;
    }
    host.replaceChildren();
    if (prompts.length === 0) {
      host.hidden = true;
      return;
    }
    host.hidden = false;
    for (const prompt of prompts) {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = CSS_CLASSES.mcpPromptChip;
      button.textContent = prompt.name;
      button.title = prompt.description?.trim() || prompt.name;
      button.disabled = options.disabled;
      button.addEventListener('click', () => {
        options.onSelect(prompt);
      });
      host.appendChild(button);
    }
  }
}

export function defaultMcpPromptArguments(prompt: McpPromptSummary): Record<string, string> {
  const args: Record<string, string> = {};
  for (const argument of prompt.arguments ?? []) {
    switch (argument.name) {
      case 'faId':
        args.faId = 'FA01';
        break;
      case 'clientName':
        args.clientName = 'Client One';
        break;
      case 'investmentAmount':
        args.investmentAmount = '50000';
        break;
      default:
        break;
    }
  }
  return args;
}

export function joinMcpPromptMessages(messages: readonly string[] | null | undefined): string {
  return (messages ?? []).map((part) => part.trim()).filter(Boolean).join('\n\n');
}

function formatToolArguments(value: string | null): string {
  if (!value) {
    return '{}';
  }
  try {
    return JSON.stringify(JSON.parse(value), null, 2);
  } catch {
    return value;
  }
}

export function createUIComponents(
  chatList: HTMLElement,
  chatCount: HTMLElement,
  chatHistory: HTMLElement
): UIComponents {
  return new UIComponents(chatList, chatCount, chatHistory);
}