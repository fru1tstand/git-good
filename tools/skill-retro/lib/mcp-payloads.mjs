/**
 * Projection & dashboard payload builders for Skill Retro MCP Server.
 * Keeps mcp-server.mjs concise and enforces the v2 UI/app-tool JSON contract.
 */

const METADATA_STALE_MS = 5 * 60 * 1000;

export function projectRun(r) {
  return {
    runId: r.runId,
    title: r.title,
    workflow: r.workflow,
    runKind: r.runKind,
    source: r.source,
    metadataSource: r.metadataSource,
    archived: r.archived,
    skillVersion: r.skillVersion ?? null,
    batchId: r.batchId,
    startedAt: r.startedAt,
    agentCount: r.agentCount,
    turns: r.turns,
    steps: r.steps,
    uncachedInputTokens: r.uncachedInputTokens,
    cacheReadTokens: r.cacheReadTokens,
    outputTokens: r.outputTokens,
    cacheHitPct: r.cacheHitPct,
    peakContextTokens: r.peakContextTokens,
    wallClockSec: r.wallClockSec,
    activeSec: r.activeSec,
    agentActiveSec: r.agentActiveSec ?? r.activeSec ?? 0,
    concurrencyRatio: r.concurrencyRatio ?? 1,
    nonColdSpikes: r.nonColdSpikes,
    failedCommandCount: r.failedCommandCount,
    toolErrorCount: r.toolErrorCount ?? 0,
    spuriousWakeupTurns: r.spuriousWakeupTurns,
    fanInWaitTurns: r.fanInWaitTurns ?? 0,
    duplicateReadCount: r.duplicateReadCount ?? 0,
    editFailureCount: r.editFailureCount ?? 0,
    sandboxDenialCount: r.sandboxDenialCount ?? 0,
    estimatedCost: r.estimatedCost,
    unpricedTokenPct: r.unpricedTokenPct ?? 0,
    verdict: r.verdict,
    fixRounds: r.fixRounds,
    hasSelfEval: r.hasSelfEval,
    reviewed: r.reviewed,
    normalRetroAt: r.normalRetroAt,
    deepRetroAt: r.deepRetroAt,
    excluded: r.excluded,
    forceInclude: r.forceInclude,
    normalOverride: r.normalOverride ?? null,
    deepOverride: r.deepOverride ?? null,
    normalIncluded: r.normalIncluded,
    normalReason: r.normalReason,
    normalDefault: Boolean(r.normalDefault),
    deepIncluded: r.deepIncluded,
    deepReason: r.deepReason,
    deepDefault: Boolean(r.deepDefault),
    tags: r.tags,
    baselineLabel: r.baselineLabel,
    batchSummary: r.batchSummary,
  };
}

export async function maybeAutoHydrateFromSidecar({ store, sidecarIpc, force = false } = {}) {
  if (!sidecarIpc?.isAlive()) return { hydrated: false };
  const lastMetaAt = store.getSyncStatus().lastMetadataSyncAt;
  const parsedMs = lastMetaAt ? Date.parse(lastMetaAt) : NaN;
  const isStale = !Number.isFinite(parsedMs) || Date.now() - parsedMs > METADATA_STALE_MS;
  if (!force && !isStale) return { hydrated: false, cached: true };

  try {
    const resp = await sidecarIpc.sendRequest('sync_conversations', { includeArchived: true }, { timeoutMs: 12_000 });
    const conversations = Array.isArray(resp?.conversations) ? resp.conversations : [];
    const { updated } = store.syncMetadata({ conversations });
    return { hydrated: true, updated, count: conversations.length };
  } catch (err) {
    return { hydrated: false, error: err?.message || String(err) };
  }
}

export function buildDashboardPayload({ store, analytics, sidecarIpc, uiFeedback }, args = {}, defaultLimit = 200) {
  const onlySinceLastDeep = args.onlySinceLastDeep !== undefined ? Boolean(args.onlySinceLastDeep) : true;
  const filters = {
    allProjects: Boolean(args.allProjects),
    since: args.since || null,
    until: args.until || null,
    workflow: args.workflow || null,
    runKind: args.runKind || null,
    batchOnly: Boolean(args.batchOnly),
    unreviewedOnly: Boolean(args.unreviewedOnly),
    includeExcluded: args.includeExcluded !== false,
    onlySinceLastDeep,
    sortBy: args.sortBy || 'startedAt',
    quickLimit: args.quickLimit ?? 5,
    limit: args.limit ?? defaultLimit,
  };

  const fullList = store.listRuns({ ...filters, limit: 2000 });
  const visibleList = store.listRuns(filters);
  const pricing = store.getPricingInfo();
  const trends = analytics.computeTrends(filters);
  const syncStatus = store.getSyncStatus();
  const sidecarStatus = sidecarIpc.getStatusSummary(syncStatus.lastMetadataSyncAt);
  const uiComments = uiFeedback.listComments();

  return {
    actionCounts: store.getActionCounts(filters),
    kpis: analytics.computeDashboardKpis(fullList.runs, pricing, filters),
    runs: visibleList.runs.map(projectRun),
    trends,
    syncStatus,
    sidecarStatus,
    pricingInfo: {
      path: pricing.path,
      isEstimate: pricing.isEstimate,
      currencySymbol: pricing.currencySymbol,
      unpricedModels: trends.unpricedModels,
    },
    availableTags: fullList.availableTags,
    availableSkillVersions: fullList.availableSkillVersions || [],
    uiFeedbackCount: uiComments.length,
    uiComments,
  };
}
