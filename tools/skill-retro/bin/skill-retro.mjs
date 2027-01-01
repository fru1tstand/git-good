#!/usr/bin/env node
/**
 * Standalone CLI for skill-retro:
 * sync, counts, runs, inspect, trends, compare, slice, annotate, import-metrics, export-metrics.
 */

import { writeFileAtomic } from '../lib/paths.mjs';
import { createIndexStore } from '../lib/index-store.mjs';
import { createAnalytics } from '../lib/analytics.mjs';
import { exportMetricsJsonl, importMetricsFile } from '../lib/metrics-importer.mjs';
import { fetchTranscriptSlice } from '../lib/outlier-slicer.mjs';

function parseCliArgs(argv) {
  const flags = {};
  const positionals = [];
  const multi = new Set(['add-tag', 'remove-tag']);
  for (let i = 0; i < argv.length; i += 1) {
    const a = argv[i];
    if (!a.startsWith('--')) {
      positionals.push(a);
      continue;
    }
    const eq = a.indexOf('=');
    let key;
    let val;
    if (eq !== -1) {
      key = a.slice(2, eq);
      val = a.slice(eq + 1);
    } else {
      key = a.slice(2);
      const next = argv[i + 1];
      if (next && !next.startsWith('--')) {
        val = next;
        i += 1;
      } else {
        val = true;
      }
    }
    if (multi.has(key)) {
      if (!Array.isArray(flags[key])) flags[key] = [];
      flags[key].push(val);
    } else {
      flags[key] = val;
    }
  }
  return { command: positionals[0] || 'counts', args: positionals.slice(1), flags };
}

function formatSummary(command, data) {
  if (command === 'sync') {
    return `Synced: scanned=${data.scanned}, updated=${data.updated}, skipped=${data.skipped}, selfEvals=${data.selfEvalsFound}, batches=${data.batchesJoined} (${data.durationMs}ms)`;
  }
  if (command === 'counts') {
    const rideAlong = data.deepRetroRuns > 0 ? ` (${data.deepFeatureRuns} product + ${data.deepRetroRuns} retro)` : '';
    return `Deep Retro: ${data.deepRuns} runs (${data.deepConversations} convs)${rideAlong} | Readiness: ${data.deepReadyProductRuns}/${data.deepRecommendedRuns} product runs since last Deep | Excluded: ${data.excludedRuns} | Other: ${data.otherRuns}`;
  }
  if (command === 'runs') {
    const lines = data.runs.map((r) => {
      const status = [
        r.excluded ? 'excluded' : null,
        r.normalRetroAt ? 'normal✓' : null,
        r.deepRetroAt ? 'deep✓' : null,
        r.forceInclude ? 'forced' : null,
        r.normalOverride === 'include' ? 'norm:in' : r.normalOverride === 'exclude' ? 'norm:ex' : null,
        r.deepOverride === 'include' ? 'deep:in' : r.deepOverride === 'exclude' ? 'deep:ex' : null,
      ].filter(Boolean).join(',') || 'un-retroed';
      const svLabel = r.skillVersion ? `sv:${r.skillVersion}` : 'sv:—';
      return `${r.runId} | ${r.title} | ${r.runKind} | ${svLabel} | ${r.agentCount} convs | ${r.cacheHitPct}% cache | ${r.uncachedInputTokens} uncached | ${r.activeSec}s | ${status}`;
    });
    return `Runs (${data.runs.length}/${data.totalRuns}, ${data.totalConversations} convs):\n${lines.join('\n')}`;
  }
  return JSON.stringify(data, null, 2);
}

