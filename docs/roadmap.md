# Finance Proposal Assistant Roadmap

**Date:** 2026-12-02

This file holds all plans for the assistant:

- **Part 1** — backlog of Spring AI and MCP features (packages P00–P09).
- **Part 2** — spec and implementation plan for each package in work.

---

## Part 1. Spring AI and MCP feature backlog

**Status:** P00–P09 are `DONE`.  
**Scope:** Pet project to explore **Spring Boot 4.2**, **Spring AI 2.1**, and **MCP (Streamable HTTP)**.

### Pet-project principles (no overengineering)

1. **Prioritize AI and Spring AI learning value.** Build features that exercise Spring AI APIs (`ChatClient.entity()`, `Advisor` chains, Modular RAG, Multimodal `Media`, `Evaluator`, Micrometer `gen_ai.*`, and MCP annotations). Skip enterprise banking CRUD.
2. **Store domain data in the existing PostgreSQL instance.** Use Spring Data JDBC and Liquibase (with CSV seed data, matching `assistant/`) in `mcp-server` for clients, accounts, risks, models, and proposals. Keep transient Spring AI `ChatResponse` objects (`PendingToolConfirmationStore`) in memory.
3. **Keep demo auth simple.** Keep the `X-User-Id` header selector and 4-character `faId`.
4. **The LLM does not calculate numbers.** Java `@McpTool` code calculates metrics and checks rules; the LLM explains results.
5. **Every agent write action needs human confirmation.** Refactor `AssistantConfiguration.createProposalConfirmationPolicy()` to read `spring.ai.tools.confirmation.tools` (or MCP tool annotations) when you add a second write tool. Direct form submits (`POST /api/proposals`) are already human actions.
6. **Keep existing contracts and tests green.** Keep `/ask`, `/ask/stream`, `/ask/decisions`, `/api/*`, `mvn clean test`, `npm run type-check`, and `npm run test:ci` passing.

### Explicitly out of scope (cut as overengineering)

- Enterprise auth and governance: OAuth2/OIDC (`Spring Security`), RBAC, four-eyes maker-checker approvals.
- Banking regulatory bloat: wash-sale guards, tax-location optimizers, sanctions/CUSIP screening, KYC expiration gates, immutable WORM archives, bias drift monitors.
- Heavy portals and corporate channels: client web portals, e-signatures, Slack/Teams bots, offline tablet PWAs, DOCX/XLSX report engines.
- Distributed systems plumbing: PostgreSQL serialization of `ChatResponse` confirmations, out-of-band MCP `Idempotency-Key` headers, multi-provider Resilience4j failover, blue/green vector re-indexing, webhooks/message buses, scheduled batch campaigns.
- Deep quantitative finance suites: Monte Carlo engines, bond duration ladders, ETF look-through, householding, historical crisis replay. One or two small Java calculators are enough to practice deterministic tool calling.

### How to use this document

- Do packages one by one. Before starting a package, add its spec and plan to Part 2.
- Status values: `IDEA` → `SPEC` → `PLAN` → `BUILD` → `DONE`.
- Effort sizes: `S` = 0.5–1 day, `M` = 2–3 days.

### Status summary and suggested order

| Wave | ID | Package | Spring AI / MCP focus | Status | Size |
| --- | --- | --- | --- | --- | --- |
| 0 | P00 | Proposal creation UX (confirmation card + builder) | Human-in-the-loop `ToolCallDecisions` + MCP REST | DONE | M |
| 1 | P01 | Structured output and AI auto-drafting | `ChatClient.entity()`, `BeanOutputConverter`, JSON Schema | DONE | S |
| 1 | P02 | Agent transparency and stream UX | Custom `StreamAdvisor`, NDJSON tool events, stream cancel | DONE | S |
| 2 | P03 | PostgreSQL persistence, validation, Text-to-SQL, and guardrails | `mcp-server` JDBC + `@McpTool` rules + `queryData` + `SafeGuardAdvisor` | DONE | M |
| 2 | P04 | Modular RAG and inline citations | `RetrievalAugmentationAdvisor`, `RewriteQueryTransformer`, `Filter.Expression` | DONE | M |
| 3 | P05 | Full MCP protocol showcase | `@McpResource`, `@McpPrompt` UI, `@McpComplete`, `@McpSampling`, `@McpElicitation` | DONE | M |
| 3 | P06 | Multimodal input and voice | `UserMessage` `Media`, Tika PDF reader, `TranscriptionModel` / Web Speech | DONE | M |
| 4 | P07 | Agentic workflows and client memory | Evaluator-Optimizer loop, model routing, custom memory `Advisor` | DONE | M |
| 4 | P08 | Spring AI Evaluators and GenAI observability | `RelevancyEvaluator`, `FactCheckingEvaluator`, Micrometer `gen_ai.*` + Zipkin | DONE | S |
| 5 | P09 | External search tool and generative UI charts | `ToolSearchToolCallingAdvisor`, `@Cacheable` external tool, inline chart specs in chat | DONE | M |

---

### P00. Proposal creation UX

- **Spec and plan:** Part 2, section P00.
- **Scope:** Confirmation card for `pendingToolCalls` (`Allow` / `Deny` via `POST /ask/decisions`) and a lightweight proposal builder panel fed by MCP `/api/*`.

---

### P01. Structured output and AI auto-drafting

Goal: practice Spring AI structured outputs (`ChatClient.entity()`) instead of parsing free-form LLM text.

#### AI-0101. Auto-fill builder from free-text notes — `S`

- Add `POST /proposals/draft` (or a "Fill form with AI" action) that uses `ChatClient.prompt()...call().entity(ProposalDraftResponse.class)`.
- Advisor pastes a rough note ("Draft $50k moderate proposal for FA01 Client One"). The assistant calls read-only MCP tools, extracts typed fields + short field rationale, and pre-fills the P00 builder without submitting.
- **Depends on:** P00 builder.

#### AI-0102. Structured next-step chips — `S`

- Return 2–3 context-aware follow-up actions (`suggestions: string[]`) at the end of an answer so the advisor can click one button to continue ("Validate suitability", "Compare models", "Explain for client").

#### AI-0103. Devil's advocate critique — `S`

- Action "Challenge this proposal" uses `.entity(ProposalCritique.class)` to return structured strengths, risks, and client questions for the active builder state or proposal.

---

### P02. Agent transparency and stream UX

Goal: show live agent tool execution in the UI and let the user stop generation cleanly.

#### AI-0201. Tool step events in `/ask/stream` — `S`

- Extend `AnswerStreamEvent` with optional `toolEvent` (`started` / `finished`, tool name, duration ms).
- Emit events around MCP tool execution (building on `ToolIterationLoggingAdvisor`) so the chat bubble displays live progress ("Calling `getAccountsByClient`…").

#### AI-0202. Stream abort button — `S`

- Add a "Stop" button in the chat composer using browser `AbortController` so cancelling the fetch cancels the backend Reactor `Flux`.

---

### P03. PostgreSQL persistence, validation, Text-to-SQL, and guardrails

Goal: persist `mcp-server` domain data in the existing PostgreSQL container, unlock SQL-backed AI tools, and add deterministic validation and guardrails.

#### AI-0301. PostgreSQL persistence for `mcp-server` and proposal edit — `M`

- Connect `mcp-server` to the existing `postgres` service using `spring-boot-starter-data-jdbc` and Liquibase (dedicated schema or `mcp_` table prefix, with realistic CSV seed data for clients, accounts, risks, and models).
- Persist created proposals and add `@McpTool` methods `getProposal(id)`, `listProposals(clientId)`, and `updateProposal(id, request)` (plus `GET /api/proposals` and `GET /api/proposals/{id}`).
- Refactor `AssistantConfiguration.createProposalConfirmationPolicy()` to read tool names from `spring.ai.tools.confirmation.tools` so both `createProposal` and `updateProposal` pause for confirmation.

#### AI-0302. Deterministic `validateProposal` and `calculateMetrics` tools — `S`

- Add `@McpTool` `validateProposal(request)` (checks closed accounts, risk mismatch, concentration, positive amount) and `calculateMetrics(securities, amount)` (computes deterministic yield/volatility in Java).
- Update the system prompt to run `validateProposal` before `createProposal` or `updateProposal` and show any warnings.

#### AI-0303. Safe read-only Text-to-SQL tool (`queryData`) — `M`

