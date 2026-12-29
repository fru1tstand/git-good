---
name: skill-retro
description: >-
  Audits Git Good Antigravity conversations, swarm trees, prompt-cache efficiency,
  tool/sandbox failures, and workflow trends using local SQLite telemetry (`skill-retro`
  MCP server) — supporting Normal Retros (Swarm, Swarm · Feedback, and Swarm · Retro
  ride-along runs), Deep Retros, Cohort Comparisons, repo hygiene checks, and Step 5
  scoped auto-commit + archiving via `swarm-harder`.
---

# Skill Retro & Optimization Runbook (`skill-retro`)

Run **Normal Retros** (`Run Retro`), **Deep Retros** (`Run Deep Retro`), and **Cohort Comparisons** via the **`swarm-harder`** pipeline (`.agents/skills/swarm-harder/SKILL.md`). Prior retro runs (`swarm-retro` / `Swarm · Retro`) **always ride along** in Normal & Deep retros so prior claims, fixes, and telemetry stay continuously audited.

## 1. Sync & Inspect Telemetry First (Zero Context Bloat)

Never bulk-read raw `transcript.jsonl` files into coordinator context. Query pre-indexed SQLite metrics via `skill-retro` MCP tools (or `node tools/skill-retro/bin/skill-retro.mjs`):

1. **Refresh the local index (Coordinator Step 0):** Coordinator calls MCP `retro_sync({})` (`{ force: true }` only if needed) before spawning `architect` so newly finished runs and `self-eval.json` are indexed. Workers use `node tools/skill-retro/bin/skill-retro.mjs` for **SQLite queries only** (`counts`, `runs`, `inspect`, `trends`, `compare`) — never `sync` or `slice` inside the worker sandbox (which hides other brain dirs). *(Manual fallback only if sidecar is off: query `ListConversations` with `curl.exe --max-time 10` (`BypassSandbox: true`) and pass to `retro_sync_metadata`.)*
2. **Scope by mode (`architect` in Step 1):**
   - **Normal Retro:** `node tools/skill-retro/bin/skill-retro.mjs runs --normal-eligible` (non-excluded `Swarm · Feedback`, `Swarm`, and `Swarm · Retro` ride-along runs with `normal_retro_at IS NULL`, incl. archived, plus runs manually included via `normalOverride: "include"`), then `node tools/skill-retro/bin/skill-retro.mjs inspect <runId>` per target run (check `agents`, `topFailures`, `apiErrorSummary`, `cacheSpikes`, `fanInWaitTurns`, `duplicateReadCount`, `editFailureCount`, `sandboxDenialCount`, and `.design-review/batches/`).
   - **Deep Retro / Compare:** `node tools/skill-retro/bin/skill-retro.mjs runs --deep-eligible`, `trends --bucket week` (includes `skillVersionBreakdown`), and `compare` (`--before-skill-version`, `--after-skill-version`, `--before`, `--after`, `--cutoff`). `skill_version` is auto-derived from git history of `.agents/` + `AGENTS.md` at `startedAt` (zero coordinator cost). Pass `--only-since-last-deep` to scope since the previous deep retro.
   - **Mandatory Subtractive Deep Retro & Graduation Pass:** Run on every Deep Retro (~15–25 runs) or whenever `audit-hygiene.mjs` flags a skill over budget: graduate deterministic rules into `tools/scripts/` or `audit-hygiene.mjs`, prune obsolete workarounds older than 2 `skill_version`s whose failures no longer recur, and target net-neutral or net-negative `SKILL.md` line delta.
   - **Mandatory `self-eval.json` synthesis:** Audit `planReviewCatches`, `fixRounds`, `deviationsFromPlan`, and `frictionNotes` from every reviewed run's `selfEval`. For `swarm-retro` ride-along runs, verify whether prior retro claims/fixes actually held up.

## 2. Mandatory Slice Verification & Unbounded Deep Scouts

- **Mandatory slice verification:** Never infer root causes for `spuriousWakeupTurns`, `fanInWaitTurns`, `cacheSpikes`, or `topFailures` without inspecting outlier steps: `architect` sends **one batched** list of outlier `(conversationId, stepIndex, window)` requests to coordinator to fetch via allowlisted MCP `retro_fetch_slice` (`window: 3, maxCharsPerStep: 1500`) into `<scratchDir>\slices.json`.
- **Unbounded scratch-file scouts (large Deep Retros):** When a Deep Retro spans `>5` distinct runs, `architect` may spawn temporary read-only scouts via `swarm(action="add", workspace="inherit")` to analyze SQLite (`skill-retro.mjs`) + coordinator-fetched `<scratchDir>\slices.json` (never raw brain dirs in worker sandbox), writing **unbounded full findings** to `<scratchDir>/scout-<name>.md` and a 1-line pointer on the board; `architect` reads all scout files in full, synthesizes one `plan.md`, and `kill`s its scouts before Step 1 `[done]`.

