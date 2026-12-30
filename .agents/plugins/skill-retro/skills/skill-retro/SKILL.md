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
   - **Worker sandbox & query rule:** Worker `run_command` sandboxes cannot write to another conversation's `scratch/` dir (`EPERM` — keep shell temp outputs in the worker's own brain scratch dir or stdout, use `write_file` for coordinator `plan.md`/`scout-*.md`, and prefer `skill-retro.mjs inspect <id> --json` / `runs --json` over ad-hoc SQLite column queries).
2. **Scope by mode (`architect` in Step 1):**
   - **Normal Retro:** `node tools/skill-retro/bin/skill-retro.mjs runs --normal-eligible` (non-excluded `Swarm · Feedback`, `Swarm`, and `Swarm · Retro` ride-along runs with `normal_retro_at IS NULL`, incl. archived, plus runs manually included via `normalOverride: "include"`), then `node tools/skill-retro/bin/skill-retro.mjs inspect <runId>` per target run (check `agents`, `topFailures`, `apiErrorSummary`, `cacheSpikes`, `fanInWaitTurns`, `duplicateReadCount`, `editFailureCount`, `sandboxDenialCount`, and `.design-review/batches/`).
   - **Deep Retro / Compare:** `node tools/skill-retro/bin/skill-retro.mjs runs --deep-eligible`, `trends --bucket week` (includes `skillVersionBreakdown`), and `compare` (`--before-skill-version`, `--after-skill-version`, `--before`, `--after`, `--cutoff`). `skill_version` is auto-derived from git history of `.agents/` + `AGENTS.md` at `startedAt` (zero coordinator cost). Pass `--only-since-last-deep` to scope since the previous deep retro.
   - **Mandatory Subtractive Deep Retro & Graduation Pass:** Run on every Deep Retro (~15–25 runs) or whenever `audit-hygiene.mjs` flags a skill over budget: graduate deterministic rules into `tools/scripts/` or `audit-hygiene.mjs`, prune obsolete workarounds older than 2 `skill_version`s whose failures no longer recur, and target net-neutral or net-negative `SKILL.md` line delta.
   - **Mandatory `self-eval.json` synthesis:** Audit `planReviewCatches`, `fixRounds`, `verifyGradleRuns`, `verifyFixFilesCount`, `fixerSpawned`, `deviationsFromPlan`, and `frictionNotes` from every reviewed run's `selfEval`. For `swarm-retro` ride-along runs, verify whether prior retro claims/fixes actually held up.

## 2. Mandatory Slice Verification & Unbounded Deep Scouts

- **Mandatory slice verification:** Never infer root causes for `spuriousWakeupTurns`, `fanInWaitTurns`, `cacheSpikes`, or `topFailures` without inspecting outlier steps: `architect` sends **one batched** list of outlier `(conversationId, stepIndex, window)` items to coordinator for a single `retro_fetch_slice({ requests: [...], outputPath: "<scratchDir>\\slices.json", window: 3, maxCharsPerStep: 1500 })` call — the server writes JSON directly and returns only a compact manifest (never re-emit slice JSON via `write_file`; workers/scouts may also inspect bounded line ranges via `read_file` on `transcript.jsonl`).
- **Unbounded scratch-file scouts (large Deep Retros):** When a Deep Retro spans `>5` distinct runs, `architect` may spawn temporary read-only scouts via `swarm(action="add", workspace="inherit")` to analyze SQLite (`skill-retro.mjs`) + coordinator-fetched `<scratchDir>\slices.json` (never raw brain dirs in worker sandbox), writing **unbounded full findings** to `<scratchDir>/scout-<name>.md` and a 1-line pointer on the board; `architect` reads all scout files in full, synthesizes one `plan.md`, and `kill`s its scouts before Step 1 `[done]`.

## 2b. Dedicated Read-Only Retro Auditors (`retro-judgement` & `retro-test-roi`)

- **Spawn & workspace (`architect`-managed):** Spawned via `swarm(action="add", workspace="inherit")`, writing unbounded findings to `<scratchDir>/scout-<name>.md` + 1-line board pointer, and `kill`ed by `architect` before Step 1 `[done]`.
- **Smart Auto-Trigger Cadence:** Deep Retro **always** spawns both auditors. Normal Retro auto-spawns `retro-judgement` (`Gemini Neon (High)`) if any reviewed run had `NEEDS_LGTM` user overrides/reversals or rule-touching deviations, and auto-spawns `retro-test-roi` (`Gemini Hydrogen (High)`) if any reviewed run touched `*Test*.kt`, had `verifyGradleRuns >= 2` / `fixerSpawned`, or ran `adb-snap.mjs`.
- **`retro-judgement` (`Q# [Judgement Tuning]` + Anti-Overfitting Self-Critique):** Audits user LGTM overrides, `Q#` reversals, and friction against VCS-tracked skills/ADRs/`docs/UI_CONTRACTS.md` + `run_annotations.notes` (checking git history of `.agents/`, `docs/DECISIONS.md`, `docs/UI_CONTRACTS.md` for contradictions). Emits structured `Q# [Judgement Tuning]` items with Principle, Supporting Evidence, Counter-Evidence & Exceptions, Overfitting Risk & Scope Guard, Prior-Learning Contradictions, Options, and Recommended Default.
- **`retro-test-roi` (Test & Verify ROI Audit):** Audits `*Test*.kt` diffs (`git show --stat <sha> -- '*Test*.kt'`), Gradle failure/retry slices, `verifyGradleRuns`/`fixerSpawned`, and `adb-snap.mjs` usage; flags statically-checkable Robolectric smoke tests, flaky churn, and zero-yield device snaps (anti-overfitting guard: never trim tests guarding real interactions, `344dp` bounds, or domain invariants).
- **Strictly VCS-Commit-able Knowledge:** Every proposed learning/rule/test trim MUST be a file-based VCS commit (zero knowledge DB; SQLite stays local telemetry cache only).

