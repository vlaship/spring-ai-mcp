# Product

<!-- impeccable:product-schema 1 -->

## Platform

web

## Users

- **Primary audience (dual):** Financial advisors creating investment proposals for clients, and engineers evaluating Spring Boot 4.2, Spring AI 2.1, and MCP (Streamable HTTP) workflows.
- **Situation and job:** An advisor selects a demo advisor identity (`X-User-Id`), reviews client accounts, risk profiles, and investment models (by 4-character `faId`), asks questions in AI chat, confirms or denies agent write actions, and submits or refines investment proposals in the side-panel Proposal Builder. Technical evaluators inspect live MCP tool calls, RAG citations, MCP quick prompts, human-in-the-loop confirmation cards, and exported session traces (`GET /chats/{chatId}/trace`).

## Product Purpose

Finance Proposal Assistant demonstrates end-to-end AI-assisted investment proposal creation over Spring AI 2.1 and MCP Streamable HTTP. It enables advisors to research clients, draft and critique proposals, generate client-facing rationales, and persist proposals while keeping every agent write action under explicit human control. Success means a credible, task-focused advisor workflow where AI and MCP mechanics remain transparent and inspectable.

## Positioning

Combines a working financial-advisor proposal workflow (streaming chat + structured Proposal Builder) with live, inspectable Spring AI 2.1 and MCP protocol mechanics: deterministic Java `@McpTool` calculations, human-in-the-loop tool confirmation (`POST /ask/decisions`), Modular RAG citations, MCP quick prompts, multimodal image/PDF attachments, and full session-event trace downloads.

## Operating Context

- **Local and containerized workspace:** Web UI (`ui/`, port `3000`) connected to `proposal-assistant-service` (`assistant/`, port `8081`) and `proposal-mcp-service` (`mcp-server/`, port `8082`) backed by PostgreSQL 18 (`pgvector`) and configurable LLM profiles (`ollama`, `openai`, `azure`, `openrouter`, `llm-studio`).
- **Dual creation workflows:**
  1. **AI Chat:** NDJSON streaming (`/ask/stream`), multimodal attachments (`/ask/multimodal`), voice input (Web Speech API), live MCP tool progress, stop/cancel, follow-up suggestion chips, RAG source citations, MCP quick-prompt chips (`/mcp/prompts`), and inline confirmation cards (`Allow` / `Deny` with optional deny note saved to `advisor_memory`).
  2. **Proposal Builder side panel:** Loads clients, accounts, risks, and models from MCP REST (`/api/*`), supports AI auto-draft (`POST /proposals/draft`), devil's-advocate critique (`POST /proposals/critique`), Evaluator-Optimizer rationale (`POST /proposals/rationale`), and direct submission (`POST /api/proposals`).

## Capabilities and Constraints

- **Framework-free frontend (confirmed):** Keep `ui/` as strict TypeScript (`npm run type-check`) with no frontend UI framework (no React, Vue, or CSS framework).
- **Quality gates:** Maintain existing Vitest coverage thresholds (`npm run test:ci`: 90% global coverage; 95% on `ui/src/state.ts` and `ui/src/chat-service.ts`) and build scripts (`npm run build:all`).
- **API and domain contracts:** Preserve existing REST, NDJSON streaming, and MCP contracts (`/ask`, `/ask/stream`, `/ask/multimodal`, `/ask/decisions`, `/proposals/*`, `/chats/*`, `/mcp/prompts`, `/api/*`), demo advisor selection (`X-User-Id`), and 4-character `faId` lookups.
- **Deterministic math and human control:** Java `@McpTool` code performs calculations and validation; the LLM explains results. Every agent write tool (`createProposal`, `updateProposal`) pauses for human confirmation; direct Proposal Builder submission is already a human action.
- **Pet-project scope (`docs/roadmap.md`):** Prioritize Spring AI and MCP learning value. Enterprise auth/RBAC (OAuth2/OIDC), banking compliance suites, client portals, and distributed systems plumbing are out of scope.
- **Open decisions:** Formal brand identity assets (logo, iconography set) and future P09 generative UI chart specs are not yet decided.

## Brand Commitments

- **Product naming:** "Finance Proposal Assistant" (header currently uses eyebrow "Finance Advisor" and heading "AI Proposal Assistant").
- **Tone and copy:** Direct, concise technical and advisory language; align documentation and UI copy clarity with plain, unambiguous wording.

## Evidence on Hand

- `README.md` and `AGENTS.md`: Architecture, service endpoints, and UX specification.
- `docs/roadmap.md`: Feature backlog (P00–P08 complete, P09 idea backlog) and scope boundaries.
- `ui/src/`: Complete working TypeScript frontend (`index.html`, `styles.css`, `app.ts`, `chat-service.ts`, `proposal-builder.ts`, `mcp-api.ts`, `state.ts`, `theme.ts`, `ui-components.ts`).
- `mcp-server/` and `assistant/`: Working Spring Boot services with Liquibase CSV seed data (demo advisors, clients, accounts, risks, models, securities).
- **Absences not to fabricate:** No real client data, live market feeds, external customer testimonials, pricing tiers, or regulatory certifications exist.

## Product Principles

1. **Credible workflow with visible mechanics:** Serve real advisor tasks clearly while keeping AI tool calls, RAG sources, and confirmations inspectable rather than hidden.
2. **Human authority over writes:** Never execute an AI-initiated proposal mutation without explicit advisor approval; keep confirmation state clear and recoverable.
3. **Deterministic truth, AI explanation:** Rely on MCP backend tools for financial numbers and validation, and use the UI to distinguish tool facts from model commentary.
4. **Zero-framework simplicity:** Keep `ui/` lean, framework-free, strictly typed, and covered by fast automated tests.
5. **Accessible by default:** Meet WCAG 2.1 AA across chat, builder, confirmation cards, and theme modes.

## Accessibility & Inclusion

- **Required standard (confirmed):** WCAG 2.1 AA baseline, including full keyboard navigation, compliant color contrast across light/dark/auto themes, clear focus management, and accurate ARIA / screen-reader labels and live regions.
