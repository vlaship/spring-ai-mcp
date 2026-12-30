---
name: Finance Proposal Assistant
description: Warm parchment-and-olive advisory desk with visible AI and MCP mechanics
colors:
  tangerine-signal: "#f97316"
  tangerine-deep: "#ea580c"
  olive-action: "#4d6b17"
  olive-deep: "#3c5412"
  emerald-action-night: "#15803d"
  warm-parchment: "#fffaf3"
  apricot-wash: "#fff7ed"
  pure-sheet: "#ffffff"
  sand-border: "#e4d4c8"
  cocoa-muted: "#6c5c4c"
  slate-ink: "#0f172a"
  indigo-charcoal: "#3f3d56"
  midnight-ledger: "#050b16"
  night-panel: "#111827"
  sage-bubble: "#d6e5c0"
  peach-bubble: "#ffd7af"
  butter-bubble: "#fef3c7"
  crimson-error: "#b91c1c"
typography:
  title:
    fontFamily: "Inter, Segoe UI, system-ui, -apple-system, BlinkMacSystemFont, sans-serif"
    fontSize: "1.5rem"
    fontWeight: 700
    lineHeight: 1.5
  heading:
    fontFamily: "Inter, Segoe UI, system-ui, -apple-system, BlinkMacSystemFont, sans-serif"
    fontSize: "1rem"
    fontWeight: 600
    lineHeight: 1.5
  body:
    fontFamily: "Inter, Segoe UI, system-ui, -apple-system, BlinkMacSystemFont, sans-serif"
    fontSize: "1rem"
    fontWeight: 400
    lineHeight: 1.5
  label:
    fontFamily: "Inter, Segoe UI, system-ui, -apple-system, BlinkMacSystemFont, sans-serif"
    fontSize: "0.85rem"
    fontWeight: 600
    lineHeight: 1.5
  overline:
    fontFamily: "Inter, Segoe UI, system-ui, -apple-system, BlinkMacSystemFont, sans-serif"
    fontSize: "0.75rem"
    fontWeight: 600
    lineHeight: 1.5
    letterSpacing: "0.15em"
  caption:
    fontFamily: "Inter, Segoe UI, system-ui, -apple-system, BlinkMacSystemFont, sans-serif"
    fontSize: "0.75rem"
    fontWeight: 400
    lineHeight: 1.35
rounded:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "24px"
  pill: "999px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "24px"
  2xl: "32px"
  3xl: "40px"
components:
  button-primary:
    backgroundColor: "{colors.olive-action}"
    textColor: "#fffdf7"
    typography: "{typography.body}"
    rounded: "{rounded.md}"
    padding: "12px 16px"
  button-primary-hover:
    backgroundColor: "{colors.olive-deep}"
  button-secondary:
    backgroundColor: "transparent"
    textColor: "{colors.slate-ink}"
    typography: "{typography.body}"
    rounded: "{rounded.md}"
    padding: "12px 16px"
  theme-toggle:
    backgroundColor: "rgba(255, 255, 255, 0.7)"
    textColor: "{colors.indigo-charcoal}"
    typography: "{typography.label}"
    rounded: "{rounded.pill}"
    padding: "6px 12px"
  select-input:
    backgroundColor: "rgba(255, 255, 255, 0.85)"
    textColor: "{colors.indigo-charcoal}"
    typography: "{typography.body}"
    rounded: "{rounded.md}"
    padding: "12px 40px 12px 12px"
  chat-card:
    backgroundColor: "rgba(255, 255, 255, 0.45)"
    textColor: "{colors.indigo-charcoal}"
    rounded: "{rounded.md}"
    padding: "12px"
  chat-bubble-assistant:
    backgroundColor: "{colors.sage-bubble}"
    textColor: "#2f3a1f"
    typography: "{typography.body}"
    rounded: "{rounded.lg}"
    padding: "16px"
  chat-bubble-user:
    backgroundColor: "{colors.peach-bubble}"
    textColor: "#5c3110"
    typography: "{typography.body}"
    rounded: "{rounded.lg}"
    padding: "16px"
  tool-confirmation:
    backgroundColor: "{colors.pure-sheet}"
    textColor: "{colors.slate-ink}"
    rounded: "{rounded.lg}"
    padding: "16px"
  chip-pill:
    backgroundColor: "{colors.pure-sheet}"
    textColor: "#2f2f2f"
    typography: "{typography.label}"
    rounded: "{rounded.pill}"
    padding: "6px 12px"
  citation-chip:
    backgroundColor: "{colors.pure-sheet}"
    textColor: "{colors.cocoa-muted}"
    typography: "{typography.caption}"
    rounded: "{rounded.sm}"
    padding: "0.4rem 0.65rem"
