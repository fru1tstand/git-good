/**
 * Dedicated Run Tree Drilldown renderer for Runs & Selection.
 */

import { escapeHtml, formatDuration, formatPct, formatTokens } from './charts.js';

export function verdictBadge(verdict) {
  if (!verdict) return '<span class="badge">—</span>';
  const cls = verdict === 'PASS' ? 'badge-pass' : verdict === 'PASS_WITH_NITS' ? 'badge-warn' : 'badge-fail';
  return `<span class="badge ${cls}">${escapeHtml(verdict)}</span>`;
}

export function runKindBadge(runKind) {
  if (runKind === 'swarm-feedback') return '<span class="badge badge-feedback">Swarm · Feedback</span>';
  if (runKind === 'swarm-retro') return '<span class="badge badge-retro">Swarm · Retro</span>';
  if (runKind === 'swarm') return '<span class="badge badge-xp">Swarm</span>';
  return '<span class="badge">Other</span>';
}

export function renderRunDetail(detail) {
  if (!detail || !detail.run) return '';
  const { run, selfEval, batch, annotations, agents = [], cacheSpikes = [], topFailures = [], failureCountsByCategory = null, apiErrorSummary = null } = detail;
  const tags = annotations?.tags || run.tags || [];
  const normalAt = annotations?.normalRetroAt || run.normalRetroAt || null;
  const deepAt = annotations?.deepRetroAt || run.deepRetroAt || null;
  const normalIncluded = Boolean(run.normalIncluded);
  const deepIncluded = Boolean(run.deepIncluded);
  const catches = selfEval?.planReviewCatches || [];
  const friction = selfEval?.frictionNotes || [];
  const deviations = selfEval?.deviationsFromPlan || [];
  const verifyRuns = selfEval?.verifyGradleRuns ?? run.verifyGradleRuns ?? null;
  const verifyFixes = selfEval?.verifyFixFilesCount ?? run.verifyFixFilesCount ?? null;
  const fixerUsed = selfEval?.fixerSpawned ?? run.fixerSpawned ?? null;
  const verifyParts = [];
  if (verifyRuns != null) verifyParts.push(`${verifyRuns} Gradle run${verifyRuns === 1 ? '' : 's'}`);
  if (verifyFixes != null) verifyParts.push(`${verifyFixes} fix file${verifyFixes === 1 ? '' : 's'}`);
  if (fixerUsed === true) verifyParts.push('fixer spawned');
  const verifyLine = verifyParts.length
    ? `<div class="tiny muted" style="margin-top:4px">Step 3 Verify: ${escapeHtml(verifyParts.join(' · '))}</div>`
    : '';
  const fanInWaits = run.fanInWaitTurns ?? agents.reduce((s, a) => s + (a.fanInWaitTurns || 0), 0);
  const dupReads = run.duplicateReadCount ?? agents.reduce((s, a) => s + (a.duplicateReadCount || 0), 0);
  const editFails = run.editFailureCount ?? agents.reduce((s, a) => s + (a.editFailureCount || 0), 0);
  const sandboxDenials = run.sandboxDenialCount ?? agents.reduce((s, a) => s + (a.sandboxDenialCount || 0), 0);
  const diagParts = [];
  if (fanInWaits > 0) diagParts.push(`Fan-in waits: ${fanInWaits}`);
  if (dupReads > 0) diagParts.push(`Dup reads: ${dupReads}`);
  if (editFails > 0) diagParts.push(`Edit fails: ${editFails}`);
  if (sandboxDenials > 0) diagParts.push(`Sandbox denials: ${sandboxDenials}`);
  const catEntries = Object.entries(failureCountsByCategory || {})
    .filter(([, n]) => n > 0)
    .sort((a, b) => b[1] - a[1]);
  const nonApiFailTotal = catEntries.length
    ? catEntries.reduce((sum, [, n]) => sum + n, 0)
    : topFailures.length;
  const catBadgeStrip = catEntries.length
    ? `<div class="toolbar-group tiny muted" style="margin-top:4px">${catEntries.map(([cat, count]) => `<span class="badge badge-fail">${escapeHtml(cat)}×${count}</span>`).join('')}</div>`
    : '';
  const apiTotal = apiErrorSummary?.total || 0;
  const apiCodes = Object.entries(apiErrorSummary?.byCode || {})
    .sort((a, b) => b[1] - a[1])
    .map(([code, count]) => `${code}×${count}`)
    .join(', ');
  const apiTitle = apiErrorSummary?.sampleSignature ? ` title="${escapeHtml(apiErrorSummary.sampleSignature)}"` : '';
  const apiBadgeStrip = apiTotal > 0
    ? `<div class="toolbar-group tiny muted" style="margin-top:4px"><span class="badge badge-warn"${apiTitle}>API errors: ${apiTotal}${apiCodes ? ` (${escapeHtml(apiCodes)})` : ''}</span></div>`
    : '';

  return `
    <div class="card-head" style="margin-bottom:0">
      <div>
        <div class="card-title">${escapeHtml(run.title || run.runId)}</div>
        <div class="toolbar-group tiny muted" style="margin-top:2px">
          <span class="mono">${escapeHtml(run.runId.slice(0, 8))}</span>
          ${runKindBadge(run.runKind)}
          ${run.skillVersion ? `<span class="badge mono">sv:${escapeHtml(run.skillVersion)}</span>` : ''}
          ${run.archived ? '<span class="badge">Archived</span>' : ''}
          <span class="badge">${escapeHtml(run.metadataSource || 'disk')}</span>
        </div>
      </div>
      <button id="closeDetailBtn" class="btn btn-ghost btn-sm" type="button" aria-label="Close drilldown">✕</button>
    </div>

    <div class="detail-section">
      <div class="toolbar-group">
        <button id="detailNormalRetroBtn" class="btn btn-sm ${normalAt ? 'btn-pass-soft' : 'btn-commit'}" type="button">
          ${normalAt ? 'Normal Retro ✓' : 'Mark Normal Retro'}
        </button>
        <button id="detailDeepRetroBtn" class="btn btn-sm ${deepAt ? 'btn-pass-soft' : 'btn-xp'}" type="button">
          ${deepAt ? 'Deep Retro ✓' : 'Mark Deep Retro'}
        </button>
        <button id="detailNormalInclBtn" class="btn btn-sm ${normalIncluded ? 'btn-pass-soft' : 'btn-ghost'}" type="button" title="${escapeHtml(run.normalReason || '')}">
          ${normalIncluded ? 'Normal: Included' : 'Normal: Excluded'}
        </button>
        <button id="detailDeepInclBtn" class="btn btn-sm ${deepIncluded ? 'btn-xp' : 'btn-ghost'}" type="button" title="${escapeHtml(run.deepReason || '')}">
          ${deepIncluded ? 'Deep: Included' : 'Deep: Excluded'}
        </button>
      </div>
      <div class="tiny muted" style="margin-top:5px">
        Normal: <strong>${escapeHtml(run.normalReason || '—')}</strong> · Deep: <strong>${escapeHtml(run.deepReason || '—')}</strong>
      </div>
    </div>

    <div class="detail-section">
      <div class="toolbar-group" style="margin-bottom:6px">
        ${tags.map((t) => `<span class="tag-chip">${escapeHtml(t)} <button type="button" class="remove-tag-btn" data-tag="${escapeHtml(t)}" aria-label="Remove tag">✕</button></span>`).join('') || '<span class="tiny muted">No tags</span>'}
      </div>
      <div class="toolbar-group">
        <input id="detailTagInput" class="text-input" type="text" placeholder="Add tag (e.g. baseline)" />
        <button id="detailAddTagBtn" class="btn btn-xp btn-sm" type="button">Add Tag</button>
      </div>
      <div class="toolbar-group" style="margin-top:6px">
        <input id="detailBaselineInput" class="text-input" type="text" placeholder="Baseline label" value="${escapeHtml(annotations?.baselineLabel ?? run.baselineLabel ?? '')}" />
        <button id="detailSaveMetaBtn" class="btn btn-ghost btn-sm" type="button">Save Meta</button>
      </div>
      <textarea id="detailNotesInput" class="prompt-textarea" rows="2" placeholder="Retro notes…" style="margin-top:6px">${escapeHtml(annotations?.notes || '')}</textarea>
    </div>

    ${batch ? `
      <div class="detail-section">
        <div class="card-title">Batch ${escapeHtml(batch.batchId || run.batchId)}</div>
        <div class="tiny muted">${batch.commentCount ?? 0} comments · Routes: ${escapeHtml((batch.routes || []).join(', ') || '—')} · autoSnap: ${batch.autoInstallAndSnap ? 'ON' : 'OFF'}</div>
      </div>` : ''}

    ${selfEval ? `
      <div class="detail-section">
        <div class="card-title">Swarm Self-Eval (${escapeHtml(selfEval.classification || 'STANDARD')} · ${verdictBadge(selfEval.finalVerdict)})</div>
        ${verifyLine}
        ${catches.length ? `<div class="tiny muted">Plan catches:</div><ul class="detail-list tiny">${catches.map((c) => `<li>${escapeHtml(c)}</li>`).join('')}</ul>` : ''}
        ${friction.length ? `<div class="tiny muted" style="margin-top:4px">Friction:</div><ul class="detail-list tiny">${friction.map((f) => `<li>${escapeHtml(f)}</li>`).join('')}</ul>` : ''}
        ${deviations.length ? `<div class="tiny muted" style="margin-top:4px">Deviations:</div><ul class="detail-list tiny">${deviations.map((d) => `<li>${escapeHtml(d)}</li>`).join('')}</ul>` : ''}
      </div>` : ''}

    <div class="detail-section">
      <div class="card-title">Agents (${agents.length})</div>
      <table class="data-table">
        <thead><tr><th>Role</th><th>Model</th><th>Cache</th><th>Uncached</th><th>Spk/Fail</th></tr></thead>
        <tbody>${agents.map((a) => `
          <tr>
            <td>${escapeHtml(a.role)}</td>
            <td class="mono tiny">${escapeHtml(a.model || '—')}</td>
            <td class="tabular">${formatPct(a.cacheHitPct)}</td>
            <td class="tabular">${formatTokens(a.uncachedInputTokens)}</td>
            <td class="tabular">${a.nonColdSpikes ?? 0}/${a.failedCommandCount ?? 0}</td>
          </tr>`).join('')}
        </tbody>
      </table>
      ${diagParts.length ? `<div class="tiny muted" style="margin-top:5px">${escapeHtml(diagParts.join(' · '))}</div>` : ''}
    </div>

    ${cacheSpikes.length ? `
      <div class="detail-section">
        <div class="card-title">Non-Cold Cache Spikes (${cacheSpikes.length})</div>
        <ul class="detail-list tiny">${cacheSpikes.slice(0, 6).map((s) => `<li class="mono">step #${s.stepIndex} (${escapeHtml(s.likelyCause)}, gap ${formatDuration(s.gapSec)}): ${formatTokens(s.inputTokens)}</li>`).join('')}</ul>
      </div>` : ''}

    ${(nonApiFailTotal > 0 || apiTotal > 0) ? `
      <div class="detail-section">
        <div class="card-title">Failures (${nonApiFailTotal})</div>
        ${catBadgeStrip}${apiBadgeStrip}
        ${topFailures.length ? `<ul class="detail-list tiny">${topFailures.slice(0, 6).map((f) => `<li><span class="badge badge-fail">${escapeHtml(f.category)}</span> <span class="mono">${escapeHtml(f.toolName || '')} #${f.stepIndex}: ${escapeHtml(f.signature)}</span></li>`).join('')}</ul>` : ''}
      </div>` : ''}`;
}

export function handleDetailAction(btn, detailHost, selectedRunId, detail, { closeDetail, updateAnnotation }) {
  if (!btn || !selectedRunId) return;
  const r = detail?.run || {};
  const ann = detail?.annotations || {};
  if (btn.id === 'closeDetailBtn') return closeDetail();
  if (btn.id === 'detailNormalRetroBtn') return void updateAnnotation(selectedRunId, { retroKind: 'normal', markNormalRetro: !(ann.normalRetroAt || r.normalRetroAt) });
  if (btn.id === 'detailDeepRetroBtn') return void updateAnnotation(selectedRunId, { retroKind: 'deep', markDeepRetro: !(ann.deepRetroAt || r.deepRetroAt) });
  if (btn.id === 'detailNormalInclBtn') {
    const next = !r.normalIncluded;
    const normalOverride = next === Boolean(r.normalDefault) ? 'auto' : (next ? 'include' : 'exclude');
    return void updateAnnotation(selectedRunId, { normalOverride }, next ? 'Included in Normal retro' : 'Excluded from Normal retro');
  }
  if (btn.id === 'detailDeepInclBtn') {
    const next = !r.deepIncluded;
    const deepOverride = next === Boolean(r.deepDefault) ? 'auto' : (next ? 'include' : 'exclude');
    return void updateAnnotation(selectedRunId, { deepOverride }, next ? 'Included in Deep retro' : 'Excluded from Deep retro');
  }
  if (btn.id === 'detailAddTagBtn') {
    const tag = detailHost.querySelector('#detailTagInput')?.value?.trim();
    if (tag) void updateAnnotation(selectedRunId, { addTags: [tag] });
    return;
  }
  if (btn.classList.contains('remove-tag-btn') && btn.dataset.tag) {
    return void updateAnnotation(selectedRunId, { removeTags: [btn.dataset.tag] });
  }
  if (btn.id === 'detailSaveMetaBtn') {
    const baselineLabel = detailHost.querySelector('#detailBaselineInput')?.value?.trim() || '';
    const notes = detailHost.querySelector('#detailNotesInput')?.value || '';
    void updateAnnotation(selectedRunId, { baselineLabel, notes });
  }
}