## 3. Cross-Check Live Repo Hygiene

Run `node tools/scripts/audit-hygiene.mjs` and `git status --short` alongside telemetry; check `AGENTS.md <= 130` lines, skill line budgets (`<= 120` standard, `<= 250` `swarm-harder`), and `tools/scripts/doctor.mjs` if toolchain/plugin errors surfaced.

## 4. Orthogonal Gate (`gate` & `rigor`) & High-ROI Fixes

- Default retro coordinator model is `Gemini Hydrogen (High)` (with `architect` and `reviewer` pinned to `Gemini Neon (High)`). Record `swarm-harder`'s `gate` (`AUTO_PROCEED | NEEDS_LGTM`) and `rigor` (`LIGHTWEIGHT | STANDARD`).
- **`AUTO_PROCEED` + `LIGHTWEIGHT` fast-path:** If all reviewed runs are clean and **zero** repo/skill/script fixes are needed, skip `reviewer`/`impl` spawns — go straight to Step 5 annotation, archiving, and report.
- **`STANDARD`:** Present findings + proposed fixes for explicit user **LGTM** (with default `Archive reviewed runs: Yes (opt-out available)`), execute via `Hydrogen (High)` `impl` (`build:ui`, `test`, `audit-hygiene.mjs`, `restart-mcp.mjs`, live `retro_sync({ force: true })`), and verify via `reviewer` Step 4 `PASS`.

## 5. Step 5 Scoped Auto-Commit, Annotate, Archive & Self-Eval

1. **Scoped Auto-Commit (`impl`):** Stage **only** the exact repo-relative paths created or modified by this retro (`git add -- <explicit paths>`, never `git add -A` or `.`; zero `.design-review/`, `training_data/`, or unrelated dirty files), verify `git diff --cached --name-only`, and commit with a concise conventional message.
2. **Persist `retroKind` Annotations (coordinator-only MCP):** Call `retro_annotate({ runId, retroKind: "normal" | "deep", markNormalRetro: true | markDeepRetro: true, addTags: [...], baselineLabel, outcome, notes })` on every reviewed run. Per-kind overrides (`normalOverride` / `deepOverride`: `"include" | "exclude" | "auto"`, alongside legacy `excluded: true`) control inclusion independently, and `markNormalRetro: true` / `markDeepRetro: true` auto-clears any manual `"include"` override for that kind. *(Note: `retro_*` MCP tools are coordinator-only; workers use `skill-retro.mjs` for SQLite queries only—never `sync`/`slice` in sandbox.)*
3. **Archive Reviewed Runs (`retro_archive_runs`, coordinator-only MCP):** Unless the user opted out at Step 1 LGTM, call `retro_archive_runs({ runIds, archived: true })` (sidecar-backed 1-call UpdateConversation + atomic SQLite `archived` sync; fall back to `curl.exe` `UpdateConversation` only if sidecar is offline).
4. **Coordinator `self-eval.json`:** Record `"workflow": "retro+swarm-harder"` and `"tags": ["swarm-harder", "skill-retro"]`. Write `scratch/self-eval.json` **before** any final `retro_sync` (or rely on the next sync) so `selfEval` is indexed cleanly.

## 6. MCP App, Hot-Restart & Permanent Allowlist

- After editing `tools/skill-retro/`, hot-restart via `.agents/skills/restart-mcp/SKILL.md` (`node tools/scripts/restart-mcp.mjs`).
- **Permanent Allowlist (`/permissions` -> Allowlist):** `command(...)` covers **sandboxed** runs only; `BypassSandbox: true` retries require **`unsandboxed(...)`** grants (Business/Enterprise plans):
  ```text
  mcp(skill-retro_skill-retro/*)
  unsandboxed(node tools/scripts/gradle.mjs)
  unsandboxed(node tools/scripts/preview-snap.mjs)
  unsandboxed(node tools/scripts/annotate-snap.mjs)
  unsandboxed(android preview render)
  unsandboxed(node tools/scripts/restart-mcp.mjs)
  unsandboxed(git add)
  unsandboxed(git commit)
  ```
