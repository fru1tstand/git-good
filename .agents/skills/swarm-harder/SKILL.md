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

Disciplined 4-stage pipeline on the `swarm` tool (`title`, `models`, `add`, `status`, `kill`).

## Root Coordinator Rules (Non-Negotiable)

You are a **pure pipeline orchestrator**—never load the problem into your own context:
- **Turn-1 Read Lock:** Read **only** this file (plus `swarm_pane` in Step 0); never bundle `docs/CODEBASE_MAP.md`, other skills, or repo files in parallel.
- **Never** read repo files, docs, specs, diffs, logs, or full plan files; **never** edit code, resolve conflicts, or run builds/tests/git directly.
- **Out-of-repo scratch exception:** Besides Step 0's `swarm/plan.json`, you may write `<appDataDir>\brain\<coordinator-id>\scratch\self-eval.json` in Step 5 strictly from board summaries already in context.
- **Never call `swarm_wait` on user-facing reply turns:** Whether woken by user input or replying with Step 1 Alignment Brief or Step 5 report, ending your turn already parks you on the board.
- **Keep the board thin:** Workers write bulky plans/findings to out-of-repo scratch files and post compact summaries. `@name` wakes a worker even inside backticks—prefix `@` only to wake and act.

## Worker Topology & Conversation Reuse

Call `swarm(action="models")` at start for exact model names (`Gemini Neon (High)` reasoning, `Gemini Hydrogen (High)` execution/orchestration). Coordinator runs best on `Gemini Hydrogen (High)`; `architect` and `reviewer` stay on `Gemini Neon (High)`; `impl` and `scout-*` run on `Gemini Hydrogen (High)`. Reuse `waiting` workers (zero idle cost) for warm context:

| Role | Model | Workspace | Lifecycle |
| :--- | :--- | :--- | :--- |
| `architect` | Neon (High) | `inherit` | Step 1 → Step 2a/2c; kept `waiting` at Step 5 (`LIGHTWEIGHT`: also does Step 4 check). |
| `reviewer` | Neon (High) | `inherit` | Fresh in Step 2b → reused in Step 4; kept `waiting` at Step 5. Independent of `architect`. |
| `impl` / `impl-1..N` | Hydrogen (High) | `inherit` or `share` | Step 3 waves. Kill `share` (after landing) & intermediate wave workers; keep final `inherit` `waiting`. |
| `scout-*` | Hydrogen (High) | `inherit` | Read-only explorers (`model="Gemini Hydrogen (High)"`); `kill`ed by `architect` before Step 1 `[done]`. |

## Pipeline