---

# Design System: Finance Proposal Assistant

## Overview

**Creative North Star: "The Warm Advisory Desk"**

Finance Proposal Assistant presents an approachable parchment-and-olive workspace where financial advisors create investment proposals while keeping AI and MCP mechanics transparent. Warm cream surfaces, soft ambient shadows, and rounded tactile controls replace the cold glare of legacy banking spreadsheets.

In Day mode, soft parchment sheets (`#fffaf3` and `#fff7ed`) frame crisp white working panels (`#ffffff`), while Night mode shifts to a deep midnight-slate study (`#050b16` and `#111827`) with high-contrast slate ink and emerald actions. Every agent write call, tool status, and RAG source remains explicitly visible on the desk rather than hidden behind opaque black-box chat.

The system deliberately rejects sterile institutional gray tables, harsh pure-black borders, and unconfirmed autonomous mutations.

**Key Characteristics:**
- Warm parchment daylight canvas paired with a midnight-slate Night mode and system-aware Auto toggle.
- Three-column advisory desk uniting navigation, streaming AI conversation, and structured Proposal Builder.
- Distinct tonal chat bubbles separating assistant, advisor, and system turns at a glance.
- Soft-lifted rounded panels (`24px`) with warm tangerine-tinted ambient shadows (`rgba(244, 114, 43, 0.15)`).
- Explicit inline confirmation cards, MCP quick-prompt pills, and RAG citation chips.

## Colors

Warm parchment neutrals and tangerine focus signals pair with olive commit actions in Day mode, inverting to deep midnight-slate surfaces with emerald commit actions in Night mode.

### Primary
- **Tangerine Signal** (`#f97316`, `--primary`): Active chat border highlight, focus ring halo, spinner indicator, busy action status, and badge tint (`rgba(249, 115, 22, 0.15)`).
- **Tangerine Deep** (`#ea580c`, `--primary-dark`): Deeper warm accent anchor reserved for high-emphasis warm states.

### Secondary
- **Olive Action** (`#4d6b17`, `--button-primary`): Primary commit buttons (`+ New Chat`, `Send`, `Allow`, `Submit`) in Day mode with warm ivory text (`#fffdf7`).
- **Olive Deep** (`#3c5412`, `--button-primary-hover`): Hover state for primary commit buttons in Day mode.
- **Emerald Action Night** (`#15803d`, `--button-primary` in `body.theme-dark`): Primary commit buttons in Night mode, darkening to `#166534` on hover.

### Neutral
- **Warm Parchment** (`#fffaf3`, `--body-bg`): Base document canvas in Day mode.
- **Apricot Wash** (`#fff7ed`, `--surface-alt`): Main workspace backdrop behind the chat and proposal panels (`--main-panel-bg`).
- **Pure Sheet** (`#ffffff`, `--surface`): Elevated primary work surfaces (`.chat-panel`, `.proposal-panel`, `.tool-confirmation`, chips).
- **Sand Border** (`#e4d4c8`, `--border`): Subtle structural 1px borders separating inputs, history containers, secondary buttons, and chips.
- **Cocoa Muted** (`#6c5c4c`, `--muted`): Secondary labels, timestamps, empty-state guidance, and citation snippets.
- **Slate Ink** (`#0f172a`, `--text-primary`): High-contrast primary headings and body text on light sheets.
- **Indigo Charcoal** (`#3f3d56`, `--sidebar-text`): Sidebar navigation copy, select text, and chat card titles; paired with translucent alpha tints (`0.6`–`0.75`) for hints and timestamps.
- **Midnight Ledger** (`#050b16`, `--body-bg` in `body.theme-dark`): Base canvas and main workspace backdrop in Night mode.
- **Night Panel** (`#111827`, `--surface` in `body.theme-dark`): Elevated work panels in Night mode, paired with `#1f2937` borders, `#0b1728` chat history, `#1e293b` chat bubbles, `#f1f5f9` primary text, and `#94a3b8` muted text.

