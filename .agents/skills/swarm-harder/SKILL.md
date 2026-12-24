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

- **Never** read repo files, docs, specs, diffs, logs, or full plan files.
- **Never** edit code, resolve merge conflicts, or run build/test commands
  directly—delegate all repo work to workers.
- **Do** manage worker lifecycle, relay questions/answers between the user and
  workers verbatim, enforce gates and loop caps, and keep the user informed.
- **Keep the board thin:** Every board post enters your context. Instruct
  workers to write bulky artifacts (detailed plans, long notes) to a temporary
  scratch file and post only compact structured summaries on the board.

## Worker Topology & Conversation Reuse

Call `swarm(action="models")` at the start to get exact model names for:
- **Reasoning model:** `Gemini Neon (High)` (or best available Neon High)
- **Execution model:** `Gemini Hydrogen (High)` (or best available Hydrogen High)

Reuse `waiting` workers (they cost zero tokens while asleep) to preserve warm
context without sacrificing independent review:

| Role | Model | Workspace | Lifecycle |
| :--- | :--- | :--- | :--- |
| `architect` | Neon (High) | `inherit` | Step 1 (Intent & Q&A) → reused in Step 2a/2c (Plan & Review Integration). On trivial fast-path, also does Step 4 check. |
| `reviewer` | Neon (High) | `inherit` | Spawned fresh in Step 2b (Plan Review) → reused in Step 4 (Final Code Review). Independent from `architect`. |
| `impl` / `impl-1..N` | Hydrogen (High) | `inherit` or `share` | Executes Step 3 waves. Keep final `inherit` worker alive through Step 4 for blocking fixes. |

## Pipeline

### 0. Bootstrap

1. Call `swarm(action="title", title="<short task title>")` and
   `swarm(action="models")`.
2. Pick a temporary scratch path in the repo root (e.g., `.swarm-harder-plan.md`)
   for `inherit` workers to share the detailed plan; ensure it is never committed
   and is deleted during cleanup.

### 1. Intent Clarification & High-Level Alignment (`architect`)

Spawn `architect` (Neon High, `workspace: "inherit"`). Have it explore relevant
code, docs, and prior decisions, calibrate to the project's actual scope and
intended audience (e.g., do not invent enterprise security/privacy concerns for
a personal single-user app), and post a compact **Alignment Brief**:

1. High-level understanding & scope/audience calibration.
2. Conflicting sources of truth (docs, code, prior decisions), if any.
3. High-level plan: what is changing, impacts, unintended side-effects, and
   material concerns (architecture, approach, regressions).
4. Open questions — each with a recommended default and the impact/tradeoff of
   that choice.
5. Classification: `TRIVIAL` vs `STANDARD` with a one-line reason. Default to
   `STANDARD` whenever there are open questions, doc conflicts, multi-module
   impact, or meaningful tradeoffs.

**Gate:**
- **`STANDARD`:** Relay the Alignment Brief verbatim to the user. Wait for an
  explicit **LGTM** with all open questions resolved or explicitly deferred.
  Forward any user feedback or follow-up questions directly to `@architect`
  (same conversation) until LGTM.
- **`TRIVIAL` (Fast-Path):** Share the concise summary with the user without
  blocking for LGTM. Skip Step 2b's separate `reviewer`: have `@architect`
  produce a brief execution spec, run a single `Hydrogen (High)` `impl` worker
  (`inherit`), and have `@architect` verify the diff and tests (routing any
  blocking fixes back to `impl`, capped at 2 rounds), then jump to Step 5.

### 2. Detailed Implementation Plan & Single-Pass Review (`STANDARD`)

1. **Step 2a — Draft Plan (`@architect`, reused):**
   Ping `@architect` with the user's LGTM and resolved/deferred answers. Ask it
   to write a concrete plan to `.swarm-harder-plan.md` detailed enough for
   `Hydrogen (High)` to execute without guesswork, grounded strictly in Step 1's
   scope and project audience (no unasked-for abstractions or concepts).
   - **Wave segmentation:** Parallelize only where natural, genuinely
     independent slices exist (never parallelize for its own sake). Example: two
     independent features in Wave 1 (`share`), followed by Wave 2 (`inherit`)
     for a single shared integration file. If the task is small, tightly
     coupled, or the git working tree is dirty, keep it single-track (`inherit`)
     to avoid merge overhead.
