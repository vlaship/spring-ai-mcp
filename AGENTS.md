# Agents Overview

This repository hosts two Spring Boot applications and one TypeScript web UI for **Finance Proposal Assistant** (`dev.vlaship.ai.proposal`), an AI-assisted platform for financial advisors creating investment proposals.

## Repository Layout

| Folder / File | Description |
| --- | --- |
| `assistant/` | Spring Boot AI assistant service (`proposal-assistant-service`) with REST, streaming, embedding, and chat directory APIs. |
| `mcp-server/` | Spring Boot MCP server (`proposal-mcp-service`) exposing financial proposal tools, prompts, and `/api/*` REST endpoints. |
| `ui/` | TypeScript web interface (`finance-proposal-ui`) for chat interactions and advisor switching. |
| `http/` | Sample HTTP requests (`ask.http`) for manual endpoint testing. |
| `.agents/` | Antigravity workspace skills and the `finance-proposal-mcp` plugin. |
| `docker-compose.yaml`, `.env`, `example.env` | Local infrastructure and environment configuration for PostgreSQL (pgvector), Ollama, and services. |
| `AZURE_OPENAI_SETUP.md` | Configuration guide for the `azure` Spring profile. |
| `OPENROUTER_SETUP.md` | Configuration guide for the `openrouter` Spring profile. |

## Tech Stack and Build Commands

- **Backend**: Java 25, Maven 3.9+, Spring Boot `4.2.0`, Spring AI `2.1.0`, MapStruct `1.6.3`, SpringDoc OpenAPI `3.2.1`, Lombok `1.18.48`, JSpecify (`@NullMarked` / `@Nullable`), Liquibase, PostgreSQL 18 (`pgvector/pgvector:pg18`).
- **Frontend**: Node.js 22+, TypeScript `7.0`, Vitest `5`, Happy DOM, MSW, Fast-Check.
- **Commands**:
  - `mcp-server`: `cd mcp-server; mvn clean test` and `mvn spring-boot:run`
  - `assistant`: `cd assistant; mvn clean test` (excludes `**/evals/**`) and `mvn spring-boot:run -Dspring-boot.run.profiles=ollama`. Opt-in Evaluator scenarios: `mvn test -Pevals` with Ollama running or `OPENROUTER_API_KEY` set (prefers Ollama when reachable).
  - `ui`: `cd ui; npm ci; npm run build:all; npm run type-check; npm run test:ci` and `npm start`

## Assistant Application (`assistant/`)

- **Artifact & Port**: `proposal-assistant-service`, context path `/proposal-assistant-service`. Runs on port `8081` (`SERVER_PORT` override supported).
- **Endpoints**:
  - `GET /ask?question=...&chatId=...&ragFilter=...` (`AssistantController`) – synchronous Q&A; requires `X-User-Id` UUID header. Optional `ragFilter` is a Spring AI `Filter.Expression` text (for example `category == 'Risk Policy'`). May return `pendingToolCalls` when `createProposal` waits for confirmation. Completed answers may include `suggestions`, RAG `citations`, and optional `charts` (omitted when `pendingToolCalls` exist).
  - `POST /ask/decisions` (`AssistantController`) – allow/deny paused tool calls (`ToolCallDecisionsRequest`); requires `X-User-Id` UUID header. Non-blank deny `message` values are stored in `advisor_memory` for `ClientMemoryAdvisor`. Continuation answers may include `charts` from local tools.
  - `GET /ask/stream?question=...&chatId=...&ragFilter=...` (`AssistantController`) – NDJSON streaming (`application/x-ndjson`, `Flux<AnswerStreamEvent>`); requires `X-User-Id` UUID header. Intermediate events may include `toolEvent` (`started` / `finished`). Final event may include `pendingToolCalls`, `suggestions`, `citations`, or `charts` (charts omitted when `pendingToolCalls` exist). Client disconnect / `AbortController` cancels the Reactor `Flux`.
  - `POST /ask/multimodal` (`AssistantController`) – multipart chat stream (question + up to 3 image/PDF files) producing the same NDJSON `AnswerStreamEvent` contract; images use Spring AI `Media`, PDFs use `TikaDocumentReader` text inside `<data>` tags.
  - `POST /transcribe` (`TranscriptionController`) – optional audio transcription (`TranscriptionModel`); present when `spring.ai.model.audio.transcription=openai` (openai profile).
  - `POST /proposals/draft` (`ProposalAiController`) – structured builder draft from a free-text note via `ChatClient.entity(ProposalDraftResponse)`; requires `X-User-Id` UUID header.
  - `POST /proposals/critique` (`ProposalAiController`) – structured devil's-advocate critique via `ChatClient.entity(ProposalCritiqueResponse)`; requires `X-User-Id` UUID header.
  - `POST /proposals/rationale` (`ProposalAiController`) – Evaluator-Optimizer writer/critic loop (at most one revision) returning `ProposalRationaleResponse`; requires `X-User-Id` UUID header.
  - `POST /embeddings` (`EmbeddingController`) – async (`@Async`, `202 Accepted`) ingestion of `List<EmbeddingDocumentRequest>` into `VectorStore` (promotes `category` / `riskLevel` / `title` metadata).
  - `GET /embeddings` (`EmbeddingController`) – lists ingested document titles/metadata from the active pgvector table.
  - `DELETE /embeddings/{id}` (`EmbeddingController`) – deletes one document from the vector store.
  - `GET /users` (`ChatDirectoryController`) – lists demo financial advisors.
  - `GET /chats` (`ChatDirectoryController`) – lists chat summaries for `X-User-Id`.
  - `GET /chats/{chatId}` (`ChatDirectoryController`) – returns message history for `X-User-Id` and `chatId`.
  - `GET /chats/{chatId}/trace` (`ChatDirectoryController`) – dumps `ai_session_event` rows (all event types) as JSON for local prompt debugging; requires `X-User-Id` and chat ownership.
  - `GET /mcp/prompts` (`McpPromptController`) – lists MCP prompts from the connected `proposal-mcp` client; requires `X-User-Id`.
  - `POST /mcp/prompts/{name}` (`McpPromptController`) – renders a prompt with optional `arguments` map; requires `X-User-Id`.
