export interface User {
  readonly userId: string;
  readonly name: string;
}

export interface Chat {
  readonly chatId: string;
  readonly title: string | null;
  readonly createdAt: string;
}

export interface Message {
  readonly id: string;
  readonly role: MessageRole;
  readonly content: string;
  readonly timestamp: string | null;
  readonly status: MessageStatus;
  readonly toolEvents?: readonly ToolStreamEvent[];
}

export type MessageRole = 'assistant' | 'user' | 'system' | 'tool';
export type MessageStatus = 'complete' | 'pending' | 'streaming';

export interface ChatHistoryResponse {
  readonly role: string;
  readonly content: string;
  readonly timestamp: string;
}

export interface PendingToolCall {
  readonly key: string;
  readonly name: string;
  readonly arguments: string | null;
  readonly requiresConfirmation: boolean;
}

export interface ToolStreamEvent {
  readonly phase: 'started' | 'finished' | string;
  readonly name: string;
  readonly durationMs?: number | null;
}

export interface RagCitation {
  readonly id: string;
  readonly title?: string | null;
  readonly snippet?: string | null;
}

export interface ChartSegment {
  readonly label: string;
  readonly value: number;
  readonly color?: string | null;
}

export interface ChartBlock {
  readonly type: 'bar' | 'donut' | string;
  readonly title?: string | null;
  readonly segments: readonly ChartSegment[];
}

export interface StreamEvent {
  readonly chatId: string;
  readonly delta?: string;
  readonly done: boolean;
  readonly answer?: string | null;
  readonly error?: string;
  readonly pendingToolCalls?: readonly PendingToolCall[] | null;
  readonly suggestions?: readonly string[] | null;
  readonly citations?: readonly RagCitation[] | null;
  readonly charts?: readonly ChartBlock[] | null;
  readonly toolEvent?: ToolStreamEvent | null;
}

export interface AskResponse {
  readonly chatId: string;
  readonly answer?: string | null;
  readonly pendingToolCalls?: readonly PendingToolCall[] | null;
  readonly suggestions?: readonly string[] | null;
  readonly citations?: readonly RagCitation[] | null;
  readonly charts?: readonly ChartBlock[] | null;
}

export interface ProposalDraftResponse {
  readonly faId?: string | null;
  readonly clientId?: string | null;
  readonly clientName?: string | null;
  readonly accountIds?: readonly string[] | null;
  readonly riskId?: string | null;
  readonly riskName?: string | null;
  readonly modelId?: string | null;
  readonly currency?: string | null;
  readonly amount?: number | null;
  readonly rationale?: string | null;
}

export interface ProposalCritiqueRequest {
  readonly faId?: string | null;
  readonly clientId?: string | null;
  readonly clientName?: string | null;
  readonly accountIds?: readonly string[] | null;
  readonly riskId?: string | null;
  readonly riskName?: string | null;
  readonly modelId?: string | null;
  readonly currency?: string | null;
  readonly amount?: number | null;
  readonly note?: string | null;
}

export interface ProposalCritiqueResponse {
  readonly strengths?: readonly string[] | null;
  readonly risks?: readonly string[] | null;
  readonly clientQuestions?: readonly string[] | null;
}

export interface ProposalRationaleRequest {
  readonly faId?: string | null;
  readonly clientId?: string | null;
  readonly clientName?: string | null;
  readonly accountIds?: readonly string[] | null;
  readonly riskId?: string | null;
  readonly riskName?: string | null;
  readonly modelId?: string | null;
  readonly currency?: string | null;
  readonly amount?: number | null;
  readonly note?: string | null;
}

export interface ProposalRationaleResponse {
  readonly rationale: string;
  readonly evaluationStatus: string;
  readonly feedback?: string | null;
  readonly revised: boolean;
}

export interface ToolCallDecisionInput {
  readonly key: string;
  readonly allow: boolean;
  readonly message?: string | null;
}

export interface AppState {
  readonly users: readonly User[];
  readonly chats: readonly Chat[];
  readonly selectedUserId: string | null;
  readonly selectedChatId: string | null;
  readonly historyByChatId: Record<string, Message[]>;
  readonly isSending: boolean;
  readonly isComposingNewChat: boolean;
  readonly pendingAssistantByChatId: Record<string, string>;
  readonly pendingAssistantIntervals: Record<string, number>;
  readonly pendingToolCallsByChatId: Record<string, readonly PendingToolCall[]>;
  readonly suggestionsByChatId: Record<string, readonly string[]>;
  readonly citationsByChatId: Record<string, readonly RagCitation[]>;
  readonly chartsByChatId: Record<string, readonly ChartBlock[]>;
}

