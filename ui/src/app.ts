import type { DOMElements, McpPromptSummary, RenderOptions } from './types.js';
import { getDOMElements, focusElement } from './dom.js';
import { createUIComponents, defaultMcpPromptArguments, joinMcpPromptMessages } from './ui-components.js';
import { chatService } from './chat-service.js';
import { stateManager } from './state.js';
import { themeManager } from './theme.js';
import { ProposalBuilder } from './proposal-builder.js';
import { DRAFT_CHAT_KEY, MAX_CHAT_ATTACHMENTS } from './constants.js';
import { ApiError, fetchChatTrace, fetchMcpPrompts, renderMcpPrompt } from './api.js';
import {
  filterAcceptedAttachments,
  renderAttachmentChips,
} from './chat-attachments.js';
import {
  appendTranscript,
  applyMicAvailability,
  VoiceInputController,
} from './voice-input.js';
import { canDownloadChatTrace, downloadChatTrace } from './chat-trace.js';

class App {
  private elements!: DOMElements;
  private uiComponents!: ReturnType<typeof createUIComponents>;
  private mcpPrompts: readonly McpPromptSummary[] = [];
  private mcpPromptLoadToken = 0;
  private pendingFiles: File[] = [];
  private voiceInput!: VoiceInputController;

  async initialize(): Promise<void> {
    try {
      this.elements = getDOMElements();
      this.uiComponents = createUIComponents(
        this.elements.chatList,
        this.elements.chatCount,
        this.elements.chatHistory
      );
      this.voiceInput = new VoiceInputController(
        () => this.elements.micButton,
        (transcript) => {
          this.elements.messageInput.value = appendTranscript(
            this.elements.messageInput.value,
            transcript
          );
          this.updateComposerState();
        },
        () => this.updateComposerState()
      );

      this.initializeTheme();
      this.attachEventListeners();
      this.initializeProposalBuilder();
      this.resetChatPanel();
      await this.loadUsers();
    } catch (error) {
      console.error('Failed to initialize app:', error);
    }
  }

  private initializeProposalBuilder(): void {
    if (!this.elements.proposalBuilder) {
      return;
    }
    new ProposalBuilder(this.elements.proposalBuilder, {
      getUserId: () => stateManager.getState().selectedUserId,
    });
  }

  private initializeTheme(): void {
    themeManager.initialize(
      this.elements.themeToggleButton,
      this.elements.themeToggleText
    );
  }

  private attachEventListeners(): void {
    this.elements.themeToggleButton?.addEventListener('click', () => {
      themeManager.toggle();
    });

    this.elements.userSelect.addEventListener('change', async (event) => {
      const target = event.target as HTMLSelectElement;
      const userId = target.value || null;

      chatService.stopStreaming();
      this.stopVoiceInput();
      this.clearPendingFiles();
      stateManager.setSelectedUserId(userId);
      this.elements.newChatButton.disabled = !userId;

      if (userId) {
        stateManager.resetChatState();
        this.prepareChatPanelForUser();
        await Promise.all([this.loadChats(userId), this.loadMcpPrompts(userId)]);
      } else {
        this.resetChatsView();
        this.resetChatPanel();
        this.clearMcpPromptChips();
      }
    });

    this.elements.chatTraceButton?.addEventListener('click', () => {
      void this.handleChatTraceDownload();
    });

    this.elements.newChatButton.addEventListener('click', () => {
      const state = stateManager.getState();
      if (!state.selectedUserId) {
        return;
      }
      this.beginNewChatSession();
    });

    this.elements.chatList.addEventListener('click', async (event) => {
      const card = (event.target as HTMLElement).closest('.chat-card') as HTMLElement;
      if (!card?.dataset.chatId) {
        return;
      }

      const state = stateManager.getState();
      const chat = state.chats.find((c) => c.chatId === card.dataset.chatId);
      if (chat) {
        chatService.stopStreaming();
        await this.selectExistingChat(chat);
      }
    });

    // Message form
    this.elements.messageForm.addEventListener('submit', async (event) => {
      event.preventDefault();
      await this.handleMessageSubmit();
    });

    // Message input
    this.elements.messageInput.addEventListener('keydown', (event) => {
      if (event.key === 'Enter' && !event.shiftKey) {
        event.preventDefault();
        this.elements.messageForm.requestSubmit();
      }
    });

    this.elements.messageInput.addEventListener('input', () => {
      this.updateComposerState();
    });

    this.elements.stopButton.addEventListener('click', () => {
      chatService.stopStreaming();
      this.updateComposerState();
    });

    this.elements.attachButton?.addEventListener('click', () => {
      this.elements.fileInput?.click();
    });

    this.elements.fileInput?.addEventListener('change', () => {
      const selected = Array.from(this.elements.fileInput?.files ?? []);
      this.addPendingFiles(selected);
      if (this.elements.fileInput) {
        this.elements.fileInput.value = '';
      }
    });

    this.elements.micButton?.addEventListener('click', () => {
      this.toggleVoiceInput();
    });

    this.setupVoiceInputAvailability();
  }

