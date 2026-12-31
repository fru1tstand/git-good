import test from 'node:test';
import assert from 'node:assert/strict';
import { renderKpis, renderOverviewInsights, renderRunsTable, updateHeaderStrip, updateSelectionPills } from '../ui/views.js';
import { renderRunDetail } from '../ui/detail-view.js';
import { filterAndSortRuns, renderTrendChart } from '../ui/charts.js';

function makeRun(overrides = {}) {
  return {
    runId: '11111111-1111-4111-8111-111111111111',
    title: 'Sample Swarm Run',
    startedAt: '2026-12-26T10:00:00Z',
    runKind: 'swarm',
    agentCount: 2,
    cacheHitPct: 85.4,
    uncachedInputTokens: 25000,
    activeSec: 120,
    nonColdSpikes: 1,
    failedCommandCount: 0,
    normalIncluded: true,
    deepIncluded: true,
    normalDefault: true,
    deepDefault: true,
    normalOverride: null,
    deepOverride: null,
    normalReason: 'Eligible',
    deepReason: 'Eligible (longitudinal)',
    tags: [],
    ...overrides,
  };
}

test('renderRunsTable renders single Deep Include checkbox, omits Normal/+Force, and unchecks non-eligible rows', () => {
  const otherRun = makeRun({
    runId: '22222222-2222-4222-8222-222222222222',
    title: 'Ad-hoc Question',
    runKind: 'other',
    deepIncluded: false,
    deepDefault: false,
    deepReason: 'Non-swarm chat',
  });
  const deepDoneRun = makeRun({
    runId: '33333333-3333-4333-8333-333333333333',
    title: 'Already Deep Retrod',
    deepRetroAt: '2026-12-26T11:00:00Z',
    deepIncluded: false,
    deepDefault: false,
    deepReason: 'Already in deep retro',
  });

  const html = renderRunsTable([otherRun, deepDoneRun]);
  assert.doesNotMatch(html, /\+Force/);
  assert.doesNotMatch(html, /force-chip/);
  assert.doesNotMatch(html, /col-normal/);
  assert.doesNotMatch(html, /toggle-normal/);
  assert.match(html, /col-deep/);
  assert.match(html, /Include/);

  // Non-eligible Other row has toggle-deep unchecked and is-unselected class
  assert.match(html, /<tr class="run-row is-unselected" data-run-id="22222222-2222-4222-8222-222222222222"/);
  const otherDeepInput = html.match(/<input[^>]*data-action="toggle-deep"[^>]*data-run-id="22222222-2222-4222-8222-222222222222"[^>]*>/)?.[0] || '';
  assert.ok(otherDeepInput && !/\bchecked\b/.test(otherDeepInput));

  // Already-deep-retro'd Swarm row has toggle-deep unchecked and Deep ✓ badge
  const doneDeepInput = html.match(/<input[^>]*data-action="toggle-deep"[^>]*data-run-id="33333333-3333-4333-8333-333333333333"[^>]*>/)?.[0] || '';
  assert.ok(doneDeepInput && !/\bchecked\b/.test(doneDeepInput));
  assert.match(html, /Deep ✓/);
});

test('renderTrendChart caps at 100 conversations, avoids NaN, places transparent hit rects on top, and includes titles', () => {
  const points = Array.from({ length: 105 }, (_, idx) => ({
    runId: `aaaaaaaa-0000-4000-8000-${String(idx + 1).padStart(12, '0')}`,
    title: `Conv Title ${String(idx + 1).padStart(3, '0')}`,
    startedAt: `2026-12-${String(Math.floor(idx / 4) + 1).padStart(2, '0')}T10:00:00Z`,
    agentCount: 2,
    cacheHitPct: 80 + (idx % 15),
    uncachedInputTokens: 10000 + idx * 500,
  }));

  const svg = renderTrendChart(points);
  assert.doesNotMatch(svg, /NaN/);
  assert.doesNotMatch(svg, /Conv Title 005/);
  assert.match(svg, /Conv Title 006/);
  assert.match(svg, /Conv Title 105/);
  assert.match(svg, /100 runs/);

  const dataBars = [...svg.matchAll(/<rect[^>]*width="([0-9.]+)"[^>]*fill="#38bdf8"/g)];
  assert.equal(dataBars.length, 100);
  const barW = Number(dataBars[0][1]);
  assert.ok(barW > 0 && barW < (580 - 44 - 40) / 100);

  const hitRects = [...svg.matchAll(/<rect[^>]*fill="transparent"[^>]*>/g)];
  assert.equal(hitRects.length, 100);
  const lastCircleIdx = svg.lastIndexOf('<circle');
  const firstHitRectIdx = svg.indexOf('fill="transparent"');
  assert.ok(firstHitRectIdx > lastCircleIdx && lastCircleIdx > 0);
});