- Add `@McpTool` `queryData(sqlQuery)` (or natural-language-to-SQL helper) over read-only PostgreSQL views (`v_clients`, `v_accounts`, `v_proposals`) with `SELECT`-only check, forced `LIMIT`, and read-only transaction timeout.
- **Depends on:** AI-0301.

#### AI-0304. Spring AI `SafeGuardAdvisor` and prompt boundaries — `S`

- Add Spring AI `SafeGuardAdvisor` (and clear `<data>` delimiters around tool/RAG payloads) to test prompt-injection and off-topic guardrails in the advisor chain.

---

### P04. Modular RAG and inline citations

Goal: replace the starter `QuestionAnswerAdvisor` setup with Spring AI 2.x Modular RAG (`spring-ai-rag`).

#### AI-0401. `RetrievalAugmentationAdvisor` with query rewriting — `M`

- Switch from basic `QuestionAnswerAdvisor` to `RetrievalAugmentationAdvisor`.
- Wire `RewriteQueryTransformer` (or `CompressionQueryTransformer`) so follow-up questions ("What about conservative clients?") are rewritten using chat context before querying pgvector.

#### AI-0402. Metadata filtering and simple RAG inspector — `S`

- Tag ingested documents with metadata (`category`, `riskLevel`) and pass `Filter.Expression` at query time.
- Add `GET /embeddings` (list document titles/metadata) and `DELETE /embeddings/{id}` next to `POST /embeddings` so you can inspect and reset RAG data from the UI or `ask.http`.

#### AI-0403. Inline RAG source footnotes — `S`

- Read retrieved `Document` entries from `ChatResponse` advisor context (`DOCUMENT_CONTEXT`) and return `{ id, title, snippet }` citations on `AnswerResponse` and the final `AnswerStreamEvent`.
- Render compact source chips below the assistant message.

---

### P05. Full MCP protocol showcase

Goal: explore the rest of the Spring AI 2.1 MCP specification beyond basic `@McpTool` calls.

#### AI-0501. MCP Prompts in UI and `@McpTool` annotations — `S`

- Add `readOnlyHint`, `destructiveHint`, and `idempotentHint` metadata on `@McpTool` methods in `McpTools`.
- Expose an `assistant` endpoint that lists `McpPrompts` (`get-client-accounts`, `create-investment-proposal`, `analyze-client-risk`, `list-all-clients`) via the MCP client and render them as quick-prompt buttons in the UI.

#### AI-0502. `@McpResource` and `@McpComplete` — `M`

- Publish model portfolio fact sheets and suitability guidelines from `mcp-server` as `@McpResource(uri = "proposal://models/{modelId}")` with `@McpComplete` argument auto-completion.
- Let `assistant` (and external MCP clients like Claude Desktop or Antigravity) browse and attach resources.

#### AI-0503. `@McpSampling` and `@McpElicitation` experiments — `M`

- Experiment with MCP server-to-client callbacks:
  - **Elicitation:** when a tool call lacks an investment horizon or currency, `mcp-server` requests the missing value from the client.
  - **Sampling:** a `generateProposalSummary` MCP tool asks the client's `ChatModel` via MCP sampling to draft a short client-friendly rationale.

---

### P06. Multimodal input and voice

Goal: practice Spring AI `Media` attachments, document readers, and audio models.

#### AI-0601. Image and PDF upload in chat — `M`

- Add file attachment support (`POST /ask/multimodal` or multipart stream) using Spring AI `UserMessage.builder().media(...)` for images/screenshots and `spring-ai-tika-document-reader` (`TikaDocumentReader`) for PDF statements.
- Example flow: drop a screenshot or PDF of a client's current holdings and ask the assistant to compare it with model `R2-M1`.

#### AI-0602. Voice input — `S`

- Add a microphone button in the chat composer: use browser Web Speech API by default, plus an optional `POST /transcribe` endpoint backed by Spring AI `AudioTranscriptionModel` (`openai` profile).

---

### P07. Agentic workflows and client memory

Goal: implement classic agentic patterns in plain Java with Spring AI `ChatClient` and custom `Advisor`s.

#### AI-0701. Evaluator-Optimizer loop (Writer + Critic) — `M`

- Implement a two-step `ChatClient` loop for client-facing proposal rationales:
  1. `proposalAssistantChatClient` drafts the rationale;
  2. a `criticChatClient` returns `.entity(EvaluationResult.class)` (`PASS` or `NEEDS_REVISION` + feedback);
  3. if `NEEDS_REVISION`, run at most one revision pass before returning.

#### AI-0702. Multi-model task routing — `S`

- Decouple fast utility calls (`summarizeClient`, query rewrite, intent classification) from the main reasoning `ChatClient` so you can pair a small/fast model with a larger tool-calling model in one profile.

#### AI-0703. Long-term advisor/client memory `Advisor` — `M`

- Build a custom Spring AI `CallAdvisor` / `StreamAdvisor` that stores concise client facts and past `Deny` reasons (when an advisor clicks `Deny` with a note) and injects relevant facts into new chats for that advisor/client.

---

### P08. Spring AI Evaluators and GenAI observability

Goal: test non-deterministic LLM behavior with Spring AI's native `Evaluator` API and inspect traces visually.

#### AI-0801. JUnit eval tests with `RelevancyEvaluator` and `FactCheckingEvaluator` — `S`

- Add an opt-in Maven test profile (`-Pevals`) that runs 5–10 reference scenarios against `ollama` or `openrouter` and asserts RAG grounding using Spring AI's `RelevancyEvaluator` and `FactCheckingEvaluator` plus expected MCP tool calls.

#### AI-0802. OpenTelemetry + Micrometer `gen_ai.*` tracing — `S`

- Enable Spring AI chat/tool observation content logging (dev-only) and add a lightweight collector/viewer (such as Arize Phoenix or Zipkin/Grafana) under an optional Docker Compose profile (`--profile observability`) to inspect prompts, token usage, and MCP latency spans.

#### AI-0803. Single-click chat trace JSON — `S`

- Add `GET /chats/{chatId}/trace` to dump `ai_session_event` turns and tool calls as formatted JSON for quick local prompt debugging.

---

### P09. External search tool and generative UI charts

Goal: combine safe external data lookup with rich structured UI blocks inside chat bubbles.

#### AI-0901. Pluggable market/news search tool — `S`

- Add an optional `webSearch(query)` / `getMarketSnapshot(ticker)` tool (enabled only when an API key is set in `.env`, cached in memory with Spring `@Cacheable`) that returns source URLs for footnotes.

#### AI-0902. Inline charts in chat (Generative UI) — `M`

- Add a tool (or structured block) that emits a compact chart payload (for example, asset allocation bar/donut rendered with lightweight SVG or CSS in `ui-components.ts` — zero heavy chart library needed) right inside the assistant message.

#### AI-0903. Dynamic tool discovery with `ToolSearchToolCallingAdvisor` — `S`

- Replace eager injection of all tool schemas with Spring AI's `ToolSearchToolCallingAdvisor` (progressive tool disclosure) once the number of MCP and external tools grows across P03–P09, reducing prompt token overhead and tool selection ambiguity.

---

## Part 2. Package specs and plans

### P00. Proposal creation UX

#### P00 spec

**Date:** 2026-12-02  
**Status:** DONE

##### Intent

Advisors create investment proposals today only through chat. That path is hard to review and correct. Keep chat for Q&A and recommendations; move create onto structured UI controls.

##### Goals

- Show pending `createProposal` tool calls in chat and let the advisor click **Allow** or **Deny**.
- Let advisors pick client, accounts, risk, model securities, and amount in a simple side panel.
- Keep MCP tools and the assistant confirmation policy unchanged.

##### Non-goals

- Replace chat or remove MCP tools.
- Map advisor `userId` to FA ID (demo keeps a 4-character `faId` input such as `FA01`).
- Persist pending `ChatResponse` confirmations in PostgreSQL (`PendingToolConfirmationStore` stays in memory; `mcp-server` PostgreSQL persistence is tracked separately in `P03`).

##### Known limits

- Pending confirmation cards live in UI memory (`PendingToolConfirmationStore` is also in memory on `assistant`). A page reload or advisor switch clears UI cards; HTTP 404 from `POST /ask/decisions` also clears stale cards.
- On `/ask/stream`, text streamed before `pendingToolCalls` stays visible in the UI during the session, though `ChatAssistantService.askStream` persists finalized chat title/answer only after the decision completes.

##### Constraints

