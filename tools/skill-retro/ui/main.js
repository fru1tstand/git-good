import { App, applyDocumentTheme, applyHostStyleVariables } from '@modelcontextprotocol/ext-apps';
import { computeSinceIso, copyText, escapeHtml, extractPayload, filterAndSortRuns } from './charts.js';
import { handleDetailAction, renderRunDetail } from './detail-view.js';
import { initFeedbackUi } from './feedback-ui.js';
import {
  renderCompareResult, renderKpis, renderOverviewInsights, renderParetoChart,
  renderRunsTable, renderSettingsTab, renderTrendChart, updateHeaderStrip, updateSelectionPills,
} from './views.js';

const app = new App({ name: 'Skill Retro', version: '1.1.0' }, {}, { autoResize: true });
const el = Object.fromEntries([...document.querySelectorAll('[id]')].map((n) => [n.id, n]));
const state = {
  connected: false, hasMessageCap: false, activeTab: 'overview', onlySinceLastDeep: false,
  filters: { allProjects: false, window: '', workflow: '', batchOnly: false },
  runsView: { inclusionFilter: 'all', runKind: '', search: '', sortBy: 'startedAt', batchOnly: false },
  dashboard: null, selectedRunId: '', selectedRunDetail: null, compareResult: null, busy: false,
};

let toastTimer = null;
function showToast(msg, kind = '') {
  el.toast.textContent = msg;
  el.toast.className = `toast ${kind}`.trim();
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.toast.classList.add('hidden'), 3600);
}
function showBanner(msg, kind = '') {
  el.statusBannerText.textContent = String(msg ?? '');
  el.statusBanner.className = `status-banner ${kind}`.trim();
}
function showPromptPreview(title, prompt) {
  el.promptPreviewTitle.textContent = title;
  el.promptPreviewText.value = prompt;
  el.promptPreviewBar.classList.remove('hidden');
}
function dashboardArgs() {
  return {
    allProjects: state.filters.allProjects || undefined, since: computeSinceIso(state.filters.window),
    workflow: state.filters.workflow || undefined, batchOnly: state.filters.batchOnly || undefined,
    onlySinceLastDeep: state.onlySinceLastDeep || undefined,
  };
}
function applyHostContext(hostCtx) {
  if (!hostCtx) return;
  if (hostCtx.theme) applyDocumentTheme(hostCtx.theme);
  if (hostCtx.styles?.variables) applyHostStyleVariables(hostCtx.styles.variables);
}
async function callTool(name, args = {}) {
  const res = await app.callServerTool({ name, arguments: args });
  if (res?.isError) throw new Error(extractPayload(res)?.error || res.content?.[0]?.text || `${name} failed`);
  return extractPayload(res);
}
async function sendViaHost(prompt, target = 'new') {
  const payload = target === 'new'
    ? { role: 'user', content: [{ type: 'text', text: prompt }], _meta: { 'com.google.antigravity/message': { target: 'new' } } }
    : { role: 'user', content: [{ type: 'text', text: prompt }] };
  return app.sendMessage(payload);
}

const feedbackUi = initFeedbackUi({
  appShell: el.appShell, callTool, getActiveTab: () => state.activeTab,
  getSidecarAlive: () => Boolean(state.dashboard?.sidecarStatus?.alive),
  getHasMessageCap: () => state.hasMessageCap, appSendMessage: (prompt) => sendViaHost(prompt, 'new'),
  showToast, showBanner, showPromptPreview,
});

function renderTagSelects() {
  const tags = state.dashboard?.availableTags || [];
  const opts = ['<option value="">(select tag)</option>', ...tags.map((t) => `<option value="${escapeHtml(t)}">${escapeHtml(t)}</option>`)].join('');
  [el.compareBeforeTag, el.compareAfterTag].forEach((sel) => { const p = sel.value; sel.innerHTML = opts; if (tags.includes(p)) sel.value = p; });
}

function renderSkillVersionSelects() {
  const versions = state.dashboard?.availableSkillVersions || [];
  const opts = ['<option value="">(select skill version)</option>', ...versions.map((v) => `<option value="${escapeHtml(v)}">sv:${escapeHtml(v)}</option>`)].join('');
  [el.compareBeforeSkillVersion, el.compareAfterSkillVersion].forEach((sel) => {
    if (!sel) return;
    const p = sel.value;
    sel.innerHTML = opts;
    if (versions.includes(p)) sel.value = p;
  });
}

