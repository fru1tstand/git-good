/**
 * View renderers for Skill Retro Overview, Runs & Selection, Compare, and Settings tabs.
 */

import {
  escapeHtml, formatCost, formatDuration, formatPct, formatShortDate, formatTokens,
  renderDeltaBars, renderParetoChart, renderTrendChart,
} from './charts.js';
import { runKindBadge, verdictBadge } from './detail-view.js';

export function renderKpis(kpis = {}, unit = '$') {
  const currency = kpis.costUnitLabel || unit;
  const costSub = kpis.estimatedCost != null
    ? ((kpis.retroRunCount || 0) > 0 && (kpis.estimatedCost || 0) > 0
        ? `Est. ${formatCost(kpis.estimatedCost, currency)} · Retro ${formatPct(kpis.retroCostSharePct)} (${formatCost(kpis.retroEstimatedCost, currency)})`
        : `Est. ${formatCost(kpis.estimatedCost, currency)}`)
    : 'Unpriced models';
  const cards = [
    { label: 'Runs / Conversations', val: `${kpis.totalRuns ?? 0} / ${kpis.totalConversations ?? 0}`, sub: 'Eligible swarm trees & convs' },
    { label: 'Weighted Cache Hit', val: formatPct(kpis.cacheHitPct), sub: `${formatTokens(kpis.cacheReadTokens)} read` },
    { label: 'Uncached Input / Cost', val: formatTokens(kpis.uncachedInputTokens), sub: costSub },
    { label: 'Avg Active Time', val: formatDuration(kpis.avgActiveSec), sub: `${formatTokens(kpis.outputTokens)} output` },
    { label: 'Spikes / Failures / Wakeups', val: `${kpis.totalSpikes ?? 0} / ${kpis.totalFailures ?? 0} / ${kpis.totalSpuriousWakeups ?? 0}`, sub: 'Non-cold / errors / board' },
  ];
  return cards.map((c) => `
    <div class="kpi-card">
      <div class="kpi-label">${escapeHtml(c.label)}</div>
      <div class="kpi-val tabular">${escapeHtml(c.val)}</div>
      <div class="kpi-sub tabular">${escapeHtml(c.sub)}</div>
    </div>`).join('');
}

