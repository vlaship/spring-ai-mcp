# OpenRouter Configuration Guide

This guide explains how to configure the Finance Proposal Assistant to use OpenRouter instead of OpenAI, Azure OpenAI, or Ollama.

## Prerequisites

1. An OpenRouter account
2. An OpenRouter API key from [OpenRouter Keys](https://openrouter.ai/keys)

## Configuration Steps

### 1. OpenAI Starter

Spring AI 2.1 connects to OpenRouter through `spring-ai-starter-model-openai`. That dependency is already active in `assistant/pom.xml`.

### 2. Configure Environment Variables

Add these variables to your `.env` file:

```bash
# OpenRouter Configuration
OPENROUTER_API_KEY=sk-or-v1-your-openrouter-api-key
OPENROUTER_CHAT_MODEL=openai/gpt-4o-mini
OPENROUTER_EMBEDDING_MODEL=openai/text-embedding-3-small
OPENROUTER_EMBEDDING_DIMENSIONS=1536
OPENROUTER_VECTOR_STORE_TABLE=vector_store_large
OPENROUTER_SITE_URL=http://localhost:3000
OPENROUTER_APP_TITLE=Finance Proposal Assistant
```

### 3. Run with the OpenRouter Profile

Start the assistant service locally with the `openrouter` profile:

```powershell
cd assistant
mvn spring-boot:run -Dspring-boot.run.profiles=openrouter
```

To run with Docker Compose, set `ASSISTANT_PROFILES=docker,openrouter` in `.env`, then run:

```powershell
docker compose up -d
```

## Configuration Details

The OpenRouter profile is defined in `assistant/src/main/resources/application-openrouter.yml`:

```yaml
spring:
  ai:
    model:
      chat: openai
      embedding: ${OPENROUTER_EMBEDDING_PROVIDER:openai}
    openai:
      api-key: ${OPENROUTER_API_KEY}
      base-url: ${OPENROUTER_BASE_URL:https://openrouter.ai/api/v1}
      custom-headers:
        "[HTTP-Referer]": ${OPENROUTER_SITE_URL:http://localhost:3000}
        "[X-OpenRouter-Title]": ${OPENROUTER_APP_TITLE:Finance Proposal Assistant}
      chat:
        model: ${OPENROUTER_CHAT_MODEL:openai/gpt-4o-mini}
      embedding:
        model: ${OPENROUTER_EMBEDDING_MODEL:openai/text-embedding-3-small}

    vectorstore:
      pgvector:
        dimensions: ${OPENROUTER_EMBEDDING_DIMENSIONS:1536}
        table-name: ${OPENROUTER_VECTOR_STORE_TABLE:vector_store_large}
```

### Key Configuration Options

- **OPENROUTER_BASE_URL**: OpenRouter OpenAI-compatible endpoint (`https://openrouter.ai/api/v1`).
- **OPENROUTER_CHAT_MODEL**: OpenRouter model slug with tool-calling support.
- **OPENROUTER_EMBEDDING_MODEL**: OpenRouter embedding model slug.
- **OPENROUTER_EMBEDDING_DIMENSIONS** and **OPENROUTER_VECTOR_STORE_TABLE**: Must match the selected embedding model (`1536` and `vector_store_large`, or `768` and `vector_store_small`).
- **OPENROUTER_SITE_URL** and **OPENROUTER_APP_TITLE**: Optional attribution headers (`HTTP-Referer` and `X-OpenRouter-Title`) sent to OpenRouter.
- **OPENROUTER_EMBEDDING_PROVIDER**: Defaults to `openai`. Set to `ollama` to use OpenRouter for chat and local Ollama for embeddings.

## Recommended OpenRouter Models

### Chat Models (Tool Calling)

- **openai/gpt-4o-mini**: Fast and low-cost default for proposal workflows.
- **openai/gpt-4o**: Strong general reasoning and tool calling.
- **anthropic/claude-sonnet-4**: High-quality analysis and structured tool use.
- **google/gemini-2.5-flash**: Fast responses with large context support.
- **meta-llama/llama-3.3-70b-instruct**: Open-weight model with tool support.

### Embedding Models

- **openai/text-embedding-3-small**: 1536 dimensions (`vector_store_large`).
- **thenlper/gte-base**: 768 dimensions (`vector_store_small`).

**Note**: When you change the embedding model, update `OPENROUTER_EMBEDDING_DIMENSIONS` and `OPENROUTER_VECTOR_STORE_TABLE` to match.

## Hybrid OpenRouter Chat with Ollama Embeddings

To use OpenRouter for chat and local Ollama for embeddings, set `OPENROUTER_EMBEDDING_PROVIDER=ollama`, `OPENROUTER_EMBEDDING_DIMENSIONS=768`, and `OPENROUTER_VECTOR_STORE_TABLE=vector_store_small`, then activate both profiles:

```powershell
cd assistant
mvn spring-boot:run -Dspring-boot.run.profiles=ollama,openrouter
```

## Troubleshooting

- **401 Unauthorized**: Verify that `OPENROUTER_API_KEY` is valid and active in your `.env` or shell environment.
- **404 or Model Error**: Verify that `OPENROUTER_CHAT_MODEL` and `OPENROUTER_EMBEDDING_MODEL` use valid OpenRouter `provider/model` slugs.
- **Tool Calling Errors**: Select a chat model that supports OpenAI-compatible tool calling.
- **Vector Dimension Mismatch**: Verify that `OPENROUTER_EMBEDDING_DIMENSIONS` matches the vector column size of `OPENROUTER_VECTOR_STORE_TABLE`.
