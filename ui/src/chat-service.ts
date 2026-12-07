import type { Message, PendingToolCall, ToolCallDecisionInput, ToolStreamEvent } from './types.js';
import {
  ApiError,
  fetchUsers,
  fetchChats,
  fetchChatHistory,
  isAbortError,
  postToolCallDecisions,
  streamAssistantResponse,
  streamMultimodalAssistantResponse,
} from './api.js';
import { stateManager } from './state.js';
import { normalizeRole } from './utils.js';
import { DRAFT_CHAT_KEY } from './constants.js';

export class ChatService {
  private activeAbort: AbortController | null = null;

  async loadUsers(): Promise<void> {
    try {
      const users = await fetchUsers();
      stateManager.setUsers(users);
    } catch (error) {
      console.error('Failed to load users:', error);
      throw error;
    }
  }

  async loadChats(userId: string): Promise<void> {
    try {
      const chats = await fetchChats(userId);
      stateManager.setChats(chats);
    } catch (error) {
      console.error('Failed to load chats:', error);
      throw error;
    }
  }

  async loadChatHistory(chatId: string, userId: string): Promise<void> {
    try {
      const history = await fetchChatHistory(chatId, userId);
      const messages: Message[] = history.map((message, index) => ({
        id: `${chatId}-${index}`,
        role: normalizeRole(message.role),
        content: message.content,
        timestamp: message.timestamp,
        status: 'complete',
      }));
      
      stateManager.setChatHistory(chatId, messages);
    } catch (error) {
      console.error('Failed to load chat history:', error);
      throw error;
    }
  }

  stopStreaming(): boolean {
    if (!this.activeAbort) {
      return false;
    }
    this.activeAbort.abort();
    return true;
  }

  isStreaming(): boolean {
    return this.activeAbort !== null;
  }

  async sendMessage(
    question: string,
    onDelta?: (content: string) => void,
    onComplete?: (chatId: string, answer: string) => void,
    files: readonly File[] = []
  ): Promise<void> {
    const state = stateManager.getState();
    
    if (!state.selectedUserId) {
      throw new Error('No user selected');
    }

    const historyKey = stateManager.getActiveHistoryKey();
    const displayQuestion = formatUserMessageWithFiles(question, files);
    
    stateManager.addMessageToHistory('user', displayQuestion, historyKey);
    
    stateManager.addAssistantPlaceholder(historyKey);
    stateManager.clearSuggestions(historyKey);
    stateManager.clearCitations(historyKey);
    stateManager.clearCharts(historyKey);
    
    stateManager.setIsSending(true);

    const abortController = new AbortController();
    this.activeAbort = abortController;
    
    let aggregatedAnswer = '';
    let currentHistoryKey = historyKey;

    try {
      const streamOptions = {
        question,
        userId: state.selectedUserId,
        ...(state.selectedChatId && { chatId: state.selectedChatId }),
        signal: abortController.signal,
      };
      const stream = files.length > 0
        ? streamMultimodalAssistantResponse({ ...streamOptions, files })
        : streamAssistantResponse(streamOptions);

      for await (const event of stream) {
        const { chatId, delta, done, answer, error } = event;

        if (error) {
          throw new ApiError(error);
        }

        if (chatId && chatId !== currentHistoryKey) {
          currentHistoryKey = stateManager.ensureChatSelection(chatId, currentHistoryKey);
        }

        if (event.toolEvent) {
          const statusText = formatToolProgress(event.toolEvent, aggregatedAnswer);
          stateManager.updateAssistantPlaceholderContent(currentHistoryKey, statusText);
          onDelta?.(statusText);
        }

        if (typeof delta === 'string' && delta.length > 0) {
          aggregatedAnswer += delta;
          stateManager.updateAssistantPlaceholderContent(currentHistoryKey, aggregatedAnswer);
          onDelta?.(aggregatedAnswer);
        }

        if (done) {
          const finalAnswer = answer ?? aggregatedAnswer;
          const resolvedChatId = chatId ?? state.selectedChatId ?? currentHistoryKey;
          if (event.pendingToolCalls?.length) {
            if (finalAnswer.trim().length > 0) {
              stateManager.resolveAssistantPlaceholder(currentHistoryKey, finalAnswer);
            } else {
              stateManager.clearAssistantPlaceholder(currentHistoryKey);
            }
            stateManager.setPendingToolCalls(resolvedChatId, event.pendingToolCalls);
            stateManager.clearSuggestions(resolvedChatId);
            stateManager.clearCitations(resolvedChatId);
            stateManager.clearCharts(resolvedChatId);
          } else {
            stateManager.resolveAssistantPlaceholder(currentHistoryKey, finalAnswer);
            stateManager.setSuggestions(resolvedChatId, event.suggestions ?? null);
            stateManager.setCitations(resolvedChatId, event.citations ?? null);
            stateManager.setCharts(resolvedChatId, event.charts ?? null);
          }
          stateManager.setIsSending(false);
          onComplete?.(resolvedChatId, finalAnswer);
          return;
        }
      }
    } catch (error) {
      if (isAbortError(error) || abortController.signal.aborted) {
        const resolvedChatId = stateManager.getState().selectedChatId ?? currentHistoryKey;
        if (aggregatedAnswer.trim().length > 0) {
          stateManager.resolveAssistantPlaceholder(currentHistoryKey, aggregatedAnswer);
        } else {
          stateManager.clearAssistantPlaceholder(currentHistoryKey);
          stateManager.addMessageToHistory('system', 'Generation stopped.', currentHistoryKey);
        }
        stateManager.setIsSending(false);
        onComplete?.(resolvedChatId, aggregatedAnswer);
        return;
      }

      console.error('Stream error:', error);
      stateManager.clearAssistantPlaceholder(currentHistoryKey);
      
      const errorMessage = error instanceof ApiError 
        ? error.message 
        : 'Failed to send message';
      
      stateManager.addMessageToHistory('system', `Failed to send message: ${errorMessage}`, currentHistoryKey);
      throw error;
    } finally {
      if (this.activeAbort === abortController) {
        this.activeAbort = null;
      }
      stateManager.setIsSending(false);
    }
  }