export function renderOverviewInsights(trends = {}, pricingInfo = {}) {
  const roi = trends.feedbackBatchRoi || {};
  const routes = (roi.topRoutes || []).slice(0, 5)
    .map((r) => `<span class="badge badge-xp">${escapeHtml(r.route)} · ${r.comments}c</span>`)
    .join(' ');
  const skills = (trends.skillScorecard || []).slice(0, 6).map((s) => `
    <tr>
      <td class="mono">${escapeHtml(s.skill)}</td>
      <td class="tabular">${s.runs ?? 0}</td>
      <td class="tabular">${formatPct(s.avgCacheHitPct)}</td>
      <td class="tabular">${formatTokens(s.avgUncachedTokens)}</td>
      <td class="tabular">${Number(s.avgFailures ?? 0).toFixed(1)}</td>
    </tr>`).join('');
  const models = (trends.modelBreakdown || []).slice(0, 6).map((m) => `
    <tr>
      <td class="mono">${escapeHtml(m.model)}</td>
      <td class="tabular">${m.turns ?? 0}</td>
      <td class="tabular">${formatTokens(m.uncachedInput)}</td>
      <td class="tabular">${formatTokens(m.cacheRead)}</td>
      <td class="tabular">${m.estimatedCost != null ? formatCost(m.estimatedCost, pricingInfo.currencySymbol || '$') : 'unpriced'}</td>
    </tr>`).join('');
  const skillVersions = (trends.skillVersionBreakdown || [])
    .filter((sv) => sv.skillVersion && sv.skillVersion !== 'unknown')
    .slice(-6)
    .reverse()
    .map((sv) => `
    <tr>
      <td class="mono">sv:${escapeHtml(sv.skillVersion)}</td>
      <td class="tabular">${sv.runs ?? 0}</td>
      <td class="tabular">${formatPct(sv.cacheHitPct)}</td>
      <td class="tabular">${formatTokens(sv.avgUncachedTokens)}</td>
      <td class="tabular">${Number(sv.avgFailures ?? 0).toFixed(1)}</td>
    </tr>`).join('');

  return `
    <article class="card">
      <div class="card-head">
        <span class="card-title">Feedback Batch ROI</span>
        <span class="badge badge-xp tabular">${roi.batchRuns ?? 0} batches · ${roi.totalComments ?? 0} comments</span>
      </div>
      <div class="kpi-grid" style="margin-bottom:8px">
        <div class="kpi-card"><div class="kpi-label">Tokens / Comment</div><div class="kpi-val tabular">${roi.avgTokensPerComment != null ? formatTokens(roi.avgTokensPerComment) : '—'}</div></div>
        <div class="kpi-card"><div class="kpi-label">Active Time / Comment</div><div class="kpi-val tabular">${roi.avgActiveSecPerComment != null ? formatDuration(roi.avgActiveSecPerComment) : '—'}</div></div>
        <div class="kpi-card"><div class="kpi-label">Auto-Install &amp; Snap</div><div class="kpi-val tabular">${formatPct(roi.autoSnapRatePct)}</div></div>
      </div>
      <div class="toolbar-group">${routes || '<span class="muted tiny">No feedback-batch routes yet.</span>'}</div>
    </article>

    <article class="card">
      <div class="card-head"><span class="card-title">Skill &amp; Model Scorecard</span><span class="muted tiny">Avg per run / model split</span></div>
      ${skills ? `
        <table class="data-table"><thead><tr><th>Skill</th><th>Runs</th><th>Cache</th><th>Uncached</th><th>Fails</th></tr></thead>
        <tbody>${skills}</tbody></table>` : '<div class="muted tiny">No skill loads detected yet.</div>'}
      ${models ? `
        <div class="detail-section" style="margin-top:8px">
          <table class="data-table"><thead><tr><th>Model</th><th>Turns</th><th>Uncached</th><th>Cache Read</th><th>Est.</th></tr></thead>
          <tbody>${models}</tbody></table>
        </div>` : ''}
      ${skillVersions ? `
        <div class="detail-section" style="margin-top:8px">
          <div class="tiny muted" style="margin-bottom:4px">Skill Versions</div>
          <table class="data-table"><thead><tr><th>Version</th><th>Runs</th><th>Cache</th><th>Uncached</th><th>Fails</th></tr></thead>
          <tbody>${skillVersions}</tbody></table>
        </div>` : ''}
    </article>`;
}

function renderRetroStatusCell(r) {
  const history = r.deepRetroAt
    ? '<span class="badge badge-xp">Deep ✓</span>'
    : '<span class="badge">Un-retro\'d</span>';
  let statusBadge;
  if (r.deepOverride === 'exclude' || (r.excluded && r.deepOverride !== 'include')) {
    statusBadge = '<span class="badge badge-fail">Excluded (manual)</span>';
  } else if (r.deepOverride === 'include') {
    statusBadge = '<span class="badge badge-xp">+Manual</span>';
  } else {
    statusBadge = `<span class="badge ${r.deepIncluded ? 'badge-xp' : ''}">${escapeHtml(r.deepReason || '—')}</span>`;
  }
  const verdict = r.verdict ? verdictBadge(r.verdict) : '';
  return `<div class="toolbar-group">${history} ${statusBadge} ${verdict}</div>`;
}

