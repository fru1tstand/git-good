---
name: project-docs
description: >-
  Local, zero-infra documentation lookup for Git Good's `docs/` specs,
  architecture, API contracts, data model, ADRs, XP economy, visual/interaction
  specs, and archived v1 docs. Use instead of reading large `docs/*.md` files
  whole whenever you need product, design, contract, or architecture details.
---

# Local Project Docs Lookup (`docs/`)

Never read large `docs/*.md` files from line 1 when you only need a specific topic, contract, formula, or ADR. All documentation is indexed locally with exact line ranges.

## 1. Fast Ranked Section Search (Preferred)

Run the zero-dependency BM25 section query CLI to jump straight to relevant sections and `Lstart–Lend` ranges:

```powershell
node tools/scripts/docs-index.mjs query "<keywords or symbol>"
```

Useful flags:
- `--doc <substr>` — restrict search to matching filenames (e.g. `--doc XP_ECONOMY`, `--doc API_CONTRACTS`, `--doc DECISIONS`).
- `--include-archive` — include historical specs under `docs/archive/` (automatically searched as a fallback when active docs have 0 hits).
- `--limit <N>` — return up to `N` sections (default `5`).

## 2. Browse the Full Heading Map

If you want to scan available sections across all docs at once, read `docs/INDEX.md` (~200 lines) and pick the exact `Lstart–Lend` range.

For code locations (Views 1–30, `*Screen.kt`, `*UseCase`, `:engine:*`, Room/DataStore/Tink), start with `docs/CODEBASE_MAP.md`.
For `design-prototype/index.html`, read `design-prototype/INDEX.md` instead of the 12k-line HTML file.

## 3. Read Only the Matched Slice

Use `read_file` with `StartLine` and `EndLine` set to the exact line range returned by `docs-index.mjs query` or `docs/INDEX.md`.

## 4. Automatic Index Freshness

`docs/INDEX.md` and `design-prototype/INDEX.md` auto-refresh via `.agents/hooks.json` (`PreToolUse` on `run_command` before `git add`/`git stage` or `git commit`, backed by `.agents/scripts/guard-git-stage.mjs` and `.agents/scripts/auto-refresh-docs.mjs`). If `git commit` is run after editing docs with a refreshed `INDEX.md` left unstaged, the hook prompts you to stage it first. You can also check or refresh explicitly anytime:

```powershell
node tools/scripts/docs-index.mjs --check
node tools/scripts/docs-index.mjs
```