- **Spring AI Configuration (`AssistantConfiguration`)**:
  - `proposalAssistantChatClient`: uses `AssistantConstants.ASSISTANT_SYSTEM_PROMPT`, `SafeGuardAdvisor`, `ClientMemoryAdvisor` (injects recent `advisor_memory` facts in `<memory>` tags), Modular RAG `RetrievalAugmentationAdvisor` (`RewriteQueryTransformer` + `VectorStoreDocumentRetriever` + `ContextualQueryAugmenter` with `<data>` delimiters and `allowEmptyContext(true)`), `ToolIterationLoggingAdvisor` (order inside `ToolCallingAdvisor`; emits optional `ToolEventBridge` progress for `/ask/stream`), JDBC session memory (`SessionService` from `spring-ai-starter-model-session-jdbc`, `SessionAdvisors` with `EventFilter.lastN(20)` at `ToolCallingAdvisor.DEFAULT_ORDER + 100` so memory stays inside the tool loop, scoped by `SessionAdvisors.session(chatId)`), Lucene `ToolSearchToolCallingAdvisor` (enabled in `application.yml`; session key `chat_memory_conversation_id`), and `defaultTools(SyncMcpToolCallbackProvider, localAssistantTools)`. `localAssistantTools` always includes `ChartTools.emitChart` and, when keys are set, optional `ExternalMarketTools` (`webSearch` / `getMarketSnapshot`, Caffeine `@Cacheable`). `createProposal` and `updateProposal` require human confirmation via `spring.ai.tools.confirmation.tools` plus a `ToolCallConfirmationPolicy` bean.
  - `summarizeClient` / `suggestClient` / RAG rewrite: may use `assistant.utility.model` (`ASSISTANT_UTILITY_MODEL`) via per-client `ChatOptions` on the same `ChatModel` bean. No-tool clients opt out of ToolSearch via `AdvisorParams.toolCallingAdvisorAutoRegister(false)`.
  - `proposalDraftChatClient`: read-only MCP tools (excludes confirmation write tools) for `POST /proposals/draft`; uses an explicit `ToolCallingAdvisor` so ToolSearch does not require a chat session id.
  - `proposalCritiqueChatClient` / `rationaleWriterChatClient` / `rationaleCriticChatClient`: no-tool clients for critique and Evaluator-Optimizer rationale (ToolSearch auto-registration disabled).
