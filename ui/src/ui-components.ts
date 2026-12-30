import type {
  ChartBlock,
  PendingToolCall,
  RagCitation,
  ToolStreamEvent,
  User,
  Chat,
  Message,
  RenderOptions,
  McpPromptSummary,
} from './types.js';
import { CSS_CLASSES, MAX_HISTORY_MESSAGES, ANIMATION_INTERVAL_MS, PENDING_DOTS_MAX } from './constants.js';
import { formatTimestamp, formatBubbleTimestamp, formatRole } from './utils.js';
import { scrollToBottom } from './dom.js';
import { renderSafeMarkdown } from './markdown.js';

export class UIComponents {
  private draftDenyNote = '';

  constructor(
    private readonly chatList: HTMLElement,
    private readonly chatCount: HTMLElement,
    private readonly chatHistory: HTMLElement
  ) {}

  populateUserSelect(userSelect: HTMLSelectElement, users: readonly User[]): void {
    userSelect.innerHTML = '';

    if (!users.length) {
      const option = document.createElement('option');
      option.textContent = 'No advisors found';
      option.disabled = true;
      userSelect.appendChild(option);
      userSelect.disabled = true;
      return;
    }

    const placeholder = document.createElement('option');
    placeholder.value = '';
    placeholder.textContent = 'Select an advisor…';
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
    option.textContent = 'Loading advisors…';
    option.disabled = true;
    option.selected = true;
    userSelect.appendChild(option);
    userSelect.disabled = true;
  }

  setUserSelectError(userSelect: HTMLSelectElement, message: string): void {
    userSelect.innerHTML = '';
    const option = document.createElement('option');
    option.textContent = `Failed to load advisors (${message})`;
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
    const card = document.createElement('button');
    card.type = 'button';
    card.className = CSS_CLASSES.chatCard;
    card.dataset.chatId = chat.chatId;
    
    if (isActive) {
      card.classList.add(CSS_CLASSES.chatCardActive);
      card.setAttribute('aria-current', 'true');
    }

    const title = document.createElement('span');
    title.className = 'chat-card__title';
    title.textContent = chat.title || 'Untitled chat';

    const timestamp = document.createElement('span');
    timestamp.className = 'chat-card__timestamp';
    timestamp.textContent = formatTimestamp(chat.createdAt);

    card.appendChild(title);
    card.appendChild(timestamp);

    return card;
  }

  renderChatPlaceholder(message: string, onRetry?: () => void): void {
    this.chatList.innerHTML = '';
    const placeholder = document.createElement('div');
    placeholder.className = CSS_CLASSES.emptyState;

    const text = document.createElement('span');
    text.textContent = message;
    placeholder.appendChild(text);

    if (onRetry) {
      const retry = document.createElement('button');
      retry.type = 'button';
      retry.className = 'button button--secondary inline-alert__retry';
      retry.textContent = 'Retry';
      retry.addEventListener('click', onRetry);
      placeholder.appendChild(document.createTextNode(' '));
      placeholder.appendChild(retry);
    }

    this.chatList.appendChild(placeholder);
  }

