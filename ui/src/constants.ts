export const DEFAULT_ASSISTANT_BASE_URL = 'http://localhost:8081/proposal-assistant-service';
export const DEFAULT_MCP_BASE_URL = 'http://localhost:8082';

export const DRAFT_CHAT_KEY = '__draft';
export const MAX_HISTORY_MESSAGES = 40;
export const THEME_STORAGE_KEY = 'finance-proposal-theme';
export const MAX_CHAT_ATTACHMENTS = 3;
export const CHAT_ATTACHMENT_ACCEPT = 'image/png,image/jpeg,image/webp,application/pdf';

export const ANIMATION_INTERVAL_MS = 400;
export const PENDING_DOTS_MAX = 3;

export const DOM_SELECTORS = {
  userSelect: '#userSelect',
  chatList: '#chatList',
  chatCount: '#chatCount',
  newChatButton: '#newChat',
  chatPanelTitle: '#chatPanelTitle',
  chatTraceButton: '#chatTraceButton',
  chatHistory: '#chatHistory',
  messageForm: '#messageForm',
  messageInput: '#messageInput',
  sendButton: '#sendMessage',
  stopButton: '#stopMessage',
  attachButton: '#attachMessage',
  micButton: '#micMessage',
  fileInput: '#messageFileInput',
  attachmentChips: '#messageAttachments',
  themeToggleButton: '#themeToggle',
  themeToggleText: '#themeToggleText',
  proposalBuilder: '#proposalBuilder',
  proposalDrawerToggle: '#proposalDrawerToggle',
  proposalDrawerBackdrop: '#proposalDrawerBackdrop',
  mcpPromptChips: '#mcpPromptChips',
  userLoadError: '#userLoadError',
  chatNotice: '#chatNotice',
  chatLiveStatus: '#chatLiveStatus'
} as const;

export const CSS_CLASSES = {
  chatCard: 'chat-card',
  chatCardActive: 'chat-card--active',
  chatBubble: 'chat-bubble',
  chatBubbleRole: 'chat-bubble__role',
  chatBubbleText: 'chat-bubble__text',
  chatBubbleTimestamp: 'chat-bubble__timestamp',
  chatBubbleInlineStatus: 'chat-bubble__inline-status',
  chatBubbleInlineStatusText: 'chat-bubble__inline-status-text',
  emptyState: 'empty-state',
  emptyStateLight: 'empty-state--light',
  themeDark: 'theme-dark',
  toolConfirmation: 'tool-confirmation',
  toolConfirmationName: 'tool-confirmation__name',
  toolConfirmationArguments: 'tool-confirmation__arguments',
  toolConfirmationActions: 'tool-confirmation__actions',
  toolConfirmationAllow: 'tool-confirmation__allow',
  toolConfirmationDeny: 'tool-confirmation__deny',
  toolConfirmationNote: 'tool-confirmation__note',
  suggestionChips: 'suggestion-chips',
  suggestionChip: 'suggestion-chip',
  citationChips: 'citation-chips',
  citationChip: 'citation-chip',
  citationChipTitle: 'citation-chip__title',
  citationChipSnippet: 'citation-chip__snippet',
  chartBlocks: 'chart-blocks',
  chartBlock: 'chart-block',
  chartBlockTitle: 'chart-block__title',
  chartBlockSvg: 'chart-block__svg',
  chartBlockDonut: 'chart-block__donut',
  chartBlockLegend: 'chart-block__legend',
  chartBlockLegendItem: 'chart-block__legend-item',
  chartBlockLegendSwatch: 'chart-block__legend-swatch',
  chartBlockLegendLabel: 'chart-block__legend-label',
  chartBlockLegendValue: 'chart-block__legend-value',
  chartBlockBars: 'chart-block__bars',
  chartBlockBarRow: 'chart-block__bar-row',
  chartBlockBarLabel: 'chart-block__bar-label',
  chartBlockBarTrack: 'chart-block__bar-track',
  chartBlockBarFill: 'chart-block__bar-fill',
  chartBlockBarValue: 'chart-block__bar-value',
  mcpPromptChips: 'mcp-prompt-chips',
  mcpPromptChip: 'mcp-prompt-chip',
  attachmentChips: 'attachment-chips',
  attachmentChip: 'attachment-chip',
  attachmentChipRemove: 'attachment-chip__remove',
  micActive: 'button--mic-active',
  proposalPanelOpen: 'proposal-panel--open'
} as const;