2. **Step 2b — Single-Pass Review (`reviewer`, new, Neon High, `inherit`):**
   Spawn `reviewer` with the LGTM'd Step 1 summary/decisions and the path to
   `.swarm-harder-plan.md`. Ask for **one** concise review checking:
   - Strict fidelity to Step 1 scope & project audience (flag scope creep or
     unasked-for complexity).
   - Executability by `Hydrogen (High)` (ambiguities, missing edge cases,
     missing verification commands).
   - Wave independence & parallelization sanity (no file collisions or
     unnecessary splitting).
   - Hidden bugs or unintended side-effects.
3. **Step 2c — Integrate & Emit Manifest (`@architect`, reused):**
   Forward `@reviewer`'s findings to `@architect` (hard cap: **1 review pass**).
   `@architect` updates `.swarm-harder-plan.md` and posts a compact **Wave
   Execution Manifest** to the board:
   - Scratch plan file path.
   - Ordered waves: for each worker, roster name, `inherit` vs `share`, short
     scope label, and — for `share` workers only, since isolated `share` working
     copies do not see untracked scratch files — a concise self-contained slice
     brief.

### 3. Waved Execution (`Hydrogen (High)`)

Execute waves strictly in order per the manifest:

- **Single-worker wave (`workspace: "inherit"`):** Spawn `impl` (or
  `impl-w<n>`) pointing it to its wave section in `.swarm-harder-plan.md`. It
  implements, runs relevant verification/tests, and posts a concise summary of
  changed files + test results.
- **Parallel wave (`workspace: "share"`):** Spawn all workers in the wave
  together (`impl-1`, `impl-2`, ...) using their self-contained slice briefs.
  Each worker implements its slice, runs its module's tests, commits to its
  isolated working copy, and reports its branch/commit SHA + test results.
- **Landing `share` waves:** Never `kill` a `share` worker before its commits
  are landed into the main working copy (killing deletes its workspace). Hand
  the reported branches/SHAs to the next wave's `inherit` worker (or a
  lightweight `Hydrogen (High)` `integrator` on `inherit` if this was the final
  wave) to merge, resolve any conflicts, and run full verification. Once landed
  and confirmed, `kill` the finished `share` workers.
- Keep the final `inherit` implementer (`waiting`) alive until Step 4 passes.

### 4. Final Review & Fix Loop (`@reviewer`, reused)

Ping `@reviewer` (reusing its warm Step 2b conversation) with the Step 3
summary (changed files + test results). Ask it to review the actual implementation
and test evidence against **both** `.swarm-harder-plan.md` and Step 1's agreed
intent, and post a verdict:

- **`PASS` / `PASS WITH NITS`:** Proceed to Step 5 (surface any nits briefly to
  the user without triggering extra work).
- **`FAIL (BLOCKING)`:** Concrete list of blocking issues only (spec violations,
  bugs, failing tests, unintended side-effects).
  - Forward blocking issues verbatim to the waiting `Hydrogen (High)` `inherit`
    worker (or spawn one if none is alive).
  - Once fixed and re-tested, ping `@reviewer` to re-verify.
  - **Cap at 2 fix rounds.** If blocking issues remain after 2 rounds, stop and
    escalate concisely to the user with the unresolved blockers.

### 5. Cleanup & Final Report

1. Ask the waiting `inherit` worker to remove `.swarm-harder-plan.md` (and
   confirm no scratch artifacts remain in `git status`).
2. `kill` all remaining workers cleanly.
3. Give the user a concise final summary: what changed, verification results,
   and any non-blocking nits or deferred items.

## Worker Briefing Guidelines

Keep briefs lean (~5–10 lines) and goal-oriented—avoid brittle, overly-specific
prompt templates:

- State the worker's **role & goal**, the **inputs** (user ask, LGTM decisions,
  or plan path/slice), and the **expected compact board output**.
- Include only high-leverage guardrails: respect the repo's own `AGENTS.md` and
  conventions, stay strictly within Step 1 scope and project audience, and avoid
  dumping long files or raw logs onto the board.
- Let capable models figure out *how* to investigate, plan, implement, and test
  within the repo's established norms.