- UI: framework-free TypeScript under `ui/`, Vitest coverage gates (90% global; 95% on `src/state.ts` and `src/chat-service.ts`).
- Assistant already returns `pendingToolCalls` and accepts `POST /ask/decisions`.
- MCP REST already exists at `/api/clients`, `/api/accounts`, `/api/risks`, `/api/models`, `/api/proposals` with CORS enabled.
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **Confirmation card** – rendered inside `renderChatHistory` whenever the active chat has `pendingToolCalls`. Shows tool name and formatted JSON arguments. One **Allow** button and one **Deny** button submit decisions for all awaiting calls (`requiresConfirmation === true`) in a single `POST /ask/decisions` request. Supports chained `pendingToolCalls` if `POST /ask/decisions` returns another pending list.
2. **Proposal builder panel** – `faId` → client → accounts → risk → model → amount; loads options from MCP `/api/*` and submits via `POST /api/proposals`.
3. **Chat** – stays independent for Q&A; builder submission never hides an open chat confirmation card.

---

#### P00 implementation plan

> **Workspace skill:** Read `.agents/skills/ui-test-suite/SKILL.md` before running or debugging UI tests and coverage gates.

**Goal:** Add confirmation cards for paused `createProposal` tool calls and a structured proposal builder panel fed by MCP REST.

**Architecture:** Extend `ui/src/api.ts`, `state.ts`, `chat-service.ts`, and `ui-components.ts` to track `pendingToolCalls` per chat and call `POST /ask/decisions`. Inject `mcpBaseUrl` from `ui/src/server.ts` (`MCP_REST_URL`, default `http://localhost:8082`) and add a small `mcp-api.ts` + `proposal-builder.ts` module for `/api/*`.

##### Global Constraints

- Do not change MCP tool signatures or `ToolCallConfirmationPolicy`.
- Keep `cd ui; npm run type-check; npm run build:all; npm run test:ci` green (90% global; 95% on `src/state.ts` and `src/chat-service.ts`).
- Default MCP REST base URL: `http://localhost:8082` (root server URL, not `/mcp` and not Docker internal `http://mcp-server:8082`).
- Keep `ui/src/app.ts` thin (event wiring only), because `app.ts` executes `app.initialize()` on module import.

##### Review Focus

- **Stream preamble preserved:** `AnswerStreamEvent.pending` omits `answer` (`undefined` on the wire). Always compute `const finalAnswer = answer ?? aggregatedAnswer;`. When `finalAnswer.trim()` is non-empty, resolve the assistant bubble with `finalAnswer`; when blank, call `clearAssistantPlaceholder` so no empty bubble remains above the card.
- **No accidental card wipe:** `UIComponents.renderChatHistory` clears `chatHistory.innerHTML` on every call. Render pending tool-call cards inside `renderChatHistory` via `RenderOptions` so every re-render preserves the active chat's card (and hides the empty-chat placeholder when a card is shown).
- **Single-click Allow/Deny:** Clicking Allow or Deny sends decisions for all `requiresConfirmation === true` items in one `POST /ask/decisions` call. No per-row radio-button state is needed.
- **Invalid `faId` guard:** Builder trims `faId` and calls `/api/clients` only when length is 4 (optional 1-line hardening: add `@NotBlank @Size(min = 4, max = 4)` on `@RequestParam("faId")` in `ProposalController`).
- **Chat isolation:** Switching chats or advisors shows only the selected chat's pending card (or clears all on advisor reset).

---

###### Task 1: Pending tool-call types and decisions API

**Files:**
- Modify: `ui/src/types.ts`
- Modify: `ui/src/api.ts`
- Create test: `ui/tests/unit/api-decisions.test.ts`

**Interfaces:**
- `PendingToolCall { readonly key: string; readonly name: string; readonly arguments: string | null; readonly requiresConfirmation: boolean }`
- `StreamEvent`: add `readonly pendingToolCalls?: readonly PendingToolCall[] | null`, widen `readonly answer?: string | null`
- `AskResponse`: `readonly chatId: string; readonly answer?: string | null; readonly pendingToolCalls?: readonly PendingToolCall[] | null`
- `ToolCallDecisionInput { readonly key: string; readonly allow: boolean; readonly message?: string | null }`
- `postToolCallDecisions(userId: string, body: { readonly chatId: string; readonly decisions: readonly ToolCallDecisionInput[] }): Promise<AskResponse>`

Note: `ui/tsconfig.json` enables `exactOptionalPropertyTypes: true`; include `| null` on optional nullable fields. Set both `Content-Type: application/json` and `X-User-Id` in `postToolCallDecisions`.

- [x] **Step 1:** Write failing unit test in `ui/tests/unit/api-decisions.test.ts` verifying `POST /ask/decisions`, headers (`Content-Type`, `X-User-Id`), JSON body, and error propagation.
- [x] **Step 2:** Run `cd ui; npx vitest run tests/unit/api-decisions.test.ts` (expect FAIL).
- [x] **Step 3:** Implement types in `ui/src/types.ts` and `postToolCallDecisions` in `ui/src/api.ts`.
- [x] **Step 4:** Re-run test (expect PASS) and commit.

---

###### Task 2: Track and decide pending tool calls in state and chat service

**Files:**
- Modify: `ui/src/types.ts` (`AppState.pendingToolCallsByChatId`)
- Modify: `ui/src/state.ts`
- Modify: `ui/src/chat-service.ts`
- Modify tests: `ui/tests/unit/state-manager.test.ts`, `ui/tests/unit/chat-service.test.ts`

**Behavior:**
- `StateManager`:
  - Add `pendingToolCallsByChatId: Record<string, readonly PendingToolCall[]>` to `AppState` (cleared in `resetChatState()`, migrated in `ensureChatSelection()` if present on `DRAFT_CHAT_KEY`).
  - Add `getPendingToolCalls(chatKey?: string): readonly PendingToolCall[]`, `setPendingToolCalls(chatId: string, calls: readonly PendingToolCall[] | null): void`, and `clearPendingToolCalls(chatId: string): void`.
- `ChatService.sendMessage`:
  - On `done`: compute `const finalAnswer = answer ?? aggregatedAnswer;`.
  - If `event.pendingToolCalls?.length`:
    - If `finalAnswer.trim().length > 0`, call `resolveAssistantPlaceholder(currentHistoryKey, finalAnswer)`; otherwise call `clearAssistantPlaceholder(currentHistoryKey)`.
    - Store `stateManager.setPendingToolCalls(resolvedChatId, event.pendingToolCalls)`.
    - Still invoke `onComplete?.(resolvedChatId, finalAnswer)` before returning so `App` stops animations and refreshes the chat list.
- `ChatService.decideToolCalls(allow: boolean, message?: string)`:
  - Guard against concurrent calls with `state.isSending`; capture `userId = state.selectedUserId` and `chatId = state.selectedChatId` before `await`.
  - Build `decisions` for every call in `getPendingToolCalls(chatId)` where `requiresConfirmation === true`.
  - Call `postToolCallDecisions(userId, { chatId, decisions })`.
  - If `response.pendingToolCalls?.length`, store the new pending list; if `response.answer?.trim()`, append that assistant message (`addMessageToHistory('assistant', response.answer, chatId)`); if no new pending list, `clearPendingToolCalls(chatId)`.
  - On `ApiError` with `status === 404`, call `clearPendingToolCalls(chatId)` and append a system note that the pending confirmation expired. On other errors, keep the pending list so the user can retry.

- [x] **Step 1:** Add failing tests in `state-manager.test.ts` and `chat-service.test.ts` (blank vs non-blank streamed preamble before `pendingToolCalls`, `onComplete` called, chained `pendingToolCalls`, HTTP 404 cleanup, `resetChatState` cleanup).
- [x] **Step 2:** Run `cd ui; npx vitest run tests/unit/state-manager.test.ts tests/unit/chat-service.test.ts` (expect FAIL).
- [x] **Step 3:** Implement state and `ChatService` logic (keep coverage >= 95% on both files).
- [x] **Step 4:** Re-run tests (expect PASS) and commit.

---

###### Task 3: Render confirmation card inside chat history

**Files:**
- Modify: `ui/src/types.ts` (`RenderOptions`)
- Modify: `ui/src/ui-components.ts`
- Modify: `ui/src/app.ts`
- Modify: `ui/src/styles.css`
- Modify tests: `ui/tests/integration/user-workflows.test.ts` (and unit tests for `ui-components` if present)