export function renderRunsTable(runs = [], selectedRunId = '') {
  if (!runs.length) {
    return '<div class="card chart-empty">No runs match the current selection or filters.</div>';
  }
  const rows = runs.map((r) => {
    const selected = r.runId === selectedRunId ? ' selected' : '';
    const unselectedCls = !r.deepIncluded ? ' is-unselected' : '';
    const shortId = escapeHtml(String(r.runId || '').slice(0, 8));
    const displayTitle = r.title || `Run ${shortId}`;
    const batchPill = r.batchSummary?.commentCount ? `<span class="badge badge-xp">${r.batchSummary.commentCount}c</span>` : '';
    const svPill = r.skillVersion ? `<span class="badge mono">sv:${escapeHtml(r.skillVersion)}</span>` : '';
    const archPill = r.archived ? '<span class="badge">Archived</span>' : '';

    return `
      <tr class="run-row${selected}${unselectedCls}" data-run-id="${escapeHtml(r.runId)}" data-ui-target="run-row">
        <td class="incl-col">
          <label class="incl-hit" title="${escapeHtml(r.deepReason || 'Toggle Deep Retro inclusion')}">
            <input type="checkbox" class="incl-checkbox incl-deep${r.deepOverride ? ' is-override' : ''}" data-action="toggle-deep" data-run-id="${escapeHtml(r.runId)}" ${r.deepIncluded ? 'checked' : ''} aria-label="Include ${escapeHtml(displayTitle)} in Deep retro" />
          </label>
        </td>
        <td>
          <div><strong>${escapeHtml(displayTitle)}</strong></div>
          <div class="tiny muted toolbar-group" style="margin-top:2px">
            <span class="mono">${shortId}</span>
            <span>${escapeHtml(formatShortDate(r.startedAt))}</span>
            ${runKindBadge(r.runKind)}
            ${svPill}
            ${archPill}
            ${batchPill}
            ${(r.tags || []).slice(0, 3).map((t) => `<span class="badge">${escapeHtml(t)}</span>`).join('')}
          </div>
        </td>
        <td>${renderRetroStatusCell(r)}</td>
        <td class="tabular">${r.agentCount ?? 1}</td>
        <td class="tabular">${formatPct(r.cacheHitPct)}</td>
        <td class="tabular">${formatTokens(r.uncachedInputTokens)}</td>
        <td class="tabular">${formatDuration(r.activeSec)}</td>
        <td class="tabular">${r.nonColdSpikes ?? 0}/${r.failedCommandCount ?? 0}</td>
      </tr>`;
  }).join('');

  return `
    <div class="card" style="padding:0;overflow-x:auto">
      <table class="data-table">
        <thead><tr>
          <th class="incl-col col-deep" title="Include in Deep Retro"><span class="incl-head"><span class="incl-dot dot-deep" aria-hidden="true"></span>Include</span></th>
          <th>Conversation</th><th>Retro Status</th><th>Agents</th><th>Cache</th><th>Uncached</th><th>Active</th><th>Spk/Fail</th>
        </tr></thead>
        <tbody>${rows}</tbody>
      </table>
    </div>`;
}

export function renderCompareResult(compare) {
  if (!compare) {
    return '<div class="card chart-empty">Choose Before/After tags or a Cutoff Date and click Compare Cohorts.</div>';
  }
  return `
    <div class="card">
      <div class="card-head">
        <span class="card-title">${escapeHtml(compare.beforeLabel || 'Before')} (${compare.before?.runs ?? 0} runs) → ${escapeHtml(compare.afterLabel || 'After')} (${compare.after?.runs ?? 0} runs)</span>
        <span class="tiny muted tabular">${compare.before?.conversations ?? 0} → ${compare.after?.conversations ?? 0} convs</span>
      </div>
      <div class="delta-row tiny uppercase muted">
        <span>Metric</span><span>Before</span><span>After</span><span>Delta</span>
      </div>
      ${renderDeltaBars(compare)}
    </div>`;
}