function renderAll() {
  const d = state.dashboard || {};
  const allRuns = d.runs || [];
  updateHeaderStrip(el, state);
  el.syncSummaryLabel.textContent = d.syncStatus?.lastSyncAt ? `Synced ${d.syncStatus.lastSyncAt.slice(11, 19)}` : 'Not synced';
  el.runsTabBadge.textContent = String(allRuns.length);
  if (Array.isArray(d.uiComments)) feedbackUi.setComments(d.uiComments);

  el.kpiGrid.innerHTML = renderKpis(d.kpis, d.pricingInfo?.currencySymbol || '$');
  const pts = d.trends?.conversationPoints || [];
  const totalPts = d.trends?.totalEligibleRuns ?? pts.length;
  el.trendBucketLabel.textContent = totalPts > pts.length
    ? `Last ${pts.length} of ${totalPts} conversations (max 100)`
    : `${pts.length} conversation${pts.length === 1 ? '' : 's'} (max 100)`;
  el.trendChartHost.innerHTML = renderTrendChart(pts);
  el.paretoChartHost.innerHTML = renderParetoChart(d.trends?.failurePareto || []);
  el.overviewInsights.innerHTML = renderOverviewInsights(d.trends, d.pricingInfo);

  updateSelectionPills(el, allRuns, state.runsView.inclusionFilter);
  el.runsListHost.innerHTML = renderRunsTable(filterAndSortRuns(allRuns, state.runsView), state.selectedRunId);
  el.runsListHost.parentElement.classList.toggle('has-detail', Boolean(state.selectedRunDetail));
  el.runDetailHost.classList.toggle('hidden', !state.selectedRunDetail);
  el.runDetailHost.innerHTML = state.selectedRunDetail ? renderRunDetail(state.selectedRunDetail) : '';

  renderTagSelects();
  renderSkillVersionSelects();
  el.compareResultHost.innerHTML = renderCompareResult(state.compareResult);
  el['tab-settings'].innerHTML = renderSettingsTab({ dashboard: { ...d, filters: state.filters } });
}

async function refreshDashboard() { state.dashboard = await callTool('app_get_dashboard', dashboardArgs()); renderAll(); }
async function runSync(force = false) {
  state.busy = true; updateHeaderStrip(el, state);
  try {
    state.dashboard = await callTool('app_sync_now', { force, ...dashboardArgs() });
    showToast(`Synced ${state.dashboard?.syncStatus?.scanned ?? 0} conversations`, 'ok');
    renderAll();
  } catch (err) { showBanner(`Sync failed: ${err.message}`, 'error'); }
  finally { state.busy = false; updateHeaderStrip(el, state); }
}

async function launchRetro(mode) {
  state.busy = true; updateHeaderStrip(el, state);
  try {
    const res = await callTool('app_prepare_retro_prompt', { mode, ...dashboardArgs() });
    const label = mode === 'quick' ? 'Normal Retro' : 'Deep Retro';
    const target = el.launchTargetSelect.value || 'new';
    const countsText = `${res.runCount} runs / ${res.conversationCount} convs`;

    if (state.dashboard?.sidecarStatus?.alive && (!state.hasMessageCap || target === 'new')) {
      const title = res.summaryLabel || `Skill Retro: ${label} (${res.runCount} runs)`;
      const launchRes = await callTool('app_launch_conversation', { title, prompt: res.prompt, model: 'gemini-4-hydrogen-high', tags: ['skill-retro'] });
      if (launchRes?.ok) {
        const cid = launchRes.conversationId ? ` · ${launchRes.conversationId.slice(0, 8)}` : '';
        el.launchStatusPill.textContent = `✓ Launched ${label} (${countsText})${cid}`;
        el.launchStatusPill.classList.remove('hidden');
        return showToast(`Launched ${label} via Sidecar`, 'ok');
      }
    }
    if (state.hasMessageCap) {
      const sendRes = await sendViaHost(res.prompt, target);
      const cid = sendRes?._meta?.['com.google.antigravity/message']?.conversationId;
      el.launchStatusPill.textContent = `✓ Started ${label} (${countsText})${cid ? ` · ${cid.slice(0, 8)}` : ''}`;
      el.launchStatusPill.classList.remove('hidden');
      return showToast(`Launched ${label}`, 'ok');
    }
    const copied = await copyText(res.prompt);
    showPromptPreview(`${res.summaryLabel || label} — ${countsText}`, res.prompt);
    const msg = copied ? `Copied ${label} prompt (${countsText}) — paste in a new chat` : `Generated ${label} prompt (${countsText}) — copy below`;
    el.launchStatusPill.textContent = msg;
    el.launchStatusPill.classList.remove('hidden');
    showToast(msg, copied ? 'ok' : '');
  } catch (err) { showBanner(`Launch failed: ${err.message}`, 'error'); }
  finally { state.busy = false; updateHeaderStrip(el, state); }
}

