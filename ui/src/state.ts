import type { AppState, ChartBlock, Message, MessageOverrides, MessageRole, PendingToolCall, RagCitation, ToolStreamEvent, User, Chat } from './types.js';
import { DRAFT_CHAT_KEY } from './constants.js';
import { generateMessageId } from './utils.js';

class StateManager {
  private state: AppState = {
    users: [],
    chats: [],
    selectedUserId: null,
    selectedChatId: null,
    historyByChatId: {},
    isSending: false,
    isComposingNewChat: false,
    pendingAssistantByChatId: {},
    pendingAssistantIntervals: {},
    pendingToolCallsByChatId: {},
    suggestionsByChatId: {},
    citationsByChatId: {},
    chartsByChatId: {}
  };

  getState(): Readonly<AppState> {
    return this.state;
  }

  setUsers(users: readonly User[]): void {
    // Validate input according to Requirements 4.3
    if (!Array.isArray(users)) {
      throw new Error('Invalid state update: users must be an array');
    }
    
    // Validate each user object
    for (const user of users) {
      if (!user || typeof user !== 'object') {
        throw new Error('Invalid state update: each user must be an object');
      }
      if (typeof user.userId !== 'string') {
        throw new Error('Invalid state update: user.userId must be a string');
      }
      if (typeof user.name !== 'string') {
        throw new Error('Invalid state update: user.name must be a string');
      }
    }
    
    this.state = { ...this.state, users };
  }

  setChats(chats: readonly Chat[]): void {
    // Validate input according to Requirements 4.3
    if (!Array.isArray(chats)) {
      throw new Error('Invalid state update: chats must be an array');
    }
    
    // Validate each chat object
    for (const chat of chats) {
      if (!chat || typeof chat !== 'object') {
        throw new Error('Invalid state update: each chat must be an object');
      }
      if (typeof chat.chatId !== 'string') {
        throw new Error('Invalid state update: chat.chatId must be a string');
      }
      if (chat.title !== null && typeof chat.title !== 'string') {
        throw new Error('Invalid state update: chat.title must be a string or null');
      }
      if (typeof chat.createdAt !== 'string') {
        throw new Error('Invalid state update: chat.createdAt must be a string');
      }
    }
    
    this.state = { ...this.state, chats };
  }

  setSelectedUserId(userId: string | null): void {
    // Validate input according to Requirements 4.3
    if (userId !== null && typeof userId !== 'string') {
      throw new Error('Invalid state update: selectedUserId must be a string or null');
    }
    
    this.state = { ...this.state, selectedUserId: userId };
  }

  setSelectedChatId(chatId: string | null): void {
    // Validate input according to Requirements 4.3
    if (chatId !== null && typeof chatId !== 'string') {
      throw new Error('Invalid state update: selectedChatId must be a string or null');
    }
    
    this.state = { ...this.state, selectedChatId: chatId };
  }

  setIsSending(isSending: boolean): void {
    // Validate input according to Requirements 4.3
    if (typeof isSending !== 'boolean') {
      throw new Error('Invalid state update: isSending must be a boolean');
    }
    
    this.state = { ...this.state, isSending };
  }

  setIsComposingNewChat(isComposingNewChat: boolean): void {
    // Validate input according to Requirements 4.3
    if (typeof isComposingNewChat !== 'boolean') {
      throw new Error('Invalid state update: isComposingNewChat must be a boolean');
    }
    
    this.state = { ...this.state, isComposingNewChat };
  }

  resetChatState(): void {
    this.state = {
      ...this.state,
      historyByChatId: {},
      selectedChatId: null,
      isComposingNewChat: true,
      pendingAssistantByChatId: {},
      pendingAssistantIntervals: {},
      pendingToolCallsByChatId: {},
      suggestionsByChatId: {},
      citationsByChatId: {},
      chartsByChatId: {}
    };
    this.clearAllPendingAnimations();
    this.initializeDraftHistory();
  }