test('filterAndSortRuns and updateSelectionPills handle deep, unselected, and all filters', () => {
  const runs = [
    makeRun({ runId: 'r1', deepIncluded: true }),
    makeRun({ runId: 'r2', deepIncluded: true, deepOverride: 'include' }),
    makeRun({ runId: 'r3', deepIncluded: false }),
  ];

  assert.deepEqual(filterAndSortRuns(runs, { inclusionFilter: 'deep' }).map((r) => r.runId), ['r1', 'r2']);
  assert.deepEqual(filterAndSortRuns(runs, { inclusionFilter: 'unselected' }).map((r) => r.runId), ['r3']);
  assert.deepEqual(filterAndSortRuns(runs, { inclusionFilter: 'all' }).map((r) => r.runId), ['r1', 'r2', 'r3']);

  const btns = [
    { dataset: { inclusion: 'deep' }, classList: { toggle: (c, v) => { btns[0].active = v; } } },
    { dataset: { inclusion: 'unselected' }, classList: { toggle: (c, v) => { btns[1].active = v; } } },
  ];
  const el = {
    pillDeepCount: { textContent: '' },
    pillUnselectedCount: { textContent: '' },
    pillAllCount: { textContent: '' },
    inclusionFilterBar: { querySelectorAll: () => btns },
    resetOverridesBtn: { classList: { toggle: (c, v) => { el.resetHidden = v; } } },
  };
  updateSelectionPills(el, runs, 'deep');
  assert.equal(el.pillDeepCount.textContent, '2');
  assert.equal(el.pillUnselectedCount.textContent, '1');
  assert.equal(el.pillAllCount.textContent, '3');
  assert.equal(btns[0].active, true);
  assert.equal(el.resetHidden, false);
});

test('updateHeaderStrip renders x/20 readiness pill, Ready state, and product + retro ride-along summary', () => {
  const makeEl = () => ({
    deepRetroBadge: { textContent: '' },
    runDeepRetroBtn: { disabled: false, title: '' },
    deepReadinessPill: { textContent: '', className: '' },
    deepRetroSub: { textContent: '' },
    sidecarStatusPill: { textContent: '', className: '', title: '' },
    launchTargetSelect: { classList: { toggle: () => {} } },
    globalHintBadge: { classList: { toggle: () => {} }, textContent: '' },
    scopePill: { textContent: '' },
  });

  const el7 = makeEl();
  updateHeaderStrip(el7, {
    busy: false,
    hasMessageCap: false,
    filters: { allProjects: false },
    dashboard: {
      actionCounts: {
        deepRuns: 9,
        deepConversations: 15,
        deepFeatureRuns: 7,
        deepRetroRuns: 2,
        deepReadyProductRuns: 7,
        deepRecommendedRuns: 20,
        deepReady: false,
      },
      sidecarStatus: { alive: true, stale: false },
    },
  });
  assert.equal(el7.deepRetroBadge.textContent, '9 runs (15 convs)');
  assert.equal(el7.deepReadinessPill.textContent, '7/20 since last Deep');
  assert.equal(el7.deepReadinessPill.className, 'readiness-pill tabular');
  assert.equal(el7.deepRetroSub.textContent, '7 product + 2 retro ride-along (15 total convs)');

  const el20 = makeEl();
  updateHeaderStrip(el20, {
    busy: false,
    hasMessageCap: false,
    filters: { allProjects: false },
    dashboard: {
      actionCounts: {
        deepRuns: 20,
        deepConversations: 40,
        deepFeatureRuns: 20,
        deepRetroRuns: 0,
        deepReadyProductRuns: 20,
        deepRecommendedRuns: 20,
        deepReady: true,
      },
      sidecarStatus: { alive: false },
    },
  });
  assert.equal(el20.deepReadinessPill.textContent, 'Ready · 20/20 runs');
  assert.equal(el20.deepReadinessPill.className, 'readiness-pill tabular is-ready');
});

