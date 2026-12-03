# Agents Overview

This repository hosts two Spring Boot applications and one TypeScript web UI for **Finance Proposal Assistant** (`dev.vlaship.ai.proposal`), an AI-assisted platform for financial advisors creating investment proposals.

## Repository Layout

| Folder / File | Description |
| --- | --- |
| `assistant/` | Spring Boot AI assistant service (`proposal-assistant-service`) with REST, streaming, embedding, and chat directory APIs. |
| `mcp-server/` | Spring Boot MCP server (`proposal-mcp-service`) exposing financial proposal tools, prompts, and `/api/*` REST endpoints. |
| `ui/` | TypeScript web interface (`finance-proposal-ui`) for chat interactions and advisor switching. |
| `http/` | Sample HTTP requests (`ask.http`) for manual endpoint testing. |
| `docs/roadmap.md` | The only roadmap document: agentic AI feature backlog (Part 1) and spec + plan of each package in work (Part 2). |
| `.agents/` | Antigravity workspace skills and the `finance-proposal-mcp` plugin. |
| `docker-compose.yaml`, `.env`, `example.env` | Local infrastructure and environment configuration for PostgreSQL (pgvector), Ollama, and services. |
| `AZURE_OPENAI_SETUP.md` | Configuration guide for the `azure` Spring profile. |
| `OPENROUTER_SETUP.md` | Configuration guide for the `openrouter` Spring profile. |

## Tech Stack and Build Commands

- **Backend**: Java 25, Maven 3.9+, Spring Boot `4.2.0`, Spring AI `2.1.0`, MapStruct `1.6.3`, SpringDoc OpenAPI `3.2.1`, Lombok `1.18.48`, JSpecify (`@NullMarked` / `@Nullable`), Liquibase, PostgreSQL 18 (`pgvector/pgvector:pg18`).
- **Frontend**: Node.js 22+, TypeScript `7.0`, Vitest `5`, Happy DOM, MSW, Fast-Check.
- **Commands**:
  - `mcp-server`: `cd mcp-server; mvn clean test` and `mvn spring-boot:run`
  - `assistant`: `cd assistant; mvn clean test` and `mvn spring-boot:run -Dspring-boot.run.profiles=ollama`
  - `ui`: `cd ui; npm ci; npm run build:all; npm run type-check; npm run test:ci` and `npm start`

## Assistant Application (`assistant/`)

- **Artifact & Port**: `proposal-assistant-service`, context path `/proposal-assistant-service`. Runs on port `8081` (`SERVER_PORT` override supported).
- **Endpoints**:
  - `GET /ask?question=...&chatId=...` (`AssistantController`) – synchronous Q&A; requires `X-User-Id` UUID header. May return `pendingToolCalls` when `createProposal` waits for confirmation.
  - `POST /ask/decisions` (`AssistantController`) – allow/deny paused tool calls (`ToolCallDecisionsRequest`); requires `X-User-Id` UUID header.
  - `GET /ask/stream?question=...&chatId=...` (`AssistantController`) – NDJSON streaming (`application/x-ndjson`, `Flux<AnswerStreamEvent>`); requires `X-User-Id` UUID header. Final event may include `pendingToolCalls`.
  - `POST /embeddings` (`EmbeddingController`) – async (`@Async`, `202 Accepted`) ingestion of `List<EmbeddingDocumentRequest>` into `VectorStore`.
  - `GET /users` (`ChatDirectoryController`) – lists demo financial advisors.
  - `GET /chats` (`ChatDirectoryController`) – lists chat summaries for `X-User-Id`.
  - `GET /chats/{chatId}` (`ChatDirectoryController`) – returns message history for `X-User-Id` and `chatId`.
- **Spring AI Configuration (`AssistantConfiguration`)**:
  - `proposalAssistantChatClient`: uses `AssistantConstants.ASSISTANT_SYSTEM_PROMPT`, `QuestionAnswerAdvisor`, `ToolIterationLoggingAdvisor` (order inside `ToolCallingAdvisor`), JDBC session memory (`SessionService` from `spring-ai-starter-model-session-jdbc`, `SessionAdvisors` with `EventFilter.lastN(20)` at `ToolCallingAdvisor.DEFAULT_ORDER + 100` so memory stays inside the tool loop, scoped by `SessionAdvisors.session(chatId)`), and `SyncMcpToolCallbackProvider` via `defaultTools`. `createProposal` requires human confirmation via `spring.ai.tools.confirmation.tools` plus a `ToolCallConfirmationPolicy` bean.
  - `summarizeClient`: uses `AssistantConstants.SUMMARY_SYSTEM_PROMPT` to generate short chat titles (max 60 characters).
- **Profiles**:
  - `ollama`: `llama3.2:3b` chat + `nomic-embed-text` (768 dimensions, `vector_store_small`).
  - `openai`: `gpt-5-nano` chat + `text-embedding-3-small` (1536 dimensions, `vector_store_large`).
  - `azure`: Microsoft Foundry through the OpenAI starter (`spring.ai.openai.chat.microsoft-foundry=true`, deployment `gpt-4o` + `text-embedding-3-small`, 1536 dimensions, `vector_store_large`). `spring-ai-starter-model-azure-openai` is not part of Spring AI 2.1.
  - `openrouter`: OpenRouter gateway at `https://openrouter.ai/api/v1` (`openai/gpt-4o-mini` chat + `openai/text-embedding-3-small`, 1536 dimensions, `vector_store_large`; configurable via `OPENROUTER_*` env vars).
  - `llm-studio`: OpenAI-compatible LM Studio at `http://127.0.0.1:12345/v1` (768 dimensions, `vector_store_small`).
  - `docker`: container environment overrides (`MCP_SERVER_URL=http://mcp-server:8082/mcp`).
