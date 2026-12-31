/**
 * Semantic `data-ui-target` mapping to `tools/skill-retro/` source files
 * and DOM leaf-to-parent selector chain collector for right-click feedback.
 */

export const TARGET_META = {
  'topbar': { label: 'Top Bar', sourceFile: 'tools/skill-retro/ui/template.html' },
  'sidecar-pill': { label: 'Sidecar Status Pill', sourceFile: 'tools/skill-retro/ui/main.js' },
  'feedback-toggle': { label: 'Feedback Drawer Toggle', sourceFile: 'tools/skill-retro/ui/feedback-ui.js' },
  'action-strip': { label: 'Retro Action Strip', sourceFile: 'tools/skill-retro/ui/template.html' },
  'deep-readiness-pill': { label: 'Deep Retro Readiness Counter', sourceFile: 'tools/skill-retro/ui/views.js' },
  'run-deep-retro-btn': { label: 'Run Deep Retro Button', sourceFile: 'tools/skill-retro/ui/main.js' },
  'tab-bar': { label: 'Dashboard Tabs', sourceFile: 'tools/skill-retro/ui/template.html' },
  'kpi-grid': { label: 'Overview KPI Cards', sourceFile: 'tools/skill-retro/ui/views.js' },
  'trend-chart': { label: 'Cache & Token Trend Chart', sourceFile: 'tools/skill-retro/ui/charts.js' },
  'pareto-chart': { label: 'Failure Pareto Chart', sourceFile: 'tools/skill-retro/ui/charts.js' },
  'overview-insights': { label: 'ROI & Skill/Model Scorecard', sourceFile: 'tools/skill-retro/ui/views.js' },
  'inclusion-filter-bar': { label: 'Runs & Selection Pills', sourceFile: 'tools/skill-retro/ui/views.js' },
  'runs-filter-bar': { label: 'Runs Search & Filter Bar', sourceFile: 'tools/skill-retro/ui/template.html' },
  'runs-table': { label: 'Runs & Selection Table', sourceFile: 'tools/skill-retro/ui/views.js' },
  'run-row': { label: 'Run Table Row', sourceFile: 'tools/skill-retro/ui/views.js' },
  'run-detail': { label: 'Run Tree Drilldown', sourceFile: 'tools/skill-retro/ui/detail-view.js' },
  'compare-controls': { label: 'Before/After Controls', sourceFile: 'tools/skill-retro/ui/template.html' },
  'compare-results': { label: 'Cohort Delta Comparison', sourceFile: 'tools/skill-retro/ui/charts.js' },
  'settings-panel': { label: 'Sync & Settings Panel', sourceFile: 'tools/skill-retro/ui/views.js' },
  'app-shell': { label: 'Skill Retro Shell', sourceFile: 'tools/skill-retro/ui/template.html' },
};

export function resolveTargetMeta(targetId) {
  return TARGET_META[targetId] || { label: targetId || 'Skill Retro UI', sourceFile: 'tools/skill-retro/ui/views.js' };
}

function buildSelectorHint(el, targetId) {
  if (!el) return `[data-ui-target="${targetId}"]`;
  const tag = String(el.tagName || 'div').toLowerCase();
  const idPart = el.id ? `#${el.id}` : '';
  const rowId = el.dataset?.runId ? `[data-run-id="${el.dataset.runId.slice(0, 8)}"]` : '';
  return `${tag}${idPart}[data-ui-target="${targetId}"]${rowId}`;
}

function extractTextSnippet(el) {
  const raw = String(el?.innerText || el?.textContent || '').replace(/\s+/g, ' ').trim();
  return raw.length > 80 ? `${raw.slice(0, 77)}...` : raw;
}

/**
 * Walks from clicked DOM node up to `rootEl`, collecting semantic `[data-ui-target]`
 * ancestors in leaf-to-parent order.
 */
export function collectTargetChain(startEl, rootEl) {
  const chain = [];
  const seen = new Set();
  let cur = startEl?.nodeType === 1 ? startEl : startEl?.parentElement || null;

  while (cur) {
    const targetEl = cur.closest?.('[data-ui-target]');
    if (!targetEl) break;
    const targetId = targetEl.dataset?.uiTarget || 'app-shell';
    if (!seen.has(targetId)) {
      seen.add(targetId);
      const meta = resolveTargetMeta(targetId);
      chain.push({
        targetId,
        label: meta.label,
        sourceFile: meta.sourceFile,
        element: targetEl,
        selector: buildSelectorHint(targetEl, targetId),
        textSnippet: extractTextSnippet(targetEl),
      });
    }
    if (targetEl === rootEl || !targetEl.parentElement) break;
    cur = targetEl.parentElement;
  }

  if (chain.length === 0 && rootEl) {
    const meta = resolveTargetMeta('app-shell');
    chain.push({
      targetId: 'app-shell',
      label: meta.label,
      sourceFile: meta.sourceFile,
      element: rootEl,
      selector: '#appShell[data-ui-target="app-shell"]',
      textSnippet: '',
    });
  }
  return chain;
}