**Behavior:**
- Extend `RenderOptions` with `readonly pendingToolCalls?: readonly PendingToolCall[]` and `readonly onDecision?: (allow: boolean) => void`, plus `readonly isBusy?: boolean`.
- In `UIComponents.renderChatHistory(messages, options)`:
  - Show the empty-state placeholder only when `messages.length === 0 && !options.pendingToolCalls?.length`.
  - When `options.pendingToolCalls?.length`, append a confirmation card after the message bubbles showing each tool `name` and pretty-printed `arguments` JSON.
  - Show **Allow** and **Deny** buttons (disabled when `options.isBusy`) if any item has `requiresConfirmation === true` and wire them to `options.onDecision?.(true)` / `options.onDecision?.(false)`.
- In `App`:
  - Add a small helper `renderActiveChat(placeholder?: string)` that passes `stateManager.getHistory(key)`, `stateManager.getPendingToolCalls(key)`, `isBusy: state.isSending`, and `onDecision` (which calls `await chatService.decideToolCalls(allow)`, `renderActiveChat()`, `await chatService.refreshActiveChatMetadata()`, and `updateComposerState()`).
  - Disable the message composer while the active chat has awaiting tool calls (`stateManager.getPendingToolCalls().some(c => c.requiresConfirmation)`).
  - Do not add new required DOM selectors in this task.

- [x] **Step 1:** Add failing workflow test in `ui/tests/integration/user-workflows.test.ts` for stream ending with `pendingToolCalls` → card rendered → Allow/Deny calls `/ask/decisions` → assistant reply rendered.
- [x] **Step 2:** Run `cd ui; npx vitest run tests/integration/user-workflows.test.ts` (expect FAIL).
- [x] **Step 3:** Implement card rendering in `ui-components.ts`, styles in `styles.css`, and helper wiring in `app.ts`.
- [x] **Step 4:** Run `cd ui; npm run type-check; npm run test:ci` (expect PASS) and commit.

---

###### Task 4: MCP REST configuration and client (`mcp-api.ts`)

**Files:**
- Modify: `ui/src/constants.ts` (`DEFAULT_MCP_BASE_URL = 'http://localhost:8082'`)
- Modify: `ui/src/types.ts` (`UIConfig.mcpBaseUrl?: string` and MCP DTO types)
- Modify: `ui/src/server.ts`
- Modify: `example.env` and `docker-compose.yaml`
- Optional 1-line backend validation fix: `mcp-server/.../ProposalController.java` (`@NotBlank @Size(min = 4, max = 4)` on `@RequestParam("faId")`)
- Create: `ui/src/mcp-api.ts`
- Create test: `ui/tests/unit/mcp-api.test.ts`

**Rules & Interfaces:**
- In `ui/src/server.ts`, resolve `mcpBaseUrl: process.env.MCP_REST_URL || envVars.MCP_REST_URL || 'http://localhost:8082'` inline inside `createServerConfig`. **Never** read `MCP_SERVER_URL` (which points to `http://mcp-server:8082/mcp` in Docker) and **never** import `ui/src/*.ts` browser modules into `server.ts` (`tsconfig.server.json` compiles CommonJS into `dist/` and would overwrite ES module browser files).
- In `docker-compose.yaml`, add `MCP_REST_URL=http://localhost:8082` and `mcp-server` under `depends_on` on `web-ui`. Document `MCP_REST_URL=http://localhost:8082` in `example.env`.
- In `ui/src/mcp-api.ts`, resolve the base URL per call via `normalizeBaseUrl(getUIConfig().mcpBaseUrl?.trim() || DEFAULT_MCP_BASE_URL)`. No `window.location` inference helper is needed because `mcp-server` has no servlet context path.
- Export:
  - `fetchClients(faId: string)` → trims `faId`, rejects immediately if `trimmed.length !== 4`, calls `GET /api/clients?faId=...` with `URLSearchParams`
  - `fetchAccounts(client)` → `POST /api/accounts`
  - `fetchRisks(client)` → `POST /api/risks`
  - `fetchModels(risk)` → `POST /api/models`
  - `createProposal(payload)` → `POST /api/proposals` (`amount: { currency: string; value: number }`)
  - Read non-2xx error bodies safely via `response.text()` (parsing JSON `message` if valid, falling back to plain text / status text because `GlobalExceptionHandler` returns plain-text 404s).

- [x] **Step 1:** Write failing unit tests in `ui/tests/unit/mcp-api.test.ts` covering all 5 endpoints, `faId` validation (`"   "`, length 3, length 5), blank `mcpBaseUrl` fallback, and plain-text 404 error handling.
- [x] **Step 2:** Run `cd ui; npx vitest run tests/unit/mcp-api.test.ts` (expect FAIL).
- [x] **Step 3:** Update config files and implement `ui/src/mcp-api.ts`.
- [x] **Step 4:** Run `cd ui; npm run build:all; npx vitest run tests/unit/mcp-api.test.ts` (expect PASS) and commit.

---

###### Task 5: Proposal builder state and UI panel

**Files:**
- Create: `ui/src/proposal-builder.ts`
- Modify: `ui/src/ui-components.ts`, `ui/src/app.ts`, `ui/src/dom.ts`, `ui/src/constants.ts`, `ui/src/types.ts`, `ui/src/styles.css`
- Modify both HTML shells (keep in sync): `ui/index.html` (local `npm start`) and `ui/src/index.html` (copied to `dist/` for Docker)
- Modify test helpers: `ui/tests/utils/test-helpers.ts`
- Create test: `ui/tests/unit/proposal-builder.test.ts` and extend `ui/tests/integration/user-workflows.test.ts`

**Selection & state rules:**
- `ProposalBuilder` manages `faId`, options + selected `client`, `accounts` (auto-check `status === 'OPEN'`, disable `status === 'CLOSED'`, require >= 1 checked), `risk`, `model` (all model securities included), `amountCurrency` (default `'USD'`), `amountValue` (positive `number`), `isLoading`, `error`, and `createdProposal`.
- Changing `faId` clears client/accounts/risk/model; changing `client` clears accounts/risk/model and loads accounts + risks; changing `risk` clears model and loads models. Use a simple monotonic counter (`++this.requestSeq`) to ignore stale responses from earlier selections.
- `submit()` posts `CreateProposalPayload` via `createProposal` and stores the returned `ProposalPayload` (showing proposal ID + status in the panel). It does not touch `pendingToolCallsByChatId`.

- [x] **Step 1:** Write failing unit tests in `ui/tests/unit/proposal-builder.test.ts` (cascade resets, stale load ignored, `CLOSED` accounts excluded and disabled, payload assembly, validation errors) and integration test verifying builder submit + chat confirmation card coexistence.
- [x] **Step 2:** Run `cd ui; npx vitest run tests/unit/proposal-builder.test.ts` (expect FAIL).
- [x] **Step 3:** Implement `proposal-builder.ts`, panel rendering, HTML shells, and `test-helpers.ts`.
- [x] **Step 4:** Run `cd ui; npm run type-check; npm run build:all; npm run test:ci` (expect PASS) and commit.

---

###### Task 6: Documentation sync and smoke check

**Files:**
- Modify: `AGENTS.md`
- Modify: `README.md`
- Modify: `docs/roadmap.md` (set P00 status to `DONE` once shipped)

- [x] **Step 1:** Update `AGENTS.md` and `README.md` (`Proposal Creation UX`) to describe the shipped confirmation card and proposal builder in present tense.
- [x] **Step 2:** Run `cd mcp-server; mvn clean test`, `cd assistant; mvn clean test`, and `cd ui; npm run type-check; npm run build:all; npm run test:ci`.
- [x] **Step 3:** Commit documentation updates.

---

### P01. Structured output and AI auto-drafting

#### P01 spec

**Date:** 2026-12-05  
**Status:** DONE

##### Intent

Advisors still type free-form notes and chat answers. Practice Spring AI structured outputs (`ChatClient.entity()`) to draft the P00 builder, suggest next chat steps, and critique a draft proposal without parsing free-form LLM text in Java or TypeScript.

##### Goals

- Auto-fill the proposal builder from a free-text note via `POST /proposals/draft` and `ChatClient.entity(ProposalDraftResponse.class)`.
- Return 2–3 follow-up suggestion chips on completed chat answers (`suggestions: string[]`).
- Challenge the active builder draft via `POST /proposals/critique` and `ChatClient.entity(ProposalCritiqueResponse.class)`.

##### Non-goals

