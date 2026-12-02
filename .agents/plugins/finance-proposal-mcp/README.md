# Finance Proposal MCP

This workspace plugin connects Antigravity to the local `mcp-server` service (`McpTools` and `McpPrompts`) over Streamable HTTP at `http://localhost:8082/mcp`.

## Usage

1. Start `mcp-server`:

   ```powershell
   cd mcp-server
   mvn spring-boot:run
   ```

2. Enable **Finance Proposal MCP** in Antigravity Customizations.

This plugin ships disabled by default so offline sessions do not fail MCP connection checks when `mcp-server` is not running.
