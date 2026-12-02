---
name: local-dev-stack
description: >-
  Start, configure, and verify the local Finance Proposal Assistant development
  stack (PostgreSQL pgvector, Ollama, mcp-server, assistant, embeddings, and UI).
  Use when asked to run the services locally, initialize the database or vector
  store, or troubleshoot port and MCP connection mismatches.
---

# Local Development Stack

Use this runbook to start and verify the Finance Proposal Assistant services locally on Windows.

## 1. Check Environment Configuration

1. Verify that `.env` exists at the repository root.
2. If `.env` does not exist, copy `example.env` to `.env` and set `DB_USER`, `DB_PASS`, `DB_NAME`, `DB_SCHEMA`, `OPENAI_API_KEY`, `OPENROUTER_API_KEY`, or `AZURE_OPENAI_*` variables as needed.

## 2. Start PostgreSQL and Ollama

Start the infrastructure containers from the repository root:

```powershell
docker compose up postgres ollama -d
```

Ensure the target schema and `vector` extension exist in PostgreSQL before starting `assistant`:

```sql
CREATE SCHEMA IF NOT EXISTS <DB_SCHEMA>;
CREATE EXTENSION IF NOT EXISTS vector;
```

## 3. Start `mcp-server`

Run the MCP server on port `8082` (Streamable HTTP endpoint `/mcp`, Swagger UI `/swagger-ui.html`):

```powershell
cd mcp-server
mvn spring-boot:run
```

## 4. Start `assistant`

Run the assistant service on port `8081` (context path `/proposal-assistant-service`):

```powershell
cd assistant
mvn spring-boot:run -Dspring-boot.run.profiles=ollama
```

- **OpenAI, OpenRouter, or LM Studio**: `spring-ai-starter-model-openai` is already active in `assistant/pom.xml`. Use `-Dspring-boot.run.profiles=openai`, `openrouter` (see `OPENROUTER_SETUP.md`), or `llm-studio`.
- **Azure OpenAI**: Follow `AZURE_OPENAI_SETUP.md` before using the `azure` profile.
- **Embeddings**: `POST` financial strategy documents to `http://localhost:8081/proposal-assistant-service/embeddings` (see `http/ask.http`).

## 5. Start `ui`

```powershell
cd ui
npm ci
npm start
```

The UI is served at `http://localhost:3000` and connects to `http://localhost:8081/proposal-assistant-service` by default (override with `$env:ASSISTANT_URL`).

## 6. Verify Endpoints

- `mcp-server` health: `GET http://localhost:8082/actuator/health`
- `mcp-server` Swagger UI: `http://localhost:8082/swagger-ui.html`
- `assistant` health: `GET http://localhost:8081/proposal-assistant-service/actuator/health`
- Demo advisors: `GET http://localhost:8081/proposal-assistant-service/users`
- Ask endpoint: `GET http://localhost:8081/proposal-assistant-service/ask?question=List%20clients%20for%20FA01` with header `X-User-Id: 00000000-0000-0000-0000-000000000001`