  renderChatHistory(messages: readonly Message[], options: RenderOptions = {}): void {
    const existingNote = this.chatHistory.querySelector<HTMLTextAreaElement>(
      `.${CSS_CLASSES.toolConfirmationNote}`
    );
    const pendingToolCalls = options.pendingToolCalls ?? [];
    const hasPending = pendingToolCalls.length > 0;
    if (hasPending && existingNote) {
      this.draftDenyNote = existingNote.value;
    } else if (!hasPending) {
      this.draftDenyNote = '';
    }

    this.chatHistory.innerHTML = '';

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
    row.setAttribute('role', 'group');
    row.setAttribute('aria-label', 'Sources');

    citations.forEach((citation) => {
      const chip = document.createElement('details');
      chip.className = CSS_CLASSES.citationChip;

      const summary = document.createElement('summary');
      summary.className = 'citation-chip__summary';

      const title = document.createElement('span');
      title.className = CSS_CLASSES.citationChipTitle;
      title.textContent = citation.title?.trim() || citation.id;
      summary.appendChild(title);
      chip.appendChild(summary);

      const snippet = citation.snippet?.trim();
      if (snippet) {
        const body = document.createElement('p');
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
    title.textContent = 'Approval required before saving';
    title.tabIndex = -1;
    card.appendChild(title);

    calls.forEach((call) => {
      const block = document.createElement('article');
      const name = document.createElement('p');
      name.className = CSS_CLASSES.toolConfirmationName;
      name.textContent = call.name;

      const summary = document.createElement('p');
      summary.className = 'tool-confirmation__summary';
      summary.textContent = summarizeToolArguments(call.arguments);

      const details = document.createElement('details');
      details.className = 'tool-confirmation__details';
      const toggle = document.createElement('summary');
      toggle.textContent = 'View raw MCP arguments';
      const args = document.createElement('pre');
      args.className = CSS_CLASSES.toolConfirmationArguments;
      args.textContent = formatToolArguments(call.arguments);
      details.appendChild(toggle);
      details.appendChild(args);

      block.appendChild(name);
      block.appendChild(summary);
      block.appendChild(details);
      card.appendChild(block);
    });

    if (calls.some((call) => call.requiresConfirmation)) {
      const note = document.createElement('textarea');
      note.className = CSS_CLASSES.toolConfirmationNote;
      note.rows = 2;
      note.maxLength = 500;
      note.placeholder = 'Reason for denial (optional, saved to advisor memory)';
      note.setAttribute('aria-label', 'Reason for denial (optional, saved to advisor memory)');
      note.value = this.draftDenyNote;
      note.disabled = Boolean(options.isBusy);
      note.addEventListener('input', () => {
        this.draftDenyNote = note.value;
      });
      card.appendChild(note);

      const isBatch = calls.length > 1;
      const actions = document.createElement('div');
      actions.className = CSS_CLASSES.toolConfirmationActions;

      const allow = document.createElement('button');
      allow.type = 'button';
      allow.className = `button button--primary ${CSS_CLASSES.toolConfirmationAllow}`;
      allow.textContent = isBatch ? 'Allow all' : 'Allow';
      allow.disabled = Boolean(options.isBusy);
      allow.addEventListener('click', () => {
        options.onDecision?.(true);
      });

      const deny = document.createElement('button');
      deny.type = 'button';
      deny.className = `button button--secondary ${CSS_CLASSES.toolConfirmationDeny}`;
      deny.textContent = isBatch ? 'Deny all' : 'Deny';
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
      if (options.isBusy) {
        const status = document.createElement('p');
        status.className = 'tool-confirmation__status';
        status.setAttribute('role', 'status');
        status.innerHTML = '<span class="spinner" aria-hidden="true"></span><span>Applying decision…</span>';
        card.appendChild(status);
      }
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

    bubble.appendChild(roleLabel);

    if (message.toolEvents?.length) {
      bubble.appendChild(this.createToolActivityStrip(message.toolEvents));
    }

    const body = document.createElement('div');
    body.className = CSS_CLASSES.chatBubbleText;

    const hasTools = Boolean(message.toolEvents?.length);
    if (message.status === 'pending' || (message.status === 'streaming' && !message.content && !hasTools)) {
      body.textContent = 'Thinking';
      body.style.minHeight = '20px';
    } else if (message.role === 'assistant' && message.content) {
      body.replaceChildren(renderSafeMarkdown(message.content));
    } else {
      body.textContent = message.content;
    }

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

  updateStreamingMessage(
    messageId: string,
    content: string,
    toolEvents?: readonly ToolStreamEvent[]
  ): boolean {
    const messageElement = Array.from(
      this.chatHistory.querySelectorAll<HTMLElement>('[data-message-id]')
    ).find((el) => el.dataset.messageId === messageId);
    const messageBody = messageElement?.querySelector<HTMLElement>(`.${CSS_CLASSES.chatBubbleText}`) ?? null;
    if (!messageElement || !messageBody) {
      return false;
    }

    const nearBottom =
      this.chatHistory.scrollHeight - this.chatHistory.scrollTop - this.chatHistory.clientHeight < 80;

    if (toolEvents?.length) {
      const existingStrip = messageElement.querySelector<HTMLElement>('.chat-bubble__tools');
      const nextStrip = this.createToolActivityStrip(toolEvents);
      if (existingStrip) {
        existingStrip.replaceWith(nextStrip);
      } else {
        messageElement.insertBefore(nextStrip, messageBody);
      }
    }

    if (content) {
      messageBody.replaceChildren(renderSafeMarkdown(content));
    } else if (!toolEvents?.length) {
      messageBody.textContent = 'Thinking';
    } else {
      messageBody.replaceChildren();
    }

    if (nearBottom) {
      scrollToBottom(this.chatHistory);
    }
    return true;
  }

  private createToolActivityStrip(toolEvents: readonly ToolStreamEvent[]): HTMLElement {
    const strip = document.createElement('div');
    strip.className = 'chat-bubble__tools';
    strip.setAttribute('role', 'list');
    strip.setAttribute('aria-label', 'Tools used');

    toolEvents.forEach((event) => {
      const pill = document.createElement('span');
      pill.className =
        event.phase === 'finished'
          ? 'tool-pill tool-pill--done'
          : 'tool-pill tool-pill--running';
      pill.setAttribute('role', 'listitem');
      if (event.phase === 'finished') {
        const duration =
          typeof event.durationMs === 'number' ? ` · ${event.durationMs} ms` : '';
        pill.textContent = `${event.name}${duration}`;
      } else {
        pill.textContent = `Calling ${event.name}…`;
      }
      strip.appendChild(pill);
    });

    return strip;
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
      button.textContent = formatMcpPromptLabel(prompt.name);
      button.dataset.promptName = prompt.name;
      const desc = prompt.description?.trim();
      button.title = desc ? `${desc} (${prompt.name})` : prompt.name;
      button.disabled = options.disabled;
      button.addEventListener('click', () => {
        options.onSelect(prompt);
      });
      host.appendChild(button);
    }
  }
}

export function formatMcpPromptLabel(name: string): string {
  const words = name.trim().replace(/[-_]+/g, ' ').replace(/\s+/g, ' ');
  if (!words) {
    return name;
  }
  return words.charAt(0).toUpperCase() + words.slice(1);
}

export interface McpPromptArgumentContext {
  readonly faId?: string | null;
  readonly clientName?: string | null;
  readonly investmentAmount?: string | null;
}

export function defaultMcpPromptArguments(
  prompt: McpPromptSummary,
  context: McpPromptArgumentContext = {}
): Record<string, string> {
  const args: Record<string, string> = {};
  const faId = context.faId?.trim();
  const clientName = context.clientName?.trim();
  const amount = context.investmentAmount?.trim();

  for (const argument of prompt.arguments ?? []) {
    switch (argument.name) {
      case 'faId':
        args.faId = faId && faId.length === 4 ? faId : 'FA01';
        break;
      case 'clientName':
        args.clientName = clientName || 'Client One';
        break;
      case 'investmentAmount':
        args.investmentAmount = amount || '50000';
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

function summarizeToolArguments(value: string | null): string {
  if (!value) {
    return 'Review the action parameters below before approving.';
  }
  try {
    const parsed: unknown = JSON.parse(value);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      return 'Review the action parameters below before approving.';
    }
    const allEntries = Object.entries(parsed as Record<string, unknown>);
    const entries = allEntries
      .slice(0, 5)
      .map(([key, item]) => `${key}: ${formatSummaryValue(item)}`);
    if (entries.length === 0) {
      return 'No parameters required.';
    }
    const extra = allEntries.length - entries.length;
    return extra > 0 ? `${entries.join(' · ')} · (+${extra} more)` : entries.join(' · ');
  } catch {
    return 'Review the action parameters below before approving.';
  }
}

function formatSummaryValue(item: unknown): string {
  if (item === null || item === undefined) {
    return 'none';
  }
  if (Array.isArray(item)) {
    if (item.length === 0) {
      return '0 items';
    }
    const labels = item
      .slice(0, 3)
      .map((entry) => {
        if (entry && typeof entry === 'object') {
          const record = entry as Record<string, unknown>;
          if (typeof record.ticker === 'string' && record.ticker.trim()) {
            return record.ticker.trim();
          }
          if (typeof record.name === 'string' && record.name.trim()) {
            return record.name.trim();
          }
          if (typeof record.id === 'string' && record.id.trim()) {
            return record.id.trim();
          }
        }
        return String(entry);
      });
    const suffix = item.length > 3 ? ` (+${item.length - 3} more)` : '';
    return `${labels.join(', ')}${suffix}`;
  }
  if (typeof item === 'object') {
    const record = item as Record<string, unknown>;
    if (typeof record.name === 'string' && record.name.trim()) {
      return record.name.trim();
    }
    if (
      typeof record.currency === 'string' &&
      (typeof record.value === 'number' || typeof record.value === 'string')
    ) {
      return `${record.currency} ${record.value}`;
    }
    if (typeof record.id === 'string' && record.id.trim()) {
      return record.id.trim();
    }
    return `${Object.keys(record).length} fields`;
  }
  return String(item);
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