function main() {
  const { command, args, flags } = parseCliArgs(process.argv.slice(2));
  const store = createIndexStore({
    pluginDataDir: typeof flags['data-dir'] === 'string' ? flags['data-dir'] : undefined,
    brainDir: typeof flags['brain-dir'] === 'string' ? flags['brain-dir'] : undefined,
    projectsDir: typeof flags['projects-dir'] === 'string' ? flags['projects-dir'] : undefined,
    repoRoot: typeof flags['repo-root'] === 'string' ? flags['repo-root'] : undefined,
  });

  try {
    const analytics = createAnalytics(store);
    const commonFilters = {
      allProjects: Boolean(flags['all-projects']),
      since: typeof flags.since === 'string' ? flags.since : null,
      until: typeof flags.until === 'string' ? flags.until : null,
      workflow: typeof flags.workflow === 'string' ? flags.workflow : null,
      runKind: typeof flags['run-kind'] === 'string' ? flags['run-kind'] : null,
      batchOnly: Boolean(flags['batch-only']),
      onlySinceLastDeep: Boolean(flags['only-since-last-deep']),
    };

    let result;
    if (command === 'sync') {
      result = store.sync({ force: Boolean(flags.force) });
    } else if (command === 'counts') {
      result = store.getActionCounts({
        ...commonFilters,
        quickLimit: flags['quick-limit'] ? Number(flags['quick-limit']) : 5,
      });
    } else if (command === 'runs') {
      result = store.listRuns({
        ...commonFilters,
        unreviewedOnly: Boolean(flags.unreviewed),
        normalEligibleOnly: Boolean(flags['normal-eligible']),
        deepEligibleOnly: Boolean(flags['deep-eligible']),
        includeExcluded: !flags['exclude-excluded'],
        limit: flags.limit ? Number(flags.limit) : (flags['deep-eligible'] || flags['only-since-last-deep'] ? 200 : 20),
        tag: typeof flags.tag === 'string' ? flags.tag : null,
        skillVersion: typeof flags['skill-version'] === 'string' ? flags['skill-version'] : null,
        sortBy: typeof flags.sort === 'string' ? flags.sort : 'startedAt',
      });
    } else if (command === 'inspect') {
      result = store.inspectRun(args[0]);
    } else if (command === 'trends') {
      result = analytics.computeTrends({
        ...commonFilters,
        bucket: typeof flags.bucket === 'string' ? flags.bucket : 'day',
      });
    } else if (command === 'compare') {
      result = analytics.compareCohorts({
        ...commonFilters,
        beforeTag: typeof flags.before === 'string' ? flags.before : null,
        afterTag: typeof flags.after === 'string' ? flags.after : null,
        beforeSkillVersion: typeof flags['before-skill-version'] === 'string' ? flags['before-skill-version'] : null,
        afterSkillVersion: typeof flags['after-skill-version'] === 'string' ? flags['after-skill-version'] : null,
        cutoffDate: typeof flags.cutoff === 'string' ? flags.cutoff : null,
      });
    } else if (command === 'slice') {
      result = fetchTranscriptSlice({
        brainDir: store.paths.brainDir,
        repoRoot: store.paths.repoRoot,
        appDataDir: store.paths.appDataDir,
        conversationId: args[0],
        stepIndex: Number(flags.step),
        window: flags.window ? Number(flags.window) : 3,
      });
    } else if (command === 'annotate') {
      result = store.annotateRun({
        runId: args[0],
        addTags: flags['add-tag'],
        removeTags: flags['remove-tag'],
        baselineLabel: typeof flags.baseline === 'string' ? flags.baseline : undefined,
        outcome: typeof flags.outcome === 'string' ? flags.outcome : undefined,
        notes: typeof flags.notes === 'string' ? flags.notes : undefined,
        retroKind: typeof flags['retro-kind'] === 'string' ? flags['retro-kind'] : undefined,
        markNormalRetro: flags['normal-retro'] ? true : undefined,
        markDeepRetro: flags['deep-retro'] ? true : undefined,
        markReviewed: flags.reviewed ? true : undefined,
        excluded: flags.exclude ? true : flags.unexclude ? false : undefined,
        forceInclude: flags['force-include'] ? true : flags['no-force-include'] ? false : undefined,
        normalOverride: typeof flags['normal-override'] === 'string' ? flags['normal-override'] : undefined,
        deepOverride: typeof flags['deep-override'] === 'string' ? flags['deep-override'] : undefined,
      });
    } else if (command === 'import-metrics') {
      result = importMetricsFile(store, args[0]);
    } else if (command === 'export-metrics') {
      const jsonl = exportMetricsJsonl(store, commonFilters);
      if (typeof flags.out === 'string') {
        writeFileAtomic(flags.out, jsonl);
        result = { exportedTo: flags.out, bytes: Buffer.byteLength(jsonl, 'utf8') };
      } else {
        process.stdout.write(jsonl);
        return;
      }
    } else {
      throw new Error(`Unknown command: ${command}`);
    }

    if (flags.json) {
      process.stdout.write(`${JSON.stringify(result, null, 2)}\n`);
    } else {
      process.stdout.write(`${formatSummary(command, result)}\n`);
    }
  } finally {
    store.close();
  }
}

try {
  main();
} catch (err) {
  process.stderr.write(`skill-retro error: ${err?.message || err}\n`);
  process.exitCode = 1;
}