- Submit or confirm `createProposal` from the draft or critique paths.
- Persist draft notes, suggestions, or critiques in PostgreSQL.
- Change MCP tool signatures or the createProposal confirmation policy.

##### Constraints

- Keep `/ask`, `/ask/stream`, `/ask/decisions`, and MCP `/api/*` green.
- Draft ChatClient may call read-only MCP tools only (exclude `createProposal`).
- Suggestions and critique fail soft when the model call fails (empty list / HTTP 502 with message).
- UI keeps Vitest coverage gates (90% global; 95% on `src/state.ts` and `src/chat-service.ts`).
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0101 Draft** – Advisor pastes a note in the builder. UI posts `{ note }` to assistant `POST /proposals/draft` with `X-User-Id`. Service runs a draft `ChatClient` with read-only MCP tools and `.entity(ProposalDraftResponse)`. UI applies returned ids/names/amount to the builder cascade without submit.
2. **AI-0102 Suggestions** – After a completed `/ask` or `/ask/stream` answer (no pending tools), assistant calls a no-tool `ChatClient.entity(FollowUpSuggestions)` and returns up to 3 strings on `AnswerResponse` / `AnswerStreamEvent`. UI renders chips; a click fills the composer and sends.
3. **AI-0103 Critique** – Builder button posts the current form payload (or partial fields + note) to `POST /proposals/critique`. Service returns strengths, risks, and client questions. UI shows them in the panel. No create call.

---

#### P01 implementation plan

> **Workspace skills:** `.agents/skills/ui-test-suite/SKILL.md` for UI tests; keep assistant tests under `assistant/src/test`.

**Architecture:** Add DTOs + `ProposalStructuredService` on `assistant` for draft/critique. Extend `AnswerResponse` / `AnswerStreamEvent` with `suggestions`. Wire builder actions in `ui/src/proposal-builder.ts`, `api.ts`, `state.ts`, `chat-service.ts`, and `ui-components.ts`.

##### Global Constraints

- Do not enable `createProposal` on the draft ChatClient.
- Do not wipe an open confirmation card when drafting or critiquing.
- Keep `cd assistant; mvn clean test` and `cd ui; npm run type-check; npm run build:all; npm run test:ci` green.

##### Review Focus

- Draft response maps onto the existing FA → client → accounts → risk → model cascade with stale-request guards.
- Suggestions appear only on completed answers (not while `pendingToolCalls` is set).
- Critique never calls MCP `createProposal` or `/api/proposals`.

###### Task 1: Assistant structured DTOs and ChatClients

**Files:**
- Modify: `AssistantConstants.java`, `AssistantConfiguration.java`
- Create: `ProposalDraftRequest`, `ProposalDraftResponse`, `ProposalCritiqueRequest`, `ProposalCritiqueResponse`, `FollowUpSuggestions`
- Modify: `AnswerResponse.java`, `AnswerStreamEvent.java`

###### Task 2: Draft and critique service + controller

**Files:**
- Create: `ProposalStructuredService.java`, `ProposalAiController.java`
- Create tests: `ProposalStructuredServiceTest.java`

###### Task 3: Suggestions on ask / stream / decisions

**Files:**
- Modify: `ChatAssistantService.java`, `ChatAssistantServiceTest.java`

###### Task 4: UI draft, chips, critique

**Files:**
- Modify: `types.ts`, `api.ts`, `state.ts`, `chat-service.ts`, `ui-components.ts`, `proposal-builder.ts`, `app.ts`, `styles.css`, `constants.ts`
- Modify/create unit + integration tests under `ui/tests/`

###### Task 5: Docs

**Files:**
- Modify: `AGENTS.md`, `README.md`, `docs/roadmap.md` (status `DONE` after review LGTM)

---

### P02. Agent transparency and stream UX

#### P02 spec

**Date:** 2026-12-05  
**Status:** DONE

##### Intent

Advisors cannot see which MCP tools the agent calls during `/ask/stream`, and they cannot stop a long generation. Practice a custom `StreamAdvisor` side-channel plus browser `AbortController` cancellation of the Reactor `Flux`.

##### Goals

- Emit live tool step events on `/ask/stream` (`toolEvent`: `started` / `finished`, tool name, optional duration ms).
- Show progress text in the streaming chat bubble ("Calling `getAccountsByClient`…").
- Add a **Stop** button that aborts the NDJSON fetch and cancels the backend stream.

##### Non-goals

- Change MCP tool signatures or the createProposal confirmation policy.
- Persist tool step events in PostgreSQL.
- Emit tool events on synchronous `/ask` or `/ask/decisions`.
- Show progress for tools that pause for confirmation (those stay on the confirmation card).

##### Constraints

- Spring AI 2.1 filters tool-call chunks out of the outer stream (`streamToolCallResponses` removed). Use an inside-loop advisor + side-channel sink; do not drive the tool loop manually.
- Keep `/ask`, `/ask/stream`, `/ask/decisions`, and MCP `/api/*` green.
- UI keeps Vitest coverage gates (90% global; 95% on `src/state.ts` and `src/chat-service.ts`).
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0201 Tool events** – Enhance `ToolIterationLoggingAdvisor` (order inside `ToolCallingAdvisor`). When a request context holds a `Sinks.Many<ToolStreamEvent>`, emit `started` for each tool name on a model response with tool calls that are not awaiting confirmation; emit `finished` with duration when the next loop iteration begins (tools have run) or the loop ends. `ChatAssistantService.askStream` creates the sink, passes it via `.advisors(spec -> spec.param(...))`, and merges sink events into the NDJSON `Flux` as `AnswerStreamEvent.toolEvent`. UI updates the streaming placeholder text.
2. **AI-0202 Stream abort** – Composer shows **Stop** while `isSending`. Click creates/`abort()` on `AbortController` passed to `fetch` for `/ask/stream`. Client disconnect cancels the WebFlux `Flux`. On abort: keep any non-blank streamed text as the assistant message; do not treat `AbortError` as a hard failure.

---

#### P02 implementation plan

> **Workspace skills:** `.agents/skills/ui-test-suite/SKILL.md` for UI tests; keep assistant tests under `assistant/src/test`.

**Architecture:** Extend `AnswerStreamEvent` + `ToolIterationLoggingAdvisor` + `ChatAssistantService.askStream` for tool progress. Extend `ui/src/api.ts`, `chat-service.ts`, `app.ts`, `ui-components.ts`, and HTML shells for Stop + live tool status.

##### Global Constraints

- Do not enable tool events when `ToolCallDecisions.awaitingDecision` is non-empty (confirmation path).
- Do not wipe an open confirmation card when stopping a stream.
- Keep `cd assistant; mvn clean test` and `cd ui; npm run type-check; npm run build:all; npm run test:ci` green.

##### Review Focus

- Tool events interleave with text deltas before the final `done` event.
- Abort keeps partial streamed text and clears `isSending`.
- Advisor remains a no-op when the sink param is absent (sync `/ask` path).

###### Task 1: Tool stream DTO and advisor side-channel

**Files:**
- Create: `ToolStreamEvent.java`
- Modify: `AnswerStreamEvent.java`, `ToolIterationLoggingAdvisor.java`, `ToolIterationLoggingAdvisorTest.java`

###### Task 2: Merge tool events in `askStream`

**Files:**
- Modify: `ChatAssistantService.java`, `ChatAssistantServiceTest.java`

###### Task 3: UI tool progress + Stop / AbortController

**Files:**
- Modify: `types.ts`, `api.ts`, `chat-service.ts`, `state.ts` (if needed), `ui-components.ts`, `app.ts`, `dom.ts`, `constants.ts`, `styles.css`
- Modify both HTML shells: `ui/index.html`, `ui/src/index.html`
- Modify/create tests under `ui/tests/`

###### Task 4: Docs

**Files:**
- Modify: `AGENTS.md`, `README.md`, `docs/roadmap.md` (status `DONE` after Round 2 review LGTM)

---

### P03. PostgreSQL persistence, validation, Text-to-SQL, and guardrails

#### P03 spec

**Date:** 2026-12-05  
**Status:** DONE

##### Intent

`mcp-server` still invents clients, accounts, risks, and models in memory and drops created proposals. Practice Spring Data JDBC + Liquibase on the shared PostgreSQL instance, add deterministic validation/metrics tools, a safe read-only Text-to-SQL tool, and Spring AI `SafeGuardAdvisor` with `<data>` prompt boundaries.

##### Goals

