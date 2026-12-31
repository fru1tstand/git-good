/**
 * Longitudinal KPIs, time-bucketed trends, failure Pareto, feedback-batch ROI,
 * skill scorecards, and before/after cohort comparison.
 */

import { isInFlightRun } from './eligibility.mjs';
import { computeCostFromModels, loadOrInitPricing, resolveModelRate } from './pricing.mjs';

export { isInFlightRun };

const round1 = (n) => Math.round((Number(n) || 0) * 10) / 10;
const round2 = (n) => Math.round((Number(n) || 0) * 100) / 100;
const pct = (num, den) => (den > 0 ? round1((num / den) * 100) : 0);

function bucketLabel(isoDate, bucket) {
  if (!isoDate) return 'unknown';
  if (bucket === 'run') return isoDate.slice(0, 16);
  if (bucket === 'week') {
    const d = new Date(isoDate);
    if (Number.isNaN(d.getTime())) return 'unknown';
    const dayNum = (d.getUTCDay() + 6) % 7;
    const thurs = new Date(d.getTime());
    thurs.setUTCDate(d.getUTCDate() - dayNum + 3);
    const firstThurs = new Date(Date.UTC(thurs.getUTCFullYear(), 0, 4));
    const week = 1 + Math.round(((thurs - firstThurs) / 86400000 - 3 + ((firstThurs.getUTCDay() + 6) % 7)) / 7);
    return `${thurs.getUTCFullYear()}-W${String(week).padStart(2, '0')}`;
  }
  return isoDate.slice(0, 10);
}

function filterEligibleForAnalytics(runs, filters = {}) {
  const nowMs = filters.nowMs ?? Date.now();
  return (runs || []).filter((r) => {
    if (filters.onlySinceLastDeep && !r.deepIncluded) return false;
    if (r.deepOverride === 'exclude' || (r.excluded && r.deepOverride !== 'include')) return false;
    const explicitlyIncluded = r.deepOverride === 'include' || r.normalOverride === 'include' || Boolean(r.forceInclude);
    if (isInFlightRun(r, nowMs) && !explicitlyIncluded) return false;
    if (filters.runKind) return r.runKind === filters.runKind;
    if (r.runKind === 'other' && !explicitlyIncluded) return false;
    return true;
  });
}

