/**
 * Imports and exports retro-metrics/v1 JSONL seed baselines into/from SQLite.
 */

import fs from 'node:fs';
import { createCodedError } from './paths.mjs';

export const RETRO_METRICS_SCHEMA = 'retro-metrics/v1';

function numOrNull(v) {
  if (v == null || v === '') return null;
  const n = Number(v);
  return Number.isFinite(n) ? n : null;
}

export function importMetricsFile(store, filePath) {
  if (!filePath || !fs.existsSync(filePath)) {
    throw createCodedError(`Metrics file not found: ${filePath}`, 'ENOENT');
  }
  const lines = fs.readFileSync(filePath, 'utf8').split(/\r?\n/);
  const rows = [];
  let skipped = 0;

  for (const line of lines) {
    if (!line || !line.trim()) continue;
    let obj;
    try {
      obj = JSON.parse(line);
    } catch {
      skipped += 1;
      continue;
    }
    if (!obj || obj.schema !== RETRO_METRICS_SCHEMA || !obj.runId) {
      skipped += 1;
      continue;
    }

    const spikes = obj.nonColdZeroCacheSpikes ?? obj.nonColdSpikes ?? 0;
    rows.push({
      run_id: String(obj.runId),
      captured_at: obj.capturedAt ?? null,
      title: obj.title ?? null,
      workflow: obj.workflow ?? null,
      agent_count: numOrNull(obj.agentCount),
      models_json: JSON.stringify(obj.models && typeof obj.models === 'object' ? obj.models : {}),
      wall_clock_sec: numOrNull(obj.wallClockSec),
      active_sec: numOrNull(obj.activeSec),
      turns: numOrNull(obj.turns),
      steps: numOrNull(obj.steps),
      uncached_input_tokens: numOrNull(obj.uncachedInputTokens),
      cache_read_tokens: numOrNull(obj.cacheReadTokens),
      cache_hit_pct: numOrNull(obj.cacheHitPct),
      output_tokens: numOrNull(obj.outputTokens),
      peak_context_tokens: numOrNull(obj.peakContextTokens),
      non_cold_spikes: numOrNull(spikes),
      non_cold_spike_tokens: numOrNull(obj.nonColdSpikeTokens),
      spurious_wakeup_turns: numOrNull(obj.spuriousWakeupTurns),
      fix_rounds: numOrNull(obj.fixRounds),
      outcome: obj.outcome ?? null,
      tags_json: JSON.stringify(Array.isArray(obj.tags) ? obj.tags : []),
      source_file: filePath,
      imported_at: new Date().toISOString(),
      skill_version: obj.skillVersion ?? null,
    });
  }

  const imported = store.upsertImportedMetrics(rows);
  return { imported, skipped, filePath };
}

export function exportMetricsJsonl(store, filters = {}) {
  const { runs } = store.listRuns({ ...filters, limit: filters.limit ?? 500 });
  const now = new Date().toISOString();
  const lines = runs.map((r) => {
    const rec = {
      schema: RETRO_METRICS_SCHEMA,
      capturedAt: r.startedAt || now,
      runId: r.runId,
      title: r.title || r.runId,
      workflow: r.workflow || 'standard',
      agentCount: r.agentCount,
      models: r.models || {},
      wallClockSec: r.wallClockSec,
      activeSec: r.activeSec,
      turns: r.turns,
      steps: r.steps,
      uncachedInputTokens: r.uncachedInputTokens,
      cacheReadTokens: r.cacheReadTokens,
      cacheHitPct: r.cacheHitPct,
      outputTokens: r.outputTokens,
      peakContextTokens: r.peakContextTokens,
      nonColdZeroCacheSpikes: r.nonColdSpikes,
      spuriousWakeupTurns: r.spuriousWakeupTurns,
      fixRounds: r.fixRounds ?? 0,
      outcome: r.verdict || null,
      tags: Array.isArray(r.tags) ? r.tags : [],
      skillVersion: r.skillVersion || null,
    };
    return JSON.stringify(rec);
  });
  return lines.join('\n') + (lines.length ? '\n' : '');
}
