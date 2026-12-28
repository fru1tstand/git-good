---
name: swarm-harder
description: >-
  Runs a strict, gated multi-agent swarm pipeline using the swarm tool:
  intent clarification & LGTM alignment, detailed implementation planning with
  single-pass reasoning review, waved Hydrogen (High) execution, and independent
  final review. Use whenever the user invokes "swarm harder" / `swarm-harder`
  or asks for a disciplined intent-first, plan-reviewed swarm workflow.
---

# Swarm Harder

A disciplined 4-stage pipeline built on the `swarm` tool. This skill explicitly
instructs you to call the `swarm` tool (`title`, `models`, `add`, `status`,
`kill`) to orchestrate workers on the shared board.

## Root Coordinator Rules (Non-Negotiable)

You are a **pure pipeline orchestrator**. Do **not** load the problem into your
own context:

- **Turn-1 Read Lock:** On Turn 1, read **only** this skill file (plus
  `swarm_pane` in Step 0) — never bundle `docs/CODEBASE_MAP.md`, other skills, or
  repo files in parallel.
- **Never** read repo files, docs, specs, diffs, logs, or full plan files.
- **Never** edit code, resolve merge conflicts, or run build/test commands
  directly—delegate all repo work to workers.
- **Out-of-repo scratch exception:** Alongside Step 0's `swarm/plan.json`, the
  coordinator may write `<appDataDir>\brain\<coordinator-id>\scratch\self-eval.json`
  in Step 5 strictly from board summaries already in its context (never reading
  repo files).
- **Do** manage worker lifecycle, relay questions/answers between the user and
  workers verbatim, enforce gates and loop caps, and keep the user informed.
- **Never call `swarm_wait` on user-facing reply turns:** Whether woken by
  user input (LGTM, feedback) or replying to the user with a Step 1 Alignment
  Brief or Step 5 final report, never call `swarm_wait` — ending your turn
  already parks you on the board and avoids wasted/rejected turns.
- **Keep the board thin:** Every board post enters your context. Instruct
  workers to write bulky artifacts (detailed plans, long notes) to the
  out-of-repo living plan file and post only compact structured summaries on the
  board. `@name` wakes that worker even inside backticks — only prefix `@` when
  you want that worker to wake and act.

## Worker Topology & Conversation Reuse

Call `swarm(action="models")` at the start to get exact model names for:
- **Reasoning model:** `Gemini Neon (High)` (or best available Neon High)
- **Execution / Orchestration model:** `Gemini Hydrogen (High)` (or best available Hydrogen High)

The **root coordinator runs best on `Gemini Hydrogen (High)`** (pure pipeline
orchestrator; saves 12%–22% Neon High burn), while **`architect` and `reviewer`
remain pinned to `Gemini Neon (High)`** and **`impl` workers + read-only scouts
run on `Gemini Hydrogen (High)`**.

Reuse `waiting` workers (they cost zero tokens while asleep) to preserve warm
context without sacrificing independent review:

| Role | Model | Workspace | Lifecycle |
| :--- | :--- | :--- | :--- |
| `architect` | Neon (High) | `inherit` | Step 1 (Intent & Q&A) → reused in Step 2a/2c. Kept parked `waiting` at Step 5 for follow-ups; on `LIGHTWEIGHT` fast-path, also does Step 4 check. |
| `reviewer` | Neon (High) | `inherit` | Spawned fresh in Step 2b (Plan Review) → reused in Step 4 (Final Review). Kept parked `waiting` at Step 5 for follow-up reviews. Independent from `architect`. |
| `impl` / `impl-1..N` | Hydrogen (High) | `inherit` or `share` | Executes Step 3 waves. Kill `share` workers (after landing) and intermediate wave workers; keep final `inherit` worker parked `waiting` at Step 5. |
| `scout-*` | Hydrogen (High) | `inherit` | Temporary read-only exploration scouts (`model="Gemini Hydrogen (High)"`); `kill`ed by `architect` before Step 1 `[done]`. |

## Pipeline

### 0. Bootstrap

1. Call `swarm(action="title", title="<short task title>")` and
   `swarm(action="models")`, and load the `swarm_pane` skill
   (`<appDataDir>\builtin\skills\swarm_pane\SKILL.md`) to write/update
   `<appDataDir>\brain\<coordinator-id>\.system_generated\swarm\plan.json`
   whenever workers or waves change.
2. Set the **living plan path** to
   `<appDataDir>\brain\<coordinator-id>\scratch\plan.md` using your own exact
   literal absolute path from `<user_information>` (outside the git repo,
   isolated per conversation, readable/writable by both `inherit` and `share`
   workers via `read_file`/`write_file`/`edit_file` — never shell commands).
   Pass this exact literal path verbatim in worker briefs, and use forward
   slashes (`file:///C:/...`) for clickable Windows links (`[plan.md](file:///...)`).