### Semantic & Conversation Roles
- **Sage Bubble** (`#d6e5c0` / `#2f3a1f` text): Assistant messages in Day mode; shifts to `#134e4a` / `#ccfbf1` in Night mode.
- **Peach Bubble** (`#ffd7af` / `#5c3110` text): Advisor (user) messages in Day mode; shifts to `#432411` / `#ffedd5` in Night mode.
- **Butter Bubble** (`#fef3c7` / `#5c3b1b` text): System notices in Day mode; shifts to `#2e1f5e` / `#ede9fe` in Night mode.
- **Crimson Error** (`#b91c1c`): Proposal form validation and error messages (`.proposal-form__error`).
- **Sidebar Gradients**: Day mode uses `linear-gradient(160deg, #fff8e7 0%, #fef3c7 40%, #e0f2fe 100%)`; Night mode uses `linear-gradient(160deg, #0f172a 0%, #1e293b 45%, #312e81 100%)`.

### Named Rules
**The Split-Accent Rule.** Use Tangerine Signal (`#f97316`) for attention, active selection, and focus states, and reserve Olive Action (`#4d6b17` / `#15803d` in Night) strictly for commit actions (`Send`, `+ New Chat`, `Allow`, `Submit`). Never swap the two roles.

**The Role-Tinted Conversation Rule.** Differentiate chat speakers by dedicated bubble fills (Sage for assistant, Peach for user, Butter for system) paired with dark ink tuned to each fill so advisor transcripts remain scannable without relying on position alone.

## Typography

**Display / Body / Label Fonts:** `"Inter", "Segoe UI", system-ui, -apple-system, BlinkMacSystemFont, sans-serif` — a single clean geometric-humanist sans-serif stack across all surfaces for legible numbers, advisor labels, and streaming prose.

### Hierarchy
- **Title** (`700`, `1.5rem`, `1.5` line-height): Application brand heading in the sidebar (`.sidebar__brand-text h1`).
- **Heading** (`600`–`700`, `1rem`, `1.5` line-height): Section titles such as `Chats` (`.sidebar__chats-header h2`) and panel headers.
- **Body** (`400`, `1rem`, `1.5` line-height): Chat messages, textarea composer, form selects, and primary button labels.
- **Label** (`600`, `0.85rem`, `1.5` line-height): Theme toggle text, sidebar hints, attachment chips, MCP prompt chips, and confirmation argument text (`0.85rem`, `400`).
- **Overline** (`600`, `0.75rem`–`0.8rem`, uppercase, `0.08em`–`0.15em` tracking): Sidebar eyebrow (`Finance Advisor`), panel eyebrows, and chat bubble speaker roles (`0.8rem`, `0.1em` tracking).
- **Caption** (`400`, `0.75rem`, `1.35`–`1.5` line-height): Chat timestamps, count badges, and RAG citation chip snippets.

## Layout

The application uses a three-column desktop flex shell (`.app-shell`, `min-height: 100vh`) with a sticky navigation rail on the left and two lifted work panels inside `.main-panel` (`padding: 40px`, `gap: 24px`):
- **Sidebar (`.sidebar`):** Fixed `320px` width (`--sidebar-width`), `height: 100vh`, `position: sticky; top: 0`, `padding: 24px`, vertical `gap: 24px`.
- **Chat Panel (`.chat-panel`):** Fluid center column (`flex: 1`, `width: min(960px, 100%)`, `padding: 32px`, `gap: 24px`, `min-height: calc(100vh - 80px)`).
- **Proposal Builder (`.proposal-panel`):** Fixed `360px` right rail (`flex-shrink: 0`, `padding: 24px`, `gap: 12px`, `min-height: calc(100vh - 80px)`).
- **Responsive Breakpoint (`max-width: 960px`):** `.app-shell` switches to `flex-direction: column`, and both `.sidebar` and `.proposal-panel` expand to `width: 100%`.
- **Spacing Rhythm:** Built on a 4px/8px progression (`4px`, `8px`, `12px`, `16px`, `24px`, `32px`, `40px`), with tight `6px`–`8px` gaps inside chip groups and form stacks, `12px`–`16px` inside cards and bubbles, and `24px`–`40px` between major work surfaces.

## Elevation & Depth

Soft-lifted panels float off the warm canvas through wide, warm-tinted ambient shadows, while sidebar controls use translucent white (or midnight slate in Night mode) layering over the sidebar gradient.

