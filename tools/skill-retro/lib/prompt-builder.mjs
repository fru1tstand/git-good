/**
 * Deterministic Quick Retro / Deep Retro / Compare prompt & count builder (v3).
 * Selects strictly from exact normalIncluded / deepIncluded runs and wraps all
 * retro modes in `swarm-harder` with Step 5 scoped auto-commit & auto-archive.
 */

function buildSwarmHarderInstructions({ mode, retroKind, step1AuditBullets, runIdsHint }) {
  const markArg = retroKind === 'deep'
    ? 'retroKind: "deep", markDeepRetro: true'
    : 'retroKind: "normal", markNormalRetro: true';
  const archiveTarget = runIdsHint || 'reviewed runIds';
  const auditorCadence = retroKind === 'deep'
    ? 'Deep Retro: **always** spawn both `retro-judgement` and `retro-test-roi` (plus any general scouts on `Gemini Hydrogen (High)`).'
    : 'Normal Retro smart-trigger: auto-spawn `retro-judgement` if any reviewed run had `NEEDS_LGTM` user overrides/reversals or rule-touching deviations; auto-spawn `retro-test-roi` if any reviewed run touched `*Test*.kt`, had `verifyGradleRuns >= 2` / `fixerSpawned`, or ran `adb-snap.mjs`.';
  const lines = [
    'Pipeline rules (follow `.agents/skills/swarm-harder/SKILL.md` strictly):',
    '- Coordinator stays a thin pipeline orchestrator (Turn 1: read `.agents/skills/swarm-harder/SKILL.md` alongside an immediate ack; run MCP `retro_sync({})` in Step 0 before spawning `architect` so newly finished runs and `self-eval.json` are indexed; never read repo files or logs yourself; delegate Step 1 to `architect` on Neon High).',
    '- Step 1 (`architect` — Telemetry & Slice Verification):',
    '  1. Read `.agents/plugins/skill-retro/skills/skill-retro/SKILL.md`.',
    ...step1AuditBullets.map((b) => `  ${b}`),
    '  - Worker sandbox & SQLite rule: shell/node commands inside worker sandboxes can only write to the workspace or the worker\'s own brain scratch dir (never another conversation\'s scratch dir — use `write_file` for coordinator\'s `plan.md`/`scout-*.md`); query telemetry via `node tools/skill-retro/bin/skill-retro.mjs` (`runs --json`, `inspect <id> --json`, `trends`, `compare`) rather than guessing raw SQLite column names.',
    '  - Mandatory: verify every non-cold spike, failure, or wakeup metric via coordinator-fetched `<scratchDir>\\slices.json` (one batched MCP `retro_fetch_slice({ requests: [...], outputPath: "<scratchDir>\\\\slices.json" })` call — server writes JSON directly and returns only a compact manifest; never re-emit slices via `write_file`) or bounded `read_file` on `transcript.jsonl` before proposing a rule/code fix.',
    '  - Synthesize `selfEval` (`planReviewCatches`, `frictionNotes`, `deviationsFromPlan`, plus optional `verifyGradleRuns`, `verifyFixFilesCount`, `fixerSpawned`); for `swarm-retro` ride-along runs, audit both `skill-retro` telemetry accuracy and whether prior retro claims/fixes held up.',
    `  - Dedicated read-only retro auditors (${auditorCadence}) spawned by \`architect\` via \`swarm(action="add", workspace="inherit")\` (writing full findings to their own scratch file + 1-line board pointer, killed before Step 1 \`[done]\`):`,
    '    - `retro-judgement` (pin to `Gemini Neon (High)`): audits user LGTM overrides, `Q#` reversals, and friction against VCS-tracked skills/ADRs/`docs/UI_CONTRACTS.md` + `run_annotations.notes`; emits structured `Q# [Judgement Tuning]` open questions (Proposed Principle, Supporting Evidence, Counter-Evidence & Exceptions, Overfitting Risk & Scope Guard, Prior-Learning Contradictions checked via git history of `.agents/**`, `docs/DECISIONS.md`, `docs/UI_CONTRACTS.md` + `run_annotations.notes`, Concrete Options, Recommended Default). Every proposed change MUST be a **VCS-commit-able** file edit (strictly file-based codified knowledge; never a knowledge DB — SQLite remains local telemetry cache only).',
    '    - `retro-test-roi` (pin to `Gemini Hydrogen (High)`): audits `*Test*.kt` diffs (`git show --stat <sha> -- \'*Test*.kt\'`), Gradle failure/retry slices, `verifyGradleRuns`/`verifyFixFilesCount`/`fixerSpawned`, and `adb-snap.mjs` usage; flags statically-checkable Robolectric smoke tests, flaky churn, and zero-yield device snaps; proposes strictly **VCS-commit-able** test trims/migrations or `audit-hygiene.mjs` graduations (anti-overfitting guard: never trim tests guarding real interactions, `344dp`/`320dp` tight bounds, or domain invariants).',
    '  - Run `node tools/scripts/audit-hygiene.mjs` and inspect `git status --short`.',
    '  - Classify `gate` (`AUTO_PROCEED` | `NEEDS_LGTM`) and `rigor` (`LIGHTWEIGHT` | `STANDARD`, default `STANDARD` when unsure) per `swarm-harder/SKILL.md` without capping/bundling open questions or hiding decisions in footnotes. Write full uncapped `Q#`s into `plan.md` and post ONLY a compact pointer summary (`[plan.md](file:///...)`, `gate`/`rigor`, scope summary, 1-line `Q#` title index) for inline user LGTM (`Archive reviewed runs: Yes (default) / No` opt-out); skip `reviewer`/`impl` if zero repo/skill fixes are needed (just annotate, archive if approved, and report). Pin general scouts and `retro-test-roi` to `Gemini Hydrogen (High)`, and `retro-judgement` to `Gemini Neon (High)`.',
    '- Steps 2–4 (`STANDARD`): `architect` plan -> `reviewer` audit -> `Hydrogen High` `impl` applies edits, runs `npm --prefix tools/skill-retro run build:ui`, `npm --prefix tools/skill-retro test`, `node tools/scripts/audit-hygiene.mjs`, hot-restarts via `node tools/scripts/restart-mcp.mjs` if `tools/skill-retro/` changed -> `reviewer` diff-first `PASS` / `PASS WITH NITS`.',
    '- Step 5 (Scoped Auto-Commit, Annotate, Auto-Archive & Self-Eval):',
    '  - Final `inherit` `impl` worker performs ONLY the scoped git commit: stage ONLY exact retro-modified paths (`git add -- <explicit paths>`, zero `.design-review/`, `training_data/`, or unrelated files) and commit with a conventional message.',
    `  - Coordinator calls MCP \`retro_sync({ force: true })\`, \`retro_annotate({ runId, ${markArg}, ... })\` on every reviewed run, and (unless opted out at Step 1 LGTM) \`retro_archive_runs({ runIds: [${archiveTarget}], archived: true })\` (workers do NOT have \`retro_*\` MCP tools bound).`,
    '  - Coordinator writes `scratch/self-eval.json` with `"workflow": "retro+swarm-harder"`, `"tags": ["swarm-harder", "skill-retro"]`, and optional Step 3 verify-rework metrics (`verifyGradleRuns`, `verifyFixFilesCount`, `fixerSpawned`) when applicable, and updates it monotonically after any post-Step-5 follow-up edits/commits.',
  ];
  if (mode === 'compare') {
    return lines.map((l) => l.replace('every reviewed run', 'any inspected regressed runs'));
  }
  return lines;
}

