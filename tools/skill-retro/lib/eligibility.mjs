/**
 * Run classification (Swarm · Feedback / Swarm · Retro / Swarm / Other),
 * structural tree workflow resolution, title resolution, and retro eligibility.
 */

import { createCodedError } from './paths.mjs';

export const DEEP_RETRO_RECOMMENDED_RUNS = 20;

export function classifyTreeWorkflow(members, selfEval = null) {
  const rows = Array.isArray(members) ? members : [];
  const rootRow = rows.find((m) => m.id === (m.root_id || m.id)) || rows[0];
  const hasWorkers = rows.some((m) => m.role === 'worker');
  const seWorkflow = String(selfEval?.workflow || '').trim();
  const explicitNonRetroSe = Boolean(seWorkflow && !/retro/i.test(seWorkflow));
  const anyCalledRetroMcp = rows.some((m) => m.called_retro_mcp === 1);

  const anyRetro = Boolean(
    /retro/i.test(seWorkflow) ||
      anyCalledRetroMcp ||
      (!explicitNonRetroSe && rows.some((m) => m.has_retro === 1 || /retro/i.test(m.workflow || ''))),
  );
  const anySwarmHarder = Boolean(
    rows.some((m) => m.has_swarm_harder === 1 || Boolean(m.self_eval_json) || /swarm-harder/i.test(m.workflow || '')) ||
      /swarm-harder/i.test(seWorkflow),
  );
  const anySwarmTool = Boolean(
    anySwarmHarder ||
      rows.some((m) => m.called_swarm_tool === 1 || m.role === 'coordinator' || /plain-swarm/i.test(m.workflow || '')) ||
      /swarm/i.test(seWorkflow),
  );
  const isSubagentOnly = Boolean(!anySwarmTool && !anyRetro && rows.length > 1 && hasWorkers);
  const anyFeedback = Boolean(
    !anyRetro &&
      (rows.some((m) => m.has_feedback === 1 || Boolean(m.batch_id) || /feedback/i.test(m.workflow || '')) ||
        Boolean(selfEval?.batchId) ||
        /feedback/i.test(seWorkflow)),
  );

  let runKind = 'other';
  if (anyRetro) runKind = 'swarm-retro';
  else if (anySwarmTool && anyFeedback) runKind = 'swarm-feedback';
  else if (anySwarmTool) runKind = 'swarm';

  let workflow = rootRow?.workflow === 'unknown' ? 'unknown' : 'standard';
  if (anyRetro && anySwarmHarder) workflow = 'retro+swarm-harder';
  else if (anyRetro && anySwarmTool) workflow = 'retro+plain-swarm';
  else if (anyRetro) workflow = 'skill-retro';
  else if (anySwarmHarder && anyFeedback) workflow = 'feedback-batch+swarm-harder';
  else if (anySwarmHarder) workflow = 'swarm-harder';
  else if (anySwarmTool && anyFeedback) workflow = 'feedback+plain-swarm';
  else if (anySwarmTool) workflow = 'plain-swarm';
  else if (isSubagentOnly) workflow = 'subagent';

  return {
    anySwarm: anySwarmTool,
    anySwarmTool,
    anySwarmHarder,
    anyFeedback,
    anyRetro,
    isSubagentOnly,
    hasWorkers,
    runKind,
    workflow,
  };
}