### 1. Intent Clarification & High-Level Alignment (`architect`)

Spawn `architect` (Neon High, `workspace: "inherit"`). Have it explore relevant
code, docs, and prior decisions, calibrate to actual scope and audience (e.g.,
do not invent enterprise concerns for a single-user app), initialize and update
`<planPath>` (`scratch/plan.md` — updating it on any follow-up alignment turn),
and post a compact **Alignment Brief** with a clickable `[plan.md](file:///...)`
link:

1. High-level understanding & scope/audience calibration.
2. Conflicting sources of truth (docs, code, prior decisions), if any.
3. High-level plan & **first-principles premise check**: what is changing,
   impacts, unintended side-effects, and material concerns. Before patching
   around an existing pattern or constraint, challenge the premise — when a
   cleaner first-principles alternative eliminates an entire class of complexity
   or risk, surface it explicitly alongside the incremental option.
4. Open questions — every unresolved open question on **every** alignment turn
   (initial brief AND every follow-up Q&A turn until LGTM) must be
   self-contained with: **Background Context**, **Concrete Options**,
   **Recommended Default**, and **Impact / Tradeoffs** (never collapse unresolved
   questions into shorthand references).
5. Orthogonal Classification (`gate` & `rigor`) with a one-line reason:
   - **`gate`:** `AUTO_PROCEED` (unambiguous from prompt/spec/code, zero open questions or tradeoffs) vs `NEEDS_LGTM` (any open question, doc conflict, creative direction, or cross-layer tradeoff — default when in doubt).
   - **`rigor`:** `LIGHTWEIGHT` (`<= 3` single-module copy/padding/style tweaks; skips Step 2b separate `reviewer` and uses `architect` diff+test check) vs `STANDARD` (full Step 2b + Step 4 independent `reviewer`).
   - *(Backward-compatible mapping: `TRIVIAL` = `AUTO_PROCEED` + `LIGHTWEIGHT`; `STANDARD` = `rigor: STANDARD`.)*
6. **Sibling composables & boundary seams:** Explicitly note any sibling composables sharing a modified UI pattern (e.g., matching row/card/scrim implementations) and any cross-screen `NavRoute`/`SavedStateHandle` result wiring or plugin→device/sidecar IPC seams that require real-stack boundary verification.

For very large Deep Retros or multi-subsystem explorations (>5 raw runs or >3
disjoint subsystems), `architect` may spawn temporary read-only scouts via
`swarm(action="add", workspace="inherit", model="Gemini Hydrogen (High)")` (always
pin scouts explicitly to Hydrogen High so they never inherit `architect`'s Neon
High) that write **unbounded full findings** to `<scratchDir>/scout-<name>.md`
and post a 1-line pointer on the board; `architect` reads all scout files in
full, synthesizes one `plan.md`, and `kill`s its scouts before posting Step 1
`[done]`.

**Gate & Fast-Path:**
- **`gate: NEEDS_LGTM`:** Relay the Alignment Brief verbatim to the user (with
  the clickable `[plan.md](file:///...)` link and complete open questions on
  every alignment turn). Wait for an explicit **LGTM** with all open questions
  resolved or deferred. Forward user feedback or follow-up questions to
  architect via `@architect` (same conversation) until LGTM.
- **`gate: AUTO_PROCEED`:** Share the concise summary and `[plan.md](file:///...)`
  link without blocking for LGTM and proceed straight to Step 2 (or Step 3 if
  `rigor: LIGHTWEIGHT`).
- **`rigor: LIGHTWEIGHT` Fast-Path:** Skip Step 2b's separate `reviewer`: have
  architect write a brief spec in `<planPath>`, run one `Hydrogen (High)` `impl`
  worker (`inherit`), and have architect verify diff and tests (fixing blockers
  via `impl`, capped at 2 rounds), then jump to Step 5.
- **`rigor: STANDARD`:** Run full Step 2 (2a → 2b → 2c), Step 3, and Step 4
  independent `reviewer`.

### 2. Detailed Implementation Plan & Single-Pass Review (`rigor: STANDARD`)