  private setupVoiceInputAvailability(): void {
    applyMicAvailability(this.elements.micButton);
  }

  private addPendingFiles(files: readonly File[]): void {
    this.pendingFiles = filterAcceptedAttachments(this.pendingFiles, files);
    this.renderAttachmentChips();
    this.updateComposerState();
  }

  private removePendingFile(index: number): void {
    this.pendingFiles.splice(index, 1);
    this.renderAttachmentChips();
    this.updateComposerState();
  }

  private clearPendingFiles(): void {
    this.pendingFiles = [];
    this.renderAttachmentChips();
  }

  private renderAttachmentChips(): void {
    renderAttachmentChips(this.elements.attachmentChips, this.pendingFiles, (index) => {
      this.removePendingFile(index);
    });
  }

  private toggleVoiceInput(): void {
    this.voiceInput.toggle();
  }

  private stopVoiceInput(): void {
    this.voiceInput?.stop();
  }

  private async loadUsers(): Promise<void> {
    this.uiComponents.setUserSelectLoading(this.elements.userSelect);

    try {
      await chatService.loadUsers();
      const state = stateManager.getState();
      this.uiComponents.populateUserSelect(this.elements.userSelect, state.users);
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Unknown error';
      this.uiComponents.setUserSelectError(this.elements.userSelect, message);
    }
  }

  private async loadChats(userId: string): Promise<void> {
    this.uiComponents.renderChatPlaceholder('Loading chats…');

    try {
      await chatService.loadChats(userId);
      const state = stateManager.getState();
      const activeChatId = state.isComposingNewChat ? null : state.selectedChatId;
      this.uiComponents.renderChats(state.chats, activeChatId);
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Unknown error';
      this.uiComponents.renderChatPlaceholder(`Failed to load chats: ${message}`);
    }
  }

  private resetChatsView(): void {
    stateManager.setChats([]);
    this.elements.chatCount.textContent = '0';
    this.uiComponents.renderChatPlaceholder('Choose a user to view their chats.');
  }

  private resetChatPanel(): void {
    chatService.stopStreaming();
    this.stopVoiceInput();
    this.clearPendingFiles();
    this.elements.chatPanelTitle.textContent = 'Select a user to get started';
    stateManager.setChatHistory(DRAFT_CHAT_KEY, []);
    stateManager.clearAllPendingAnimations();
    this.clearAllPendingToolCalls();
    this.clearAllSuggestions();
    this.clearAllCitations();
    this.clearAllCharts();
    this.clearMcpPromptChips();
    
    this.renderActiveChat('Choose a user, then start a new chat or open an existing one.');
    
    this.elements.messageInput.value = '';
    stateManager.setIsSending(false);
    stateManager.setIsComposingNewChat(false);
    this.updateComposerState();
  }

  private async loadMcpPrompts(userId: string): Promise<void> {
    const token = ++this.mcpPromptLoadToken;
    try {
      const prompts = await fetchMcpPrompts(userId);
      if (
        token !== this.mcpPromptLoadToken
        || stateManager.getState().selectedUserId !== userId
      ) {
        return;
      }
      this.mcpPrompts = prompts;
      this.renderMcpPromptChips();
    } catch (error) {
      if (
        token !== this.mcpPromptLoadToken
        || stateManager.getState().selectedUserId !== userId
      ) {
        return;
      }
      console.error('Failed to load MCP prompts:', error);
      this.clearMcpPromptChips();
    }
  }

  private clearMcpPromptChips(): void {
    this.mcpPromptLoadToken += 1;
    this.mcpPrompts = [];
    this.uiComponents.clearMcpPromptChips(this.elements.mcpPromptChips);
  }

  private renderMcpPromptChips(): void {
    const busy =
      !stateManager.getState().selectedUserId
      || stateManager.getState().isSending
      || this.hasAwaitingToolCall();
    this.uiComponents.renderMcpPromptChips(this.elements.mcpPromptChips, this.mcpPrompts, {
      disabled: busy,
      onSelect: (prompt) => {
        void this.handleMcpPromptClick(prompt);
      },
    });
  }

