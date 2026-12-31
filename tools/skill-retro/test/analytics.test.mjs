import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { createIndexStore } from '../lib/index-store.mjs';
import { createAnalytics } from '../lib/analytics.mjs';
import { importMetricsFile, exportMetricsJsonl } from '../lib/metrics-importer.mjs';
import { computeCostFromModels, loadOrInitPricing } from '../lib/pricing.mjs';
import { createTempWorkspace, seedSyntheticSwarmTree, seedV2Cohorts, writeBatchJson, writeTranscript } from './fixtures.mjs';

test('pricing handles live token maps, retro-metrics/v1 agent-count maps without NaN, and unpriced models', () => {
  const ws = createTempWorkspace();
  try {
    const p1 = loadOrInitPricing(path.join(ws.pluginDataDir, 'pricing.json'));
    assert.equal(p1.isEstimate, true);
    assert.ok(fs.existsSync(p1.path));

    // User custom edit is preserved on reload
    fs.writeFileSync(
      p1.path,
      JSON.stringify({ ...p1, models: { ...p1.models, 'custom-model': { uncachedPer1M: 10, cacheReadPer1M: 1, outputPer1M: 20 } } }),
      'utf8',
    );
    const p2 = loadOrInitPricing(p1.path);
    assert.ok(p2.models['custom-model']);

    // Integer agent-count map from retro-metrics/v1 must NOT cause NaN
    const impCost = computeCostFromModels({ 'gemini-4-neon-high': 3, 'unknown-future-model': 1 }, p2);
    assert.equal(impCost.estimatedCost, 0);
    assert.deepEqual(impCost.unpricedModels, ['unknown-future-model']);

    // Live token buckets compute weighted cost accurately
    const liveCost = computeCostFromModels(
      {
        'gemini-4-neon-high': { turns: 2, uncachedInput: 1_000_000, cacheRead: 4_000_000, output: 100_000 },
        'unpriced-x': { turns: 1, uncachedInput: 1000, cacheRead: 0, output: 0 },
      },
      p2,
    );
    // 2.5 + 1.0 + 1.5 = 5.0
    assert.equal(liveCost.estimatedCost, 5);
    assert.deepEqual(liveCost.unpricedModels, ['unpriced-x']);
  } finally {
    ws.cleanup();
  }
});