1. **Step 2a — Draft Plan (`architect`, reused):**
   Ping `@architect` with the user's LGTM (or auto-proceed confirmation) and
   resolved/deferred answers. Ask it to update `<planPath>` (`scratch/plan.md`)
   detailed enough for `Hydrogen (High)` to execute without guesswork, grounded
   strictly in Step 1's scope and audience.
   - **Absolute `REPO_ROOT` & verified paths:** Include `REPO_ROOT = <absolute workspace path>`
     at the top of `<planPath>` and write **verified absolute paths** (or
     `REPO_ROOT`-prefixed paths) in Wave file ownership lists (never guessed
     filenames) so execution workers do not waste turns on ENOENT reads.
   - **Wave segmentation & peak-context guardrails:**
     - Use a **single `impl` worker (`inherit`)** for `<= 15–20` files or
       single-subsystem plugin/tooling work (no multi-worker + cold-verifier split).
     - **No micro-workers:** Never spawn a dedicated worker for `<= 3` files or
       `< 60s` of mechanical edits — fold those into an adjacent owner.
     - **Reuse the heaviest final-wave `inherit` worker** for verification and
       Steps 4–5 instead of spawning a cold `verifier`, unless final-wave
       workers already exceed `~250k` peak context.
     - **Defer Gradle strictly to the single final verification wave** whenever
       possible.
     - **Never wake a `>300k`-context parked worker** for a trivial 1-line
       compile/import fix — let the active verification worker fix it directly.
     - Parallelize only where genuinely independent slices exist. Permit
       **parallel `inherit` waves** when file ownership is strictly disjoint and
       all builds/tests run in a serialized final wave (zero worktree merge
       overhead); use `workspace: "share"` for cross-cutting or overlapping
       edits; keep small, tightly coupled, or dirty-tree tasks single-track
       (`inherit`). If another swarm is concurrently active on the same
       repository, use `workspace: "share"` or serialize rather than colliding
       on `inherit`.
   - **Boundary verification requirement:** Plans modifying cross-screen
     `NavRoute`/`SavedStateHandle` result wiring or plugin→ADB/sidecar IPC must
     include a real-stack integration test (not just isolated VM/mock unit tests).
2. **Step 2b — Single-Pass Review (`reviewer`, new, Neon High, `inherit`):**
   Spawn `reviewer` with the LGTM'd Step 1 decisions and the exact literal
   `<planPath>`. Ask for **one** concise review checking Step 1 fidelity &
   audience calibration, `Hydrogen (High)` executability (exact paths/commands,
   edge cases), wave independence & parallelization sanity, and hidden bugs or
   side-effects.
3. **Step 2c — Integrate & Emit Manifest (`architect`, reused):**
   Forward reviewer's findings to `@architect` (hard cap: **1 review pass**;
   prefer targeted `edit_file` updates over full-file rewrites). Do NOT re-read
   unchanged files already loaded in Step 1/2a context; apply reviewer's
   findings directly to `<planPath>` via `edit_file`. Architect updates
   `<planPath>` and posts a compact **Wave Execution Manifest**:
   - Exact `<planPath>` and `[plan.md](file:///...)` link.
   - Ordered waves: roster name, `inherit` vs `share`, and short scope/slice
     pointers (`share` workers can read `<planPath>` directly via `read_file`,
     so `share` briefs need only short slice pointers rather than duplicating
     whole plan sections).

### 3. Waved Execution (`Hydrogen (High)`)

Execute waves strictly in order per the manifest:

- **Single-worker wave (`workspace: "inherit"`):** Spawn `impl` (or `impl-w<n>`)
  pointing to its wave in `<planPath>`. It implements, runs verification/tests,
  and posts a compact summary: changed file count/list, test results, and any
  **deviations from `<planPath>`**.
- **Parallel `inherit` wave (disjoint files, deferred verify):** Spawn wave
  workers on `inherit` with strictly disjoint file ownership and no concurrent
  builds/tests; defer verification to the serialized final `inherit` wave.
  Require deferred-Gradle workers to read exact target enum, constructor, and
  API signatures before writing code or tests so the verification wave does
  not inherit preventable compile errors.
- **Parallel `share` wave (`workspace: "share"`):** Spawn wave workers
  (`impl-1`, `impl-2`, ...) pointing to `<planPath>` plus their short slice
  scope. Each implements, runs its module's tests, commits to its isolated
  working copy, and reports its branch/commit SHA, test results, and plan
  deviations.
- **Landing `share` waves:** Never `kill` a `share` worker before its commits
  are landed into the main working copy (killing deletes its workspace). Hand
  reported branches/SHAs to the next `inherit` worker (or an `integrator` on
  `inherit`) to merge and verify, then `kill` finished `share` workers.
- Keep the final `inherit` implementer (`waiting`) alive through Steps 4 and 5.

### 4. Final Review & Fix Loop (`reviewer`, reused)

