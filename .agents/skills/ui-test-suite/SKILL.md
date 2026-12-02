---
name: ui-test-suite
description: >-
  Build, type-check, and run Vitest unit, integration, and Fast-Check
  property-based tests with coverage gates for the Finance Proposal UI. Use
  when modifying files under ui/ or debugging frontend test or coverage
  failures.
---

# UI Test Suite

Use this workflow when changing files under `ui/` or diagnosing frontend test and coverage failures.

## 1. Install, Type-Check, and Build

Run from `ui/`:

```powershell
cd ui
npm ci
npm run type-check
npm run build:all
```

Use `npm install` instead of `npm ci` if `node_modules/` is already present and you are iterating locally.

## 2. Run Targeted Test Suites

- **All tests**: `npm test`
- **Unit tests**: `npm run test:unit`
- **Integration tests**: `npm run test:integration`
- **Property-based tests**: `npm run test:properties`
- **Increase property iterations**: `$env:FAST_CHECK_NUM_RUNS = "1000"; npm run test:properties`

## 3. Verify CI Coverage Gates

Run the CI suite with coverage and reporters:

```powershell
npm run test:ci
```

The suite enforces these coverage thresholds:
- **Global**: 90% lines, functions, branches, and statements
- **`src/state.ts`**: 95% across all metrics
- **`src/chat-service.ts`**: 95% across all metrics
- **`src/dom.ts`**: 90% across all metrics

## 4. Inspect Results

- Machine-readable results: `ui/test-results/results.json` and `ui/test-results/junit.xml`
- Coverage report: open `ui/coverage/index.html` or inspect `ui/coverage/coverage-final.json`