test('analytics computes trends, Pareto, feedback-batch ROI, compareCohorts, and metrics import/export', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const { coordId } = seedSyntheticSwarmTree(ws, { day: '2026-12-25' });
    store.sync();
    store.annotateRun({ runId: coordId, addTags: ['after'], markReviewed: true });

    // Import 2 synthetic retro-metrics/v1 rows: one matching coordId (deduped) + one historical baseline
    const metricsPath = path.join(ws.root, 'synthetic-metrics.jsonl');
    const rowHistorical = {
      schema: 'retro-metrics/v1',
      capturedAt: '2026-12-20T07:00:00Z',
      runId: '00000000-0000-4000-8000-000000000001',
      title: 'Historical Baseline Run',
      workflow: 'swarm-harder',
      agentCount: 4,
      models: { 'gemini-4-neon-high': 3, 'gemini-4-hydrogen-high': 1 },
      wallClockSec: 3600,
      activeSec: 1200,
      turns: 100,
      steps: 400,
      uncachedInputTokens: 1_000_000,
      cacheReadTokens: 9_000_000,
      cacheHitPct: 90.0,
      outputTokens: 100_000,
      peakContextTokens: 200_000,
      nonColdZeroCacheSpikes: 5,
      nonColdSpikeTokens: 400_000,
      spuriousWakeupTurns: 8,
      fixRounds: 1,
      outcome: 'PASS',
      tags: ['before'],
    };
    const rowDuplicateLive = {
      schema: 'retro-metrics/v1',
      capturedAt: '2026-12-25T10:00:00Z',
      runId: coordId,
      title: 'Should Be Overridden By Live',
      workflow: 'swarm-harder',
      agentCount: 99,
      models: { 'gemini-4-neon-high': 99 },
      nonColdSpikes: 99,
    };
    fs.writeFileSync(metricsPath, `${JSON.stringify(rowHistorical)}\n${JSON.stringify(rowDuplicateLive)}\n{bad\n`, 'utf8');

    const impRes = importMetricsFile(store, metricsPath);
    assert.equal(impRes.imported, 2);
    assert.equal(impRes.skipped, 1);

    const list = store.listRuns();
    assert.equal(list.totalRuns, 2);
    const live = list.runs.find((r) => r.runId === coordId);
    const hist = list.runs.find((r) => r.runId === '00000000-0000-4000-8000-000000000001');
    assert.equal(live.source, 'live');
    assert.equal(live.agentCount, 3);
    assert.equal(hist.source, 'imported');
    assert.equal(hist.nonColdSpikes, 5);

    const analytics = createAnalytics(store);
    const kpis = analytics.computeDashboardKpis(list.runs, store.getPricingInfo());
    assert.equal(kpis.totalRuns, 2);
    assert.equal(kpis.totalConversations, 7);
    assert.equal(Number.isNaN(kpis.estimatedCost), false);

    const trends = analytics.computeTrends({ bucket: 'day' });
    assert.equal(trends.buckets.length, 2);
    assert.ok(trends.failurePareto.some((p) => p.category === 'sandbox_denied'));
    assert.ok(trends.skillScorecard.some((s) => s.skill === 'swarm-harder'));
    assert.equal(trends.feedbackBatchRoi.batchRuns, 1);
    assert.equal(trends.feedbackBatchRoi.totalComments, 2);
    assert.equal(trends.feedbackBatchRoi.autoSnapRatePct, 100);
    assert.equal(trends.feedbackBatchRoi.topRoutes[0].route, 'TodayHub');

    const cmpTags = analytics.compareCohorts({ beforeTag: 'before', afterTag: 'after' });
    assert.equal(cmpTags.before.runs, 1);
    assert.equal(cmpTags.after.runs, 1);
    assert.ok(cmpTags.deltas.avgSpikes < 0);

    const cmpCutoff = analytics.compareCohorts({ cutoffDate: '2026-12-24' });
    assert.equal(cmpCutoff.before.runs, 1);
    assert.equal(cmpCutoff.after.runs, 1);

    const jsonlOut = exportMetricsJsonl(store);
    const exportedLines = jsonlOut.trim().split('\n').map((l) => JSON.parse(l));
    assert.equal(exportedLines.length, 2);
    assert.equal(exportedLines[0].schema, 'retro-metrics/v1');
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('analytics excludes manually excluded runs and non-forced other chats from KPIs and trends', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const { swarmFbCoord, swarmPlainCoord, otherChatId } = seedV2Cohorts(ws);
    store.sync();
    store.syncMetadata({ conversations: [{ id: swarmFbCoord, archived: true }] });
    store.annotateRun({ runId: swarmPlainCoord, excluded: true });

    const analytics = createAnalytics(store);
    const { runs } = store.listRuns({ includeExcluded: true });
    assert.equal(runs.length, 3); // all visible in Runs & Selection

    const kpis = analytics.computeDashboardKpis(runs, store.getPricingInfo());
    // Only swarmFbCoord (archived=true, 2 convs) is eligible; plain (excluded) & other (non-swarm) omitted
    assert.equal(kpis.totalRuns, 1);
    assert.equal(kpis.totalConversations, 2);

    const trends = analytics.computeTrends({});
    assert.equal(trends.buckets[0].runs, 1);

    // Force-including 'other' includes it in analytics
    store.annotateRun({ runId: otherChatId, forceInclude: true });
    const kpis2 = analytics.computeDashboardKpis(store.listRuns({ includeExcluded: true }).runs, store.getPricingInfo());
    assert.equal(kpis2.totalRuns, 2);
    assert.equal(kpis2.totalConversations, 3);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('analytics computes exact per-route feedbackBatchRoi.topRoutes without multi-counting and supports runIds scoping', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const { coordId: runA } = seedSyntheticSwarmTree(ws, {
      coordId: '11111111-1111-4111-8111-111111111111',
      worker1Id: '22222222-2222-4222-8222-222222222222',
      worker2Id: '33333333-3333-4333-8333-333333333333',
      batchId: 'batch_1735000001_aaaa01',
      day: '2026-12-25',
    });
    const batch2 = 'batch_1735000002_bbbb02';
    const runB = '77777777-7777-4777-8777-777777777777';
    writeTranscript(ws.brainDir, runB, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-26T10:00:00Z', content: `Address feedback batch ${batch2} using /swarm-harder` },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-26T10:00:10Z', model: 'gemini-4-neon-high', input_tokens: 6000, cache_read_tokens: 0, output_tokens: 150, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }] },
    ]);
    writeBatchJson(ws.batchesDir, batch2, {
      commentCount: 7,
      comments: [
        { uid: '1', routeName: 'gg_route:ActiveWorkout' },
        { uid: '2', routeName: 'gg_route:ActiveWorkout' },
        { uid: '3', routeName: 'ActiveWorkout' },
        { uid: '4', routeName: 'ActiveWorkout' },
        { uid: '5', routeName: 'ActiveWorkout' },
        { uid: '6', routeName: 'gg_route:Debrief' },
        { uid: '7', routeName: 'Debrief' },
      ],
      snapshots: [{ id: 's1', activeRoute: 'TodayHub' }],
    });

    store.sync();
    const analytics = createAnalytics(store);

    // Total across both batches: 2 comments (1 TodayHub + 1 History) + 7 comments (5 ActiveWorkout + 2 Debrief) = 9
    const allTrends = analytics.computeTrends({ bucket: 'day' });
    assert.equal(allTrends.feedbackBatchRoi.totalComments, 9);
    const activeWorkout = allTrends.feedbackBatchRoi.topRoutes.find((r) => r.route === 'ActiveWorkout');
    const debrief = allTrends.feedbackBatchRoi.topRoutes.find((r) => r.route === 'Debrief');
    assert.equal(activeWorkout.comments, 5);
    assert.equal(debrief.comments, 2);
    const routeSum = allTrends.feedbackBatchRoi.topRoutes.reduce((s, r) => s + r.comments, 0);
    assert.equal(routeSum, 9);

    // Scoping trends strictly to runB excludes runA's failures & batch comments
    const scopedTrends = analytics.computeTrends({ bucket: 'day', runIds: [runB] });
    assert.equal(scopedTrends.buckets.length, 1);
    assert.equal(scopedTrends.feedbackBatchRoi.totalComments, 7);
    assert.equal(scopedTrends.failurePareto.length, 0);
    assert.ok(allTrends.failurePareto.length > 0);
    assert.ok(runA !== runB);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('analytics computes chronological conversationPoints capped at 100 and honors per-kind overrides', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const metricsPath = path.join(ws.root, '105-runs.jsonl');
    const lines = [];
    for (let i = 1; i <= 105; i += 1) {
      const day = String(Math.floor((i - 1) / 4) + 1).padStart(2, '0');
      const hour = String((i - 1) % 24).padStart(2, '0');
      lines.push(JSON.stringify({
        schema: 'retro-metrics/v1',
        capturedAt: `2026-12-${day}T${hour}:00:00Z`,
        runId: `99999999-0000-4000-8000-${String(i).padStart(12, '0')}`,
        title: `Synthetic Run ${String(i).padStart(3, '0')}`,
        workflow: 'swarm-harder',
        agentCount: 2,
        uncachedInputTokens: i * 1000,
        cacheReadTokens: i * 9000,
        cacheHitPct: 90,
        activeSec: 60 + i,
      }));
    }
    fs.writeFileSync(metricsPath, `${lines.join('\n')}\n`, 'utf8');
    const imp = importMetricsFile(store, metricsPath);
    assert.equal(imp.imported, 105);

    const analytics = createAnalytics(store);
    const trends = analytics.computeTrends({});
    assert.equal(trends.totalEligibleRuns, 105);
    assert.equal(trends.conversationPoints.length, 100);
    // Oldest 5 (001..005) dropped; chronological ascending order (006 -> 105)
    assert.equal(trends.conversationPoints[0].title, 'Synthetic Run 006');
    assert.equal(trends.conversationPoints[99].title, 'Synthetic Run 105');
    for (let i = 1; i < trends.conversationPoints.length; i += 1) {
      assert.ok(trends.conversationPoints[i - 1].startedAt <= trends.conversationPoints[i].startedAt);
    }

    // normalOverride: 'exclude' keeps run in Overview KPIs & conversationPoints; deepOverride: 'exclude' removes it
    const targetId = '99999999-0000-4000-8000-000000000105';
    store.annotateRun({ runId: targetId, normalOverride: 'exclude' });
    let kpis = analytics.computeDashboardKpis(store.listRuns({ includeExcluded: true, limit: 200 }).runs, store.getPricingInfo());
    assert.equal(kpis.totalRuns, 105);
    assert.ok(analytics.computeTrends({}).conversationPoints.some((p) => p.runId === targetId));

    store.annotateRun({ runId: targetId, deepOverride: 'exclude' });
    kpis = analytics.computeDashboardKpis(store.listRuns({ includeExcluded: true, limit: 200 }).runs, store.getPricingInfo());
    assert.equal(kpis.totalRuns, 104);
    assert.equal(analytics.computeTrends({}).totalEligibleRuns, 104);
    assert.equal(analytics.computeTrends({}).conversationPoints.some((p) => p.runId === targetId), false);
  } finally {
    store.close();
    ws.cleanup();
  }
});

