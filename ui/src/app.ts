import type { DOMElements, McpPromptSummary, RenderOptions } from './types.js';
import { getDOMElements, focusElement } from './dom.js';
import { createUIComponents, defaultMcpPromptArguments, joinMcpPromptMessages } from './ui-components.js';
import { chatService } from './chat-service.js';
import { stateManager } from './state.js';
import { themeManager } from './theme.js';
import { ProposalBuilder } from './proposal-builder.js';
import { CSS_CLASSES, DRAFT_CHAT_KEY, MAX_CHAT_ATTACHMENTS } from './constants.js';
import { ApiError, fetchChatTrace, fetchMcpPrompts, renderMcpPrompt } from './api.js';
import {
  describeRejectedAttachments,
  filterAcceptedAttachments,
  renderAttachmentChips,
} from './chat-attachments.js';
import {
  appendTranscript,
  applyMicAvailability,
  getSpeechRecognitionCtor,
  VoiceInputController,
} from './voice-input.js';
import { canDownloadChatTrace, downloadChatTrace } from './chat-trace.js';

class App {
  private elements!: DOMElements;
  private uiComponents!: ReturnType<typeof createUIComponents>;
  private mcpPrompts: readonly McpPromptSummary[] = [];
  private mcpPromptLoadToken = 0;
  private isRenderingMcpPrompt = false;
  private pendingFiles: File[] = [];
  private voiceInput!: VoiceInputController;
  private wasVoiceListening = false;
  private proposalBuilder: ProposalBuilder | null = null;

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
        () => {
          const isListening = this.voiceInput.isListening();
          if (isListening !== this.wasVoiceListening) {
            this.wasVoiceListening = isListening;
            this.announceLiveStatus(isListening ? 'Voice input started.' : 'Voice input stopped.');
          }
          this.updateComposerState();
        },
        getSpeechRecognitionCtor,
        (errorMessage) => {
          this.setChatNotice(errorMessage, 'error');
          this.announceLiveStatus(errorMessage);
        }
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
    this.proposalBuilder = new ProposalBuilder(this.elements.proposalBuilder, {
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
      this.proposalBuilder?.refresh();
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
      this.announceLiveStatus('Generation stopped.');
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

    this.elements.proposalDrawerToggle?.addEventListener('click', () => {
      const isOpen =
        this.elements.proposalBuilder?.classList.contains(CSS_CLASSES.proposalPanelOpen) ?? false;
      this.setProposalDrawerOpen(!isOpen);
    });

    this.elements.proposalDrawerBackdrop?.addEventListener('click', () => {
      this.setProposalDrawerOpen(false);
      focusElement(this.elements.proposalDrawerToggle);
    });

    this.elements.proposalBuilder?.addEventListener('click', (event) => {
      if ((event.target as HTMLElement).closest('#proposalDrawerClose')) {
        this.setProposalDrawerOpen(false);
        focusElement(this.elements.proposalDrawerToggle);
      }
    });

    document.addEventListener('keydown', (event) => {
      const panel = this.elements.proposalBuilder;
      const isDrawerOpen = panel?.classList.contains(CSS_CLASSES.proposalPanelOpen) ?? false;
      if (!isDrawerOpen || !panel) {
        if (event.key === 'Escape' && chatService.isStreaming()) {
          chatService.stopStreaming();
          this.announceLiveStatus('Generation stopped.');
          this.updateComposerState();
        }
        return;
      }
      if (event.key === 'Escape') {
        this.setProposalDrawerOpen(false);
        focusElement(this.elements.proposalDrawerToggle);
        return;
      }
      if (event.key === 'Tab') {
        const focusable = Array.from(
          panel.querySelectorAll<HTMLElement>(
            'a[href], summary, button:not(:disabled), input:not(:disabled), select:not(:disabled), textarea:not(:disabled), [tabindex]:not([tabindex="-1"])'
          )
        ).filter((el) => el.offsetParent !== null || el === document.activeElement);
        if (focusable.length === 0) {
          return;
        }
        const first = focusable[0]!;
        const last = focusable[focusable.length - 1]!;
        if (!panel.contains(document.activeElement)) {
          event.preventDefault();
          focusElement(first);
        } else if (event.shiftKey && document.activeElement === first) {
          event.preventDefault();
          focusElement(last);
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          focusElement(first);
        }
      }
    });

    if (typeof window.matchMedia === 'function') {
      const desktopQuery = window.matchMedia('(min-width: 1280px)');
      desktopQuery.addEventListener('change', (event) => {
        if (event.matches && this.elements.proposalBuilder?.classList.contains(CSS_CLASSES.proposalPanelOpen)) {
          this.setProposalDrawerOpen(false);
        }
      });
    }

    this.setupVoiceInputAvailability();
  }

  private setProposalDrawerOpen(open: boolean): void {
    const panel = this.elements.proposalBuilder;
    panel?.classList.toggle(CSS_CLASSES.proposalPanelOpen, open);
    this.elements.proposalDrawerToggle?.setAttribute('aria-expanded', String(open));
    if (this.elements.proposalDrawerBackdrop) {
      this.elements.proposalDrawerBackdrop.hidden = !open;
    }
    document.body.style.overflow = open ? 'hidden' : '';
    document.querySelector('.skip-link')?.toggleAttribute('inert', open);
    document.querySelector('.sidebar')?.toggleAttribute('inert', open);
    document.querySelector('.chat-panel')?.toggleAttribute('inert', open);
    if (panel) {
      if (open) {
        panel.setAttribute('role', 'dialog');
        panel.setAttribute('aria-modal', 'true');
        const closeBtn = panel.querySelector<HTMLElement>('#proposalDrawerClose');
        const faInput = panel.querySelector<HTMLElement>('#proposalFaId');
        focusElement(closeBtn ?? faInput);
      } else {
        panel.removeAttribute('role');
        panel.removeAttribute('aria-modal');
      }
    }
  }

  private setupVoiceInputAvailability(): void {
    applyMicAvailability(this.elements.micButton);
  }

  private addPendingFiles(files: readonly File[]): void {
    const rejected = describeRejectedAttachments(this.pendingFiles, files);
    this.pendingFiles = filterAcceptedAttachments(this.pendingFiles, files);
    if (rejected) {
      this.setChatNotice(rejected, 'error');
      this.announceLiveStatus(rejected);
    }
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
    if (this.elements.userLoadError) {
      this.elements.userLoadError.hidden = true;
      this.elements.userLoadError.textContent = '';
    }

    try {
      await chatService.loadUsers();
      const state = stateManager.getState();
      this.uiComponents.populateUserSelect(this.elements.userSelect, state.users);
    } catch (error) {
      const message = error instanceof Error ? error.message : 'Unknown error';
      this.uiComponents.setUserSelectError(this.elements.userSelect, message);
      if (this.elements.userLoadError) {
        this.elements.userLoadError.innerHTML = '';
        const text = document.createElement('span');
        text.textContent = `Could not load advisors (${message}).`;
        const retry = document.createElement('button');
        retry.type = 'button';
        retry.className = 'button button--secondary inline-alert__retry';
        retry.textContent = 'Retry';
        retry.addEventListener('click', () => {
          void this.loadUsers();
        });
        this.elements.userLoadError.appendChild(text);
        this.elements.userLoadError.appendChild(retry);
        this.elements.userLoadError.hidden = false;
      }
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
      this.uiComponents.renderChatPlaceholder(`Failed to load chats: ${message}`, () => {
        void this.loadChats(userId);
      });
    }
  }

  private resetChatsView(): void {
    stateManager.setChats([]);
    this.elements.chatCount.textContent = '0';
    this.uiComponents.renderChatPlaceholder('Choose an advisor to view their chats.');
  }

  private resetChatPanel(): void {
    chatService.stopStreaming();
    this.stopVoiceInput();
    this.clearPendingFiles();
    this.elements.chatPanelTitle.textContent = 'Select an advisor to get started';
    stateManager.setChatHistory(DRAFT_CHAT_KEY, []);
    stateManager.clearAllPendingAnimations();
    this.clearAllPendingToolCalls();
    this.clearAllSuggestions();
    this.clearAllCitations();
    this.clearAllCharts();
    this.clearMcpPromptChips();
    
    this.renderActiveChat('Choose an advisor, then start a new chat or open an existing one.');
    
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
      || this.hasAwaitingToolCall()
      || this.isRenderingMcpPrompt;
    this.uiComponents.renderMcpPromptChips(this.elements.mcpPromptChips, this.mcpPrompts, {
      disabled: busy,
      onSelect: (prompt) => {
        void this.handleMcpPromptClick(prompt);
      },
    });
  }

  private async handleMcpPromptClick(prompt: McpPromptSummary): Promise<void> {
    const userId = stateManager.getState().selectedUserId;
    if (
      !userId
      || stateManager.getState().isSending
      || this.hasAwaitingToolCall()
      || this.isRenderingMcpPrompt
    ) {
      return;
    }
    this.isRenderingMcpPrompt = true;
    this.renderMcpPromptChips();
    try {
      if (!chatService.canSendMessages()) {
        this.beginNewChatSession();
      }
      const builderState = this.proposalBuilder?.getState();
      const args = defaultMcpPromptArguments(prompt, {
        faId: builderState?.faId ?? null,
        clientName: builderState?.client?.name ?? null,
        investmentAmount: builderState?.amountText ?? null,
      });
      const rendered = await renderMcpPrompt(userId, prompt.name, args);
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
      const existing = this.elements.messageInput.value.trim();
      this.elements.messageInput.value = existing ? `${existing}\n\n${text}` : text;
      this.elements.messageInput.dispatchEvent(new Event('input', { bubbles: true }));
      const argPairs = Object.entries(args);
      if (argPairs.length > 0) {
        const summary = argPairs.map(([key, value]) => `${key}=${value}`).join(', ');
        this.setChatNotice(`Inserted sample prompt (${summary}). Edit before sending.`, 'info');
      }
      focusElement(this.elements.messageInput);
    } catch (error) {
      console.error('Failed to render MCP prompt:', error);
      this.setChatNotice('Failed to render MCP prompt.');
    } finally {
      this.isRenderingMcpPrompt = false;
      this.renderMcpPromptChips();
    }
  }

  private prepareChatPanelForUser(): void {
    this.beginNewChatSession();
  }

  private beginNewChatSession(): void {
    chatService.beginNewChatSession();
    this.stopVoiceInput();
    this.clearPendingFiles();
    this.setChatNotice(null);
    this.uiComponents.renderChats(stateManager.getState().chats, null);
    
    this.elements.chatPanelTitle.textContent = 'New conversation';
    this.elements.messageInput.value = '';
    this.renderActiveChat('Say hello to begin the conversation.');
    
    this.updateComposerState();
    focusElement(this.elements.messageInput);
  }

  private async selectExistingChat(chat: { chatId: string; title: string | null }): Promise<void> {
    this.stopVoiceInput();
    this.setChatNotice(null);
    stateManager.setSelectedChatId(chat.chatId);
    stateManager.setIsComposingNewChat(false);
    this.uiComponents.renderChats(stateManager.getState().chats, chat.chatId);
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
      this.setChatNotice(`Failed to load chat: ${message}`, 'error', () => {
        void this.selectExistingChat(chat);
      });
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
    this.setChatNotice(null);
    let historyKey = stateManager.getActiveHistoryKey();
    this.elements.messageInput.value = '';
    this.clearPendingFiles();
    
    let animationId: number | null = null;

    this.announceLiveStatus('Assistant is responding.');
    try {
      // Start the sendMessage process (this adds user message and placeholder to state immediately)
      const sendPromise = chatService.sendMessage(
        question,
        // onDelta
        () => {
          // Update historyKey in case it changed during streaming
          historyKey = stateManager.getActiveHistoryKey();
          const activePendingId = stateManager.getState().pendingAssistantByChatId[historyKey];
          const pendingMessage = activePendingId
            ? stateManager.getHistory(historyKey).find((m) => m.id === activePendingId)
            : undefined;
          if (
            pendingMessage &&
            this.uiComponents.updateStreamingMessage(
              pendingMessage.id,
              pendingMessage.content,
              pendingMessage.toolEvents
            )
          ) {
            return;
          }
          this.renderActiveChat();
        },
        // onComplete
        async (chatId: string) => {
          // Update historyKey to the final chatId
          historyKey = chatId || stateManager.getActiveHistoryKey();
          if (animationId !== null) {
            stateManager.stopPendingAnimation(animationId.toString());
          }
          if (this.hasAwaitingToolCall()) {
            this.announceLiveStatus('Approval required before saving. Review the pending action.');
          } else {
            this.announceLiveStatus('Assistant response complete.');
          }
          this.renderActiveChat();
          if (this.hasAwaitingToolCall()) {
            focusElement(
              this.elements.chatHistory.querySelector<HTMLElement>('.tool-confirmation h3')
            );
          }
          await chatService.refreshActiveChatMetadata();
          
          // Update chat title and active sidebar highlight
          const updatedState = stateManager.getState();
          this.uiComponents.renderChats(updatedState.chats, updatedState.selectedChatId);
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
      if (this.elements.messageInput.value.trim() === '' && question) {
        this.elements.messageInput.value = question;
      }
      if (this.pendingFiles.length === 0 && files.length > 0) {
        this.pendingFiles = [...files];
        this.renderAttachmentChips();
      }
      this.setChatNotice('Could not send message. Your draft was restored.', 'error');
      this.announceLiveStatus('Failed to send message. Draft restored.');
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
    if (this.hasAwaitingToolCall()) {
      focusElement(this.elements.chatHistory.querySelector<HTMLElement>('.tool-confirmation h3'));
    } else {
      focusElement(this.elements.messageInput);
    }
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
    const awaitingTool = this.hasAwaitingToolCall();
    const canSend = chatService.canSendMessages() && !awaitingTool;
    const hasAttachments = this.pendingFiles.length > 0;
    const pendingNotice = 'Approve or deny the pending action above to continue chatting.';
    if (awaitingTool) {
      this.setChatNotice(pendingNotice, 'info');
    } else if (this.elements.chatNotice?.textContent === pendingNotice) {
      this.setChatNotice(null);
    }
    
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
      this.setChatNotice(`Failed to download chat trace: ${message}`);
    } finally {
      this.updateTraceButtonState();
    }
  }

  private setChatNotice(
    message: string | null,
    variant: 'info' | 'error' = 'error',
    onRetry?: () => void
  ): void {
    const notice = this.elements.chatNotice;
    if (!notice) {
      return;
    }
    notice.classList.toggle('inline-alert--info', variant === 'info' && Boolean(message));
    notice.classList.toggle('inline-alert--error', variant === 'error' && Boolean(message));
    const isError = Boolean(message) && variant === 'error';
    notice.setAttribute('role', isError ? 'alert' : 'status');
    notice.setAttribute('aria-live', isError ? 'assertive' : 'polite');
    notice.replaceChildren();
    if (message) {
      const text = document.createElement('span');
      text.textContent = message;
      notice.appendChild(text);
      if (onRetry || isError) {
        const actions = document.createElement('span');
        actions.className = 'inline-alert__actions';
        if (onRetry) {
          const retry = document.createElement('button');
          retry.type = 'button';
          retry.className = 'button button--secondary inline-alert__retry';
          retry.textContent = 'Retry';
          retry.addEventListener('click', onRetry);
          actions.appendChild(retry);
        }
        if (isError) {
          const dismiss = document.createElement('button');
          dismiss.type = 'button';
          dismiss.className = 'button button--secondary inline-alert__retry';
          dismiss.textContent = '×';
          dismiss.setAttribute('aria-label', 'Dismiss notice');
          dismiss.addEventListener('click', () => {
            this.setChatNotice(null);
          });
          actions.appendChild(dismiss);
        }
        notice.appendChild(actions);
      }
      notice.hidden = false;
    } else {
      notice.hidden = true;
    }
  }

  private announceLiveStatus(message: string): void {
    const live = this.elements.chatLiveStatus;
    if (!live) {
      return;
    }
    live.textContent = '';
    queueMicrotask(() => {
      if (this.elements.chatLiveStatus === live) {
        live.textContent = message;
      }
    });
  }
}

// Initialize the application
const app = new App();
app.initialize().catch(console.error);