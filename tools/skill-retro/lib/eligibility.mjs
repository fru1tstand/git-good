/**
 * Run classification (Swarm · Feedback / Swarm / Other), title resolution,
 * and Normal/Deep retro eligibility evaluation.
 */

export function classifyRunKind({ anySwarm, anyFeedback, workflow } = {}) {
  if (anySwarm !== undefined || anyFeedback !== undefined) {
    if (anySwarm && anyFeedback) return 'swarm-feedback';
    if (anySwarm) return 'swarm';
    return 'other';
  }
  const wf = String(workflow || '');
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

export function computeRunEligibility(
  { runKind, isRepoMatch, archived, normalRetroAt, deepRetroAt, excluded, forceInclude } = {},
  { onlySinceLastDeep = false } = {},
) {
  let normalIncluded = false;
  let normalReason = 'Non-swarm chat';
  if (excluded) {
    normalIncluded = false;
    normalReason = 'Excluded (manual)';
  } else if (!isRepoMatch && !forceInclude) {
    normalIncluded = false;
    normalReason = 'Other workspace';
  } else if (forceInclude) {
    normalIncluded = true;
    normalReason = 'Included (manual)';
  } else if (runKind === 'other') {
    normalIncluded = false;
    normalReason = 'Non-swarm chat';
  } else if (normalRetroAt) {
    normalIncluded = false;
    normalReason = 'Already in normal retro';
  } else {
    normalIncluded = true;
    normalReason = archived ? 'Eligible (archived)' : 'Eligible';
  }

  let deepIncluded = false;
  let deepReason = 'Non-swarm chat';
  if (excluded) {
    deepIncluded = false;
    deepReason = 'Excluded (manual)';
  } else if (!isRepoMatch && !forceInclude) {
    deepIncluded = false;
    deepReason = 'Other workspace';
  } else if (forceInclude) {
    deepIncluded = true;
    deepReason = 'Included (manual)';
  } else if (runKind === 'other') {
    deepIncluded = false;
    deepReason = 'Non-swarm chat';
  } else if (onlySinceLastDeep && deepRetroAt) {
    deepIncluded = false;
    deepReason = 'Already in deep retro';
  } else {
    deepIncluded = true;
    deepReason = deepRetroAt ? 'Eligible (longitudinal · deep ✓)' : 'Eligible (longitudinal)';
  }

  return { normalIncluded, normalReason, deepIncluded, deepReason };
}