  private async handleMcpPromptClick(prompt: McpPromptSummary): Promise<void> {
    const userId = stateManager.getState().selectedUserId;
    if (!userId || stateManager.getState().isSending || this.hasAwaitingToolCall()) {
      return;
    }
    try {
      const rendered = await renderMcpPrompt(userId, prompt.name, defaultMcpPromptArguments(prompt));
      if (
        stateManager.getState().selectedUserId !== userId
        || stateManager.getState().isSending
        || this.hasAwaitingToolCall()
      ) {
        return;
      }
      const text = joinMcpPromptMessages(rendered.messages);
      if (!text) {
        return;
      }
      this.elements.messageInput.value = text;
      this.elements.messageInput.dispatchEvent(new Event('input', { bubbles: true }));
      focusElement(this.elements.messageInput);
    } catch (error) {
      console.error('Failed to render MCP prompt:', error);
    }
  }

  private prepareChatPanelForUser(): void {
    this.elements.chatPanelTitle.textContent = 'Pick a chat or start a new one';
    this.renderActiveChat('Type a message to start a new chat or pick one on the left.');
    this.updateComposerState();
  }

  private beginNewChatSession(): void {
    chatService.beginNewChatSession();
    this.stopVoiceInput();
    this.clearPendingFiles();
    
    this.elements.chatPanelTitle.textContent = 'New conversation';
    this.elements.messageInput.value = '';
    this.renderActiveChat('Say hello to begin the conversation.');
    
    this.updateComposerState();
    focusElement(this.elements.messageInput);
  }

  private async selectExistingChat(chat: { chatId: string; title: string | null }): Promise<void> {
    this.stopVoiceInput();
    stateManager.setSelectedChatId(chat.chatId);
    stateManager.setIsComposingNewChat(false);
    this.elements.chatPanelTitle.textContent = chat.title || 'Untitled chat';
    
    const cachedHistory = stateManager.getHistory(chat.chatId);
    if (cachedHistory.length) {
      this.renderActiveChat();
    } else {
      this.renderActiveChat('Loading chat history…');
    }
    
    this.updateComposerState();

    try {
      await chatService.selectExistingChat(chat.chatId);
      this.renderActiveChat('No messages yet. Start the conversation!');
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Unknown error';
      this.renderActiveChat(`Failed to load chat: ${message}`);
    } finally {
      focusElement(this.elements.messageInput);
    }
  }

  private async handleMessageSubmit(): Promise<void> {
    const question = this.elements.messageInput.value.trim();
    const files = [...this.pendingFiles];
    const state = stateManager.getState();

    if (
      (!question && files.length === 0) ||
      state.isSending ||
      this.hasAwaitingToolCall() ||
      !chatService.canSendMessages()
    ) {
      return;
    }

    this.stopVoiceInput();
    let historyKey = stateManager.getActiveHistoryKey();
    this.elements.messageInput.value = '';
    this.clearPendingFiles();
    
    let animationId: number | null = null;

    try {
      // Start the sendMessage process (this adds user message and placeholder to state immediately)
      const sendPromise = chatService.sendMessage(
        question,
        // onDelta
        () => {
          // Update historyKey in case it changed during streaming
          historyKey = stateManager.getActiveHistoryKey();
          this.renderActiveChat();
        },
        // onComplete
        async (chatId: string) => {
          // Update historyKey to the final chatId
          historyKey = chatId || stateManager.getActiveHistoryKey();
          if (animationId !== null) {
            stateManager.stopPendingAnimation(animationId.toString());
          }
          this.renderActiveChat();
          await chatService.refreshActiveChatMetadata();
          
          // Update chat title if we have a new chat
          const updatedState = stateManager.getState();
          if (updatedState.selectedChatId) {
            const activeChat = updatedState.chats.find(
              (chat) => chat.chatId === updatedState.selectedChatId
            );
            if (activeChat) {
              this.elements.chatPanelTitle.textContent = activeChat.title || 'Untitled chat';
            }
          }
        },
        files
      );

      // Show user message and placeholder immediately (they're now in state)
      this.renderActiveChat();
      this.updateComposerState();

      // Start animation for pending message
      const pendingState = stateManager.getState();
      const pendingId = pendingState.pendingAssistantByChatId[historyKey];
      if (pendingId) {
        animationId = this.uiComponents.startPendingStatusAnimation(pendingId);
        stateManager.startPendingAnimation(pendingId, animationId);
      }

      // Wait for the message to complete
      await sendPromise;

    } catch (error) {
      console.error('Failed to send message:', error);
    } finally {
      this.renderActiveChat();
      this.updateComposerState();
    }
  }