**Shadow Vocabulary:**
- **Panel Lift** (`0 20px 45px rgba(244, 114, 43, 0.15)`): Used on `.chat-panel` and `.proposal-panel` to lift the two primary work sheets above `.main-panel`.
- **Sidebar Rail** (`8px 0 30px rgba(249, 115, 22, 0.15)`): Cast rightward by `.sidebar` to separate navigation from the workspace.
- **Bubble Lift** (`0 10px 25px rgba(249, 115, 22, 0.12)`): Applied to `.chat-bubble` turns inside `.chat-history`.
- **Focus Halo** (`0 0 0 3px rgba(249, 115, 22, 0.15)`): Combined with `border-color: var(--primary)` on `.select-wrapper select:focus`.

### Named Rules
**The Warm Ambient Lift Rule.** Use wide, low-opacity tangerine-tinted shadows (`rgba(249, 115, 22, 0.12–0.15)` / `rgba(244, 114, 43, 0.15)`) on primary panels and bubbles instead of cold gray drop shadows. Keep nested utility cards (`.tool-confirmation`, `.chat-history`, `.proposal-form__accounts`) flat with `1px solid var(--border)`.

## Shapes

Generously rounded corners soften the multi-panel workspace into nested tactile tiers:
- **Directional Notch (`4px`):** Applied to the top-left corner of `.chat-bubble--assistant` and top-right corner of `.chat-bubble--user` to anchor each turn to its speaker side.
- **Compact Chips (`8px` / `0.5rem`):** `.attachment-chip` and `.citation-chip` use crisp small radii for dense inline metadata.
- **Interactive Controls (`12px`):** All buttons (`.button`), selects, proposal inputs, `.chat-list`, and `.chat-card` share a `12px` radius.
- **Conversation Containers (`16px`):** `.chat-history`, `.chat-bubble`, `.message-form textarea`, and `.tool-confirmation` step up to `16px`.
- **Primary Work Sheets (`24px`):** `.chat-panel` and `.proposal-panel` frame the workspace with soft `24px` outer corners.
- **Pills & Indicators (`999px` / `50%`):** `.theme-toggle`, `.badge`, `.mcp-prompt-chip`, and `.suggestion-chip` are full pills (`999px`); `.spinner` is circular (`50%`).

## Components

### Primary Button (`.button--primary`)
Confident olive commit control for irreversible or primary workflow triggers (`+ New Chat`, `Send`, `Allow`, `Submit`).
- **Shape & Padding:** `12px` radius, `12px 16px` padding, borderless, `font-weight: 600`.
- **Colors:** `var(--button-primary)` (`#4d6b17` Day / `#15803d` Night) with `#fffdf7` text.
- **States:** Hover darkens to `var(--button-primary-hover)` (`#3c5412` Day / `#166534` Night) and lifts `translateY(-1px)` (`0.1s ease`); disabled drops to `opacity: 0.45` with `cursor: not-allowed`.

### Secondary Button (`.button--secondary`)
Quiet outlined utility action (`Trace`, `Attach`, `Mic`, `Stop`, `Deny`, AI helper buttons).
- **Shape & Padding:** `12px` radius, `12px 16px` padding, `1px solid var(--border)`.
- **Colors:** Transparent background with `var(--text-primary)` ink. Active microphone state (`.button--mic-active`) highlights border and text in `#c45c26`.
- **States:** Disabled drops to `opacity: 0.5`.

### Theme Toggle Pill (`.theme-toggle`)
Compact tri-state switcher (`Auto`, `Day`, `Night`) anchored in the sidebar header.
- **Shape & Padding:** `999px` pill, `6px 12px` padding, `1px solid var(--border)`.
- **Colors:** Translucent `rgba(255, 255, 255, 0.7)` in Day mode; `rgba(15, 23, 42, 0.8)` with `rgba(226, 232, 240, 0.25)` border in Night mode.
- **States:** Animated icon swap (`0.3s ease` opacity and `translateY` scale) driven by `body.theme-dark` and `[data-theme="auto"]`.