test('analytics computeDashboardKpis computes retroRunCount, retroEstimatedCost, and retroCostSharePct accurately', () => {
  const ws = createTempWorkspace();
  const store = createIndexStore({
    pluginDataDir: ws.pluginDataDir,
    brainDir: ws.brainDir,
    projectsDir: '__none__',
    repoRoot: ws.repoRoot,
    batchesDir: ws.batchesDir,
    appDataDir: ws.appDataDir,
  });

  try {
    const prodId = '11111111-0000-4000-8000-000000000001';
    const retroId = '22222222-0000-4000-8000-000000000002';
    const filePath = path.join(ws.repoRoot, 'feature', 'Kpi.kt');
    // 1M uncached * $2.50 = $2.50 on product; 1M uncached * $2.50 = $2.50 on retro -> 50% share
    writeTranscript(ws.brainDir, prodId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-27T10:00:00Z', content: '/swarm-harder Build feature' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T10:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1_000_000, cache_read_tokens: 0, output_tokens: 0, tool_calls: [{ name: 'swarm', args: { action: 'add', name: 'impl' } }, { name: 'read_file', args: { Path: filePath } }] },
    ]);
    writeTranscript(ws.brainDir, retroId, [
      { step_index: 0, type: 'USER_INPUT', created_at: '2026-12-27T11:00:00Z', content: 'Run Deep Skill Retro' },
      { step_index: 1, type: 'PLANNER_RESPONSE', created_at: '2026-12-27T11:00:10Z', model: 'gemini-4-neon-high', input_tokens: 1_000_000, cache_read_tokens: 0, output_tokens: 0, tool_calls: [{ name: 'retro_annotate', args: {} }, { name: 'read_file', args: { Path: filePath } }] },
    ]);
    store.sync();

    const analytics = createAnalytics(store);
    const kpis = analytics.computeDashboardKpis(store.listRuns({ includeExcluded: true }).runs, store.getPricingInfo());
    assert.equal(kpis.totalRuns, 2);
    assert.equal(kpis.retroRunCount, 1);
    assert.equal(kpis.estimatedCost, 5);
    assert.equal(kpis.retroEstimatedCost, 2.5);
    assert.equal(kpis.retroCostSharePct, 50);
  } finally {
    store.close();
    ws.cleanup();
  }
});