- **Profiles**:
  - `ollama`: `llama3.2:3b` chat + `nomic-embed-text` (768 dimensions, `vector_store_small`). `spring.ai.model.audio.transcription=none`.
  - `openai`: `gpt-5-nano` chat + `text-embedding-3-small` (1536 dimensions, `vector_store_large`); Whisper transcription enabled.
  - `azure`: Microsoft Foundry through the OpenAI starter (`spring.ai.openai.chat.microsoft-foundry=true`, deployment `gpt-4o` + `text-embedding-3-small`, 1536 dimensions, `vector_store_large`). `spring-ai-starter-model-azure-openai` is not part of Spring AI 2.1.
  - `openrouter`: OpenRouter gateway at `https://openrouter.ai/api/v1` (`openai/gpt-4o-mini` chat + `openai/text-embedding-3-small`, 1536 dimensions, `vector_store_large`; configurable via `OPENROUTER_*` env vars).
  - `llm-studio`: OpenAI-compatible LM Studio at `http://127.0.0.1:12345/v1` (768 dimensions, `vector_store_small`).
  - `docker`: container environment overrides (`MCP_SERVER_URL=http://mcp-server:8082/mcp`).
  - `observability`: enables Spring AI chat/tool observation content logging and 100% Micrometer/Zipkin sampling (`application-observability.yml`, `ZIPKIN_ENDPOINT`). Pair with Compose profile `observability` (`docker compose --profile observability up zipkin`).
- **Database Prerequisites**:
  - Liquibase (`db/changelog/db.changelog-master.yaml`) creates `users`, `chats`, `spring_ai_chat_memory`, `ai_session`, `ai_session_index`, `ai_session_event`, `advisor_memory`, `vector_store_small`, and `vector_store_large`, and loads `users.csv`. New turns are stored in `ai_session_event`. `GET /chats/{chatId}` reads that log and the older `spring_ai_chat_memory` rows. `GET /chats/{chatId}/trace` returns all `ai_session_event` types for the session.
  - Before first startup, create the target schema and `vector` extension in PostgreSQL:

  ```sql
  CREATE SCHEMA IF NOT EXISTS ${DB_SCHEMA};
  CREATE EXTENSION IF NOT EXISTS vector;
  ```

  - `mcp-server` creates schema `${MCP_DB_SCHEMA:mcp}` on startup before Liquibase runs.

## Proposal MCP Service (`mcp-server/`)

- **Artifact & Port**: `proposal-mcp-service` on port `8082` (`SERVER_PORT` override supported).
- **Transport**: MCP **Streamable HTTP** (`spring.ai.mcp.server.protocol=STREAMABLE`, default endpoint `/mcp`, `tool-change-notification=true`, `spring.threads.virtual.enabled=true`) via `spring-ai-starter-mcp-server-webmvc`. `assistant/src/main/resources/application.yml` connects via `spring.ai.mcp.client.streamable-http.connections.proposal-mcp.url` with `spring.ai.mcp.client.request-timeout` (`MCP_CLIENT_REQUEST_TIMEOUT`, default `30s`).
- **Database**: Shares the Compose `postgres` service. Liquibase loads schema `${MCP_DB_SCHEMA:mcp}` with CSV seed data for clients, accounts, risks, models, and securities. Created proposals are persisted.
- **MCP Tools (`McpTools`, `McpProtocolTools`)**: `getClientsByFaId`, `getAccountsByClient`, `getRisksByClient`, `getModelsByRisk`, `validateProposal`, `calculateMetrics`, `queryData`, `getProposal`, `listProposals`, `createProposal`, `updateProposal`, plus experimental `collectInvestmentPreferences` (elicitation) and `generateProposalSummary` (sampling). Tools use `@McpTool` / `@McpToolParam` with `readOnlyHint` / `destructiveHint` / `idempotentHint`. Each tool returns `McpToolResult<T>` (`success`, `data`, or `McpToolError(code, message, hint)`). `queryData` is SELECT-only over `v_clients` / `v_accounts` / `v_proposals`.
- **MCP Prompts (`McpPrompts`)**: `get-client-accounts`, `create-investment-proposal`, `analyze-client-risk`, `list-all-clients` using `@McpPrompt` and `@McpArg`, with `@McpComplete` for `faId` / related args.
- **MCP Resources (`McpResources`)**: `proposal://models/{modelId}` fact sheets and `proposal://guidelines/suitability`, with `@McpComplete` for model ids.
- **Assistant MCP client handlers**: `ProposalMcpClientHandlers` registers `@McpSampling` / `@McpElicitation` for connection `proposal-mcp` (demo defaults: currency `USD`, horizon `5` years).
- **REST API & Swagger**: `ProposalController` exposes `/api/clients`, `/api/accounts`, `/api/risks`, `/api/models`, `/api/proposals` (POST create, GET list by `clientId`, GET by id, PUT update); Swagger UI is at `/swagger-ui.html`.