export function prepareRetroPrompt(store, analytics, options = {}) {
  const mode = options.mode === 'deep' || options.mode === 'compare' ? options.mode : 'quick';
  const onlySinceLastDeep = Boolean(options.onlySinceLastDeep);
  const baseFilters = {
    allProjects: Boolean(options.allProjects),
    since: options.since || null,
    until: options.until || null,
    workflow: options.workflow || null,
    batchOnly: Boolean(options.batchOnly),
    onlySinceLastDeep,
  };

  const counts = store.getActionCounts(baseFilters);
  const allList = store.listRuns({ ...baseFilters, includeExcluded: true, limit: 2000 });

  let targetRuns = [];
  if (mode === 'quick') {
    targetRuns = allList.runs.filter((r) => r.normalIncluded);
  } else if (mode === 'deep') {
    targetRuns = allList.runs.filter((r) => r.deepIncluded);
  }

  const runCount = targetRuns.length;
  const conversationCount = targetRuns.reduce((sum, r) => sum + (Number(r.agentCount) || 1), 0);
  const runIds = targetRuns.map((r) => r.runId);
  const trendsFilters = (mode === 'quick' || mode === 'deep') && runIds.length > 0 ? { ...baseFilters, runIds } : baseFilters;
  const trends = analytics.computeTrends(trendsFilters);
  const topPareto = (trends.failurePareto || [])
    .slice(0, 3)
    .map((p) => `${p.category} (${p.count})`)
    .join(', ');

  if (mode === 'compare') {
    const cmp = analytics.compareCohorts({
      beforeTag: options.beforeTag || null,
      afterTag: options.afterTag || null,
      beforeSkillVersion: options.beforeSkillVersion || null,
      afterSkillVersion: options.afterSkillVersion || null,
      cutoffDate: options.cutoffDate || null,
      allProjects: baseFilters.allProjects,
      workflow: baseFilters.workflow,
    });
    const summaryLabel = `Compare Retro · ${cmp.beforeLabel} vs ${cmp.afterLabel}`;
    const prompt = [
      `Run the \`swarm-harder\` skill (\`.agents/skills/swarm-harder/SKILL.md\`) for a cohort comparison retro (${summaryLabel}).`,
      `Before (${cmp.beforeLabel}): ${cmp.before.runs} runs, ${cmp.before.cacheHitPct}% cache hit, avg ${cmp.before.avgUncachedTokens} uncached tokens, avg ${cmp.before.avgActiveSec}s active.`,
      `After (${cmp.afterLabel}): ${cmp.after.runs} runs, ${cmp.after.cacheHitPct}% cache hit, avg ${cmp.after.avgUncachedTokens} uncached tokens, avg ${cmp.after.avgActiveSec}s active.`,
      ...buildSwarmHarderInstructions({
        mode: 'compare',
        retroKind: 'normal',
        step1AuditBullets: [
          '2. Query pre-indexed SQLite via `node tools/skill-retro/bin/skill-retro.mjs` (`compare`, `trends`, `inspect` — never run `sync` or `slice` inside the worker sandbox, which hides other brain dirs) and send one batched `requests` list of outlier `(conversationId, stepIndex, window)` items to coordinator to write via MCP `retro_fetch_slice({ requests, outputPath: "<scratchDir>\\slices.json" })` (never re-emit slices via `write_file`).',
        ],
      }),
    ].join('\n');
    return {
      mode,
      runCount,
      conversationCount,
      unreviewedRunCount: counts.quickRuns,
      runIds: [],
      summaryLabel,
      prompt,
    };
  }

  const runLines = targetRuns.slice(0, 15).map((r) => {
    const label = r.title || r.runId;
    return `- ${r.runId} | ${label} | ${r.runKind} | ${r.agentCount} convs | ${r.cacheHitPct}% cache | ${r.nonColdSpikes} spikes | ${r.failedCommandCount} failures`;
  });

  if (mode === 'quick') {
    const summaryLabel = `${runCount} eligible runs (${conversationCount} convs)`;
    const prompt = runCount === 0
      ? 'No eligible Swarm runs remain for Normal Retro — check Normal on any row in Runs & Selection to include or re-run, or run retro_sync first.'
      : [
          `Run the \`swarm-harder\` skill (\`.agents/skills/swarm-harder/SKILL.md\`) for a Quick Skill Retro over ${summaryLabel}.`,
          topPareto ? `Top failure modes right now: ${topPareto}.` : '',
          `Target runs:\n${runLines.join('\n')}`,
          ...buildSwarmHarderInstructions({
            mode: 'quick',
            retroKind: 'normal',
            runIdsHint: runIds.join(', '),
            step1AuditBullets: [
              '2. Query pre-indexed SQLite via `node tools/skill-retro/bin/skill-retro.mjs` (`runs --normal-eligible`, `inspect` on each target run) — never run `sync` or `slice` inside the worker sandbox (which hides other brain dirs) — and send one batched `requests` list of outlier `(conversationId, stepIndex, window)` items (cache spikes, wakeups, or repeated failures) to coordinator to write via MCP `retro_fetch_slice({ requests, outputPath: "<scratchDir>\\slices.json" })` (never re-emit slices via `write_file`).',
            ],
          }),
        ]
          .filter(Boolean)
          .join('\n');

    return {
      mode,
      runCount,
      conversationCount,
      unreviewedRunCount: counts.quickRuns,
      runIds,
      summaryLabel,
      prompt,
    };
  }

  const summaryLabel = `${runCount} runs (${conversationCount} convs)`;
  const deepRunIdsHint = runIds.length > 15
    ? `${runIds.slice(0, 15).join(', ')} ... (+${runIds.length - 15} more; query retro_list_runs({ deepEligibleOnly: true }))`
    : runIds.join(', ');
  const prompt = [
    `Run the \`swarm-harder\` skill (\`.agents/skills/swarm-harder/SKILL.md\`) for a Deep Longitudinal Skill Retro across ${summaryLabel}.`,
    topPareto ? `Failure Pareto leaders: ${topPareto}.` : '',
    runLines.length ? `Top recent runs:\n${runLines.slice(0, 8).join('\n')}` : 'No eligible Swarm runs indexed yet — call retro_sync first.',
    ...buildSwarmHarderInstructions({
      mode: 'deep',
      retroKind: 'deep',
      runIdsHint: deepRunIdsHint,
      step1AuditBullets: [
        '2. Query pre-indexed SQLite via `node tools/skill-retro/bin/skill-retro.mjs` (`runs --deep-eligible`, `trends`, `compare` before vs after recent baseline changes, plus `inspect` on top 3–5 outlier runs and check feedback-batch ROI & skill scorecard) — never run `sync` or `slice` inside the worker sandbox — and send one batched `requests` list of outlier `(conversationId, stepIndex, window)` items to coordinator to write via MCP `retro_fetch_slice({ requests, outputPath: "<scratchDir>\\slices.json" })` (never re-emit slices via `write_file`).',
        '3. For large Deep Retros spanning >5 distinct runs: `architect` may spawn temporary read-only scouts via `swarm(action="add", workspace="inherit")` to query SQLite via `node tools/skill-retro/bin/skill-retro.mjs` (`runs`, `inspect`, `trends`, `compare`) and analyze coordinator-fetched `<scratchDir>\\slices.json`, writing unbounded full findings to `<scratchDir>/scout-<name>.md` + 1-line board pointer, then `kill` scouts before Step 1 `[done]`.',
        '4. Mandatory Subtractive Pruning & Graduation Pass: check `audit-hygiene.mjs` for any `SKILL.md` over line budget (`<= 120` standard, `<= 250` `swarm-harder`), inspect `skillVersionBreakdown` in `retro_trends` / `retro_compare` across `skillVersion` cohorts, graduate deterministic rules into `audit-hygiene.mjs`/`tools/scripts/`, delete obsolete workarounds older than 2 skill versions whose failures no longer recur, and target net-neutral or net-negative `SKILL.md` line delta.',
      ],
    }),
  ]
    .filter(Boolean)
    .join('\n');

  return {
    mode,
    runCount,
    conversationCount,
    unreviewedRunCount: counts.quickRuns,
    runIds,
    summaryLabel,
    prompt,
  };
}
