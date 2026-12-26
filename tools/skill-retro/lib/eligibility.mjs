/**
 * Run classification (Swarm · Feedback / Swarm · Retro / Swarm / Other),
 * structural tree workflow resolution, title resolution, and retro eligibility.
 */

import { createCodedError } from './paths.mjs';

export function classifyTreeWorkflow(members, selfEval = null) {
  const rows = Array.isArray(members) ? members : [];
  const rootRow = rows.find((m) => m.id === (m.root_id || m.id)) || rows[0];
  const hasWorkers = rows.some((m) => m.role === 'worker');
  const seWorkflow = String(selfEval?.workflow || '');
  const seTags = Array.isArray(selfEval?.tags) ? selfEval.tags : [];

  const anyRetro = Boolean(
    rows.some((m) => m.has_retro === 1 || /retro/i.test(m.workflow || '')) ||
      /retro/i.test(seWorkflow) ||
      seTags.includes('skill-retro'),
  );
  const anySwarm = Boolean(
    (rows.length > 1 && hasWorkers) ||
      rows.some(
        (m) =>
          m.has_swarm_harder === 1 ||
          m.role === 'coordinator' ||
          Boolean(m.self_eval_json) ||
          /swarm/i.test(m.workflow || ''),
      ) ||
      /swarm/i.test(seWorkflow),
  );
  const anyFeedback = Boolean(
    !anyRetro &&
      (rows.some((m) => m.has_feedback === 1 || Boolean(m.batch_id) || /feedback/i.test(m.workflow || '')) ||
        Boolean(selfEval?.batchId) ||
        /feedback/i.test(seWorkflow)),
  );

  let runKind = 'other';
  if (anyRetro) runKind = 'swarm-retro';
  else if (anySwarm && anyFeedback) runKind = 'swarm-feedback';
  else if (anySwarm) runKind = 'swarm';

  let workflow = rootRow?.workflow === 'unknown' ? 'unknown' : 'standard';
  if (anyRetro && anySwarm) workflow = 'retro+swarm-harder';
  else if (anyRetro) workflow = 'skill-retro';
  else if (anySwarm && anyFeedback) workflow = 'feedback-batch+swarm-harder';
  else if (anySwarm) workflow = 'swarm-harder';

  return { anySwarm, anyFeedback, anyRetro, hasWorkers, runKind, workflow };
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

export function computeRunEligibility(
  { runKind, isRepoMatch, archived, normalRetroAt, deepRetroAt, excluded, forceInclude, normalOverride, deepOverride } = {},
  { onlySinceLastDeep = false } = {},
) {
  const normalDefault = Boolean(isRepoMatch && runKind !== 'other' && !normalRetroAt);
  const deepDefault = Boolean(isRepoMatch && runKind !== 'other' && !(onlySinceLastDeep && deepRetroAt));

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
  else if (normalRetroAt) normalReason = 'Already in normal retro';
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
  else if (onlySinceLastDeep && deepRetroAt) deepReason = 'Already in deep retro';
  else deepReason = deepRetroAt ? 'Eligible (longitudinal · deep ✓)' : 'Eligible (longitudinal)';

  return { normalIncluded, normalReason, normalDefault, deepIncluded, deepReason, deepDefault };
}