### 0. Bootstrap
1. Call `swarm(action="title", ...)` and `swarm(action="models")`, and load `<appDataDir>\builtin\skills\swarm_pane\SKILL.md` to update `<appDataDir>\brain\<coordinator-id>\.system_generated\swarm\plan.json` whenever workers/waves change.
2. Set `<planPath>` to literal `<appDataDir>\brain\<coordinator-id>\scratch\plan.md` from `<user_information>` (outside git, readable/writable by `inherit` & `share` via `read_file`/`write_file`/`edit_file`—never worker `run_command`, which hits `EPERM` in sandbox; all shell/`run_command`/`preview-snap --out-dir` writes must go to `<worker-id>\scratch\` or gitignored `build/`, never `<coordinator-id>\scratch\`). Pass `<planPath>` verbatim to workers; use `file:///C:/...` for clickable links (`[plan.md](file:///...)`).

### 1. Intent Clarification & High-Level Alignment (`architect`)
Spawn `architect` (Neon High, `inherit`) to inspect code/docs/decisions, calibrate to actual scope/audience (e.g., solo offline app), initialize/update `<planPath>` (and on any follow-up alignment turn), and post an **Alignment Brief** with `[plan.md](file:///...)` (keep prose crisp *within* each item; never drop or merge items for brevity):
1. Understanding & scope/audience calibration.
2. Conflicting sources of truth, if any.
3. High-level plan & **first-principles premise check**: changes, impacts, side-effects, and cleaner first-principles alternatives that eliminate a class of complexity/risk.
4. **Open questions (no cap):** Every distinct unresolved ambiguity, creative/UX tradeoff, or sibling/scope question on **every** alignment turn (initial + all follow-ups until LGTM) gets its own numbered `Q#` with crisp **Background Context**, **Concrete Options**, **Recommended Default**, and **Impact / Tradeoffs**. **Never cap open questions** (no 3–4 ceiling), **never bundle unrelated choices into one `Q#`**, and **never hide UX/behavior decisions in `"Minor defaults"` footnotes or silent design calls**.
5. **Orthogonal Classification (`gate` & `rigor`)** + 1-line reason:
   - **`gate`:** `AUTO_PROCEED` (unambiguous, zero open questions/tradeoffs) vs `NEEDS_LGTM` (any open question, doc conflict, creative direction, or cross-layer tradeoff—default when unsure).
   - **`rigor`:** `LIGHTWEIGHT` (**strictly** `<= 3` files AND single-module copy/padding/style tweaks only — never logic, multi-file layout rework, bugfixes, contracts, or IPC; **default `STANDARD` when unsure**; skips Step 2b separate `reviewer`, uses `architect` diff+test check) vs `STANDARD` (full Step 2b + Step 4 `reviewer`).
6. **Sibling composables & boundary seams:** Matching UI patterns, `NavRoute`/`SavedStateHandle` result wiring, or plugin→device/sidecar IPC seams needing real-stack verification.

For large Deep Retros or multi-subsystem explorations (`>5` runs or `>3` disjoint subsystems), `architect` may spawn temporary `scout-*` workers (`workspace="inherit"`, explicit `model="Gemini Hydrogen (High)"`) writing unbounded findings to `<scratchDir>/scout-<name>.md` and posting 1-line pointers; `architect` reads all scout files, synthesizes one `plan.md`, and `kill`s scouts before Step 1 `[done]`.

- **`NEEDS_LGTM`:** Relay Alignment Brief verbatim to user (with `[plan.md](file:///...)` and full open questions). Wait for explicit LGTM; relay feedback via `@architect` until LGTM.
- **`AUTO_PROCEED`:** Share summary + `[plan.md](file:///...)` and proceed directly to Step 2 (or Step 3 if `LIGHTWEIGHT`).
- **`LIGHTWEIGHT` Fast-Path:** `architect` writes a brief spec in `<planPath>`, one `Hydrogen (High)` `impl` (`inherit`) executes, `architect` verifies diff & tests (cap 2 rounds), then Step 5.

### 2. Detailed Plan & Single-Pass Review (`rigor: STANDARD`)
1. **Step 2a — Draft Plan (`architect`, reused):** Ping `@architect` with LGTM/answers to update `<planPath>` for `Hydrogen (High)` execution:
   - **Interfaces & constraints first:** Prefer exact signatures/types, target test assertions, and explicit `"Do NOT touch"` negative constraints over prose; declare required **Verification Tier (1/2/3)** per `.agents/skills/verify-module/SKILL.md`.
   - **`REPO_ROOT` & verified paths:** Put `REPO_ROOT = <absolute workspace path>` at top of `<planPath>` and list verified absolute/`REPO_ROOT`-prefixed paths (no guessed names).
   - **Wave & peak-context guardrails:** Use one `impl` (`inherit`) for `<= 15–20` files or single-subsystem tooling/plugin work. No micro-workers (`<= 3` files / `< 60s` edits—fold into adjacent owner). Reuse heaviest final-wave `inherit` worker for verification & Steps 4–5 unless `> ~250k` peak context. Defer Gradle strictly to the single final verification wave when possible. Never wake a `>300k`-context worker for a trivial 1-line import/compile fix—let the active verifier fix it. Permit parallel `inherit` waves when files are strictly disjoint and builds/tests run in a serialized final wave; use `share` for overlapping edits or if another swarm is active on the repo.
   - **Boundary verification:** Plans touching `NavRoute`/`SavedStateHandle` wiring or plugin→ADB/sidecar IPC must include a real-stack integration test.
2. **Step 2b — Single-Pass Review (`reviewer`, new, Neon High, `inherit`):** Review Step 1 fidelity/audience calibration, `Hydrogen (High)` executability, wave independence, and hidden bugs/side-effects.
3. **Step 2c — Integrate & Emit Manifest (`architect`, reused):** Hard cap: **1 review pass**. Apply findings via targeted `edit_file` (do not re-read unchanged files already in context) and post a compact **Wave Execution Manifest** (`<planPath>`, `[plan.md](file:///...)`, ordered waves with worker, `inherit`/`share`, and short slice pointers).

### 3. Waved Execution (`Hydrogen (High)`)
Execute waves strictly in order:
- **Single-worker `inherit`:** Implements, runs tests/verification, posts changed file list/count, test results, and plan deviations.
- **Parallel `inherit` (disjoint files, deferred verify):** Require workers to read exact target enum/constructor/API signatures before editing so the serialized verification wave hits zero preventable compile errors.
- **Parallel `share`:** Each implements, tests its module, commits to its isolated copy, and posts branch/commit SHA, test results, and plan deviations. Never `kill` a `share` worker before landing its commits into main working copy (`inherit` integrator merges/verifies, then `kill`s `share` workers).
- **UI/Android verification:** Follow `.agents/skills/verify-module/SKILL.md` 3-Tier Ladder (Tier 1 `preview-snap.mjs` PNGs rendered by `impl` for `reviewer` multimodal inspection; Tier 2 Robolectric; Tier 3 `adb-snap.mjs` when device online).
- Keep the final `inherit` implementer `waiting` through Steps 4–5.

### 4. Final Review & Fix Loop (`reviewer`, reused)
Ping `@reviewer` with Step 3 summary and **explicitly highlight plan deviations**. Reviewer runs a **diff-first** pass (`git diff --stat` + targeted `git diff -- <path>` hunks instead of monolithic `git diff`; `git grep` sweep when bundled assets/files are renamed or deleted) against `<planPath>` and Step 1 intent, inspects Tier 1/3 PNGs multimodally when present, includes a 1–2 line `Retro Notes:` item (catches/friction or `none`), and posts:
- **`PASS` / `PASS WITH NITS`:** Proceed to Step 5 (report nits briefly to user).
- **`FAIL (BLOCKING)`:** Forward concrete blockers verbatim to waiting `@impl`, re-test, and re-verify via `@reviewer`. **Cap at 2 fix rounds**; escalate remaining blockers to the user.

### 5. Cleanup, Follow-Ups & Final Report
1. No repo plan file to delete. If repo files changed, final `inherit` worker confirms clean `git status --short`; when committing, chain `git add -- <explicit paths>; if ($LASTEXITCODE -eq 0) { git diff --cached --name-only; git commit -m "..." }` unsandboxed on Windows (1 prompt instead of 2).
2. Write `<appDataDir>\brain\<coordinator-id>\scratch\self-eval.json` directly via `write_file` on **both** `STANDARD` and `LIGHTWEIGHT` runs using `swarm-self-eval/v1` (never count tokens/cache/duration—`skill-retro` computes those from `transcript.jsonl`; `skillVersion` is optional and auto-derived from git history at `startedAt`):
   ```json
   {
     "schema": "swarm-self-eval/v1",
     "capturedAt": "<ISO-8601 UTC>",
     "coordinatorId": "<exact coordinator conversation UUID>",
     "title": "<short task title>",
     "workflow": "swarm-harder | feedback-batch+swarm-harder | retro+swarm-harder",
     "batchId": "<batch_... or null>",
     "skillVersion": "<optional short git hash or null>",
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
3. `kill` remaining `share` workers (after landing) and intermediate wave workers; **keep the core `inherit` trio (`architect`, `reviewer`, final `impl`) parked `waiting`**.
4. Give user a concise final summary with `[plan.md](file:///...)`, changes, verification results, and nits/deferred items. For post-Step-5 follow-ups, stay pure orchestrator and reuse waiting `inherit` workers (`@architect` for substantive changes, `@impl` → `@reviewer` for trivial tweaks/commits); whenever a follow-up modifies files, upgrades `rigor`, adds `reviewer` catches, or commits, update `scratch/self-eval.json` monotonically (upgrade `rigor` if `STANDARD`, append catches/deviations/frictionNotes, update `fixRounds`/`changedFilesCount`/latest `commitSha`, refresh `capturedAt`).

## Worker Briefing Guidelines
Keep briefs lean (~5–10 lines) with `<planPath>` verbatim, role/goal, inputs, and expected compact output:
- Instruct new workers to skip cold-start `read_board()` when brief + `<planPath>` suffice; enforce `AGENTS.md`, Step 1 scope/audience, plain-name worker citations (no `@` in prose), **absolute paths** for file tools, and one `Get-ChildItem` listing before `read_file` instead of guessing paths.