  private initializeDraftHistory(): void {
    this.state.historyByChatId[DRAFT_CHAT_KEY] = [];
  }

  getHistory(chatKey: string = this.getActiveHistoryKey()): Message[] {
    if (!this.state.historyByChatId[chatKey]) {
      this.state.historyByChatId[chatKey] = [];
    }
    return this.state.historyByChatId[chatKey]!;
  }

  getActiveHistoryKey(): string {
    return this.state.selectedChatId ?? DRAFT_CHAT_KEY;
  }

  getPendingToolCalls(chatKey: string = this.getActiveHistoryKey()): readonly PendingToolCall[] {
    return this.state.pendingToolCallsByChatId[chatKey] ?? [];
  }

  setPendingToolCalls(chatId: string, calls: readonly PendingToolCall[] | null): void {
    if (calls !== null && !Array.isArray(calls)) {
      throw new Error('Invalid state update: pending tool calls must be an array or null');
    }

    if (!calls || calls.length === 0) {
      this.clearPendingToolCalls(chatId);
      return;
    }

    this.state = {
      ...this.state,
      pendingToolCallsByChatId: {
        ...this.state.pendingToolCallsByChatId,
        [chatId]: calls
      }
    };
  }

  clearPendingToolCalls(chatId: string): void {
    if (!Object.prototype.hasOwnProperty.call(this.state.pendingToolCallsByChatId, chatId)) {
      return;
    }

    const pendingToolCallsByChatId = { ...this.state.pendingToolCallsByChatId };
    delete pendingToolCallsByChatId[chatId];
    this.state = { ...this.state, pendingToolCallsByChatId };
  }

  getSuggestions(chatKey: string = this.getActiveHistoryKey()): readonly string[] {
    return this.state.suggestionsByChatId[chatKey] ?? [];
  }

  setSuggestions(chatId: string, suggestions: readonly string[] | null): void {
    if (suggestions !== null && !Array.isArray(suggestions)) {
      throw new Error('Invalid state update: suggestions must be an array or null');
    }

    if (!suggestions || suggestions.length === 0) {
      this.clearSuggestions(chatId);
      return;
    }

    this.state = {
      ...this.state,
      suggestionsByChatId: {
        ...this.state.suggestionsByChatId,
        [chatId]: suggestions
      }
    };
  }

  clearSuggestions(chatId: string): void {
    if (!Object.prototype.hasOwnProperty.call(this.state.suggestionsByChatId, chatId)) {
      return;
    }

    const suggestionsByChatId = { ...this.state.suggestionsByChatId };
    delete suggestionsByChatId[chatId];
    this.state = { ...this.state, suggestionsByChatId };
  }

  getCitations(chatKey: string = this.getActiveHistoryKey()): readonly RagCitation[] {
    return this.state.citationsByChatId[chatKey] ?? [];
  }

  setCitations(chatId: string, citations: readonly RagCitation[] | null): void {
    if (citations !== null && !Array.isArray(citations)) {
      throw new Error('Invalid state update: citations must be an array or null');
    }

    if (!citations || citations.length === 0) {
      this.clearCitations(chatId);
      return;
    }

    this.state = {
      ...this.state,
      citationsByChatId: {
        ...this.state.citationsByChatId,
        [chatId]: citations
      }
    };
  }

  clearCitations(chatId: string): void {
    if (!Object.prototype.hasOwnProperty.call(this.state.citationsByChatId, chatId)) {
      return;
    }

    const citationsByChatId = { ...this.state.citationsByChatId };
    delete citationsByChatId[chatId];
    this.state = { ...this.state, citationsByChatId };
  }

  getCharts(chatKey: string = this.getActiveHistoryKey()): readonly ChartBlock[] {
    return this.state.chartsByChatId[chatKey] ?? [];
  }