async function openRunDetail(runId) {
  try {
    state.selectedRunId = runId;
    state.selectedRunDetail = await callTool('app_inspect_run', { runId, onlySinceLastDeep: state.onlySinceLastDeep });
    renderAll();
  } catch (err) { showBanner(`Inspect failed: ${err.message}`, 'error'); }
}

async function updateAnnotation(runId, patch, toastMsg = 'Annotation saved') {
  if (!runId) return;
  try {
    await callTool('app_update_annotation', { runId, onlySinceLastDeep: state.onlySinceLastDeep, ...patch });
    if (state.selectedRunId === runId) {
      state.selectedRunDetail = await callTool('app_inspect_run', { runId, onlySinceLastDeep: state.onlySinceLastDeep });
    }
    await refreshDashboard();
    showToast(toastMsg, 'ok');
  } catch (err) { showBanner(`Annotation failed: ${err.message}`, 'error'); }
}

el.runDetailHost.addEventListener('click', (e) => {
  handleDetailAction(e.target.closest('button'), el.runDetailHost, state.selectedRunId, state.selectedRunDetail, {
    closeDetail: () => { state.selectedRunId = ''; state.selectedRunDetail = null; renderAll(); },
    updateAnnotation,
  });
});

el['tab-settings'].addEventListener('click', (e) => {
  const id = e.target.closest('button')?.id;
  if (id === 'settingsSyncBtn') void runSync(false);
  else if (id === 'settingsForceSyncBtn') void runSync(true);
});
el['tab-settings'].addEventListener('change', (e) => {
  if (e.target.id === 'filterAllProjects') state.filters.allProjects = e.target.checked;
  else if (e.target.id === 'filterWindowSelect') state.filters.window = e.target.value;
  else if (e.target.id === 'filterWorkflowSelect') state.filters.workflow = e.target.value;
  else return;
  void refreshDashboard();
});

app.ontoolinput = () => {};
app.ontoolresult = (result) => {
  if (result?.isError) return showBanner(extractPayload(result)?.error || result?.content?.[0]?.text || 'Tool error', 'error');
  const payload = extractPayload(result);
  if (payload?.actionCounts) { state.dashboard = payload; if (state.connected) renderAll(); }
};
app.ontoolcancelled = ({ reason }) => showBanner(reason || 'Tool cancelled', 'error');
app.onhostcontextchanged = applyHostContext;

el.mainTabs.querySelectorAll('.tab-btn').forEach((btn) => btn.addEventListener('click', () => {
  state.activeTab = btn.dataset.tab;
  el.mainTabs.querySelectorAll('.tab-btn').forEach((b) => { b.classList.toggle('active', b === btn); b.setAttribute('aria-selected', String(b === btn)); });
  ['overview', 'runs', 'compare', 'settings'].forEach((id) => el[`tab-${id}`].classList.toggle('hidden', id !== btn.dataset.tab));
}));

el.inclusionFilterBar.addEventListener('click', (e) => {
  const btn = e.target.closest('[data-inclusion]');
  if (!btn) return;
  state.runsView.inclusionFilter = btn.dataset.inclusion;
  renderAll();
});

el.resetOverridesBtn.addEventListener('click', async () => {
  const overrides = (state.dashboard?.runs || []).filter((r) => Boolean(r.normalOverride || r.deepOverride || r.excluded || r.forceInclude));
  if (!overrides.length) return;
  try {
    await Promise.all(overrides.map((r) => callTool('app_update_annotation', {
      runId: r.runId, normalOverride: 'auto', deepOverride: 'auto', onlySinceLastDeep: state.onlySinceLastDeep,
    })));
    if (state.selectedRunId) {
      state.selectedRunDetail = await callTool('app_inspect_run', { runId: state.selectedRunId, onlySinceLastDeep: state.onlySinceLastDeep });
    }
    await refreshDashboard();
    showToast(`Reset ${overrides.length} overrides`, 'ok');
  } catch (err) { showBanner(`Reset failed: ${err.message}`, 'error'); }
});