## Web UI (`ui/`)

- **Package & Port**: `finance-proposal-ui` on port `3000`.
- **Architecture**: Framework-free TypeScript client (`src/app.ts`, `src/chat-service.ts`, `src/state.ts`, `src/dom.ts`, `src/ui-components.ts`, `src/mcp-api.ts`, `src/proposal-builder.ts`) served by `src/server.ts`.
- **Configuration**: `src/server.ts` injects `window.UI_CONFIG.assistantBaseUrl` from `ASSISTANT_URL` (defaults to `http://localhost:8081/proposal-assistant-service`) and `window.UI_CONFIG.mcpBaseUrl` from `MCP_REST_URL` (defaults to `http://localhost:8082`).
- **Testing**: Vitest suites (`tests/unit`, `tests/integration`, `tests/properties`) enforce 90% global coverage and 95% coverage on `src/state.ts` and `src/chat-service.ts`.

## Proposal Creation UX

Advisors use chat and a proposal builder.

1. **Confirmation card.** When a chat answer ends with `pendingToolCalls`, the chat shows the tool name and the arguments. **Allow** and **Deny** send one `POST /ask/decisions` request for every call that needs confirmation. An optional deny note is stored in long-term advisor memory. A page reload clears the card. HTTP 404 from `/ask/decisions` also clears the card.
2. **Proposal builder.** The side panel loads clients, accounts, risks, and models from MCP REST (`/api/clients`, `/api/accounts`, `/api/risks`, `/api/models`). The advisor enters a 4-character `faId`, selects the fields, and submits. Submit calls `POST /api/proposals`. **Fill form with AI** posts to assistant `POST /proposals/draft`. **Challenge this proposal** posts to `POST /proposals/critique`. **Generate rationale** posts to `POST /proposals/rationale`. The builder does not remove an open confirmation card.
3. **Chat.** Chat stays available for questions and recommendations. Completed answers may show suggestion chips that send the next message, compact RAG source chips from retrieved documents, and optional inline bar/donut charts from `emitChart`. Charts, suggestions, and citations clear when a confirmation card is open. MCP quick-prompt chips (from `GET /mcp/prompts`) fill the composer with a rendered prompt. During `/ask/stream`, the bubble shows live tool progress (`Calling \`getAccountsByClient\`…`). A **Stop** button aborts the fetch and cancels the backend stream; partial streamed text is kept. **Attach** uploads images/PDFs via `POST /ask/multimodal`. **Mic** uses the browser Web Speech API to fill the composer (no auto-send). **Trace** downloads `GET /chats/{chatId}/trace` JSON for the active saved chat.

MCP tools and the assistant confirmation policy stay in place.

### External search, charts, and tool search

- Optional local tools `webSearch` (Tavily, `WEB_SEARCH_API_KEY`) and `getMarketSnapshot` (Finnhub, `MARKET_DATA_API_KEY`), cached with Caffeine (`@Cacheable`). Blank keys omit the tools (`@ConditionalOnExpression`).
- Local `emitChart` tool queues bar/donut specs on `AnswerResponse` / `AnswerStreamEvent.charts` via `ChartBridge` in tool context; UI renders lightweight SVG/CSS charts (donut includes a legend) under the assistant message.
- `ToolSearchToolCallingAdvisor` is enabled (`spring.ai.chat.client.tool-search-advisor`, Lucene index, session id `chat_memory_conversation_id` aligned with `SessionAdvisors`). Non-session ChatClients opt out so draft/critique/rationale/summarize/suggest do not require a conversation id.

## Coding Conventions

- **Java**: Java 25 records and syntax, `@NullMarked` / `@Nullable` (JSpecify), `@RequiredArgsConstructor` constructor injection, `@Slf4j` logging, MapStruct `1.6.3` mappers.
- **UI**: Strict TypeScript (`npm run type-check`) and Vitest coverage gates (`npm run test:ci`).
- **Git / PRs**: Do **not** add `Co-authored-by` trailers (including Cursor / `cursoragent@cursor.com`) to commits, PR descriptions, or squash-merge messages.

## Communication Style
Enforce strict Controlled Technical Language across all responses:
- **English output:** Adhere to **ASD-STE100 (Simplified Technical English)**.
- **Russian output:** Adhere to **УТР (Упрощенный технический русский)** per **ГОСТ Р 58049-2017** («Перевод эксплуатационной документации на изделия авиационной техники с/на иностранные языки»).
