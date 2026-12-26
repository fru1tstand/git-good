/**
 * Deterministic Quick Retro / Deep Retro / Compare prompt & count builder (v2).
 * Selects strictly from exact normalIncluded / deepIncluded runs.
 */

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
  const trends = analytics.computeTrends(baseFilters);
  const topPareto = (trends.failurePareto || [])
    .slice(0, 3)
    .map((p) => `${p.category} (${p.count})`)
    .join(', ');

  if (mode === 'compare') {
    const cmp = analytics.compareCohorts({
      beforeTag: options.beforeTag || null,
      afterTag: options.afterTag || null,
      cutoffDate: options.cutoffDate || null,
      allProjects: baseFilters.allProjects,
      workflow: baseFilters.workflow,
    });
    const summaryLabel = `Compare Retro · ${cmp.beforeLabel} vs ${cmp.afterLabel}`;
    const prompt = [
      `Run a cohort comparison retro using skill-retro MCP tools (${summaryLabel}).`,
      `Before (${cmp.beforeLabel}): ${cmp.before.runs} runs, ${cmp.before.cacheHitPct}% cache hit, avg ${cmp.before.avgUncachedTokens} uncached tokens, avg ${cmp.before.avgActiveSec}s active.`,
      `After (${cmp.afterLabel}): ${cmp.after.runs} runs, ${cmp.after.cacheHitPct}% cache hit, avg ${cmp.after.avgUncachedTokens} uncached tokens, avg ${cmp.after.avgActiveSec}s active.`,
      'Load the skill-retro skill, call retro_compare and retro_trends, inspect any regressed runs with retro_inspect_run / retro_fetch_slice, and propose concrete skill, rule, or script updates.',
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
      ? 'No eligible Swarm runs remain for Normal Retro. Toggle +Force on any row in Runs & Selection to re-run, or run retro_sync first.'
      : [
          `Run a Quick Skill Retro over ${summaryLabel}.`,
          topPareto ? `Top failure modes right now: ${topPareto}.` : '',
          `Target runs:\n${runLines.join('\n')}`,
          'Instructions:',
          '1. Read the skill-retro SKILL.md runbook.',
          '2. Call retro_sync, retro_inspect_run on each target run, and retro_fetch_slice ONLY on outlier steps (cache spikes or repeated failures).',
          '3. Run `node tools/scripts/audit-hygiene.mjs` and inspect `git status --short`.',
          '4. Propose/apply high-ROI skill, rule, or script fixes, then call `retro_annotate({ runId, retroKind: "normal", markNormalRetro: true })` on every reviewed run.',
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
  const prompt = [
    `Run a Deep Longitudinal Skill Retro across ${summaryLabel}.`,
    topPareto ? `Failure Pareto leaders: ${topPareto}.` : '',
    runLines.length ? `Top recent runs:\n${runLines.slice(0, 8).join('\n')}` : 'No eligible Swarm runs indexed yet — call retro_sync first.',
    'Instructions:',
    '1. Read the skill-retro SKILL.md runbook (Deep Mode).',
    '2. Call retro_sync, retro_trends, and retro_compare (before vs after recent baseline changes).',
    '3. Use retro_inspect_run and retro_fetch_slice on the top 3–5 outlier runs by uncached tokens, cache spikes, or failures.',
    '4. Check feedback-batch ROI (tokens/comment, autoInstallAndSnap rate) and skill scorecard.',
    '5. Propose systemic optimizations for skills, AGENTS.md, hooks, or tooling, then call `retro_annotate({ runId, retroKind: "deep", markDeepRetro: true })` on included runs.',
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