export function createAnalytics(store) {
  function computeDashboardKpis(runs, pricing, filters = {}) {
    const eligible = filterEligibleForAnalytics(runs, filters);
    const totalRuns = eligible.length;
    const totalConversations = eligible.reduce((s, r) => s + (r.agentCount || 1), 0);
    const uncachedInputTokens = eligible.reduce((s, r) => s + (r.uncachedInputTokens || 0), 0);
    const cacheReadTokens = eligible.reduce((s, r) => s + (r.cacheReadTokens || 0), 0);
    const outputTokens = eligible.reduce((s, r) => s + (r.outputTokens || 0), 0);
    const estimatedCost = round2(eligible.reduce((s, r) => s + (r.estimatedCost || 0), 0));
    const retroEligible = eligible.filter((r) => r.runKind === 'swarm-retro');
    const retroRunCount = retroEligible.length;
    const retroEstimatedCost = round2(retroEligible.reduce((s, r) => s + (r.estimatedCost || 0), 0));
    const retroCostSharePct = estimatedCost > 0 ? pct(retroEstimatedCost, estimatedCost) : 0;
    const avgActiveSec = totalRuns
      ? Math.round(eligible.reduce((s, r) => s + (r.activeSec || 0), 0) / totalRuns)
      : 0;

    return {
      totalRuns,
      totalConversations,
      cacheHitPct: pct(cacheReadTokens, uncachedInputTokens + cacheReadTokens),
      uncachedInputTokens,
      cacheReadTokens,
      outputTokens,
      estimatedCost,
      retroRunCount,
      retroEstimatedCost,
      retroCostSharePct,
      costUnitLabel: pricing?.currencySymbol || '$',
      avgActiveSec,
      totalFailures: eligible.reduce((s, r) => s + (r.failedCommandCount || 0), 0),
      totalSpikes: eligible.reduce((s, r) => s + (r.nonColdSpikes || 0), 0),
      totalSpuriousWakeups: eligible.reduce((s, r) => s + (r.spuriousWakeupTurns || 0), 0),
      totalFanInWaits: eligible.reduce((s, r) => s + (r.fanInWaitTurns || 0), 0),
    };
  }

  function computeTrends(filters = {}) {
    const pricing = loadOrInitPricing(store.paths.pricingPath);
    const bucketMode = filters.bucket === 'week' || filters.bucket === 'run' ? filters.bucket : 'day';
    const { runs: rawRuns } = store.listRuns({ ...filters, includeExcluded: true, limit: 2000, nowMs: filters.nowMs });
    let runs = filterEligibleForAnalytics(rawRuns, filters);
    if (Array.isArray(filters.runIds) && filters.runIds.length) {
      const idSet = new Set(filters.runIds.map(String));
      runs = runs.filter((r) => idSet.has(r.runId));
    }

    const bucketMap = new Map();
    const skillMap = new Map();
    const skillVerMap = new Map();
    const modelMap = new Map();
    const unpricedSet = new Set();
    const convIds = [];
    const routeStats = new Map();

    let batchRuns = 0, totalComments = 0, batchTokens = 0, batchActiveSec = 0, autoSnapCount = 0;

    for (const r of runs) {
      for (const cid of r.conversationIds || []) convIds.push(cid);

      const lbl = bucketLabel(r.startedAt, bucketMode);
      if (!bucketMap.has(lbl)) {
        bucketMap.set(lbl, {
          label: lbl, runs: 0, uncachedInputTokens: 0, cacheReadTokens: 0, activeSecSum: 0, estimatedCost: 0,
        });
      }
      const b = bucketMap.get(lbl);
      b.runs += 1;
      b.uncachedInputTokens += r.uncachedInputTokens || 0;
      b.cacheReadTokens += r.cacheReadTokens || 0;
      b.activeSecSum += r.activeSec || 0;
      b.estimatedCost = round2(b.estimatedCost + (r.estimatedCost || 0));

      for (const sk of r.skillsLoaded || []) {
        if (!skillMap.has(sk)) skillMap.set(sk, { skill: sk, runs: 0, cacheSum: 0, uncachedSum: 0, failSum: 0 });
        const s = skillMap.get(sk);
        s.runs += 1;
        s.cacheSum += r.cacheHitPct || 0;
        s.uncachedSum += r.uncachedInputTokens || 0;
        s.failSum += r.failedCommandCount || 0;
      }

      const svKey = r.skillVersion || 'unknown';
      if (!skillVerMap.has(svKey)) {
        skillVerMap.set(svKey, {
          skillVersion: svKey,
          runs: 0,
          conversations: 0,
          uncachedSum: 0,
          cacheReadSum: 0,
          activeSecSum: 0,
          failSum: 0,
          estimatedCost: 0,
          firstStartedAt: r.startedAt || null,
          lastStartedAt: r.startedAt || null,
        });
      }
      const sv = skillVerMap.get(svKey);
      sv.runs += 1;
      sv.conversations += r.agentCount || 1;
      sv.uncachedSum += r.uncachedInputTokens || 0;
      sv.cacheReadSum += r.cacheReadTokens || 0;
      sv.activeSecSum += r.activeSec || 0;
      sv.failSum += r.failedCommandCount || 0;
      sv.estimatedCost = round2(sv.estimatedCost + (r.estimatedCost || 0));
      if (r.startedAt) {
        if (!sv.firstStartedAt || r.startedAt < sv.firstStartedAt) sv.firstStartedAt = r.startedAt;
        if (!sv.lastStartedAt || r.startedAt > sv.lastStartedAt) sv.lastStartedAt = r.startedAt;
      }

      for (const [mName, val] of Object.entries(r.models || {})) {
        if (typeof val !== 'object' || val === null || Array.isArray(val)) {
          if (!resolveModelRate(mName, pricing.models) && mName !== 'unknown') unpricedSet.add(mName);
          continue;
        }
        if (!modelMap.has(mName)) modelMap.set(mName, { model: mName, turns: 0, uncachedInput: 0, cacheRead: 0, output: 0 });
        const mb = modelMap.get(mName);
        mb.turns += Number(val.turns || 0);
        mb.uncachedInput += Number(val.uncachedInput || 0);
        mb.cacheRead += Number(val.cacheRead || 0);
        mb.output += Number(val.output || 0);
      }

      if (r.runKind !== 'swarm-retro' && r.batchSummary) {
        batchRuns += 1;
        const cc = Number(r.batchSummary.commentCount || 0);
        totalComments += cc;
        batchTokens += r.uncachedInputTokens || 0;
        batchActiveSec += r.activeSec || 0;
        if (r.batchSummary.autoInstallAndSnap) autoSnapCount += 1;
        const rcc = r.batchSummary.routeCommentCounts;
        if (rcc && typeof rcc === 'object' && Object.keys(rcc).length > 0) {
          for (const [rt, cnt] of Object.entries(rcc)) {
            if (!routeStats.has(rt)) routeStats.set(rt, { route: rt, comments: 0, runs: 0 });
            const rs = routeStats.get(rt);
            rs.runs += 1;
            rs.comments += Number(cnt || 0);
          }
        } else {
          const routes = r.batchSummary.routes || [];
          const perRoute = routes.length <= 1 ? cc : Math.max(1, Math.round(cc / routes.length));
          for (const rt of routes) {
            if (!routeStats.has(rt)) routeStats.set(rt, { route: rt, comments: 0, runs: 0 });
            const rs = routeStats.get(rt);
            rs.runs += 1;
            rs.comments += perRoute;
          }
        }
      }
    }

    const buckets = Array.from(bucketMap.values())
      .sort((a, b) => a.label.localeCompare(b.label))
      .map((b) => ({
        label: b.label, runs: b.runs,
        cacheHitPct: pct(b.cacheReadTokens, b.uncachedInputTokens + b.cacheReadTokens),
        uncachedInputTokens: b.uncachedInputTokens,
        avgActiveSec: b.runs ? Math.round(b.activeSecSum / b.runs) : 0,
        estimatedCost: b.estimatedCost,
      }));

    const failureRows = store.getFailuresByConversationIds(convIds).filter((f) => f.category !== 'sandbox_expected_retry');
    const catMap = new Map();
    for (const f of failureRows) {
      if (!catMap.has(f.category)) catMap.set(f.category, { category: f.category, count: 0, sampleSignature: f.signature });
      catMap.get(f.category).count += 1;
    }
    const totalFailures = failureRows.length;
    const failurePareto = Array.from(catMap.values())
      .sort((a, b) => b.count - a.count)
      .map((c) => ({ ...c, pct: pct(c.count, totalFailures) }));

    const skillScorecard = Array.from(skillMap.values())
      .sort((a, b) => b.runs - a.runs)
      .map((s) => ({
        skill: s.skill, runs: s.runs, avgCacheHitPct: round1(s.cacheSum / s.runs),
        avgUncachedTokens: Math.round(s.uncachedSum / s.runs), avgFailures: round1(s.failSum / s.runs),
      }));

    const skillVersionBreakdown = Array.from(skillVerMap.values())
      .sort((a, b) => {
        if (a.skillVersion === 'unknown' && b.skillVersion !== 'unknown') return 1;
        if (b.skillVersion === 'unknown' && a.skillVersion !== 'unknown') return -1;
        const cmp = String(a.firstStartedAt || '').localeCompare(String(b.firstStartedAt || ''));
        return cmp !== 0 ? cmp : a.skillVersion.localeCompare(b.skillVersion);
      })
      .map((sv) => ({
        skillVersion: sv.skillVersion,
        runs: sv.runs,
        conversations: sv.conversations,
        cacheHitPct: pct(sv.cacheReadSum, sv.uncachedSum + sv.cacheReadSum),
        avgUncachedTokens: sv.runs ? Math.round(sv.uncachedSum / sv.runs) : 0,
        avgActiveSec: sv.runs ? Math.round(sv.activeSecSum / sv.runs) : 0,
        avgFailures: sv.runs ? round1(sv.failSum / sv.runs) : 0,
        estimatedCost: sv.estimatedCost,
        firstStartedAt: sv.firstStartedAt,
        lastStartedAt: sv.lastStartedAt,
      }));

    const modelBreakdown = Array.from(modelMap.values())
      .map((mb) => {
        const c = computeCostFromModels({ [mb.model]: mb }, pricing);
        c.unpricedModels.forEach((m) => unpricedSet.add(m));
        return { ...mb, estimatedCost: c.estimatedCost };
      })
      .sort((a, b) => b.uncachedInput - a.uncachedInput);

    const feedbackBatchRoi = {
      batchRuns, totalComments,
      avgTokensPerComment: totalComments > 0 ? Math.round(batchTokens / totalComments) : 0,
      avgActiveSecPerComment: totalComments > 0 ? Math.round(batchActiveSec / totalComments) : 0,
      autoSnapRatePct: batchRuns > 0 ? pct(autoSnapCount, batchRuns) : 0,
      topRoutes: Array.from(routeStats.values()).sort((a, b) => b.comments - a.comments).slice(0, 8),
    };

    const conversationPoints = [...runs]
      .sort((a, b) => String(a.startedAt || '').localeCompare(String(b.startedAt || '')) || String(a.runId || '').localeCompare(String(b.runId || '')))
      .slice(-100)
      .map((r) => ({
        runId: r.runId,
        title: r.title || `Run ${String(r.runId || '').slice(0, 8)}`,
        startedAt: r.startedAt || null,
        runKind: r.runKind || 'other',
        agentCount: r.agentCount || 1,
        cacheHitPct: r.cacheHitPct ?? 0,
        uncachedInputTokens: r.uncachedInputTokens || 0,
        activeSec: r.activeSec || 0,
        estimatedCost: r.estimatedCost || 0,
      }));

    return {
      buckets, conversationPoints, totalEligibleRuns: runs.length,
      failurePareto, skillScorecard, skillVersionBreakdown, feedbackBatchRoi, modelBreakdown,
      unpricedModels: Array.from(unpricedSet).sort(),
    };
  }

  function summarizeCohort(runs) {
    const n = runs.length;
    const conversations = runs.reduce((s, r) => s + (r.agentCount || 1), 0);
    const uncached = runs.reduce((s, r) => s + (r.uncachedInputTokens || 0), 0);
    const cacheRead = runs.reduce((s, r) => s + (r.cacheReadTokens || 0), 0);
    const batchRuns = runs.filter((r) => r.runKind !== 'swarm-retro' && r.batchSummary && r.batchSummary.commentCount > 0);
    const batchComments = batchRuns.reduce((s, r) => s + r.batchSummary.commentCount, 0);
    const batchTokens = batchRuns.reduce((s, r) => s + (r.uncachedInputTokens || 0), 0);
    const fixRuns = runs.filter((r) => typeof r.fixRounds === 'number');

    return {
      runs: n, conversations, cacheHitPct: pct(cacheRead, uncached + cacheRead),
      avgUncachedTokens: n ? Math.round(uncached / n) : 0,
      avgActiveSec: n ? Math.round(runs.reduce((s, r) => s + (r.activeSec || 0), 0) / n) : 0,
      avgSpikes: n ? round2(runs.reduce((s, r) => s + (r.nonColdSpikes || 0), 0) / n) : 0,
      avgFailures: n ? round2(runs.reduce((s, r) => s + (r.failedCommandCount || 0), 0) / n) : 0,
      avgWakeups: n ? round2(runs.reduce((s, r) => s + (r.spuriousWakeupTurns || 0), 0) / n) : 0,
      avgFixRounds: fixRuns.length ? round2(fixRuns.reduce((s, r) => s + r.fixRounds, 0) / fixRuns.length) : 0,
      avgTokensPerComment: batchComments > 0 ? Math.round(batchTokens / batchComments) : 0,
    };
  }

  function compareCohorts({ beforeTag, afterTag, beforeSkillVersion, afterSkillVersion, cutoffDate, allProjects = false, workflow, runKind, nowMs } = {}) {
    const { runs: rawRuns } = store.listRuns({ allProjects, workflow: workflow || null, includeExcluded: true, limit: 2000, nowMs });
    const runs = filterEligibleForAnalytics(rawRuns, { runKind, nowMs });
    let beforeRuns = [], afterRuns = [], beforeLabel = 'Before', afterLabel = 'After';

    if (beforeSkillVersion || afterSkillVersion) {
      beforeLabel = beforeSkillVersion ? `sv:${beforeSkillVersion}` : 'Unset';
      afterLabel = afterSkillVersion ? `sv:${afterSkillVersion}` : 'Unset';
      beforeRuns = beforeSkillVersion ? runs.filter((r) => r.skillVersion === beforeSkillVersion) : [];
      afterRuns = afterSkillVersion ? runs.filter((r) => r.skillVersion === afterSkillVersion) : [];
    } else if (beforeTag || afterTag) {
      beforeLabel = beforeTag || 'Untagged';
      afterLabel = afterTag || 'After';
      beforeRuns = beforeTag ? runs.filter((r) => r.tags.includes(beforeTag) || r.baselineLabel === beforeTag) : [];
      afterRuns = afterTag ? runs.filter((r) => r.tags.includes(afterTag) || r.baselineLabel === afterTag) : [];
    } else {
      const cutoff = cutoffDate || new Date().toISOString().slice(0, 10);
      beforeLabel = `< ${cutoff}`;
      afterLabel = `>= ${cutoff}`;
      beforeRuns = runs.filter((r) => r.startedAt && r.startedAt < cutoff);
      afterRuns = runs.filter((r) => r.startedAt && r.startedAt >= cutoff);
    }

    const before = summarizeCohort(beforeRuns);
    const after = summarizeCohort(afterRuns);
    const pctDelta = (a, b) => (a > 0 ? round1(((b - a) / a) * 100) : 0);

    return {
      beforeLabel, afterLabel, before, after,
      deltas: {
        cacheHitPct: round1(after.cacheHitPct - before.cacheHitPct),
        avgUncachedTokensPct: pctDelta(before.avgUncachedTokens, after.avgUncachedTokens),
        avgActiveSecPct: pctDelta(before.avgActiveSec, after.avgActiveSec),
        avgSpikes: round2(after.avgSpikes - before.avgSpikes),
        avgFailures: round2(after.avgFailures - before.avgFailures),
        avgWakeups: round2(after.avgWakeups - before.avgWakeups),
        avgFixRounds: round2(after.avgFixRounds - before.avgFixRounds),
        avgTokensPerCommentPct: pctDelta(before.avgTokensPerComment, after.avgTokensPerComment),
      },
    };
  }

  return { computeDashboardKpis, computeTrends, compareCohorts };
}