- Persist domain data in schema `mcp` with CSV seed data that keeps demo IDs (`C-FA01-1`, …).
- Persist proposals; expose `getProposal`, `listProposals`, `updateProposal` (MCP + REST).
- Gate `createProposal` and `updateProposal` with confirmation tools from `spring.ai.tools.confirmation.tools`.
- Add `validateProposal` and `calculateMetrics` (Java calculates; LLM explains).
- Add `queryData` over read-only views with SELECT-only guards.
- Add `SafeGuardAdvisor` and `<data>` delimiters around RAG/tool payloads.

##### Non-goals

- Proposal edit UI in the builder panel.
- Enterprise auth, WORM archives, or PostgreSQL-backed pending confirmations.
- Natural-language-to-SQL LLM helper (accept SQL string with guards only).

##### Constraints

- Keep `/ask`, `/ask/stream`, `/ask/decisions`, MCP `/api/*`, and existing FA01 contracts green.
- Draft ChatClient excludes every confirmation write tool.
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0301** – Liquibase schema `mcp`, JDBC repositories, CRUD tools/REST, confirmation policy reads configured tool names.
2. **AI-0302** – `validateProposal` / `calculateMetrics` `@McpTool`s; system prompt runs validate before create/update.
3. **AI-0303** – `queryData` on `v_clients` / `v_accounts` / `v_proposals` with SELECT-only, forced LIMIT, read-only TX.
4. **AI-0304** – `SafeGuardAdvisor` on `proposalAssistantChatClient` + `<data>` wrappers in system/QA prompt.

---

#### P03 implementation plan

> **Workspace skills:** `.agents/skills/mcp-tool-authoring/SKILL.md` for MCP tools; keep assistant tests under `assistant/src/test`.

**Architecture:** Move `ProposalService` onto JDBC. Add validation/metrics/query services. Wire confirmation list + `SafeGuardAdvisor` in `AssistantConfiguration`. Use Testcontainers PostgreSQL for mcp-server `@SpringBootTest`.

##### Global Constraints

- Seed FA01/FA02 IDs so existing controller/tool tests stay stable.
- Do not wipe open confirmation cards from unrelated paths.
- Keep `cd mcp-server; mvn clean test` and `cd assistant; mvn clean test` green.

##### Review Focus

- Write tools pause for confirmation; draft client cannot call them.
- `queryData` rejects non-SELECT and non-view tables.
- SafeGuard sensitive words do not appear in the system prompt.

###### Task 1: JDBC + Liquibase + proposal CRUD

**Files:** mcp-server pom/yml/Liquibase/CSV, repositories, `ProposalService`, `McpTools`, `ProposalController`, assistant confirmation policy + yml, docker-compose, example.env, Testcontainers tests.

###### Task 2: validateProposal + calculateMetrics

**Files:** new DTOs/services, `McpTools`, `AssistantConstants` system prompt, unit tests.

###### Task 3: queryData

**Files:** `QueryDataService`, `McpTools`, unit tests for SQL guards.

###### Task 4: SafeGuardAdvisor + delimiters

**Files:** `AssistantConfiguration`, `AssistantConstants`, QA prompt template, assistant unit tests.

###### Task 5: Docs

**Files:** `AGENTS.md`, `README.md`, `docs/roadmap.md` (status `DONE` after review LGTM).

---

### P04. Modular RAG and inline citations

#### P04 spec

**Date:** 2026-12-05  
**Status:** DONE

##### Intent

The assistant still uses starter `QuestionAnswerAdvisor`. Practice Spring AI 2.1 Modular RAG (`spring-ai-rag`): query rewrite, metadata filters, embedding inspect/reset, and inline source citations in chat.

##### Goals

- Replace `QuestionAnswerAdvisor` with `RetrievalAugmentationAdvisor` plus `RewriteQueryTransformer` and `VectorStoreDocumentRetriever`.
- Keep RAG context inside `<data>` tags via a custom `ContextualQueryAugmenter` prompt; allow empty context so tool-first questions still work.
- Tag ingested documents with `category` / `riskLevel` (and `title`); support optional `ragFilter` on `/ask` and `/ask/stream`.
- Add `GET /embeddings` and `DELETE /embeddings/{id}` next to `POST /embeddings`.
- Return `{ id, title, snippet }` citations on completed `AnswerResponse` / `AnswerStreamEvent` and render compact source chips in the UI.

##### Non-goals

- Full RAG admin UI or bulk re-index jobs.
- Compression query transformer (use rewrite only).
- Citations on pending confirmation responses.
- Changing MCP tools or confirmation policy.

##### Constraints

- Add `spring-ai-rag` dependency; keep Boot 4.2 / Spring AI 2.1.
- Rewrite `ChatClient` must not inherit the Modular RAG advisor (no recursive retrieval).
- Keep `/ask`, `/ask/stream`, `/ask/decisions`, `/api/*`, `mvn clean test`, and UI Vitest gates green.
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0401** – `RetrievalAugmentationAdvisor` with `RewriteQueryTransformer` (`ChatClient.builder(chatModel)`), `VectorStoreDocumentRetriever` (topK/threshold), `ContextualQueryAugmenter` (`allowEmptyContext(true)`, `{query}`/`{context}` prompt with `<data>`).
2. **AI-0402** – Promote `category`/`riskLevel`/`title` into document metadata on ingest; optional `ragFilter` → `VectorStoreDocumentRetriever.FILTER_EXPRESSION`; JDBC list + VectorStore delete for embeddings.
3. **AI-0403** – Read `RetrievalAugmentationAdvisor.DOCUMENT_CONTEXT` from `ChatResponse` metadata; map to `RagCitationResponse`; UI chips under the assistant message (with suggestions).

---

#### P04 implementation plan

> **Workspace skills:** `.agents/skills/ui-test-suite/SKILL.md` for UI tests; keep assistant tests under `assistant/src/test`.

**Architecture:** Swap RAG advisor in `AssistantConfiguration`. Extend `EmbeddingService` / `EmbeddingController`. Extend answer DTOs + `ChatAssistantService`. Mirror suggestion-chip pattern for citations in `ui/`.

##### Global Constraints

- `allowEmptyContext(true)` so empty vector hits do not replace tool-capable user queries.
- Citations only on completed answers (not while `pendingToolCalls` is set).
- Keep `cd assistant; mvn clean test` and `cd ui; npm run type-check; npm run build:all; npm run test:ci` green.

##### Review Focus

- Rewrite client has no RAG advisor.
- `<data>` delimiters remain around retrieved context.
- `ragFilter` reaches the document retriever; list/delete embeddings work against the active pgvector table.
- Stream and sync paths both surface citations when documents were retrieved.

###### Task 1: Modular RAG advisor wiring

**Files:**
- Modify: `assistant/pom.xml` (add `spring-ai-rag`)
- Modify: `AssistantConfiguration.java` (replace `QuestionAnswerAdvisor`)
- Modify: `AssistantConfigurationTest.java`

###### Task 2: Embedding metadata, list/delete, optional filter

**Files:**
- Modify: `EmbeddingService.java`, `EmbeddingController.java`, `EmbeddingDocumentRequest.java` (if needed)
- Create: `EmbeddingDocumentResponse.java`
- Modify: `AssistantController.java`, `ChatAssistantService.java` (`ragFilter` param)
- Modify: `http/ask.http`
- Create tests: `EmbeddingServiceTest.java` (unit)

###### Task 3: Citations on answers + UI chips

**Files:**
- Create: `RagCitationResponse.java`
- Modify: `AnswerResponse.java`, `AnswerStreamEvent.java`, `ChatAssistantService.java`, tests
- Modify: `ui/src/types.ts`, `api.ts`, `state.ts`, `chat-service.ts`, `ui-components.ts`, `app.ts`, `constants.ts`, `styles.css`
- Modify/create UI unit tests

###### Task 4: Docs

**Files:**
- Modify: `AGENTS.md`, `README.md`, `docs/roadmap.md` (status `DONE` after review LGTM)

---

### P05. Full MCP protocol showcase

#### P05 spec

**Date:** 2026-12-05  
**Status:** DONE

##### Intent

The project already uses `@McpTool` and `@McpPrompt`. Practice the rest of Spring AI 2.1 MCP: tool hints, prompt listing in the UI, resources with completion, and server→client sampling/elicitation experiments.

##### Goals