### Advisor Select & Form Inputs (`.select-wrapper select`, `.proposal-form input/select/textarea`, `.message-form textarea`)
Rounded warm-tinted fields built for clear scanning and multi-line drafting.
- **Shape & Padding:** `12px` radius (`16px` on `.message-form textarea`), `10px 12px` on proposal inputs (`12px 40px 12px 12px` on advisor select, `16px` on composer), `1px solid var(--border)`.
- **Colors:** Advisor select uses translucent `var(--select-bg)`; form inputs and composer use `var(--message-form-bg)` (`#fff4e6` Day / `#1f2937` Night).
- **States:** Select focus switches border to `var(--primary)` with a `3px` tangerine halo; disabled lowers opacity to `0.7`.

### Chat Card (`.chat-card`)
Translucent history item in the sidebar chat list.
- **Shape & Padding:** `12px` radius, `12px` padding, `background: var(--sidebar-card)`.
- **States:** Hover brightens to `var(--chat-card-bg-hover)`; active selection (`.chat-card--active`) adds `1px solid var(--primary)`.

### Chat Bubbles (`.chat-bubble`)
Speaker-aligned conversational cards (`max-width: 80%`) with role overline, `pre-wrap` body, inline streaming tool status, and timestamp.
- **Shape & Padding:** `16px` radius with a `4px` corner notch on the speaker's side, `16px` padding, Bubble Lift shadow.
- **Variants:** `--assistant` (left-aligned, Sage), `--user` (right-aligned, Peach), `--system` (centered, Butter).

### Tool Confirmation Card (`.tool-confirmation`)
Signature human-in-the-loop gate displayed when an agent write tool pauses for advisor approval.
- **Shape & Padding:** `16px` radius, `16px` padding, `1px solid var(--border)`, `background: var(--surface)`, `12px` vertical stack.
- **Anatomy:** Bold tool name (`.tool-confirmation__name`), `pre-wrap` JSON arguments (`0.85rem`), optional deny-note textarea, and horizontal `Allow` / `Deny` action row (`gap: 12px`).

### Chips (`.mcp-prompt-chip`, `.suggestion-chip`, `.citation-chip`, `.attachment-chip`)
Compact inline triggers and evidence tags inside the chat workspace.
- **Interactive Pills (`.mcp-prompt-chip`, `.suggestion-chip`):** `999px` radius, `1px solid var(--border)`, `background: var(--surface)`, `6px 12px` or `8px 12px` padding; disabled drops to `opacity: 0.6`.
- **Metadata Chips (`.citation-chip`, `.attachment-chip`):** `8px` (`0.5rem`) radius, `1px solid var(--border)`; citation chips cap width at `18rem` with bold title and single-line ellipsized snippet.

### Proposal Builder Panel (`.proposal-panel`)
Dedicated `360px` structured workspace for loading MCP domain entities, running AI draft/critique/rationale helpers, and submitting proposals.
- **Shape & Padding:** `24px` radius, `24px` padding, `background: var(--surface)`, Panel Lift shadow, `12px` vertical gap.

## Do's and Don'ts

### Do:
- **Do** keep all CSS variables synchronized between `:root` (Day) and `body.theme-dark` (Night) so `Auto`, `Day`, and `Night` transitions stay legible across every panel.
- **Do** reserve Olive Action (`#4d6b17` Day / `#15803d` Night) for primary commit actions and Tangerine Signal (`#f97316`) for focus, active selection, and busy indicators.
- **Do** maintain the nested corner-radius progression (`24px` work panels → `16px` chat containers and confirmation cards → `12px` controls → `8px` metadata chips → `999px` pills).
- **Do** keep human-in-the-loop confirmation cards, MCP tool progress, and RAG citation chips visually distinct and accessible to keyboard and screen-reader users (WCAG 2.1 AA).
- **Do** keep styling in framework-free CSS (`ui/src/styles.css`) using custom properties and explicit BEM-style class names.

### Don't:
- **Don't** introduce cold neutral gray drop shadows where the system uses warm tangerine-tinted ambient shadows (`rgba(249, 115, 22, 0.12–0.15)`).
- **Don't** hide agent write arguments, tool execution status, or RAG citations behind collapsed-by-default chrome.
- **Don't** use `--message-form-text` (`#d9a36a` in Day mode) for low-contrast body copy; verify WCAG 2.1 AA contrast (`4.5:1` minimum for normal text) whenever updating input or chip colors.
- **Don't** add CSS frameworks or utility-class dependencies that conflict with the framework-free TypeScript constraint in `PRODUCT.md`.
