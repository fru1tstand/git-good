import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { createIndexStore } from '../lib/index-store.mjs';
import { createAnalytics } from '../lib/analytics.mjs';
import { importMetricsFile, exportMetricsJsonl } from '../lib/metrics-importer.mjs';
import { computeCostFromModels, loadOrInitPricing } from '../lib/pricing.mjs';
import { createTempWorkspace, seedSyntheticSwarmTree, seedV2Cohorts } from './fixtures.mjs';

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