  setCharts(chatId: string, charts: readonly ChartBlock[] | null): void {
    if (charts !== null && !Array.isArray(charts)) {
      throw new Error('Invalid state update: charts must be an array or null');
    }

    if (!charts || charts.length === 0) {
      this.clearCharts(chatId);
      return;
    }

    this.state = {
      ...this.state,
      chartsByChatId: {
        ...this.state.chartsByChatId,
        [chatId]: charts
      }
    };
  }

  clearCharts(chatId: string): void {
    if (!Object.prototype.hasOwnProperty.call(this.state.chartsByChatId, chatId)) {
      return;
    }

    const chartsByChatId = { ...this.state.chartsByChatId };
    delete chartsByChatId[chatId];
    this.state = { ...this.state, chartsByChatId };
  }

  addMessageToHistory(
    role: MessageRole,
    content: string,
    chatKey: string,
    overrides: MessageOverrides = {}
  ): Message {
    const history = this.getHistory(chatKey);
    const entry: Message = {
      id: generateMessageId(),
      role,
      content,
      status: overrides.status ?? 'complete',
      timestamp: overrides.hasOwnProperty('timestamp') && overrides.timestamp !== undefined
        ? overrides.timestamp
        : new Date().toISOString(),
    };
    history.push(entry);
    return entry;
  }

  removeMessageFromHistory(chatKey: string, messageId: string): void {
    const history = this.state.historyByChatId[chatKey];
    if (!history) {
      return;
    }
    const index = history.findIndex((message) => message.id === messageId);
    if (index >= 0) {
      history.splice(index, 1);
    }
  }

  addAssistantPlaceholder(chatKey: string): Message {
    const entry = this.addMessageToHistory('assistant', '', chatKey, {
      status: 'pending',
      timestamp: null,
    });
    this.state.pendingAssistantByChatId[chatKey] = entry.id;
    return entry;
  }

  updateAssistantPlaceholderContent(chatKey: string, content: string): void {
    const pendingId = this.state.pendingAssistantByChatId[chatKey];
    if (!pendingId) {
      return;
    }

    const history = this.getHistory(chatKey);
    const entry = history.find((message) => message.id === pendingId);
    if (!entry) {
      return;
    }

    const updatedEntry: Message = {
      ...entry,
      content: content ?? '',
      status: entry.status === 'pending' ? 'streaming' : entry.status
    };

    const index = history.findIndex((message) => message.id === pendingId);
    if (index >= 0) {
      history[index] = updatedEntry;
    }

    if (entry.status === 'pending' && content && content.length > 0) {
      this.stopPendingAnimation(pendingId);
    }
  }

  recordAssistantToolEvent(chatKey: string, toolEvent: ToolStreamEvent): void {
    const pendingId = this.state.pendingAssistantByChatId[chatKey];
    if (!pendingId) {
      return;
    }

    const history = this.getHistory(chatKey);
    const index = history.findIndex((message) => message.id === pendingId);
    if (index < 0) {
      return;
    }

    const entry = history[index];
    if (!entry) {
      return;
    }
    const existing = entry.toolEvents ? [...entry.toolEvents] : [];
    if (toolEvent.phase === 'finished') {
      let matchedIndex = -1;
      for (let i = existing.length - 1; i >= 0; i -= 1) {
        const item = existing[i];
        if (item && item.name === toolEvent.name && item.phase === 'started') {
          matchedIndex = i;
          break;
        }
      }
      if (matchedIndex >= 0) {
        existing[matchedIndex] = toolEvent;
      } else {
        existing.push(toolEvent);
      }
    } else {
      existing.push(toolEvent);
    }

    history[index] = {
      ...entry,
      toolEvents: existing,
      status: entry.status === 'pending' ? 'streaming' : entry.status,
    };

    if (entry.status === 'pending') {
      this.stopPendingAnimation(pendingId);
    }
  }

