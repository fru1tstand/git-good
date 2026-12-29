---
name: project-docs
description: >-
  Local, zero-infra documentation lookup for Git Good's living `docs/`
  (`CODEBASE_MAP.md`, `DECISIONS.md`, `UI_CONTRACTS.md`, `ITERATION_INFRA.md`)
  and frozen `docs/archive/` v1 specs via `docs-index.mjs query`. Use instead of
  reading large docs whole.
---

# Local Project Docs Lookup (`docs/`)

Never read large `docs/*.md` files from line 1 when you only need a specific topic, contract, or ADR. Query sections locally with exact line ranges.

## 1. Fast Ranked Section Search (Preferred)

Run the zero-dependency BM25 section query CLI against living `docs/` to jump straight to relevant sections and `Lstart–Lend` ranges:

```powershell
node tools/scripts/docs-index.mjs query "<keywords or symbol>"
```

Useful flags:
- `--doc <substr>` — restrict search to matching filenames (e.g. `--doc DECISIONS`, `--doc UI_CONTRACTS`, `--doc ITERATION_INFRA`).
- `--include-archive` — include frozen historical v1 specs under `docs/archive/` (excluded by default unless living docs have 0 hits; never treat archived specs as current SSoT).
- `--limit <N>` — return up to `N` sections (default `5`).

## 2. Living Docs vs Frozen Archive

- **Code locations (`NavRoute`, `*Screen.kt`, `*ViewModel.kt`, `*UseCase`, `:engine:*`, Room/DataStore/Tink):** Read `docs/CODEBASE_MAP.md` (~110 lines).
- **UI/gesture invariants & breakpoints:** Read `docs/UI_CONTRACTS.md` (~100 lines) and `design-prototype/DESIGN_TOKENS.md`.
- **Architecture decisions:** Query or read `docs/DECISIONS.md`.
- **Prototype mock (`design-prototype/index.html`):** Read `design-prototype/INDEX.md` first — never read all 12k+ lines of `index.html`. (`design-prototype/INDEX.md` auto-refreshes via `.agents/hooks.json` before `git add`/`git commit`.)
- **Frozen historical specs (`docs/archive/`):** Historical v1 specs only; live code (`:core:contracts`, `:core:database`, `XpEconomyConfig.kt`) and living docs are the SSoT.

## 3. Read Only the Matched Slice

Use `read_file` with `StartLine` and `EndLine` set to the exact line range returned by `docs-index.mjs query`.
