/**
 * Pure vanilla-JS formatters & inline SVG chart renderers for Skill Retro.
 * Zero external dependencies — CSP-compliant for isolated MCP App iframes.
 */

export function escapeHtml(str) {
  return String(str ?? '')
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

export function formatTokens(n) {
  const val = Number(n || 0);
  if (val >= 1_000_000) return `${(val / 1_000_000).toFixed(2)}M`;
  if (val >= 1_000) return `${(val / 1_000).toFixed(1)}k`;
  return String(Math.round(val));
}

export function formatDuration(sec) {
  const s = Math.max(0, Math.round(Number(sec || 0)));
  if (s < 60) return `${s}s`;
  const m = Math.floor(s / 60);
  const rem = s % 60;
  if (m < 60) return rem > 0 ? `${m}m ${rem}s` : `${m}m`;
  const h = Math.floor(m / 60);
  return `${h}h ${m % 60}m`;
}

export function formatPct(v) {
  if (v == null || Number.isNaN(Number(v))) return '—';
  return `${Number(v).toFixed(1)}%`;
}

export function formatCost(v, unit = '$') {
  if (v == null || Number.isNaN(Number(v))) return '—';
  return `${unit}${Number(v).toFixed(2)}`;
}

export function formatShortDate(iso) {
  if (!iso) return '—';
  const s = String(iso);
  return s.length >= 10 ? s.slice(0, 10) : s;
}

/**
 * Dual-series SVG: Uncached Input Token bars + Cache Hit % trend line per conversation (max 100).
 */
export function renderTrendChart(points = []) {
  if (!Array.isArray(points) || points.length === 0) {
    return '<div class="chart-empty">No eligible conversations in active scope. Run Sync to populate.</div>';
  }

  const items = points.slice(-100);
  const n = items.length;
  const W = 580;
  const H = 195;
  const padL = 44;
  const padR = 40;
  const padT = 18;
  const padB = 34;
  const plotW = W - padL - padR;
  const plotH = H - padT - padB;
  const maxTokens = Math.max(1, ...items.map((b) => Number(b.uncachedInputTokens || 0)));
  const stepX = plotW / n;
  const barW = Math.max(1.8, Math.min(26, stepX * (n > 40 ? 0.72 : 0.58)));
  const barRx = barW >= 6 ? 3 : barW >= 3 ? 1.5 : 0.6;
  const dotR = n <= 20 ? 3.2 : n <= 50 ? 2.2 : 1.5;
  const strokeW = n <= 30 ? 2.2 : n <= 65 ? 1.7 : 1.3;

  const gridLines = [0, 25, 50, 75, 100].map((pct) => {
    const y = padT + plotH - (pct / 100) * plotH;
    return `
      <line x1="${padL}" y1="${y.toFixed(1)}" x2="${W - padR}" y2="${y.toFixed(1)}" stroke="currentColor" stroke-opacity="0.1" />
      <text x="${W - padR + 5}" y="${(y + 3).toFixed(1)}" font-size="9" fill="currentColor" fill-opacity="0.55">${pct}%</text>`;
  }).join('');

  const bars = [];
  const pts = [];
  const hitRects = [];

  items.forEach((b, idx) => {
    const cx = padL + stepX * idx + stepX / 2;
    const tok = Number(b.uncachedInputTokens || 0);
    const barH = (tok / maxTokens) * plotH;
    const bx = cx - barW / 2;
    const by = padT + plotH - barH;
    const cachePct = Math.max(0, Math.min(100, Number(b.cacheHitPct || 0)));
    const py = padT + plotH - (cachePct / 100) * plotH;
    const shortId = String(b.runId || '').slice(0, 8);
    const rawTip = b.runId || !b.label
      ? `#${idx + 1} · ${b.title || `Run ${shortId}`} (${shortId}) · ${formatShortDate(b.startedAt)} · ${Number(b.agentCount || 1)} conv${Number(b.agentCount || 1) === 1 ? '' : 's'} | Cache ${formatPct(cachePct)} | Uncached ${formatTokens(tok)}`
      : `${b.label}: ${b.runs || 0} runs | Cache ${formatPct(cachePct)} | Uncached ${formatTokens(tok)}`;

    bars.push(`<rect x="${bx.toFixed(1)}" y="${by.toFixed(1)}" width="${barW.toFixed(1)}" height="${Math.max(1, barH).toFixed(1)}" rx="${barRx}" fill="#38bdf8" fill-opacity="0.35" stroke="#38bdf8" stroke-opacity="0.7" />`);
    pts.push({ x: cx, y: py });
    hitRects.push(`<rect x="${(padL + stepX * idx).toFixed(1)}" y="${padT}" width="${stepX.toFixed(1)}" height="${plotH}" fill="transparent"><title>${escapeHtml(rawTip)}</title></rect>`);
  });

  const tickCount = Math.min(6, n);
  const candidates = n === 1 ? [0] : [...new Set(Array.from({ length: tickCount }, (_, k) => Math.round((k * (n - 1)) / (tickCount - 1))))];
  const keptTicks = [0];
  let lastX = padL + stepX / 2;
  const finalX = padL + stepX * (n - 1) + stepX / 2;
  for (const idx of candidates) {
    if (idx === 0 || idx === n - 1) continue;
    const x = padL + stepX * idx + stepX / 2;
    if (x - lastX >= 52 && finalX - x >= 52) {
      keptTicks.push(idx);
      lastX = x;
    }
  }
  if (n > 1) keptTicks.push(n - 1);

  const xLabels = keptTicks.map((idx) => {
    const cx = padL + stepX * idx + stepX / 2;
    const item = items[idx];
    let lbl = `#${idx + 1}`;
    if (item.label && !item.runId) lbl = String(item.label).slice(-5);
    else if ((idx === 0 || idx === n - 1) && item.startedAt) lbl = `#${idx + 1} · ${String(item.startedAt).slice(5, 10)}`;
    return `<text x="${cx.toFixed(1)}" y="${H - 10}" text-anchor="middle" font-size="9" fill="currentColor" fill-opacity="0.65">${escapeHtml(lbl)}</text>`;
  }).join('');

  const pathD = pts.map((p, i) => `${i === 0 ? 'M' : 'L'}${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
  const dots = pts.map((p) => `<circle cx="${p.x.toFixed(1)}" cy="${p.y.toFixed(1)}" r="${dotR}" fill="#22c55e" stroke="#0b0e14" stroke-width="${dotR >= 2.5 ? 1.2 : 0.7}" />`).join('');

  return `
    <svg viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Cache hit percentage and uncached tokens trend">
      ${gridLines}
      <text x="${padL - 5}" y="${padT + 8}" text-anchor="end" font-size="9" fill="#38bdf8">${formatTokens(maxTokens)}</text>
      <text x="${padL - 5}" y="${padT + plotH}" text-anchor="end" font-size="9" fill="currentColor" fill-opacity="0.55">0</text>
      ${bars.join('')}
      <path d="${pathD}" fill="none" stroke="#22c55e" stroke-width="${strokeW}" stroke-linejoin="round" />
      ${dots}
      ${xLabels}
      ${hitRects.join('')}
    </svg>
    <div class="toolbar-group tiny muted" style="margin-top:4px">
      <span><strong style="color:#22c55e">●</strong> Cache Hit % (right)</span>
      <span><strong style="color:#38bdf8">■</strong> Uncached Input (left)</span>
      <span style="margin-left:auto">X-axis: oldest → newest (${n} conv${n === 1 ? '' : 's'})</span>
    </div>`;
}

/**
 * Horizontal Pareto bar chart for failure categories.
 */
export function renderParetoChart(failurePareto = []) {
  if (!Array.isArray(failurePareto) || failurePareto.length === 0) {
    return '<div class="chart-empty">Zero recorded tool/command failures in active scope.</div>';
  }

  const items = failurePareto.slice(0, 7);
  const rowH = 26;
  const W = 540;
  const H = items.length * rowH + 12;
  const labelW = 135;
  const barMaxW = W - labelW - 90;
  const maxCount = Math.max(1, ...items.map((f) => Number(f.count || 0)));

  const rows = items.map((f, idx) => {
    const y = 8 + idx * rowH;
    const count = Number(f.count || 0);
    const barW = Math.max(4, (count / maxCount) * barMaxW);
    const color = f.category === 'sandbox_denied' || f.category === 'api_error' || f.category === 'hook_denied' ? '#f59e0b' : '#ef4444';
    const sig = f.sampleSignature ? `\nSample: ${f.sampleSignature}` : '';
    const tip = `${f.category}: ${count} (${formatPct(f.pct)})${sig}`;
    return `
      <g>
        <title>${escapeHtml(tip)}</title>
        <text x="${labelW - 8}" y="${y + 13}" text-anchor="end" font-size="10.5" fill="currentColor" font-family="ui-monospace, monospace">${escapeHtml(f.category)}</text>
        <rect x="${labelW}" y="${y + 3}" width="${barW.toFixed(1)}" height="14" rx="4" fill="${color}" fill-opacity="0.75" />
        <text x="${(labelW + barW + 6).toFixed(1)}" y="${y + 13}" font-size="10" fill="currentColor" fill-opacity="0.85" class="tabular">${count} (${formatPct(f.pct)})</text>
      </g>`;
  }).join('');

  return `<svg viewBox="0 0 ${W} ${H}" width="100%" role="img" aria-label="Failure mode Pareto chart">${rows}</svg>`;
}

/**
 * Renders color-coded delta rows for Before/After comparison.
 */
export function renderDeltaBars(compare) {
  if (!compare || !compare.before || !compare.after || !compare.deltas) {
    return '<div class="chart-empty">Select Before/After tags or a Cutoff Date and click Compare Cohorts.</div>';
  }
  const b = compare.before;
  const a = compare.after;
  const d = compare.deltas;

  const metrics = [
    { label: 'Cache Hit %', before: formatPct(b.cacheHitPct), after: formatPct(a.cacheHitPct), delta: d.cacheHitPct, suffix: ' pp', higherBetter: true },
    { label: 'Avg Uncached Tokens', before: formatTokens(b.avgUncachedTokens), after: formatTokens(a.avgUncachedTokens), delta: d.avgUncachedTokensPct, suffix: '%', higherBetter: false },
    { label: 'Avg Active Time', before: formatDuration(b.avgActiveSec), after: formatDuration(a.avgActiveSec), delta: d.avgActiveSecPct, suffix: '%', higherBetter: false },
    { label: 'Avg Non-Cold Spikes', before: Number(b.avgSpikes ?? 0).toFixed(1), after: Number(a.avgSpikes ?? 0).toFixed(1), delta: d.avgSpikes, suffix: '', higherBetter: false },
    { label: 'Avg Failures', before: Number(b.avgFailures ?? 0).toFixed(1), after: Number(a.avgFailures ?? 0).toFixed(1), delta: d.avgFailures, suffix: '', higherBetter: false },
    { label: 'Avg Spurious Wakeups', before: Number(b.avgWakeups ?? 0).toFixed(1), after: Number(a.avgWakeups ?? 0).toFixed(1), delta: d.avgWakeups, suffix: '', higherBetter: false },
    { label: 'Avg Fix Rounds', before: Number(b.avgFixRounds ?? 0).toFixed(1), after: Number(a.avgFixRounds ?? 0).toFixed(1), delta: d.avgFixRounds, suffix: '', higherBetter: false },
    { label: 'Tokens / Comment', before: b.avgTokensPerComment != null ? formatTokens(b.avgTokensPerComment) : '—', after: a.avgTokensPerComment != null ? formatTokens(a.avgTokensPerComment) : '—', delta: d.avgTokensPerCommentPct, suffix: '%', higherBetter: false },
  ];

  return metrics.map((m) => {
    const val = m.delta == null || Number.isNaN(Number(m.delta)) ? null : Number(m.delta);
    const isGood = val === null ? null : val === 0 ? null : (m.higherBetter ? val > 0 : val < 0);
    const badgeCls = isGood === true ? 'badge-pass' : isGood === false ? 'badge-fail' : '';
    const sign = val > 0 ? '+' : '';
    const deltaStr = val == null ? '—' : `${sign}${val.toFixed(1)}${m.suffix}`;
    return `
      <div class="delta-row">
        <strong>${escapeHtml(m.label)}</strong>
        <span class="mono tabular muted">${escapeHtml(m.before)}</span>
        <span class="mono tabular">${escapeHtml(m.after)}</span>
        <span><span class="badge ${badgeCls} tabular">${escapeHtml(deltaStr)}</span></span>
      </div>`;
  }).join('');
}

export async function copyText(text) {
  const value = String(text ?? '');
  if (!value) return false;
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
      return true;
    }
  } catch { /* fallback below */ }
  try {
    const ta = document.createElement('textarea');
    ta.value = value;
    ta.setAttribute('readonly', '');
    ta.style.cssText = 'position:fixed;left:-9999px;top:0;opacity:0';
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(ta);
    return Boolean(ok);
  } catch {
    return false;
  }
}

export function filterAndSortRuns(list = [], runsView = {}) {
  const q = String(runsView.search || '').trim().toLowerCase();
  const inclusion = runsView.inclusionFilter || 'all';
  const kind = runsView.runKind || '';

  const filtered = list.filter((r) => {
    if ((inclusion === 'normal' || inclusion === 'next') && !r.normalIncluded) return false;
    if (inclusion === 'deep' && !r.deepIncluded) return false;
    if ((inclusion === 'unselected' || inclusion === 'excluded-done') && (r.normalIncluded || r.deepIncluded)) return false;
    if (kind && r.runKind !== kind) return false;
    if (runsView.batchOnly && !r.batchId && r.runKind !== 'swarm-feedback') return false;
    if (!q) return true;
    const hay = `${r.title || ''} ${r.runId} ${r.workflow || ''} ${r.runKind || ''} ${r.skillVersion ? `sv:${r.skillVersion}` : ''} ${r.normalReason || ''} ${r.deepReason || ''} ${(r.tags || []).join(' ')} ${(r.batchSummary?.routes || []).join(' ')}`.toLowerCase();
    return hay.includes(q);
  });

  const key = runsView.sortBy || 'startedAt';
  filtered.sort((a, b) => {
    if (key === 'startedAt') return String(b.startedAt || '').localeCompare(String(a.startedAt || ''));
    if (key === 'cacheHitPct') return Number(a.cacheHitPct ?? 100) - Number(b.cacheHitPct ?? 100);
    return Number(b[key] ?? 0) - Number(a[key] ?? 0);
  });
  return filtered;
}

export function computeSinceIso(win) {
  const days = win === '7d' ? 7 : win === '30d' ? 30 : win === '90d' ? 90 : 0;
  return days ? new Date(Date.now() - days * 86_400_000).toISOString() : undefined;
}

export function extractPayload(res) {
  if (!res) return null;
  if (res.structuredContent && typeof res.structuredContent === 'object') return res.structuredContent;
  const txt = res.content?.find((c) => c.type === 'text')?.text;
  if (txt && txt.trim().startsWith('{')) {
    try { return JSON.parse(txt); } catch { return null; }
  }
  return null;
}
