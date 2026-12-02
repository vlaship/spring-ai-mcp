---
name: mcp-tool-authoring
description: >-
  Create or update Spring AI 2.1 MCP tools and prompts in mcp-server and verify
  tool consumption in assistant over Streamable HTTP. Use when adding financial
  proposal tools or prompts, updating MCP annotations, or debugging MCP
  transport configuration.
---

# MCP Tool Authoring

Use this workflow to add or modify MCP tools and prompts in `mcp-server` and verify integration with `assistant`.

## 1. Author Tools and Prompts in `mcp-server`

1. Edit or add `@Service` classes under `mcp-server/src/main/java/dev/vlaship/ai/proposal/mcp/server/mcp/`.
2. Annotate tool methods with `org.springframework.ai.mcp.annotation.McpTool` and parameters with `org.springframework.ai.mcp.annotation.McpToolParam`.
3. Annotate prompt methods with `org.springframework.ai.mcp.annotation.McpPrompt` and prompt arguments with `org.springframework.ai.mcp.annotation.McpArg`.
   - Do not use legacy `org.springaicommunity.mcp.annotation.*` annotations.
4. Keep DTOs in `dto/`, models in `model/`, and MapStruct mappers in `mapper/` using `@NullMarked` and Java 25 records.

## 2. Verify Transport Configuration

1. Confirm `mcp-server/src/main/resources/application.yml` configures Streamable HTTP:
   - `spring.ai.mcp.server.protocol: STREAMABLE`
   - `spring.ai.mcp.server.tool-change-notification: true`
   - Default endpoint `/mcp` on port `8082`.
2. Confirm `assistant/src/main/resources/application.yml` and `application-docker.yml` connect via `spring.ai.mcp.client.streamable-http.connections.proposal-mcp.url`.
3. Confirm `AssistantConfiguration` injects `SyncMcpToolCallbackProvider` into `proposalAssistantChatClient`.

## 3. Update System Prompt and Verify Builds

1. Update `AssistantConstants.ASSISTANT_SYSTEM_PROMPT` if the assistant requires explicit instructions for new tools.
2. Run tests in both modules:

```powershell
cd mcp-server; mvn clean test
cd ..\assistant; mvn clean test
```