  beginNewChatSession(): void {
    this.stopStreaming();
    const state = stateManager.getState();
    
    if (!state.selectedUserId) {
      return;
    }

    stateManager.setSelectedChatId(null);
    stateManager.setIsComposingNewChat(true);
    
    stateManager.setChatHistory(DRAFT_CHAT_KEY, []);
    stateManager.clearSuggestions(DRAFT_CHAT_KEY);
    stateManager.clearCitations(DRAFT_CHAT_KEY);
    stateManager.clearCharts(DRAFT_CHAT_KEY);
    
    const pendingId = state.pendingAssistantByChatId[DRAFT_CHAT_KEY];
    if (pendingId) {
      stateManager.stopPendingAnimation(pendingId);
      stateManager.clearAssistantPlaceholder(DRAFT_CHAT_KEY);
    }
  }

  async selectExistingChat(chatId: string): Promise<void> {
    const state = stateManager.getState();
    
    if (!state.selectedUserId) {
      throw new Error('No user selected');
    }

    stateManager.setSelectedChatId(chatId);
    stateManager.setIsComposingNewChat(false);

    const cachedHistory = stateManager.getHistory(chatId);
    if (cachedHistory.length === 0) {
      await this.loadChatHistory(chatId, state.selectedUserId);
    }
  }

  async decideToolCalls(allow: boolean, message?: string): Promise<void> {
    const state = stateManager.getState();
    if (state.isSending) {
      return;
    }

    const userId = state.selectedUserId;
    const chatId = state.selectedChatId;
    if (!userId || !chatId) {
      throw new Error('No active chat');
    }

    const decisions = stateManager.getPendingToolCalls(chatId)
      .filter((call) => call.requiresConfirmation)
      .map((call) => toToolCallDecision(call, allow, message));

    if (decisions.length === 0) {
      return;
    }

    stateManager.setIsSending(true);
    try {
      const response = await postToolCallDecisions(userId, { chatId, decisions });
      if (stateManager.getState().selectedUserId !== userId) {
        return;
      }
      if (response.pendingToolCalls?.length) {
        stateManager.setPendingToolCalls(chatId, response.pendingToolCalls);
        stateManager.clearSuggestions(chatId);
        stateManager.clearCitations(chatId);
        stateManager.clearCharts(chatId);
      } else {
        stateManager.clearPendingToolCalls(chatId);
        stateManager.setSuggestions(chatId, response.suggestions ?? null);
        stateManager.setCitations(chatId, response.citations ?? null);
        stateManager.setCharts(chatId, response.charts ?? null);
      }
      const answerText = response.answer;
      if (answerText?.trim()) {
        stateManager.addMessageToHistory('assistant', answerText, chatId);
      }
    } catch (error) {
      const sameAdvisor = stateManager.getState().selectedUserId === userId;
      if (error instanceof ApiError && error.status === 404) {
        if (sameAdvisor) {
          stateManager.clearPendingToolCalls(chatId);
          stateManager.addMessageToHistory('system', 'The pending confirmation expired.', chatId);
        }
        return;
      }
      if (sameAdvisor) {
        const message = error instanceof Error ? error.message : 'Request failed';
        stateManager.addMessageToHistory('system', `Failed to confirm the tool call: ${message}`, chatId);
      }
      throw error;
    } finally {
      stateManager.setIsSending(false);
    }
  }

  canSendMessages(): boolean {
    const state = stateManager.getState();
    return Boolean(state.selectedUserId && (state.selectedChatId || state.isComposingNewChat));
  }

  async refreshActiveChatMetadata(): Promise<void> {
    const state = stateManager.getState();
    
    if (!state.selectedUserId || !state.selectedChatId) {
      return;
    }

    try {
      await this.loadChats(state.selectedUserId);
    } catch (error) {
      console.error('Failed to refresh chat metadata:', error);
    }
  }
}

export const chatService = new ChatService();

function toToolCallDecision(
  call: PendingToolCall,
  allow: boolean,
  message: string | undefined
): ToolCallDecisionInput {
  if (message === undefined) {
    return { key: call.key, allow };
  }
  return { key: call.key, allow, message };
}

function formatToolProgress(toolEvent: ToolStreamEvent, aggregatedAnswer: string): string {
  const prefix = aggregatedAnswer.trim().length > 0 ? `${aggregatedAnswer}\n\n` : '';
  if (toolEvent.phase === 'finished') {
    const duration =
      typeof toolEvent.durationMs === 'number' ? ` (${toolEvent.durationMs} ms)` : '';
    return `${prefix}Finished \`${toolEvent.name}\`${duration}`;
  }
  return `${prefix}Calling \`${toolEvent.name}\`…`;
}

function formatUserMessageWithFiles(question: string, files: readonly File[]): string {
  const trimmed = question.trim();
  if (!files.length) {
    return trimmed;
  }
  const labels = files.map((file) => `[file: ${file.name}]`).join(' ');
  return trimmed ? `${trimmed}\n${labels}` : labels;
}