  resolveAssistantPlaceholder(chatKey: string, answer: string): boolean {
    const pendingId = this.state.pendingAssistantByChatId[chatKey];
    if (!pendingId) {
      return false;
    }

    const history = this.getHistory(chatKey);
    const entry = history.find((message) => message.id === pendingId);
    if (!entry) {
      delete this.state.pendingAssistantByChatId[chatKey];
      return false;
    }

    const updatedEntry: Message = {
      ...entry,
      content: answer,
      status: 'complete',
      timestamp: new Date().toISOString()
    };

    const index = history.findIndex((message) => message.id === pendingId);
    if (index >= 0) {
      history[index] = updatedEntry;
    }

    this.stopPendingAnimation(entry.id);
    delete this.state.pendingAssistantByChatId[chatKey];
    return true;
  }

  clearAssistantPlaceholder(chatKey: string): void {
    const pendingId = this.state.pendingAssistantByChatId[chatKey];
    if (!pendingId) {
      return;
    }
    const history = this.getHistory(chatKey);
    const index = history.findIndex((message) => message.id === pendingId);
    if (index >= 0) {
      history.splice(index, 1);
    }
    this.stopPendingAnimation(pendingId);
    delete this.state.pendingAssistantByChatId[chatKey];
  }

  ensureChatSelection(chatId: string, previousHistoryKey: string): string {
    if (!chatId) {
      return previousHistoryKey;
    }

    if (previousHistoryKey !== chatId) {
      const previousHistory = this.state.historyByChatId[previousHistoryKey] ?? [];
      this.state.historyByChatId[chatId] = previousHistory;
      delete this.state.historyByChatId[previousHistoryKey];

      const pendingId = this.state.pendingAssistantByChatId[previousHistoryKey];
      if (pendingId) {
        this.state.pendingAssistantByChatId[chatId] = pendingId;
        delete this.state.pendingAssistantByChatId[previousHistoryKey];
      }

      const pendingCalls = this.state.pendingToolCallsByChatId[previousHistoryKey];
      if (pendingCalls) {
        this.state.pendingToolCallsByChatId[chatId] = pendingCalls;
        delete this.state.pendingToolCallsByChatId[previousHistoryKey];
      }

      const suggestions = this.state.suggestionsByChatId[previousHistoryKey];
      if (suggestions) {
        this.state.suggestionsByChatId[chatId] = suggestions;
        delete this.state.suggestionsByChatId[previousHistoryKey];
      }

      const citations = this.state.citationsByChatId[previousHistoryKey];
      if (citations) {
        this.state.citationsByChatId[chatId] = citations;
        delete this.state.citationsByChatId[previousHistoryKey];
      }

      const charts = this.state.chartsByChatId[previousHistoryKey];
      if (charts) {
        this.state.chartsByChatId[chatId] = charts;
        delete this.state.chartsByChatId[previousHistoryKey];
      }
    }

    if (!this.state.selectedChatId) {
      this.state = {
        ...this.state,
        selectedChatId: chatId,
        isComposingNewChat: false
      };
    }

    return chatId;
  }

  setChatHistory(chatId: string, messages: Message[]): void {
    this.state.historyByChatId[chatId] = messages;
  }

  startPendingAnimation(messageId: string, intervalId: number): void {
    this.state.pendingAssistantIntervals[messageId] = intervalId;
  }

  stopPendingAnimation(messageId: string): void {
    const timerId = this.state.pendingAssistantIntervals[messageId];
    if (timerId) {
      window.clearInterval(timerId);
      delete this.state.pendingAssistantIntervals[messageId];
    }
  }

  clearAllPendingAnimations(): void {
    Object.keys(this.state.pendingAssistantIntervals).forEach((messageId) => {
      window.clearInterval(this.state.pendingAssistantIntervals[messageId]!);
      delete this.state.pendingAssistantIntervals[messageId];
    });
  }
}

export const stateManager = new StateManager();