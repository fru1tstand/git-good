/**
 * Single-run SQLite lookup and detailed run inspection (separating non-API topFailures
 * from compact apiErrorSummary).
 */

import { createCodedError } from './paths.mjs';
import { resolveOverridesFromRow } from './eligibility.mjs';
import { loadOrInitPricing, primaryModel } from './pricing.mjs';
import { mapImportedRow, parseJsonSafe, rollupLiveGroup, roundPct } from './self-eval-reader.mjs';

export function buildSingleRunRecord(db, paths, runId, { onlySinceLastDeep = false, nowMs } = {}) {
  const members = db.prepare('SELECT * FROM conversations WHERE root_id = ? OR id = ?').all(runId, runId);
  const ann = db.prepare('SELECT * FROM run_annotations WHERE run_id = ?').get(runId);
  const imp = db.prepare('SELECT * FROM imported_metrics WHERE run_id = ?').get(runId);
  const pricing = loadOrInitPricing(paths.pricingPath);
  if (members.length > 0) {
    return rollupLiveGroup(runId, members, { imp, ann, pricing, onlySinceLastDeep, nowMs });
  }
  if (imp) {
    return mapImportedRow(imp, ann, { onlySinceLastDeep });
  }
  return null;
}

function summarizeApiErrors(apiRows) {
  const byCode = {};
  for (const row of apiRows) {
    const codeKey =
      row.exitCode != null
        ? String(row.exitCode)
        : String(row.signature || '').match(/\b(429|500|502|503|504)\b/)?.[1] || 'unknown';
    byCode[codeKey] = (byCode[codeKey] || 0) + 1;
  }
  return {
    total: apiRows.length,
    byCode,
    sampleSignature: apiRows[0]?.signature ?? null,
  };
}

export function inspectRunById(db, paths, runId, opts = {}) {
  const run = buildSingleRunRecord(db, paths, runId, opts);
  if (!run) throw createCodedError(`Run not found: ${runId}`, 'ENOENT');

  const members = db.prepare('SELECT * FROM conversations WHERE root_id = ? OR id = ?').all(runId, runId);
  const rootRow = members.find((m) => m.id === runId) || members[0];
  const annRow = db.prepare('SELECT * FROM run_annotations WHERE run_id = ?').get(runId);
  const overrides = resolveOverridesFromRow(annRow);
  const convIds = members.map((m) => m.id);
  const ph = convIds.map(() => '?').join(',');

  const apiRows = convIds.length
    ? db
        .prepare(
          `SELECT exit_code AS exitCode, signature FROM tool_failures WHERE conversation_id IN (${ph}) AND category = 'api_error' ORDER BY step_index ASC`,
        )
        .all(...convIds)
    : [];
  const catRows = convIds.length
    ? db
        .prepare(
          `SELECT category, COUNT(*) AS count FROM tool_failures WHERE conversation_id IN (${ph}) AND category NOT IN ('api_error', 'sandbox_expected_retry') GROUP BY category`,
        )
        .all(...convIds)
    : [];
  const expectedSandboxRetryCount = convIds.length
    ? db
        .prepare(
          `SELECT COUNT(*) AS c FROM tool_failures WHERE conversation_id IN (${ph}) AND category = 'sandbox_expected_retry'`,
        )
        .get(...convIds)?.c ?? 0
    : 0;
  const failureCountsByCategory = {};
  for (const row of catRows) {
    failureCountsByCategory[row.category] = Number(row.count) || 0;
  }

  return {
    run,
    selfEval: parseJsonSafe(rootRow?.self_eval_json || members.find((m) => m.self_eval_json)?.self_eval_json, null),
    batch: run.runKind === 'swarm-retro'
      ? null
      : parseJsonSafe(rootRow?.batch_meta_json || members.find((m) => m.batch_meta_json)?.batch_meta_json, null),
    annotations: {
      runId,
      tags: annRow ? parseJsonSafe(annRow.tags_json, []) : run.tags,
      baselineLabel: annRow?.baseline_label ?? null,
      outcome: annRow?.outcome ?? run.verdict,
      notes: annRow?.notes ?? null,
      reviewedAt: annRow?.reviewed_at ?? null,
      normalRetroAt: annRow?.normal_retro_at ?? annRow?.reviewed_at ?? null,
      deepRetroAt: annRow?.deep_retro_at ?? null,
      excluded: overrides.excluded,
      forceInclude: overrides.forceInclude,
      normalOverride: overrides.normalOverride,
      deepOverride: overrides.deepOverride,
      updatedAt: annRow?.updated_at ?? null,
    },
    agents: members.map((m) => ({
      id: m.id,
      role: m.role,
      model: primaryModel(parseJsonSafe(m.models_json, {})),
      turns: m.turns,
      steps: m.steps,
      uncachedInputTokens: m.uncached_input_tokens,
      cacheReadTokens: m.cache_read_tokens,
      outputTokens: m.output_tokens,
      cacheHitPct: roundPct(m.cache_read_tokens, m.uncached_input_tokens + m.cache_read_tokens),
      peakContextTokens: m.peak_context_tokens,
      wallClockSec: m.wall_clock_sec,
      activeSec: m.active_sec,
      nonColdSpikes: m.non_cold_spikes,
      failedCommandCount: m.failed_command_count,
      sandboxDenialCount: m.sandbox_denial_count,
      editFailureCount: m.edit_failure_count,
      duplicateReadCount: m.duplicate_read_count,
      spuriousWakeupTurns: m.spurious_wakeup_turns,
      fanInWaitTurns: m.fan_in_wait_turns,
      truncatedStepCount: m.truncated_step_count,
      skillsLoaded: parseJsonSafe(m.skills_json, []),
    })),
    cacheSpikes: convIds.length
      ? db
          .prepare(
            `SELECT conversation_id AS conversationId, step_index AS stepIndex, created_at AS createdAt, model, input_tokens AS inputTokens, gap_sec AS gapSec, likely_cause AS likelyCause FROM cache_spikes WHERE conversation_id IN (${ph}) ORDER BY input_tokens DESC LIMIT 30`,
          )
          .all(...convIds)
      : [],
    topFailures: convIds.length
      ? db
          .prepare(
            `SELECT conversation_id AS conversationId, step_index AS stepIndex, tool_name AS toolName, category, exit_code AS exitCode, signature FROM tool_failures WHERE conversation_id IN (${ph}) AND category NOT IN ('api_error', 'sandbox_expected_retry') ORDER BY step_index ASC LIMIT 40`,
          )
          .all(...convIds)
      : [],
    failureCountsByCategory,
    expectedSandboxRetryCount,
    apiErrorSummary: summarizeApiErrors(apiRows),
  };
}
