/**
 * Run classification (Swarm · Feedback / Swarm · Retro / Swarm / Other),
 * structural tree workflow resolution, title resolution, and retro eligibility.
 */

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
  } else if (runKind === 'swarm-retro') {
    normalIncluded = true;
    normalReason = archived ? 'Eligible (retro ride-along · archived)' : 'Eligible (retro ride-along)';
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
