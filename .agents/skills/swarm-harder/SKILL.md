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
- **Never call `swarm_wait` on `USER_INPUT` turns (or Step 1/5 replies):** Post to the board using `post_message(text=...)` (never `Message`), emit a 1-line user ack, and end your turn (which already parks you). Reserve `swarm_wait` strictly for board-woken internal handoffs.
- **Keep the board thin:** Workers write bulky plans/findings to out-of-repo scratch files and post compact summaries. `@name` wakes a worker even inside backticks—prefix `@` only to wake and act.

## Worker Topology & Conversation Reuse

Call `swarm(action="models")` at start for exact model names (`Gemini Neon (High)` reasoning, `Gemini Hydrogen (High)` execution/orchestration). Coordinator runs best on `Gemini Hydrogen (High)`; `architect` and `reviewer` stay on `Gemini Neon (High)`; `impl` and `scout-*` run on `Gemini Hydrogen (High)`. Reuse `waiting` workers (zero idle cost) for warm context:

| Role | Model | Workspace | Lifecycle |
| :--- | :--- | :--- | :--- |
| `architect` | Neon (High) | `inherit` | Step 1 → Step 2a/2c (and `fixer` escalations on true spec defects); kept `waiting` at Step 5 (`LIGHTWEIGHT`: also does Step 4 check). |
| `reviewer` | Neon (High) | `inherit` | Fresh in Step 2b → reused in Step 4 (audits `impl` + any `fixer` edits); kept `waiting` at Step 5. Independent of `architect`. |
| `impl` / `impl-1..N` | Hydrogen (High) | `inherit` or `share` | Step 3 execution waves. Kill `share` (after landing) & intermediate wave workers; keep final `inherit` `waiting`. |
| `verifier` | Hydrogen (High) | `inherit` | Strictly **read-only** final-wave runner on multi-wave/deferred-Gradle runs (`--continue` Gradle/tests, hygiene, Tier 1 `preview-snap.mjs`; never edits code; posts failure bundle to coordinator). |
| `fixer` | Neon (High) | `inherit` | Spawned fresh **by coordinator** ONLY on `verifier` failure (or if 1-wave `impl` stalls `>= 2` verify loops); fixes mechanical/cross-module/test failures; escalates to `architect` ONLY on true spec/design defects; coordinator routes `[done]` back to `verifier`, updates `plan.json` & `self-eval.json` (`fixerSpawned`, `verifyFixFilesCount`), and kills `fixer` after green re-verify. |
| `scout-*` | Hydrogen (High) | `inherit` | Read-only explorers (`retro-test-roi`, optional `scout-visuals` on `>= 3`-module Step 1 renders) + `retro-judgement` (`Neon High`); `kill`ed by `architect` before Step 1 `[done]`. |

## Pipeline

