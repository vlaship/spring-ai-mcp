# Finance Proposal Assistant – Spring AI MCP Agents

[![License](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Java Version](https://img.shields.io/badge/Java-25-orange)](https://www.oracle.com/java/technologies/javase-downloads.html)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.2.0-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![Spring AI](https://img.shields.io/badge/Spring%20AI-2.1.0-blue.svg)](https://docs.spring.io/spring-ai/reference/)

Demo workspace showcasing AI-assisted workflows for **Finance Proposal Assistant**, helping financial advisors create investment proposals. Features Spring AI 2.1 with MCP (Model Context Protocol) Streamable HTTP tool calling and RAG (Retrieval-Augmented Generation) over pgvector.

## Components

* **Assistant Service** (`assistant/`) - Spring Boot AI assistant with REST and NDJSON streaming endpoints, persistent chat history, RAG over pgvector, and MCP tool integration
* **MCP Server** (`mcp-server/`) - Spring Boot MCP server exposing financial proposal tools and guided prompts over Streamable HTTP (`/mcp`), plus direct REST endpoints (`/api/*`) and Swagger UI
* **Web UI** (`ui/`) - TypeScript web interface with Vitest unit, integration, and Fast-Check property-based tests

## Repository Structure

| Folder | Description |
| --- | --- |
| `assistant/` | Spring Boot assistant service (`proposal-assistant-service`) with chat, draft/critique/rationale, multimodal, memory, observability, and embedding APIs (`/ask`, `/ask/stream`, `/ask/multimodal`, `/ask/decisions`, `/transcribe`, `/proposals/draft`, `/proposals/critique`, `/proposals/rationale`, `/users`, `/chats`, `/chats/{chatId}/trace`, `GET|POST|DELETE /embeddings`) |
| `mcp-server/` | Spring Boot MCP server (`proposal-mcp-service`) hosting proposal tools, prompts, and `/api/*` endpoints |
| `ui/` | TypeScript web interface (`finance-proposal-ui`) with Vitest coverage gates |
| `http/` | HTTP request samples (`ask.http`) for manual testing |
| `docs/roadmap.md` | Roadmap: agentic AI feature backlog and package specs/plans |
| `docker-compose.yaml`, `.env`, `example.env` | Infrastructure and environment configuration |
| `AZURE_OPENAI_SETUP.md` | Guide for configuring Azure OpenAI (`azure` profile) |
| `OPENROUTER_SETUP.md` | Guide for configuring OpenRouter (`openrouter` profile) |

## Key Features

* **Financial Proposal Workflow** - Retrieve clients by 4-character FA ID, inspect accounts, evaluate risk profiles, browse investment models, and create proposals
* **Modular RAG** - `RetrievalAugmentationAdvisor` with query rewrite, optional metadata `ragFilter`, pgvector tables (`vector_store_small` / `vector_store_large`), embedding list/delete, and inline source citations
* **Chat Memory** - JDBC-persisted conversation history (`MessageChatMemoryAdvisor`) with automatic title generation
* **MCP Tools & Prompts** - Spring AI 2.1 `@McpTool` and `@McpPrompt` over Streamable HTTP (`/mcp`) with structured `McpToolResult`/`McpToolError` responses, PostgreSQL-backed domain data (`MCP_DB_SCHEMA`), validation/metrics/`queryData` tools, virtual threads, and configurable `MCP_CLIENT_REQUEST_TIMEOUT` (default `30s`)
* **Guardrails** - `SafeGuardAdvisor` plus `<data>` delimiters around RAG context on the assistant chat client
* **Multi-Model Support** - Ollama, OpenAI, Azure OpenAI ([AZURE_OPENAI_SETUP.md](./AZURE_OPENAI_SETUP.md)), OpenRouter ([OPENROUTER_SETUP.md](./OPENROUTER_SETUP.md)), and LM Studio profiles
* **TypeScript UI** - Modern web interface with dark/light/auto theme support
* **External search & charts (P09)** - Optional Tavily `webSearch` / Finnhub `getMarketSnapshot` (cached; keys in `.env`), inline SVG bar/donut charts from `emitChart`, and Lucene `ToolSearchToolCallingAdvisor` for progressive tool disclosure

## Proposal Creation UX

Advisors create proposals in two ways:

1. **Confirmation card.** When chat pauses on `createProposal`, the UI shows the arguments and **Allow** / **Deny**. Those buttons call `POST /ask/decisions`.
2. **Proposal builder.** A side panel loads clients, accounts, risks, and models from MCP REST and submits `POST /api/proposals`. Advisors can fill the form from a note (`POST /proposals/draft`), challenge the draft (`POST /proposals/critique`), and generate a client-facing rationale (`POST /proposals/rationale`).
3. **Chat** stays available for questions and recommendations, with optional follow-up suggestion chips, RAG citation chips, and inline charts on completed answers. Streaming shows live MCP tool progress and a **Stop** button that aborts generation.

Details for agents: [AGENTS.md – Proposal Creation UX](./AGENTS.md#proposal-creation-ux). Spec, plan, and feature backlog: [docs/roadmap.md](./docs/roadmap.md).

## Quick Start

### Docker Compose

```bash
# Configure environment
cp example.env .env
# Edit .env with your API keys and database settings

# Start all services
docker compose up -d

# Access the application
open http://localhost:3000
```

**Service URLs:**
- Web UI: http://localhost:3000
- Assistant API: http://localhost:8081/proposal-assistant-service
- MCP Server: http://localhost:8082/mcp
- Swagger UI (MCP Server REST API): http://localhost:8082/swagger-ui.html
- PostgreSQL: localhost:5432
- Ollama: http://localhost:11434
- Zipkin (optional): http://localhost:9411 — start with `docker compose --profile observability up zipkin -d`, then run the assistant with Spring profile `observability` (for example `ollama,observability`)

### Local Development

**Prerequisites:** Java 25, Maven 3.9+, Node.js 22+, Docker Desktop

```powershell
# 1. Configure environment
cp example.env .env

# 2. Start infrastructure
docker compose up postgres ollama -d

# 3. Create schema and pgvector extension in PostgreSQL
# CREATE SCHEMA IF NOT EXISTS public;
# CREATE EXTENSION IF NOT EXISTS vector;

# 4. Run services (separate terminals)
cd mcp-server; mvn spring-boot:run
cd assistant; mvn spring-boot:run -Dspring-boot.run.profiles=ollama
cd ui; npm ci; npm start
```

## API Reference

### Assistant Service (`http://localhost:8081/proposal-assistant-service`)

**Required Header:** `X-User-Id` (UUID from `/users` endpoint)

| Endpoint | Description |
| --- | --- |
| `GET /users` | List demo financial advisors |
| `GET /chats` | List chats for current user |
| `GET /chats/{chatId}` | Get chat message history |
| `GET /chats/{chatId}/trace` | Dump `ai_session_event` turns/tool calls as JSON |
| `GET /ask?question=...&chatId=...&ragFilter=...` | Send question to assistant; optional Modular RAG metadata filter; may return `pendingToolCalls`, `suggestions`, or `citations` |
| `GET /ask/stream?question=...&chatId=...&ragFilter=...` | Stream assistant response as NDJSON; may emit `toolEvent` progress; final event may include `pendingToolCalls`, `suggestions`, or `citations` |
| `POST /ask/multimodal` | Multipart NDJSON stream with optional image/PDF files (images as Spring AI `Media`; PDFs via Tika `<data>` text) |
| `POST /transcribe` | Optional audio transcription (`TranscriptionModel`; openai profile) |
| `POST /ask/decisions` | Allow or deny paused tool calls (`ToolCallDecisionsRequest`) |
| `POST /proposals/draft` | Structured builder draft from a free-text note (`ProposalDraftResponse`) |
| `POST /proposals/critique` | Structured devil's-advocate critique (`ProposalCritiqueResponse`) |
| `POST /proposals/rationale` | Evaluator-Optimizer client-facing rationale (`ProposalRationaleResponse`) |
| `POST /embeddings` | Asynchronously ingest documents into `VectorStore` (promotes `category` / `riskLevel` / `title`) |
| `GET /embeddings` | List ingested document titles and metadata |
| `DELETE /embeddings/{id}` | Delete one embedding document |
| `GET /mcp/prompts` | List MCP prompts from the connected MCP server |
| `POST /mcp/prompts/{name}` | Render an MCP prompt with optional arguments |

### MCP Server (`http://localhost:8082`)

* **MCP Streamable HTTP**: `http://localhost:8082/mcp`
* **Swagger UI**: `http://localhost:8082/swagger-ui.html`
* **MCP Tools**: domain tools plus `collectInvestmentPreferences` / `generateProposalSummary` (returning `McpToolResult<T>` with `McpToolError(code, message, hint)` on validation/execution errors); tools publish `readOnlyHint` / `destructiveHint` / `idempotentHint`
* **MCP Prompts**: `get-client-accounts`, `create-investment-proposal`, `analyze-client-risk`, `list-all-clients` (with completions)
* **MCP Resources**: `proposal://models/{modelId}`, `proposal://guidelines/suitability`
* **REST Endpoints**: `GET /api/clients?faId=...`, `POST /api/accounts`, `POST /api/risks`, `POST /api/models`, `POST /api/proposals`

## Testing

```powershell
cd mcp-server; mvn clean test
cd assistant; mvn clean test
# Optional live Evaluator scenarios (Ollama or OPENROUTER_API_KEY):
# cd assistant; mvn test -Pevals
cd ui; npm run type-check; npm run build:all; npm run test:ci
```

## License

MIT – see [LICENSE](./LICENSE).