- **Database Prerequisites**:
  - Liquibase (`db/changelog/db.changelog-master.yaml`) creates `users`, `chats`, `spring_ai_chat_memory`, `ai_session`, `ai_session_index`, `ai_session_event`, `vector_store_small`, and `vector_store_large`, and loads `users.csv`. New turns are stored in `ai_session_event`. `GET /chats/{chatId}` reads that log and the older `spring_ai_chat_memory` rows.
  - Before first startup, create the target schema and `vector` extension in PostgreSQL:

  ```sql
  CREATE SCHEMA IF NOT EXISTS ${DB_SCHEMA};
  CREATE EXTENSION IF NOT EXISTS vector;
  ```

## Proposal MCP Service (`mcp-server/`)

- **Artifact & Port**: `proposal-mcp-service` on port `8082` (`SERVER_PORT` override supported).
- **Transport**: MCP **Streamable HTTP** (`spring.ai.mcp.server.protocol=STREAMABLE`, default endpoint `/mcp`, `tool-change-notification=true`, `spring.threads.virtual.enabled=true`) via `spring-ai-starter-mcp-server-webmvc`. `assistant/src/main/resources/application.yml` connects via `spring.ai.mcp.client.streamable-http.connections.proposal-mcp.url` with `spring.ai.mcp.client.request-timeout` (`MCP_CLIENT_REQUEST_TIMEOUT`, default `30s`).
- **MCP Tools (`McpTools`)**: `getClientsByFaId(faId)`, `getAccountsByClient(client)`, `getRisksByClient(client)`, `getModelsByRisk(risk)`, `createProposal(request)` using `org.springframework.ai.mcp.annotation.@McpTool` and `@McpToolParam`. Each tool returns `McpToolResult<T>` (`success`, `data`, or `McpToolError(code, message, hint)`) for structured error handling.
- **MCP Prompts (`McpPrompts`)**: `get-client-accounts`, `create-investment-proposal`, `analyze-client-risk`, `list-all-clients` using `@McpPrompt` and `@McpArg`.
- **REST API & Swagger**: `ProposalController` exposes `/api/*` endpoints; Swagger UI is at `/swagger-ui.html`.

## Web UI (`ui/`)

- **Package & Port**: `finance-proposal-ui` on port `3000`.
- **Architecture**: Framework-free TypeScript client (`src/app.ts`, `src/chat-service.ts`, `src/state.ts`, `src/dom.ts`, `src/ui-components.ts`) served by `src/server.ts`.
- **Configuration**: `src/server.ts` injects `window.UI_CONFIG.assistantBaseUrl` from `ASSISTANT_URL` (defaults to `http://localhost:8081/proposal-assistant-service`).
- **Testing**: Vitest suites (`tests/unit`, `tests/integration`, `tests/properties`) enforce 90% global coverage and 95% coverage on `src/state.ts` and `src/chat-service.ts`.

## Proposal Creation UX

### Current state

- Advisors create proposals only through chat. The system prompt drives a five-step dialogue: client → accounts → risk → models → `createProposal`.
- Assistant pauses `createProposal` for human confirmation (`pendingToolCalls` on `/ask` and `/ask/stream`; resume via `POST /ask/decisions`).
- UI streams chat text only. It does **not** yet parse `pendingToolCalls`, show Allow/Deny, or call `/ask/decisions`.
- MCP already exposes the same workflow as structured REST (`/api/clients`, `/api/accounts`, `/api/risks`, `/api/models`, `/api/proposals`) and as MCP tools.

### Planned direction (hybrid form + chat)

Chat-only creation is hard to review and correct. Preferred UX keeps chat for questions and recommendations, and moves the create path onto structured controls:

1. **Tool-call confirmation card** – when the stream ends with `pendingToolCalls`, render the proposed `createProposal` arguments and Allow/Deny actions that call `POST /ask/decisions`.
2. **Proposal builder panel** – side panel (or dedicated step flow) with selects for client, accounts, risk, model/securities, and amount, fed by MCP `/api/*`. Submit creates the proposal via MCP REST `POST /api/proposals`.
3. **Chat stays optional assist** – advisors can still ask “which risk fits?”; the form remains the source of truth for field values and final submit.

Do not replace MCP tools or the confirmation policy; extend the UI to use the APIs that already exist.

Spec, plan, and the full feature backlog: [docs/roadmap.md](./docs/roadmap.md) (P00 in Part 2).

## Coding Conventions

- **Java**: Java 25 records and syntax, `@NullMarked` / `@Nullable` (JSpecify), `@RequiredArgsConstructor` constructor injection, `@Slf4j` logging, MapStruct `1.6.3` mappers.
- **UI**: Strict TypeScript (`npm run type-check`) and Vitest coverage gates (`npm run test:ci`).
- **Git / PRs**: Do **not** add `Co-authored-by` trailers (including Cursor / `cursoragent@cursor.com`) to commits, PR descriptions, or squash-merge messages.

## Communication Style
Enforce strict Controlled Technical Language across all responses:
- **English output:** Adhere to **ASD-STE100 (Simplified Technical English)**.
- **Russian output:** Adhere to **УТР (Упрощенный технический русский)** per **ГОСТ Р 58049-2017** («Перевод эксплуатационной документации на изделия авиационной техники с/на иностранные языки»).