el.statusBannerClose.addEventListener('click', () => el.statusBanner.classList.add('hidden'));
el.topSyncBtn.addEventListener('click', () => void runSync(false));
el.runQuickRetroBtn.addEventListener('click', () => void launchRetro('quick'));
el.runDeepRetroBtn.addEventListener('click', () => void launchRetro('deep'));
el.deepSinceLastToggle.addEventListener('change', async (e) => {
  state.onlySinceLastDeep = e.target.checked;
  try {
    if (state.selectedRunId) {
      state.selectedRunDetail = await callTool('app_inspect_run', { runId: state.selectedRunId, onlySinceLastDeep: state.onlySinceLastDeep });
    }
    await refreshDashboard();
  } catch (err) { showBanner(`Refresh failed: ${err.message}`, 'error'); }
});
el.closePromptBtn.addEventListener('click', () => el.promptPreviewBar.classList.add('hidden'));
el.copyPromptBtn.addEventListener('click', async () => { const ok = await copyText(el.promptPreviewText.value); showToast(ok ? 'Prompt copied' : 'Copy failed', ok ? 'ok' : 'error'); });

el.runsSearchInput.addEventListener('input', (e) => { state.runsView.search = e.target.value; renderAll(); });
el.runsKindSelect.addEventListener('change', (e) => { state.runsView.runKind = e.target.value; renderAll(); });
el.runsSortSelect.addEventListener('change', (e) => { state.runsView.sortBy = e.target.value; renderAll(); });
el.runsBatchOnly.addEventListener('change', (e) => { state.runsView.batchOnly = e.target.checked; renderAll(); });
el.runsListHost.addEventListener('click', (e) => {
  if (e.target.closest('.incl-col')) return;
  const row = e.target.closest('tr[data-run-id]');
  if (row?.dataset.runId) void openRunDetail(row.dataset.runId);
});
el.runsListHost.addEventListener('change', (e) => {
  const cb = e.target.closest('input[type="checkbox"][data-action]');
  if (!cb) return;
  const runId = cb.dataset.runId;
  const r = (state.dashboard?.runs || []).find((item) => item.runId === runId);
  if (!r) return;
  const nextIncluded = cb.checked;
  if (cb.dataset.action === 'toggle-normal') {
    const normalOverride = nextIncluded === Boolean(r.normalDefault) ? 'auto' : (nextIncluded ? 'include' : 'exclude');
    void updateAnnotation(runId, { normalOverride }, nextIncluded ? 'Included in Normal retro' : 'Excluded from Normal retro');
  } else if (cb.dataset.action === 'toggle-deep') {
    const deepOverride = nextIncluded === Boolean(r.deepDefault) ? 'auto' : (nextIncluded ? 'include' : 'exclude');
    void updateAnnotation(runId, { deepOverride }, nextIncluded ? 'Included in Deep retro' : 'Excluded from Deep retro');
  }
});

el.compareTodayBtn.addEventListener('click', () => { el.compareCutoffInput.value = new Date().toISOString().slice(0, 10); });
el.runCompareBtn.addEventListener('click', async () => {
  try {
    state.compareResult = await callTool('app_compare_cohorts', {
      beforeSkillVersion: el.compareBeforeSkillVersion?.value || undefined,
      afterSkillVersion: el.compareAfterSkillVersion?.value || undefined,
      beforeTag: el.compareBeforeTag.value || undefined, afterTag: el.compareAfterTag.value || undefined,
      cutoffDate: el.compareCutoffInput.value.trim() || undefined,
      allProjects: state.filters.allProjects || undefined, workflow: state.filters.workflow || undefined,
    });
    renderAll();
  } catch (err) { showBanner(`Compare failed: ${err.message}`, 'error'); }
});

(async () => {
  try {
    await app.connect();
    state.connected = true;
    state.hasMessageCap = Boolean(app.getHostCapabilities()?.message);
    applyHostContext(app.getHostContext());
    if (!state.dashboard) await refreshDashboard();
    else renderAll();
  } catch (err) { showBanner(`Skill Retro init error: ${err.message}`, 'error'); }
})();