## 3. Cross-Check Live Repo Hygiene

Run `node tools/scripts/audit-hygiene.mjs` and `git status --short` alongside telemetry; check `AGENTS.md <= 130` lines, skill line budgets (`<= 120` standard, `<= 250` `swarm-harder`), and `tools/scripts/doctor.mjs` if toolchain/plugin errors surfaced.

## 4. Orthogonal Gate (`gate` & `rigor`) & High-ROI Fixes

- Default retro coordinator model is `Gemini Hydrogen (High)` (with `architect` and `reviewer` pinned to `Gemini Neon (High)`). Record `swarm-harder`'s `gate` (`AUTO_PROCEED | NEEDS_LGTM`) and `rigor` (`LIGHTWEIGHT | STANDARD`) alongside `TRIVIAL`/`STANDARD`.
- **`TRIVIAL` / `AUTO_PROCEED` + `LIGHTWEIGHT` fast-path:** If all reviewed runs are clean and **zero** repo/skill/script fixes are needed, skip `reviewer`/`impl` spawns — go straight to Step 5 annotation, archiving, and report.
- **`STANDARD`:** Present findings + proposed fixes for explicit user **LGTM** (with default `Archive reviewed runs: Yes (opt-out available)`), execute via `Hydrogen (High)` `impl` (`build:ui`, `test`, `audit-hygiene.mjs`, `restart-mcp.mjs`, live `retro_sync({ force: true })`), and verify via `reviewer` Step 4 `PASS`.

## 5. Step 5 Scoped Auto-Commit, Annotate, Archive & Self-Eval

1. **Scoped Auto-Commit (`impl`):** Stage **only** the exact repo-relative paths created or modified by this retro (`git add -- <explicit paths>`, never `git add -A` or `.`; zero `.design-review/`, `training_data/`, or unrelated dirty files), verify `git diff --cached --name-only`, and commit with a concise conventional message.
2. **Persist `retroKind` Annotations (coordinator-only MCP):** Call `retro_annotate({ runId, retroKind: "normal" | "deep", markNormalRetro: true | markDeepRetro: true, addTags: [...], baselineLabel, outcome, notes })` on every reviewed run. Per-kind overrides (`normalOverride` / `deepOverride`: `"include" | "exclude" | "auto"`, alongside legacy `excluded: true`) control inclusion independently, and `markNormalRetro: true` / `markDeepRetro: true` auto-clears any manual `"include"` override for that kind. *(Note: `retro_*` MCP tools are coordinator-only; workers use `skill-retro.mjs` for SQLite queries only—never `sync`/`slice` in sandbox.)*
3. **Archive Reviewed Runs (`retro_archive_runs`, coordinator-only MCP):** Unless the user opted out at Step 1 LGTM, call `retro_archive_runs({ runIds, archived: true })` (sidecar-backed 1-call UpdateConversation + atomic SQLite `archived` sync; fall back to `curl.exe` `UpdateConversation` only if sidecar is offline).
4. **Coordinator `self-eval.json`:** Record `"workflow": "retro+swarm-harder"` and `"tags": ["swarm-harder", "skill-retro"]`. Write `scratch/self-eval.json` **before** any final `retro_sync` (or rely on the next sync) so `selfEval` is indexed cleanly.

## 6. MCP App, Hot-Restart & Permanent Allowlist

- Open the interactive dashboard via `open_skill_retro`, right-click any element for `💬 Feedback (N)`, and enable **Skill Retro Sync & Launcher** in **Plugins → Skill Retro** for auto-hydration, `retro_archive_runs`, and 1-click **Global** launch.
- After editing `tools/skill-retro/`, hot-restart via `.agents/skills/restart-mcp/SKILL.md`:
  ```bash
  node tools/scripts/restart-mcp.mjs
  ```
- **Permanent Allowlist (`/permissions` -> Global or Project -> Allowlist)** to avoid mid-swarm approval hangs: `command(...)` only covers **sandboxed** runs; retries with `BypassSandbox: true` check **`unsandboxed(...)`** grants (Business/Enterprise plans; personal plans ignore `unsandboxed(...)` and still prompt unless Project-level Terminal Sandbox is disabled for trusted repos):
  ```text
  mcp(skill-retro_skill-retro/*)
  unsandboxed(node tools/scripts/gradle.mjs)
  unsandboxed(node tools/scripts/preview-snap.mjs)
  unsandboxed(android preview render)
  unsandboxed(node tools/scripts/restart-mcp.mjs)
  unsandboxed(git add)
  unsandboxed(git commit)
  ```
