---
name: skill-retro
description: >-
  Audits Git Good Antigravity conversations, swarm trees, prompt-cache efficiency,
  tool/sandbox failures, and workflow trends using local SQLite telemetry (`skill-retro`
  MCP server) — supporting Deep Retros (`Swarm`, `Swarm · Feedback`, and `Swarm · Retro`
  ride-alongs), Cohort Comparisons, manual meta-retros, repo hygiene, and Step 5 commit/archive.
---

# Skill Retro & Optimization Runbook (`skill-retro`)

Run **Deep Retros** (`Run Deep Retro`), **Cohort Comparisons**, and manual question-driven meta-retros via `.agents/skills/swarm-harder/SKILL.md`. Prior retro runs (`swarm-retro` / `Swarm · Retro`) always ride along in Deep Retros so prior claims, fixes, and telemetry stay continuously audited.

## 1. Sync & Inspect Telemetry First (Zero Context Bloat)

1. **Refresh index (Coordinator Step 0):** Call MCP `retro_sync({})` before spawning `architect` so newly finished runs and `self-eval.json` are indexed. Workers query SQLite via `node tools/skill-retro/bin/skill-retro.mjs` (`counts`, `runs`, `inspect`, `trends`, `compare`) — never `sync` or `slice` inside worker sandboxes (hides other brain dirs; keep temp shell outputs in worker scratch or stdout and write coordinator `plan.md`/`scout-*.md` via `write_file`).
2. **Scope & longitudinal queries (`architect` Step 1):** Run `runs --deep-eligible --only-since-last-deep` (recommended cadence: every ~15–25 product runs, tracked by the UI `x/20` counter), `trends --bucket week` (`skillVersionBreakdown`), `compare` (`--before-skill-version`, `--after-skill-version`, `--before`, `--after`, `--cutoff`), and `inspect <runId>` on top 3–5 outliers + `swarm-retro` ride-alongs.
3. **Mandatory `self-eval.json` & Subtractive Pruning Pass:** Synthesize `planReviewCatches`, `fixRounds`, `verifyGradleRuns`, `verifyFixFilesCount`, `fixerSpawned`, `deviationsFromPlan`, and `frictionNotes`; verify whether prior `swarm-retro` claims held up. Graduate deterministic rules into `tools/scripts/` or `audit-hygiene.mjs`, prune workarounds `>2` `skill_version`s old whose failures no longer recur, and target net-neutral/negative `SKILL.md` lines.

## 2. Slice Verification, Scouts & Always-On Auditors

- **Batched slice verification:** Never infer spike, wakeup, or failure root causes from aggregates alone. `architect` sends one batched `requests` list of outlier `(conversationId, stepIndex, window)` items to coordinator for `retro_fetch_slice({ requests, outputPath: "<scratchDir>\\slices.json", window: 3, maxCharsPerStep: 1500 })` (server writes JSON directly and returns a compact manifest).
- **Unbounded Deep scouts (`>5` runs):** `architect` may spawn temporary read-only scouts via `swarm(action="add", workspace="inherit")` to analyze SQLite + `<scratchDir>\slices.json`, writing full findings to `<scratchDir>/scout-<name>.md` + 1-line board pointer, then `kill` scouts before Step 1 `[done]`.
- **Always-on Deep auditors:** Deep Retro **always** spawns `retro-judgement` (`Gemini Neon (High)`, audits user LGTM overrides/`Q#` reversals vs VCS skills/ADRs/`docs/UI_CONTRACTS.md` + `run_annotations.notes` and emits `Q# [Judgement Tuning]` with Prior-Learning Contradictions) and `retro-test-roi` (`Gemini Hydrogen (High)`, audits `*Test*.kt` diffs, Gradle churn, `adb-snap.mjs` ROI without trimming real interaction/tight-bound/invariant guards). Every proposed fix MUST be a **VCS-commit-able** file edit (zero knowledge DB).

## 3. Maturity Heuristic & Manual Meta-Retro Playbook

- **Maturity (zero-maintenance):** New/rewritten skill → ad-hoc 1-off `swarm-harder` check after 3–5 runs if needed; active skills → Deep Retro every ~20 product runs; dormant/stable skills (`0` recent edits, `0` incidents) → leave untouched unless `audit-hygiene.mjs` flags drift or Deep prunes dead rules.
- **Manual "retro of the retro" playbook:** (1) Lead with a specific falsifiable question/hypothesis, (2) allow zero-edit Step 1 exit (`NEEDS_LGTM`), (3) keep `retro-judgement`/`retro-test-roi` OFF unless the question is about judgement/tests, (4) judge prior retros by product KPIs (`compare` / `skillVersion` / `Retro share %`) and delete rules with no effect after 2 `skill_version`s.
- **Anti-overfitting & Zero-Edit Exit Default:** Fix deterministic bugs/tool defects on 1st hit; prefer `>= 2` recurring instances or high-severity impact for new `SKILL.md` prose rules (target net-neutral/negative lines); `~5–10%` retro spend share is advisory, not a hard cap; if clean, classify `AUTO_PROCEED + LIGHTWEIGHT` and skip straight to Step 5.

## 4. Hygiene, Step 5 Commit, Annotate & Archive

- Run `node tools/scripts/audit-hygiene.mjs` (`AGENTS.md <= 130L`, skill budgets `<= 120L` / `<= 250L`) and `git status --short`.
- Default coordinator is `Gemini Hydrogen (High)` (`architect`/`reviewer` on `Gemini Neon (High)`). On `STANDARD` (`NEEDS_LGTM`), post compact pointer summary (`Archive reviewed runs: Yes/No`), verify via `impl` + `reviewer`, then let `impl` stage **only** exact retro-modified paths (`git add -- <explicit paths>`) and commit.
- Coordinator calls `retro_sync({ force: true })`, `retro_annotate({ runId, retroKind: "deep", markDeepRetro: true, ... })`, `retro_archive_runs({ runIds, archived: true })` (unless opted out), and writes `scratch/self-eval.json` (`"workflow": "retro+swarm-harder"`, `"tags": ["swarm-harder", "skill-retro"]`).

## 5. MCP Hot-Restart & Allowlist

- After editing `tools/skill-retro/`, run `node tools/scripts/restart-mcp.mjs` (`.agents/skills/restart-mcp/SKILL.md`).
- **Permanent Allowlist:** Use `unsandboxed(...)` for Windows-unsandboxed tools (`mcp(skill-retro_skill-retro/*)`, `unsandboxed(node tools/scripts/gradle.mjs)`, `unsandboxed(node tools/scripts/preview-snap.mjs)`, `unsandboxed(node tools/scripts/annotate-snap.mjs)`, `unsandboxed(android preview render)`, `unsandboxed(node tools/scripts/restart-mcp.mjs)`, `unsandboxed(git add)`, `unsandboxed(git commit)`).