test('renderKpis includes Retro spend share subtitle only when retroRunCount > 0', () => {
  const withRetro = renderKpis({
    totalRuns: 5,
    totalConversations: 10,
    cacheHitPct: 80,
    uncachedInputTokens: 50000,
    cacheReadTokens: 200000,
    outputTokens: 5000,
    estimatedCost: 100,
    retroRunCount: 1,
    retroEstimatedCost: 25,
    retroCostSharePct: 25.0,
    avgActiveSec: 60,
  });
  assert.match(withRetro, /Est\. \$100\.00 · Retro 25\.0% \(\$25\.00\)/);

  const withoutRetro = renderKpis({
    totalRuns: 4,
    totalConversations: 8,
    cacheHitPct: 80,
    uncachedInputTokens: 40000,
    cacheReadTokens: 160000,
    outputTokens: 4000,
    estimatedCost: 75,
    retroRunCount: 0,
    retroEstimatedCost: 0,
    retroCostSharePct: 0,
    avgActiveSec: 60,
  });
  assert.match(withoutRetro, /Est\. \$75\.00/);
  assert.doesNotMatch(withoutRetro, /Retro 0\.0%/);
});

test('renderRunDetail renders failureCountsByCategory totals and category badges', () => {
  const html = renderRunDetail({
    run: makeRun({ failedCommandCount: 26 }),
    agents: [{ role: 'impl', model: 'hydrogen', cacheHitPct: 90, uncachedInputTokens: 1000, nonColdSpikes: 0, failedCommandCount: 26 }],
    topFailures: [{ category: 'tool_error', toolName: 'read_file', stepIndex: 3, signature: 'ENOENT' }],
    failureCountsByCategory: { tool_error: 25, sandbox_denied: 1 },
    apiErrorSummary: { total: 2, byCode: { 503: 2 }, sampleSignature: 'HTTP 503' },
  });
  assert.match(html, /Failures \(26\)/);
  assert.match(html, /tool_error×25/);
  assert.match(html, /sandbox_denied×1/);
  assert.match(html, /API errors: 2 \(503×2\)/);
});

test('renderRunsTable, renderRunDetail, renderOverviewInsights, and filterAndSortRuns surface skillVersion', () => {
  const r1 = makeRun({ runId: '44444444-1111-4111-8111-111111111111', skillVersion: 'abc1234' });
  const r2 = makeRun({ runId: '55555555-1111-4111-8111-111111111111', skillVersion: 'def5678-dirty' });

  const tableHtml = renderRunsTable([r1, r2]);
  assert.match(tableHtml, /sv:abc1234/);
  assert.match(tableHtml, /sv:def5678-dirty/);

  const detailHtml = renderRunDetail({ run: r1, agents: [] });
  assert.match(detailHtml, /sv:abc1234/);

  const insightsHtml = renderOverviewInsights({
    skillVersionBreakdown: [
      { skillVersion: 'abc1234', runs: 2, cacheHitPct: 91.5, avgUncachedTokens: 12000, avgFailures: 0.5 },
      { skillVersion: 'unknown', runs: 1, cacheHitPct: 80, avgUncachedTokens: 20000, avgFailures: 1 },
    ],
  });
  assert.match(insightsHtml, /Skill Versions/);
  assert.match(insightsHtml, /sv:abc1234/);
  assert.doesNotMatch(insightsHtml, /sv:unknown/);

  assert.deepEqual(
    filterAndSortRuns([r1, r2], { search: 'sv:def5678' }).map((r) => r.runId),
    [r2.runId],
  );
});

test('renderRunDetail renders Step 3 verify rework metrics when present and omits them when absent', () => {
  const withVerify = renderRunDetail({
    run: makeRun(),
    selfEval: {
      classification: 'STANDARD',
      finalVerdict: 'PASS',
      verifyGradleRuns: 3,
      verifyFixFilesCount: 2,
      fixerSpawned: true,
    },
    agents: [],
  });
  assert.match(withVerify, /Step 3 Verify: 3 Gradle runs · 2 fix files · fixer spawned/);

  const withoutVerify = renderRunDetail({
    run: makeRun(),
    selfEval: {
      classification: 'STANDARD',
      finalVerdict: 'PASS',
    },
    agents: [],
  });
  assert.doesNotMatch(withoutVerify, /Step 3 Verify:/);
});