export function normalizeSelfEval(parsed) {
  if (!parsed || typeof parsed !== 'object') return null;
  const schema = parsed.schema || parsed.schemaVersion;
  if (schema !== 'swarm-self-eval/v1') return null;
  const out = { ...parsed, schema: 'swarm-self-eval/v1' };
  if (!out.coordinatorId && typeof out.conversationId === 'string' && out.conversationId.trim()) {
    out.coordinatorId = out.conversationId.trim();
  }
  if (typeof out.finalVerdict === 'string' && out.finalVerdict.trim()) {
    out.finalVerdict = out.finalVerdict.trim().toUpperCase().replace(/\s+/g, '_');
  }
  if (typeof out.planReviewCatches === 'number') {
    out.planReviewCatchesCount = out.planReviewCatches;
    out.planReviewCatches = [];
  }
  if (Object.hasOwn(out, 'verifyGradleRuns')) {
    out.verifyGradleRuns =
      typeof out.verifyGradleRuns === 'number' && Number.isFinite(out.verifyGradleRuns)
        ? Math.max(0, Math.trunc(out.verifyGradleRuns))
        : null;
  }
  if (Object.hasOwn(out, 'verifyFixFilesCount')) {
    out.verifyFixFilesCount =
      typeof out.verifyFixFilesCount === 'number' && Number.isFinite(out.verifyFixFilesCount)
        ? Math.max(0, Math.trunc(out.verifyFixFilesCount))
        : null;
  }
  if (Object.hasOwn(out, 'fixerSpawned')) {
    out.fixerSpawned = Boolean(out.fixerSpawned);
  }
  return out;
}

export function classifyRunKind({ anySwarm, anyFeedback, anyRetro, workflow } = {}) {
  if (anyRetro !== undefined || anySwarm !== undefined || anyFeedback !== undefined) {
    if (anyRetro) return 'swarm-retro';
    if (anySwarm && anyFeedback) return 'swarm-feedback';
    if (anySwarm) return 'swarm';
    return 'other';
  }
  const wf = String(workflow || '');
  if (/retro/i.test(wf)) return 'swarm-retro';
  if (/feedback/i.test(wf)) return 'swarm-feedback';
  if (/swarm/i.test(wf)) return 'swarm';
  return 'other';
}

export function resolveRunTitle({ runId, rootRow, selfEval, batchMeta, imp } = {}) {
  const serviceTitle = rootRow?.metadata_source === 'service' && rootRow?.title ? String(rootRow.title).trim() : '';
  const candidates = [
    serviceTitle,
    selfEval?.title,
    batchMeta?.title,
    imp?.title,
    rootRow?.title,
    rootRow?.prompt_title,
  ];
  for (const c of candidates) {
    if (typeof c === 'string' && c.trim()) return c.trim();
  }
  return `Run ${String(runId || '').slice(0, 8)}`;
}

export function normalizeOverride(val, fieldName = 'override') {
  if (val === undefined) return undefined;
  if (val === null || val === '' || val === 'auto') return null;
  if (val === 'include' || val === 'exclude') return val;
  throw createCodedError(
    `Invalid ${fieldName}: ${String(val)} (expected include, exclude, or auto)`,
    'INVALID_ARGUMENT',
  );
}

export function resolveOverridesFromRow(ann) {
  let normalOverride = ann?.normal_override !== undefined
    ? normalizeOverride(ann.normal_override, 'normal_override')
    : null;
  let deepOverride = ann?.deep_override !== undefined
    ? normalizeOverride(ann.deep_override, 'deep_override')
    : null;
  if (normalOverride === null && deepOverride === null) {
    if (ann?.excluded) {
      normalOverride = 'exclude';
      deepOverride = 'exclude';
    } else if (ann?.force_include) {
      normalOverride = 'include';
      deepOverride = 'include';
    }
  }
  return {
    normalOverride,
    deepOverride,
    excluded: normalOverride === 'exclude' && deepOverride === 'exclude',
    forceInclude: normalOverride === 'include' || deepOverride === 'include',
  };
}