Ping `@reviewer` (reusing its Step 2b conversation) with the Step 3 summary
(changed files + test results) and **explicitly highlight any Step 3 plan
deviations** for close audit. Instruct reviewer to use a **diff-first** pass
(start with `git diff --stat` and inspect targeted per-module/per-file
`git diff -- <path>` hunks instead of a monolithic `git diff`, which truncates
on >20-file changes and triggers full-file `read_file` fallbacks; when bundled
assets/files are renamed or deleted, run a `git grep` sweep for stale
script/config references) against `<planPath>` and Step 1 intent, include a
compact 1–2 line `Retro Notes:` item in the verdict post noting Step 2b/Step 4
catches or process/tooling friction (or `none`), and post a verdict:

- **`PASS` / `PASS WITH NITS`:** Proceed to Step 5 (surface nits briefly to the
  user without triggering extra work).
- **`FAIL (BLOCKING)`:** Concrete list of blocking issues only. Forward
  verbatim to the waiting `inherit` worker (`@impl`), re-test, and re-verify via
  `@reviewer`. **Cap at 2 fix rounds**; escalate remaining blockers to the user.

### 5. Cleanup, Follow-Ups & Final Report

1. No repo plan file to delete! If repo files were modified, have the final
   `inherit` worker confirm `git status --short` has no stray scratch artifacts.
   When a scoped VCS commit is requested, chain
   `git add -- <explicit paths>; if ($LASTEXITCODE -eq 0) { git diff --cached --name-only; git commit -m "..." }`
   on the unsandboxed retry to cut `.git/index.lock` sandbox denials and
   approval prompts from 2 to 1.
2. Write `<appDataDir>\brain\<coordinator-id>\scratch\self-eval.json` directly
   via `write_file` (on **both** `STANDARD` and `LIGHTWEIGHT`/`TRIVIAL` runs,
   alongside Step 0's out-of-repo `swarm/plan.json` — zero repo touches, zero
   extra worker wakeups), using `swarm-self-eval/v1`. Do NOT count tokens,
   cache hits, or durations here — `skill-retro` derives those deterministically
   from `transcript.jsonl`:
   ```json
   {
     "schema": "swarm-self-eval/v1",
     "capturedAt": "<ISO-8601 UTC>",
     "coordinatorId": "<exact coordinator conversation UUID>",
     "title": "<short task title>",
     "workflow": "swarm-harder | feedback-batch+swarm-harder | retro+swarm-harder",
     "batchId": "<batch_... or null>",
     "classification": "TRIVIAL | STANDARD | CLEAR | NEEDS_ALIGNMENT",
     "gate": "AUTO_PROCEED | NEEDS_LGTM",
     "rigor": "LIGHTWEIGHT | STANDARD",
     "coordinatorModel": "<model>",
     "scoutCount": 0,
     "commentCount": null,
     "lgtmRounds": 1,
     "planReviewCatches": ["<short 1-line catch>"],
     "waveCount": 2,
     "workers": [{ "name": "architect", "model": "<model>", "workspace": "inherit" }],
     "deviationsFromPlan": [],
     "fixRounds": 0,
     "finalVerdict": "PASS | PASS_WITH_NITS | ESCALATED",
     "changedFilesCount": 0,
     "commitSha": "<short sha or null>",
     "nits": [],
     "frictionNotes": ["<short actionable friction>"],
     "tags": ["swarm-harder"]
   }
   ```
3. `kill` any remaining `share` workers (after landing) and finished
   intermediate wave workers, **but keep the core `inherit` trio (`architect`,
   `reviewer`, final `impl`) parked `waiting`** (zero idle cost).
4. Give the user a concise final summary with `[plan.md](file:///...)`, what
   changed, verification results, and any non-blocking nits or deferred items.

**Post-Step-5 Follow-Ups:** If the user reports live bugs, tweaks, or commit
requests later in the same conversation, stay a pure orchestrator and reuse the
waiting `inherit` workers (re-running `swarm-harder` via `@architect` for
substantive changes, or routing straight to `@impl` then `@reviewer` for trivial
tweaks/commits; only kill & respawn if context becomes heavily bloated).

## Worker Briefing Guidelines

Keep briefs lean (~5–10 lines), goal-oriented, and pass `<planPath>` verbatim:
- State role & goal, inputs, and expected compact board output; tell newly
  spawned workers to skip cold-start `read_board()` when their brief plus
  `<planPath>` are self-contained.
- Enforce `AGENTS.md`, Step 1 scope/audience, and plain-name citations (never
  prefix `@` in prose when referencing another worker).
- Remind workers that `read_file`/`edit_file`/`write_file` require **absolute paths** (prefix repo-relative paths from `<planPath>` with the workspace root) and to run one `Get-ChildItem` listing rather than guessing unverified file paths.