export function renderSettingsTab(state) {
  const { syncStatus = {}, pricingInfo = {}, sidecarStatus = {}, filters = {} } = state.dashboard || {};
  const unpriced = pricingInfo.unpricedModels || [];
  const sidecarState = !sidecarStatus.alive ? 'Offline' : sidecarStatus.stale ? 'Stale' : 'Online';
  const sidecarMsg = !sidecarStatus.alive
    ? 'Offline — enable "Skill Retro Sync & Launcher" under Plugins → Skill Retro'
    : sidecarStatus.stale
      ? 'Running older sidecar code — toggle "Skill Retro Sync & Launcher" off/on under Plugins → Skill Retro'
      : `Active (heartbeat ${formatShortDate(sidecarStatus.heartbeatAt)} ${String(sidecarStatus.heartbeatAt || '').slice(11, 19)})`;
  return `
    <div class="card">
      <div class="card-head">
        <span class="card-title">Index Sync, Sidecar &amp; Scope</span>
        <div class="toolbar-group">
          <button id="settingsSyncBtn" class="btn btn-commit btn-sm" type="button">Sync Now</button>
          <button id="settingsForceSyncBtn" class="btn btn-ghost btn-sm" type="button">Force Resync</button>
        </div>
      </div>
      <div class="kpi-grid">
        <div class="kpi-card"><div class="kpi-label">Last Sync</div><div class="kpi-val tabular" style="font-size:13px">${escapeHtml(syncStatus.lastSyncAt || 'Never')}</div><div class="kpi-sub">${syncStatus.scanned ?? 0} scanned · ${syncStatus.updated ?? 0} updated</div></div>
        <div class="kpi-card"><div class="kpi-label">Enrichments</div><div class="kpi-val tabular">${syncStatus.selfEvalsFound ?? 0} / ${syncStatus.batchesJoined ?? 0}</div><div class="kpi-sub">Self-evals / batches joined</div></div>
        <div class="kpi-card"><div class="kpi-label">Sidecar Status</div><div class="kpi-val" style="font-size:13px">${sidecarState}</div><div class="kpi-sub">${escapeHtml(sidecarMsg)}</div></div>
      </div>
      <div class="filter-bar" style="margin-top:10px">
        <label class="check-inline"><input id="filterAllProjects" type="checkbox" ${filters.allProjects ? 'checked' : ''} /> Include All Projects</label>
        <select id="filterWindowSelect" class="select-input select-sm" aria-label="Time window">
          <option value="">All Time</option>
          <option value="7d" ${filters.window === '7d' ? 'selected' : ''}>Last 7 days</option>
          <option value="30d" ${filters.window === '30d' ? 'selected' : ''}>Last 30 days</option>
          <option value="90d" ${filters.window === '90d' ? 'selected' : ''}>Last 90 days</option>
        </select>
        <select id="filterWorkflowSelect" class="select-input select-sm" aria-label="Workflow filter">
          <option value="">All Workflows</option>
          <option value="feedback-batch+swarm-harder" ${filters.workflow === 'feedback-batch+swarm-harder' ? 'selected' : ''}>feedback-batch+swarm-harder</option>
          <option value="retro+swarm-harder" ${filters.workflow === 'retro+swarm-harder' ? 'selected' : ''}>retro+swarm-harder</option>
          <option value="skill-retro" ${filters.workflow === 'skill-retro' ? 'selected' : ''}>skill-retro</option>
          <option value="swarm-harder" ${filters.workflow === 'swarm-harder' ? 'selected' : ''}>swarm-harder</option>
          <option value="standard" ${filters.workflow === 'standard' ? 'selected' : ''}>standard</option>
        </select>
      </div>
    </div>

    <div class="card">
      <div class="card-head">
        <span class="card-title">Pricing Estimates</span>
        <span class="badge">${pricingInfo.isEstimate ? 'Editable Estimate' : 'Custom'}</span>
      </div>
      <div class="tiny muted">Rates file (read-only view): <code class="mono">${escapeHtml(pricingInfo.path || '${PLUGIN_DATA}/pricing.json')}</code></div>
      <div class="tiny muted" style="margin-top:6px">Unpriced models: ${unpriced.length ? `<span class="mono">${escapeHtml(unpriced.join(', '))}</span>` : 'None — all active models priced.'}</div>
    </div>`;
}