export function resolveNextAnnotationOverrides(
  existing,
  { excluded, forceInclude, normalOverride, deepOverride, applyNormal, applyDeep } = {},
) {
  const base = resolveOverridesFromRow(existing);
  let nextNormal = base.normalOverride;
  let nextDeep = base.deepOverride;

  if (excluded === true) {
    nextNormal = 'exclude';
    nextDeep = 'exclude';
  } else if (excluded === false) {
    if (nextNormal === 'exclude') nextNormal = null;
    if (nextDeep === 'exclude') nextDeep = null;
  }

  if (forceInclude === true) {
    nextNormal = 'include';
    nextDeep = 'include';
  } else if (forceInclude === false) {
    if (nextNormal === 'include') nextNormal = null;
    if (nextDeep === 'include') nextDeep = null;
  }

  if (normalOverride !== undefined) nextNormal = normalizeOverride(normalOverride, 'normalOverride');
  if (deepOverride !== undefined) nextDeep = normalizeOverride(deepOverride, 'deepOverride');

  if (applyNormal === true && nextNormal === 'include' && normalOverride === undefined && forceInclude === undefined) {
    nextNormal = null;
  }
  if (applyDeep === true && nextDeep === 'include' && deepOverride === undefined && forceInclude === undefined) {
    nextDeep = null;
  }

  return {
    normalOverride: nextNormal,
    deepOverride: nextDeep,
    excluded: nextNormal === 'exclude' && nextDeep === 'exclude' ? 1 : 0,
    forceInclude: nextNormal === 'include' || nextDeep === 'include' ? 1 : 0,
  };
}

export function isInFlightRun(r, nowMs = Date.now()) {
  if (!r || r.source !== 'live' || r.hasSelfEval || r.verdict || !r.endedAt) return false;
  const endMs = Date.parse(r.endedAt);
  if (!Number.isFinite(endMs)) return false;
  const ageMs = nowMs - endMs;
  if (ageMs < 0) return false;
  return (r.turns || 0) <= 2 ? ageMs < 10 * 60 * 1000 : ageMs < 5 * 60 * 1000;
}

export function computeRunEligibility(
  { runKind, isRepoMatch, archived, normalRetroAt, deepRetroAt, excluded, forceInclude, normalOverride, deepOverride } = {},
  { onlySinceLastDeep = false, isInFlight = false } = {},
) {
  const normalDefault = Boolean(isRepoMatch && runKind !== 'other' && !normalRetroAt && !deepRetroAt && !isInFlight);
  const deepDefault = Boolean(isRepoMatch && runKind !== 'other' && !isInFlight && !(onlySinceLastDeep && deepRetroAt));

  let normOv = normalOverride !== undefined ? normalizeOverride(normalOverride, 'normalOverride') : null;
  let deepOv = deepOverride !== undefined ? normalizeOverride(deepOverride, 'deepOverride') : null;
  if (normalOverride === undefined) {
    if (excluded) normOv = 'exclude';
    else if (forceInclude) normOv = 'include';
  }
  if (deepOverride === undefined) {
    if (excluded) deepOv = 'exclude';
    else if (forceInclude) deepOv = 'include';
  }

  const normalIncluded = normOv === 'exclude' ? false : normOv === 'include' ? true : normalDefault;
  let normalReason;
  if (normOv === 'exclude') normalReason = 'Excluded (manual)';
  else if (normOv === 'include') normalReason = 'Included (manual)';
  else if (!isRepoMatch) normalReason = 'Other workspace';
  else if (runKind === 'other') normalReason = 'Non-swarm chat';
  else if (isInFlight) normalReason = 'In-flight run';
  else if (normalRetroAt) normalReason = 'Already in normal retro';
  else if (deepRetroAt) normalReason = 'Already in deep retro';
  else if (runKind === 'swarm-retro') {
    normalReason = archived ? 'Eligible (retro ride-along · archived)' : 'Eligible (retro ride-along)';
  } else {
    normalReason = archived ? 'Eligible (archived)' : 'Eligible';
  }

  const deepIncluded = deepOv === 'exclude' ? false : deepOv === 'include' ? true : deepDefault;
  let deepReason;
  if (deepOv === 'exclude') deepReason = 'Excluded (manual)';
  else if (deepOv === 'include') deepReason = 'Included (manual)';
  else if (!isRepoMatch) deepReason = 'Other workspace';
  else if (runKind === 'other') deepReason = 'Non-swarm chat';
  else if (isInFlight) deepReason = 'In-flight run';
  else if (onlySinceLastDeep && deepRetroAt) deepReason = 'Already in deep retro';
  else deepReason = deepRetroAt ? 'Eligible (longitudinal · deep ✓)' : 'Eligible (longitudinal)';

  return { normalIncluded, normalReason, normalDefault, deepIncluded, deepReason, deepDefault };
}