export enum Theme {
  AUTO = 'auto',
  DAY = 'day',
  NIGHT = 'night'
}

export interface UIConfig {
  readonly assistantBaseUrl?: string;
  readonly mcpBaseUrl?: string;
}

export interface ClientPayload {
  readonly id: string;
  readonly name: string;
}

export interface AccountPayload {
  readonly id: string;
  readonly status: string;
}

export interface RiskPayload {
  readonly id: string;
  readonly name: string;
}

export interface SecurityPayload {
  readonly id: string;
  readonly ticker: string;
  readonly cusip: string;
  readonly isin: string;
}

export interface ModelPayload {
  readonly id: string;
  readonly securities: readonly SecurityPayload[];
}

export interface AmountPayload {
  readonly currency: string;
  readonly value: number;
}

export interface CreateProposalPayload {
  readonly client: ClientPayload;
  readonly accounts: readonly AccountPayload[];
  readonly risk: RiskPayload;
  readonly securities: readonly SecurityPayload[];
  readonly amount: AmountPayload;
}

export interface ProposalPayload {
  readonly id: string;
  readonly status: string;
  readonly client: ClientPayload;
  readonly accounts: readonly AccountPayload[];
  readonly risk: RiskPayload;
  readonly securities: readonly SecurityPayload[];
  readonly amount: AmountPayload;
}

export interface McpPromptArgument {
  readonly name: string;
  readonly description?: string | null;
  readonly required: boolean;
}

export interface McpPromptSummary {
  readonly name: string;
  readonly description?: string | null;
  readonly arguments: readonly McpPromptArgument[];
}

export interface McpPromptRenderResponse {
  readonly name: string;
  readonly description?: string | null;
  readonly messages: readonly string[];
}

export interface ChatTraceEvent {
  readonly seq: number;
  readonly id: string;
  readonly timestamp: string;
  readonly eventType: string;
  readonly messageType?: string | null;
  readonly messageContent?: string | null;
  readonly payload: unknown;
  readonly synthetic: boolean;
  readonly metadata: unknown;
}

export interface ChatTraceResponse {
  readonly chatId: string;
  readonly events: readonly ChatTraceEvent[];
}

export interface DOMElements {
  readonly userSelect: HTMLSelectElement;
  readonly chatList: HTMLElement;
  readonly chatCount: HTMLElement;
  readonly newChatButton: HTMLButtonElement;
  readonly chatPanelTitle: HTMLElement;
  readonly chatTraceButton: HTMLButtonElement | null;
  readonly chatHistory: HTMLElement;
  readonly messageForm: HTMLFormElement;
  readonly messageInput: HTMLTextAreaElement;
  readonly sendButton: HTMLButtonElement;
  readonly stopButton: HTMLButtonElement;
  readonly attachButton: HTMLButtonElement | null;
  readonly micButton: HTMLButtonElement | null;
  readonly fileInput: HTMLInputElement | null;
  readonly attachmentChips: HTMLElement | null;
  readonly themeToggleButton: HTMLButtonElement | null;
  readonly themeToggleText: HTMLElement | null;
  readonly proposalBuilder: HTMLElement | null;
  readonly proposalDrawerToggle: HTMLButtonElement | null;
  readonly proposalDrawerBackdrop: HTMLElement | null;
  readonly mcpPromptChips: HTMLElement | null;
  readonly userLoadError: HTMLElement | null;
  readonly chatNotice: HTMLElement | null;
  readonly chatLiveStatus: HTMLElement | null;
}

export interface RenderOptions {
  readonly placeholder?: string;
  readonly pendingToolCalls?: readonly PendingToolCall[];
  readonly suggestions?: readonly string[];
  readonly citations?: readonly RagCitation[];
  readonly charts?: readonly ChartBlock[];
  readonly onDecision?: (allow: boolean, message?: string) => void;
  readonly onSuggestion?: (suggestion: string) => void;
  readonly isBusy?: boolean;
}

export interface ThemeOptions {
  readonly skipPersist?: boolean;
}

export interface MessageOverrides {
  readonly status?: MessageStatus;
  readonly timestamp?: string | null;
}