- Add `readOnlyHint` / `destructiveHint` / `idempotentHint` on every `@McpTool` in `McpTools`.
- Expose `GET /mcp/prompts` and `POST /mcp/prompts/{name}` on `assistant` (via `McpSyncClient`) and render quick-prompt buttons in the UI.
- Publish `@McpResource` URIs `proposal://models/{modelId}` and `proposal://guidelines/suitability` with `@McpComplete` for model ids and prompt `faId`.
- Add experimental tools that call `McpSyncRequestContext.elicit(...)` / `sample(...)`, plus assistant `@McpElicitation` / `@McpSampling` handlers for connection `proposal-mcp`.

##### Non-goals

- Interactive elicitation UI (demo handler accepts defaults: currency USD, horizon 5 years).
- Modern MCP protocol migration (`STREAMABLE` stays).
- Changing confirmation policy or existing REST `/api/*` contracts beyond additive endpoints.

##### Constraints

- Keep `/ask`, `/ask/stream`, `/ask/decisions`, `/api/*`, and tests green.
- Keep server protocol `STREAMABLE` (not `MODERN`): server tools may use `McpSyncRequestContext.elicit` / `sample`.
- Client annotation scanner stays enabled (`spring.ai.mcp.client.annotation-scanner.enabled=true` default).
- Sampling/elicitation tools fail soft when the client capability is missing.
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0501** – Annotate tools; `McpPromptService` lists/gets prompts through `CloseableMcpSyncClients`; UI chips fill the composer.
2. **AI-0502** – `McpResources` + `McpCompletions` on `mcp-server`; fact sheets from JDBC models; static suitability text.
3. **AI-0503** – `collectInvestmentPreferences` (elicit) and `generateProposalSummary` (sample) tools; `ProposalMcpClientHandlers` on `assistant`.

---

#### P05 implementation plan

> **Workspace skills:** `.agents/skills/mcp-tool-authoring/SKILL.md`; `.agents/skills/ui-test-suite/SKILL.md` for UI tests.

**Architecture:** Extend `mcp-server` annotations (`McpTools`, `McpResources`, `McpCompletions`). Add assistant MCP prompt REST + client handlers. Add UI quick-prompt chips.

##### Global Constraints

- Confirmation write tools stay gated by `spring.ai.tools.confirmation.tools`.
- Do not wipe open confirmation cards when applying a quick prompt.
- Keep `cd mcp-server; mvn clean test`, `cd assistant; mvn clean test`, and UI gates green.

##### Review Focus

- Tool hints match read vs write semantics.
- Prompt list comes from MCP client, not a hardcoded UI list.
- Resources resolve known model ids; completion filters by prefix.
- Sampling/elicitation handlers use `clients = "proposal-mcp"`.

###### Task 1: Tool hints + prompt API + UI chips

**Files:** `McpTools.java`, assistant `McpPromptService` / controller / DTOs, `ui/` types + api + components + tests.

###### Task 2: Resources + completions

**Files:** `McpResources.java`, `McpCompletions.java`, `ProposalRepository`/`ProposalService` model lookup, mcp-server tests.

###### Task 3: Sampling + elicitation experiments

**Files:** new MCP tools + DTOs on mcp-server; `ProposalMcpClientHandlers` on assistant; system prompt note; tests.

###### Task 4: Docs

**Files:** `AGENTS.md`, `README.md`, `docs/roadmap.md` (`DONE` after LGTM).

---

### P06. Multimodal input and voice

#### P06 spec

**Date:** 2026-12-05  
**Status:** DONE

##### Intent

Advisors can only send plain text in chat. Practice Spring AI `Media` attachments, `TikaDocumentReader` for PDF statements, browser Web Speech, and optional `TranscriptionModel` (openai profile).

##### Goals

- Upload images and PDFs with a chat question via `POST /ask/multimodal` (multipart → NDJSON `AnswerStreamEvent`, same contract as `/ask/stream`).
- Images go on the user message as Spring AI `Media`; PDFs become Tika-extracted text inside `<data>` tags.
- Mic button fills the composer with Web Speech API (no auto-send).
- Optional `POST /transcribe` when `TranscriptionModel` is present (openai / Whisper).

##### Non-goals

- Persist binary attachments in JDBC session or chat history.
- Change default ollama chat model to a vision model.
- Sync twin of multimodal ask; interactive elicitation UI.
- Assume OpenRouter exposes Whisper without verification.

##### Constraints

- Keep `GET /ask`, `GET /ask/stream`, `/ask/decisions`, MCP `/api/*`, and Vitest gates green.
- Max 3 files; `image/png`, `image/jpeg`, `image/webp`, `application/pdf` only; multipart 5MB/file, 15MB/request.
- Set `spring.ai.model.audio.transcription=none` outside the openai profile (dual openai+ollama starters default transcription to openai).
- Image understanding needs a vision-capable chat model; PDF path works on every profile via Tika.
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0601** – `POST /ask/multimodal` multipart (`question`, optional `chatId`/`ragFilter`, `files`). Shared stream pipeline with `/ask/stream`. UI posts `FormData` when files are attached; text-only stays on GET `/ask/stream`.
2. **AI-0602** – Composer mic uses Web Speech into the textarea. `POST /transcribe` is `@ConditionalOnBean(TranscriptionModel.class)`.

---

#### P06 implementation plan

> **Workspace skills:** `.agents/skills/ui-test-suite/SKILL.md` for UI tests; keep assistant tests under `assistant/src/test`.

**Architecture:** Add `spring-ai-tika-document-reader`. Factor stream pipeline in `ChatAssistantService`. Add multimodal + optional transcription controllers. Extend UI composer (attach + mic) and `api.ts` FormData NDJSON client.

##### Global Constraints

- Do not wipe open confirmation cards when attaching files or using the mic.
- PDFs never sent as raw `Media`.
- Keep `cd assistant; mvn clean test` and `cd ui; npm run type-check; npm run build:all; npm run test:ci` green.

##### Review Focus

- Multimodal path preserves tool events, pending confirmation, suggestions, citations, and AbortController cancel.
- Transcription disabled outside openai profile.
- UI hides or disables mic when Web Speech is unavailable.

###### Task 1: Roadmap status + assistant multimodal stream

**Files:** `docs/roadmap.md`, `assistant/pom.xml`, yml multipart/transcription defaults, `MultimodalAttachmentService`, `ChatAssistantService`, `AssistantController`, tests, `http/ask.http`.

###### Task 2: Optional transcription

**Files:** `TranscriptionController`, `TranscriptionResponse` DTO, openai profile enable, unit test.

###### Task 3: UI attach + mic

**Files:** HTML shells, `dom.ts`, `constants.ts`, `api.ts`, `chat-service.ts`, `app.ts`, `ui-components.ts`, `styles.css`, Vitest tests.

###### Task 4: Docs

**Files:** `AGENTS.md`, `README.md`, `docs/roadmap.md` (`DONE` after green tests / LGTM).

---

### P07. Agentic workflows and client memory

#### P07 spec

**Date:** 2026-12-06  
**Status:** DONE

##### Intent

Practice classic agentic patterns with Spring AI `ChatClient`: Evaluator-Optimizer (Writer + Critic), utility-model routing via `ChatOptions`, and a custom long-term memory `Advisor` fed by deny notes.

##### Goals

- `POST /proposals/rationale` runs Writer → Critic (`.entity(EvaluationResult)`) with at most one revision pass.
- Utility clients (`summarize`, `suggest`, RAG rewrite) can use `assistant.utility.model` / `ASSISTANT_UTILITY_MODEL` without a second `ChatModel` bean.
- JDBC `advisor_memory` + `ClientMemoryAdvisor` inject recent facts; Deny with a note persists `DENY_REASON`.

##### Non-goals

- Wire Evaluator-Optimizer into every chat turn.
- Second `ChatModel` bean or multi-provider failover.
- New MCP write tool for storing FACT rows.
- Enterprise auth or distributed confirmation stores.

##### Constraints

- Keep `/ask`, `/ask/stream`, `/ask/decisions`, `/proposals/*`, MCP `/api/*`, and Vitest gates green.
- One `ChatModel` bean; route utilities with per-client `ChatOptions.model`.
- Cap injected memory (last 8 facts); treat `<memory>` as untrusted like `<data>`.
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0701** – `rationaleWriterChatClient` + `criticChatClient`; builder button calls `POST /proposals/rationale`.
2. **AI-0702** – Optional utility model on summarize/suggest/rewrite; main + draft/critique/rationale stay on primary model.
3. **AI-0703** – Liquibase `advisor_memory`; `ClientMemoryAdvisor` after SafeGuard / before RAG; confirmation card deny note → persist on non-blank message.