export function updateHeaderStrip(el, state) {
  const ac = state.dashboard?.actionCounts || {};
  const sc = state.dashboard?.sidecarStatus || {};
  const dRuns = ac.deepRuns ?? 0;
  const dConvs = ac.deepConversations ?? 0;
  const dFeature = ac.deepFeatureRuns ?? dRuns;
  const dRetro = ac.deepRetroRuns ?? 0;

  el.deepRetroBadge.textContent = `${dRuns} runs (${dConvs} convs)`;
  el.runDeepRetroBtn.disabled = state.busy || dRuns === 0;

  const readyX = ac.deepReadyProductRuns ?? 0;
  const readyTarget = ac.deepRecommendedRuns ?? 20;
  const isReady = Boolean(ac.deepReady ?? (readyX >= readyTarget));
  el.deepReadinessPill.textContent = isReady
    ? `Ready · ${readyX}/${readyTarget} runs`
    : `${readyX}/${readyTarget} since last Deep`;
  el.deepReadinessPill.className = `readiness-pill tabular${isReady ? ' is-ready' : ''}`;

  if (dRuns === 0) {
    el.deepRetroSub.textContent = 'No runs selected — uncheck "Only since last deep" or check Include on any row';
  } else if (dFeature === 0 && dRetro > 0) {
    el.deepRetroSub.textContent = `${dRetro} retro ride-along (waits for product runs — ${dConvs} total conv${dConvs === 1 ? '' : 's'})`;
  } else if (dFeature > 0 && dRetro > 0) {
    el.deepRetroSub.textContent = `${dFeature} product + ${dRetro} retro ride-along (${dConvs} total conv${dConvs === 1 ? '' : 's'})`;
  } else {
    el.deepRetroSub.textContent = `${dRuns} eligible Swarm run${dRuns === 1 ? '' : 's'} (${dConvs} total conv${dConvs === 1 ? '' : 's'})`;
  }
  el.runDeepRetroBtn.title = el.deepRetroSub.textContent;

  const [pillText, pillCls, pillTitle] = !sc.alive ? ['Sidecar Off', 'off', '']
    : sc.stale ? ['Sidecar Stale', 'stale', 'Sidecar predates recent code edits — toggle Plugins → Skill Retro off/on to reload']
    : ['Sidecar On', 'on', ''];
  el.sidecarStatusPill.textContent = pillText;
  el.sidecarStatusPill.className = `sidecar-pill ${pillCls}`;
  el.sidecarStatusPill.title = pillTitle;
  el.launchTargetSelect.classList.toggle('hidden', !state.hasMessageCap);
  el.globalHintBadge.classList.toggle('hidden', state.hasMessageCap);
  el.globalHintBadge.textContent = sc.alive ? '1-click launch via Sidecar' : 'Copies prompt · enable Sidecar for 1-click';
  el.scopePill.textContent = state.filters.allProjects ? 'All Projects' : 'git-good';
}

export function updateSelectionPills(el, runs = [], inclusionFilter = 'all') {
  const deepCount = runs.filter((r) => r.deepIncluded).length;
  const unselectedCount = runs.filter((r) => !r.deepIncluded).length;
  el.pillDeepCount.textContent = String(deepCount);
  el.pillUnselectedCount.textContent = String(unselectedCount);
  el.pillAllCount.textContent = String(runs.length);
  el.inclusionFilterBar.querySelectorAll('.seg-btn').forEach((btn) => {
    btn.classList.toggle('active', btn.dataset.inclusion === inclusionFilter);
  });
  el.resetOverridesBtn.classList.toggle(
    'hidden',
    !runs.some((r) => Boolean(r.deepOverride || r.excluded || r.forceInclude)),
  );
}

export { renderTrendChart, renderParetoChart };