### 0. Bootstrap
1. Call `swarm(action="title", ...)` and `swarm(action="models")`, and load `<appDataDir>\builtin\skills\swarm_pane\SKILL.md` to update `<appDataDir>\brain\<coordinator-id>\.system_generated\swarm\plan.json` whenever workers/waves change.
2. Set `<planPath>` to literal `<appDataDir>\brain\<coordinator-id>\scratch\plan.md` from `<user_information>` (readable/writable via `read_file`/`write_file`/`edit_file`—never worker `run_command`; worker shell/`preview-snap` outputs go to `<worker-id>\scratch\` or `build/`, except Step 1 `step1-visuals/` PNGs per §1 below). Pass `<planPath>` verbatim to workers and `[plan.md](file:///...)` to users. **Blocking UUID typo recovery:** if any `write_file` to `brain/<id>/...` (`plan.json`, `self-eval.json`) fails with `Matches hardcoded system protection boundary rule`, immediately re-copy the exact 36-char UUID from `<user_information>` (`Conversation ID` / `Artifact Directory Path`) and **retry `write_file` until it succeeds**—never proceed with an unverified `<planPath>`, never ask `architect` to relocate `plan.md`, and never skip Step 5 `self-eval.json`.

### 1. Intent Clarification & High-Level Alignment (`architect`)
Spawn `architect` (Neon High, `inherit`) to inspect code/docs/decisions, calibrate to actual scope/audience (e.g., solo offline app), and write the full **Alignment Brief** + uncapped `Q#`s into `<planPath>` (initial + all follow-ups until LGTM; keep prose crisp *within* each item; never drop or merge items for brevity):
1. Understanding & scope/audience calibration.
2. Conflicting sources of truth, if any. Never silently supersede an active ADR in Step 2a—any ADR change requires an explicit Step 1 `Q#` citing the affected ADR.
3. High-level plan & **first-principles premise check**: changes, impacts, side-effects, and cleaner alternatives eliminating complexity/risk (prefer disabling ambiguous/conflicting actions over multi-branch escape hatches, deleting verified-dead legacy code/backups via `git grep` over keeping them untouched, deterministic + manual recovery over heuristics, and minimal status chrome—without cutting visual craft or accessibility).
4. **Open questions (no cap):** Every distinct ambiguity, UX tradeoff, or sibling/scope question on **every** alignment turn gets its own numbered `Q#` in `<planPath>` with **Background Context** (opening with plain user-facing impact—what the user sees, breaks, or must manage—before naming internal symbols), **Concrete Options**, **Recommended Default**, and **Impact / Tradeoffs** (plus `![Q#](step1-visuals/<file>.png)` when visual). Self-check before `[done]` that every `(Recommended)` tag matches `Recommended Default:`. **Never cap open questions**, **never bundle unrelated choices into one `Q#`**, and **never hide UX/behavior decisions in `"Minor defaults"` footnotes or silent design calls**.
5. **Orthogonal Classification (`gate` & `rigor`)** + 1-line reason:
   - **`gate`:** `AUTO_PROCEED` (unambiguous, zero open questions/tradeoffs) vs `NEEDS_LGTM` (any open question, doc conflict, creative direction, or cross-layer tradeoff—default when unsure).
   - **`rigor`:** `LIGHTWEIGHT` (**strictly** `<= 3` files AND single-module copy/padding/style tweaks only — never logic, multi-file layout rework, bugfixes, contracts, or IPC; **default `STANDARD` when unsure**; skips Step 2b separate `reviewer`, uses `architect` diff+test check) vs `STANDARD` (full Step 2b + Step 4 `reviewer`).
6. **Sibling composables & boundary seams:** Apply the **App-Wide Visual Consistency Default** (discover sibling views via `git grep` across all call sites before proposing local patches, including systemic interaction/focus/touch-target bug classes across shared primitives and parallel copies; list the full sibling roster here for veto visibility; open a `Q#` ONLY for genuine view-specific ambiguity, semantic divergence, or documented ADR exceptions), plus `NavRoute`/`SavedStateHandle` or plugin→device/sidecar IPC seams.
- **Step 1 Visual Grounding (read-only):** Reuse batch screenshots first via direct literal `node tools/scripts/annotate-snap.mjs --copy --in ... --out-dir ...` into `<coordinator-id>\scratch\step1-visuals\` (never raw PowerShell `New-Item`/`Copy-Item`), or render existing `@Preview`s via direct literal `node tools/scripts/preview-snap.mjs` + `node tools/scripts/annotate-snap.mjs` (unsandboxed on Windows; never `$var = ...;` or `;`-chain; never edit repo code in Step 1; **never** `adb-snap.mjs`). Whenever any `Q#` touches a shared widget, compares visual sizing/typography/token tiers, or cites an unpictured view, embed annotated PNGs under that `Q#` (**max 5 representative screens**; note *"no `@Preview` exists"* if absent). Before `[done]`, verify on disk that every `step1-visuals/<file>.png` link in `plan.md` exists. May spawn `Hydrogen (High)` `scout-visuals` when `>= 3` modules need parallel renders.
- **Parallel scouts (heavy investigations):** Stay solo `architect` for localized work (regardless of item/comment count) and trivial cross-layer touches; proactively spawn 2–4 temporary read-only `scout-*` workers (`workspace="inherit"`, `Gemini Hydrogen (High)` for general/`retro-test-roi`/`scout-visuals`, `Gemini Neon (High)` for `retro-judgement`) for large Deep Retros (`>5` runs) or whenever genuine **heavy read load** would otherwise pull dozens of cross-layer or cross-module files into `architect`'s Neon context (broad multi-module sibling sweeps or deep architectural/contract/schema impact, even from 1–2 items). Scouts write unbounded findings to `<scratchDir>/scout-<name>.md` and post 1-line pointers; `architect` reads all scout files, synthesizes one `plan.md`, and `kill`s scouts before Step 1 `[done]`.

- **`plan.md`-First Review & `NEEDS_LGTM`:** `architect` writes full uncapped `Q#`s + embedded screenshots into `<planPath>`, posting ONLY a **compact ~10–15 line pointer summary** (`[plan.md](file:///...)`, `gate`/`rigor`, 3–5 line scope summary, 1-line `Q#` title index) on the board. Coordinator relays that compact pointer + `[plan.md](file:///...)` so the user reviews, comments inline, and LGTMs directly in `plan.md` (do not paste full `Q#` bodies into chat); relay follow-ups via `@architect` until LGTM.
- **`AUTO_PROCEED`:** Share compact summary + `[plan.md](file:///...)` and proceed directly to Step 2 (or Step 3 if `LIGHTWEIGHT`).
- **`LIGHTWEIGHT` Fast-Path:** `architect` writes a brief spec in `<planPath>`, one `Hydrogen (High)` `impl` (`inherit`) executes, `architect` verifies diff & tests (cap 2 rounds), then Step 5.

### 2. Detailed Plan & Single-Pass Review (`rigor: STANDARD`)
1. **Step 2a — Draft Plan (`architect`, reused):** Ping `@architect` with LGTM/answers to update `<planPath>` for `Hydrogen (High)` execution:
   - **Interfaces & constraints first:** Prefer exact signatures/types, target test assertions, and explicit `"Do NOT touch"` negative constraints over prose; declare required **Verification Tier (1/2/3)** per `.agents/skills/verify-module/SKILL.md`.
   - **`REPO_ROOT`, verified paths & breaking-change sweep:** Put `REPO_ROOT = <absolute workspace path>` at top of `<planPath>` and list verified absolute/`REPO_ROOT`-prefixed paths. On **breaking** public/shared symbol changes (deletes, renames, non-defaulted signature/constructor edits, removed/renamed enum/sealed members), run repo-wide `git grep` across all modules & test targets (`src/test/`, `:app`, `:tools:sim`, `tools/`) and assign every affected caller/test to an explicit wave owner (skip additive/defaulted/private edits).
   - **Wave & verification guardrails:** Use one `impl` (`inherit`) for `<= 15–20` files or single-subsystem tooling/plugin work; no micro-workers (`<= 3` files / `< 60s` edits—fold into adjacent owner); conversely, split overloaded heavy `impl` slices along disjoint boundaries (e.g., dense stateful subpackages or cross-layer domain vs UI) when a single worker's combined read+edit surface would risk context bloat or edit drift (avoid brittle file-count caps). Defer Gradle strictly to the final wave when possible. On multi-wave/deferred-Gradle runs, use a strictly **read-only** `verifier` (`Hydrogen High`, `inherit`): on failure, `verifier` posts the `--continue` error bundle and coordinator spawns a fresh scoped `fixer` (`Neon High`, `inherit`) rather than letting `verifier` edit or waking a `>300k`-context worker; single-`impl` 1-wave runs verify inline first and escalate to `fixer` only if stuck (`>= 2` failed loops). Permit parallel `inherit` waves for strictly disjoint files; use `share` for overlapping edits or concurrent swarms. Avoid scheduling non-allowlisted `BypassSandbox: true` host commands (e.g., raw `Stop-Process` or arbitrary PowerShell mutations) in unattended Step 3 waves when an allowlisted script or in-app trigger achieves the same result; if unavoidable, flag the 60s approval timeout risk in Step 1.
   - **Boundary verification:** Plans touching `NavRoute`/`SavedStateHandle` wiring or plugin→ADB/sidecar IPC must include a real-stack integration test.
2. **Step 2b — Single-Pass Review (`reviewer`, new, Neon High, `inherit`):** Review Step 1 fidelity/audience calibration, `Hydrogen (High)` executability, wave independence, and hidden bugs/side-effects.
3. **Step 2c — Integrate & Emit Manifest (`architect`, reused):** Hard cap: **1 review pass**. Apply findings via targeted `edit_file` (do not re-read unchanged files already in context) and post a compact **Wave Execution Manifest** (`<planPath>`, `[plan.md](file:///...)`, ordered waves with worker, `inherit`/`share`, and short slice pointers).

### 3. Waved Execution (`Hydrogen (High)`)
Execute waves strictly in order:
- **Single-worker `inherit`:** Implements, runs `--continue` tests/verification (never firing `gradle.mjs` in the same turn as `edit_file`), posts changed file list/count, test results, and plan deviations (escalates via coordinator to fresh `fixer` only if stuck `>= 2` loops).
- **Parallel `inherit` (disjoint files, deferred verify):** Workers skip builds/tests and read exact target signatures before editing; final read-only `verifier` runs `--continue` Gradle/tests + `audit-hygiene.mjs` (never in the same turn as edits). On any failure, coordinator spawns scoped `fixer` (`Neon High`), routes `fixer` `[done]` back to `verifier` for green re-verify, and kills `fixer` once green.
- **Parallel `share`:** Each implements, tests its module, commits to its isolated copy, and posts branch/commit SHA, test results, and plan deviations. Never `kill` a `share` worker before landing its commits into main working copy (`inherit` integrator merges/verifies, then `kill`s `share` workers).
- **UI/Android verification:** Follow `.agents/skills/verify-module/SKILL.md` 3-Tier Ladder (Tier 1 `preview-snap.mjs` PNGs rendered for `reviewer` with exact **full absolute paths**; Tier 2 Robolectric; Tier 3 `adb-snap.mjs` strictly for device-only interactive E2E). Keep final `inherit` worker `waiting` through Steps 4–5.

### 4. Final Review & Fix Loop (`reviewer`, reused)
Ping `@reviewer` with Step 3 summary and **explicitly highlight plan deviations**. Reviewer runs a **diff-first** pass (`git diff --stat` + targeted `git diff -- <path>` hunks instead of monolithic `git diff`; `git grep` sweep when bundled assets/files are renamed or deleted) against `<planPath>` and Step 1 intent (auditing both `impl` and any `fixer` edits), inspects Tier 1/3 PNGs multimodally when present, includes a 1–2 line `Retro Notes:` item (catches/friction or `none`), and posts:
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
     "verifyGradleRuns": 0,
     "verifyFixFilesCount": 0,
     "fixerSpawned": false,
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
- Keep briefs lean (~5–10 lines) with `<planPath>` verbatim, role/goal, inputs, and expected compact output; instruct new workers to skip cold-start `read_board()` when brief + `<planPath>` suffice, enforce `AGENTS.md`, Step 1 scope/audience, plain-name worker citations (no `@` in prose), **absolute paths** for file tools, and one `Get-ChildItem` listing before `read_file` instead of guessing paths.