  private renderActiveChat(placeholder?: string): void {
    const key = stateManager.getActiveHistoryKey();
    const options: RenderOptions = {
      pendingToolCalls: stateManager.getPendingToolCalls(key),
      suggestions: stateManager.getSuggestions(key),
      citations: stateManager.getCitations(key),
      charts: stateManager.getCharts(key),
      isBusy: stateManager.getState().isSending,
      onDecision: (allow: boolean, message?: string) => {
        void this.handleToolDecision(allow, message);
      },
      onSuggestion: (suggestion: string) => {
        void this.handleSuggestion(suggestion);
      },
    };
    const history = stateManager.getHistory(key);
    if (placeholder !== undefined) {
      this.uiComponents.renderChatHistory(history, { ...options, placeholder });
      return;
    }
    this.uiComponents.renderChatHistory(history, options);
  }

  private async handleSuggestion(suggestion: string): Promise<void> {
    const trimmed = suggestion.trim();
    if (!trimmed || stateManager.getState().isSending || this.hasAwaitingToolCall()) {
      return;
    }
    this.elements.messageInput.value = trimmed;
    await this.handleMessageSubmit();
  }

  private async handleToolDecision(allow: boolean, message?: string): Promise<void> {
    try {
      const decision = chatService.decideToolCalls(allow, message);
      this.renderActiveChat();
      await decision;
    } catch (error) {
      console.error('Failed to decide tool calls:', error);
    }
    this.renderActiveChat();
    this.updateComposerState();
    await chatService.refreshActiveChatMetadata();
    this.renderChatListAndTitle();
  }

  private renderChatListAndTitle(): void {
    const state = stateManager.getState();
    const activeChatId = state.isComposingNewChat ? null : state.selectedChatId;
    this.uiComponents.renderChats(state.chats, activeChatId);
    if (!state.selectedChatId) {
      return;
    }
    const activeChat = state.chats.find((chat) => chat.chatId === state.selectedChatId);
    if (activeChat) {
      this.elements.chatPanelTitle.textContent = activeChat.title || 'Untitled chat';
    }
  }

  private hasAwaitingToolCall(): boolean {
    return stateManager.getPendingToolCalls().some((call) => call.requiresConfirmation);
  }

  private clearAllPendingToolCalls(): void {
    const pending = stateManager.getState().pendingToolCallsByChatId;
    Object.keys(pending).forEach((chatId) => {
      stateManager.clearPendingToolCalls(chatId);
    });
  }

  private clearAllSuggestions(): void {
    const suggestions = stateManager.getState().suggestionsByChatId;
    Object.keys(suggestions).forEach((chatId) => {
      stateManager.clearSuggestions(chatId);
    });
  }

  private clearAllCitations(): void {
    const citations = stateManager.getState().citationsByChatId;
    Object.keys(citations).forEach((chatId) => {
      stateManager.clearCitations(chatId);
    });
  }

  private clearAllCharts(): void {
    const charts = stateManager.getState().chartsByChatId;
    Object.keys(charts).forEach((chatId) => {
      stateManager.clearCharts(chatId);
    });
  }

  private updateComposerState(): void {
    const state = stateManager.getState();
    const canSend = chatService.canSendMessages() && !this.hasAwaitingToolCall();
    const hasAttachments = this.pendingFiles.length > 0;
    
    this.uiComponents.updateComposerState(
      this.elements.messageInput,
      this.elements.sendButton,
      canSend,
      state.isSending,
      this.elements.stopButton,
      chatService.isStreaming(),
      hasAttachments
    );

    const controlsEnabled = canSend && !state.isSending;
    if (this.elements.attachButton) {
      this.elements.attachButton.disabled = !controlsEnabled || this.pendingFiles.length >= MAX_CHAT_ATTACHMENTS;
    }
    if (this.elements.micButton && !this.elements.micButton.hidden) {
      this.elements.micButton.disabled = !controlsEnabled;
    }

    this.updateTraceButtonState();
    this.renderMcpPromptChips();
  }

  private updateTraceButtonState(): void {
    const button = this.elements.chatTraceButton;
    if (!button) {
      return;
    }
    button.disabled = !canDownloadChatTrace(stateManager.getState());
  }

  private async handleChatTraceDownload(): Promise<void> {
    const state = stateManager.getState();
    if (!canDownloadChatTrace(state)) {
      return;
    }
    const userId = state.selectedUserId;
    const chatId = state.selectedChatId;
    if (!userId || !chatId) {
      return;
    }

    const button = this.elements.chatTraceButton;
    if (button) {
      button.disabled = true;
    }

    try {
      const trace = await fetchChatTrace(chatId, userId);
      downloadChatTrace(chatId, trace);
    } catch (error) {
      const message = error instanceof ApiError ? error.message : 'Failed to load chat trace';
      console.error('Failed to download chat trace:', message, error);
      window.alert(`Failed to download chat trace: ${message}`);
    } finally {
      this.updateTraceButtonState();
    }
  }
}

// Initialize the application
const app = new App();
app.initialize().catch(console.error);