---

#### P07 implementation plan

> **Workspace skills:** `.agents/skills/ui-test-suite/SKILL.md` for UI tests; assistant tests under `assistant/src/test`.

**Architecture:** Extend `ProposalStructuredService` / `ProposalAiController` for rationale. Add utility `ChatOptions` helper. Add JDBC memory + `ClientMemoryAdvisor` on `proposalAssistantChatClient`. Extend confirmation UI for deny notes.

##### Global Constraints

- Max one revision in the Evaluator-Optimizer loop.
- Utility options must not strip tools from the main client.
- Deny without a note still works; persist memory only when the note is non-blank.

##### Review Focus

- PASS skips second write; NEEDS_REVISION runs exactly one rewrite.
- `OpenRouterProfileConfigTest` still sees a single `ChatModel` bean.
- Memory injection is bounded; confirmation card deny note reaches `/ask/decisions`.

###### Task 1: Roadmap + Evaluator-Optimizer

**Files:** `docs/roadmap.md`, DTOs, `AssistantConstants`, `AssistantConfiguration`, `ProposalStructuredService`, `ProposalAiController`, tests, `http/ask.http`, builder UI.

###### Task 2: Utility model routing

**Files:** `application.yml` / `application-ollama.yml`, utility options helper, summarize/suggest/rewrite wiring, config test.

###### Task 3: Client memory Advisor + deny note

**Files:** Liquibase, entity/repo/service, `ClientMemoryAdvisor`, `ChatAssistantService` decide path, UI confirmation card, Vitest.

###### Task 4: Docs

**Files:** `AGENTS.md`, `README.md`, `docs/roadmap.md` (`DONE` after green tests / LGTM).

---

### P08. Spring AI Evaluators and GenAI observability

#### P08 spec

**Date:** 2026-12-06  
**Status:** DONE

##### Intent

Practice Spring AI's native `Evaluator` API for non-deterministic RAG grounding checks, and add lightweight GenAI observability (Micrometer `gen_ai.*` + Zipkin) plus a one-click chat session-event dump for local prompt debugging.

##### Goals

- Opt-in Maven profile `-Pevals` runs reference scenarios with `RelevancyEvaluator` and `FactCheckingEvaluator` (and expected tool-name checks) against Ollama or OpenRouter.
- Optional Docker Compose profile `observability` runs Zipkin; Spring profile `observability` enables chat/tool observation content logging and 100% trace sampling.
- `GET /chats/{chatId}/trace` returns `ai_session_event` turns/tool calls as JSON; UI exposes a one-click Trace action.

##### Non-goals

- Arize Phoenix or Grafana Tempo.
- Always-on prompt/completion logging in the default profile.
- Forcing live-LLM evals in GitHub Actions CI.
- Changing `/ask`, `/ask/stream`, `/ask/decisions`, or MCP tool contracts.

##### Constraints

- Keep `mvn clean test` (without `-Pevals`) and UI Vitest gates green.
- Content logging only under Spring profile `observability`.
- Trace endpoint requires `X-User-Id` and chat ownership (same as `GET /chats/{chatId}`).
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0801** – Surefire excludes `**/evals/**` by default; profile `evals` includes them. Scenarios use Spring AI evaluators; gate with reachable Ollama or `OPENROUTER_API_KEY`.
2. **AI-0802** – `spring-boot-starter-zipkin` + `application-observability.yml` + Compose service `zipkin` under `--profile observability`.
3. **AI-0803** – Repository reads all `ai_session_event` rows for the session; controller returns `ChatTraceResponse`; UI Trace button fetches and shows JSON.

---

#### P08 implementation plan

> **Workspace skills:** `.agents/skills/ui-test-suite/SKILL.md` for UI tests; assistant tests under `assistant/src/test`.

**Architecture:** Add opt-in Evaluator ITs under `evals/`. Wire Zipkin/Micrometer via Boot starter and an observability profile. Expose chat session-event JSON for local debugging.

##### Global Constraints

- Default CI and `mvn clean test` must not call a live LLM.
- Observation content logging stays off unless profile `observability` is active.
- Trace JSON is scoped to the advising user who owns the chat.

##### Review Focus

- `-Pevals` is opt-in; default Surefire excludes eval packages.
- Zipkin is optional Compose profile; assistant starts without it.
- Trace endpoint 404s for unknown chat or wrong user; UI Trace disabled without a real chat id.

###### Task 1: Roadmap + Evaluator tests (`-Pevals`)

**Files:** `docs/roadmap.md`, `assistant/pom.xml`, `assistant/src/test/java/.../evals/*`, fixtures.

###### Task 2: Zipkin + observation profile

**Files:** `assistant/pom.xml`, `application-observability.yml`, `docker-compose.yaml`, `example.env`, README.

###### Task 3: Chat trace API + UI

**Files:** `ChatMemoryRepository`, `ChatDirectoryService`, `ChatDirectoryController`, DTOs, tests, `ui/src/api.ts`, UI components, Vitest, `http/ask.http`.

###### Task 4: Docs

**Files:** `AGENTS.md`, `README.md`, `docs/roadmap.md` (`DONE` after green tests / LGTM).

---

### P09. External search tool and generative UI charts

#### P09 spec

**Date:** 2026-12-06  
**Status:** DONE

##### Intent

Practice progressive tool disclosure with Spring AI `ToolSearchToolCallingAdvisor`, optional cached external search tools, and generative UI chart blocks inside chat.

##### Goals

- Optional `webSearch` (Tavily) and `getMarketSnapshot` (Finnhub) local `@Tool`s, enabled only when API keys are set, cached with `@Cacheable` + Caffeine.
- `emitChart` local tool that emits bar/donut chart specs on completed answers; UI renders lightweight SVG.
- Enable `ToolSearchToolCallingAdvisor` (Lucene index) so tool schemas are disclosed on demand.

##### Non-goals

- Paid search always on in CI or default local demos without keys.
- Heavy chart libraries (Chart.js, D3, etc.).
- Enterprise rate limiting, vendor failover, or multi-provider search aggregation.
- Changing MCP write-tool confirmation policy.

##### Constraints

- Keep `/ask`, `/ask/stream`, `/ask/decisions`, `/proposals/*`, MCP `/api/*`, and Vitest gates green.
- Draft ChatClient stays read-only MCP (no external search on draft).
- Charts/suggestions/citations clear when `pendingToolCalls` is set.
- Follow ASD-STE100 / УТР in docs; do not add `Co-authored-by` trailers.

##### Design

1. **AI-0901** – Conditional Tavily/Finnhub tools + Caffeine cache; wire into main ChatClient and `toolCallingOptions()`.
2. **AI-0902** – `emitChart` + `ChartBridge` → `charts` on `AnswerResponse` / `AnswerStreamEvent` → SVG in UI.
3. **AI-0903** – `spring-ai-starter-tool-search-advisor` with Lucene; align session id with SessionAdvisors.

---

#### P09 implementation plan

> **Workspace skills:** `.agents/skills/ui-test-suite/SKILL.md` for UI tests; assistant tests under `assistant/src/test`.

**Architecture:** Add local `@Tool` beans for search and charts on `proposalAssistantChatClient`. Enable ToolSearch advisor via Boot properties. Extend answer DTOs and UI chip-row pattern for charts.

##### Global Constraints

- Missing API keys omit search tools (no startup failure).
- `toolCallingOptions()` must include local + MCP callbacks.
- Keep `ToolIterationLoggingAdvisor` working inside the tool-search loop.

##### Review Focus

- External tools absent when keys blank; cache avoids repeat HTTP.
- Charts only on completed answers; confirmation card hides charts.
- Tool search does not break confirmation, tool events, or decide continuation.

###### Task 1: External search tools + cache

**Files:** properties, `ExternalMarketTools`, `CacheConfig`, `AssistantConfiguration`, `ChatAssistantService`, `AssistantConstants`, `example.env`, unit tests.

###### Task 2: Chart tool + UI SVG

**Files:** DTOs, `ChartTools` / `ChartBridge`, answer DTOs, `ChatAssistantService`, UI types/state/chat-service/ui-components/styles, Vitest.

###### Task 3: ToolSearchToolCallingAdvisor

**Files:** `assistant/pom.xml`, `application.yml`, config test.

###### Task 4: Docs

**Files:** `AGENTS.md`, `README.md`, `docs/roadmap.md` (`DONE` after green tests / LGTM).
