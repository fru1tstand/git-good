package me.fru1t.gitgood.tools.sim

import kotlinx.serialization.json.Json
import kotlin.math.max

/**
 * Generates a self-contained Obsidian Forge dark-themed HTML report (`report.html`)
 * with inline CSS, inline SVG charts, and lightweight vanilla JS (zero external CDN requests).
 */
internal object SimHtmlReportRenderer {

  private val compactJson = Json { encodeDefaults = true }

  fun render(summary: SimReplaySummary): String {
    val embeddedData = compactJson.encodeToString(SimReplaySummary.serializer(), summary)
      .replace("</", "<\\/")

    val tierRows = summary.predictionByTier.joinToString("\n") { b ->
      "<tr><td>${esc(b.label)}</td><td>${b.count}</td><td>${fmtOpt(b.anchorMaeKg)} kg</td>" +
        "<td>${fmtOptSigned(b.anchorBiasKg)} kg</td><td>${fmtOpt(b.reactiveMae)}</td></tr>"
    }
    val repRows = summary.predictionByRepRange.joinToString("\n") { b ->
      "<tr><td>${esc(b.label)}</td><td>${b.count}</td><td>${fmtOpt(b.anchorMaeKg)} kg</td>" +
        "<td>${fmtOptSigned(b.anchorBiasKg)} kg</td><td>${fmtOpt(b.reactiveMae)}</td></tr>"
    }
    val muscleRows = summary.muscleStatusSnapshot.joinToString("\n") { m ->
      val badgeClass = when {
        m.isColdStart -> "badge-cold"
        m.neglectState == "NEGLECTED" -> "badge-neg"
        m.neglectState == "WARNING" -> "badge-warn"
        else -> "badge-ok"
      }
      val statusLabel = if (m.isColdStart) "COLD (${m.coldStartSessions}/6)" else m.neglectState
      "<tr><td>${esc(m.muscleId)}</td><td>Lv.${m.lifetimeLevel}</td><td>${fmt(m.capacity42d)}</td>" +
        "<td>${fmt(m.acute7d)}</td><td>${fmt(m.freshness)}</td><td>${fmt(m.neglectRatio)}</td>" +
        "<td><span class='badge $badgeClass'>${esc(statusLabel)}</span></td></tr>"
    }
    val calibRows = summary.calibrationDrift.take(20).joinToString("\n") { d ->
      "<tr><td>${esc(d.canonicalName)}</td><td>${d.sessionCount}</td><td>${fmt(d.ke)}</td>" +
        "<td>${fmtSigned(d.deltaKeFromDefault)}</td><td>${fmt(d.meanSem)}</td><td>${fmt(d.maxSemDeviation)}</td></tr>"
    }

    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Git Good Simulation Report</title>
<style>
  :root {
    --canvas: #0A0E14;
    --surface: #111822;
    --surface-hi: #182230;
    --border: #253244;
    --text: #E6EDF3;
    --muted: #8B9BB0;
    --accent: #38BDF8;
    --emerald: #34D399;
    --amber: #FBBF24;
    --rose: #FB7185;
  }
  * { box-sizing: border-box; }
  body { margin: 0; font-family: ui-sans-serif, system-ui, -apple-system, sans-serif; background: var(--canvas); color: var(--text); padding: 24px; line-height: 1.45; }
  .wrap { max-width: 1180px; margin: 0 auto; }
  h1 { font-size: 24px; margin: 0 0 6px; letter-spacing: -0.02em; }
  h2 { font-size: 16px; margin: 0 0 12px; color: var(--text); }
  .sub { color: var(--muted); font-size: 13px; margin-bottom: 20px; }
  .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(190px, 1fr)); gap: 12px; margin-bottom: 20px; }
  .card { background: var(--surface); border: 1px solid var(--border); border-radius: 12px; padding: 16px; margin-bottom: 16px; }
  .kpi-label { font-size: 11px; text-transform: uppercase; letter-spacing: 0.08em; color: var(--muted); }
  .kpi-val { font-size: 24px; font-weight: 700; margin-top: 4px; color: var(--text); }
  .kpi-sub { font-size: 12px; color: var(--accent); margin-top: 2px; }
  .two-col { display: grid; grid-template-columns: repeat(auto-fit, minmax(360px, 1fr)); gap: 16px; }
  table { width: 100%; border-collapse: collapse; font-size: 13px; }
  th, td { padding: 8px 10px; border-bottom: 1px solid var(--border); text-align: left; }
  th { color: var(--muted); font-weight: 600; font-size: 11px; text-transform: uppercase; letter-spacing: 0.05em; }
  .bar-track { background: var(--surface-hi); height: 14px; border-radius: 999px; overflow: hidden; display: flex; margin: 10px 0 6px; }
  .bar-a { background: var(--accent); height: 100%; }
  .bar-b { background: var(--amber); height: 100%; }
  .badge { padding: 2px 8px; border-radius: 999px; font-size: 11px; font-weight: 600; }
  .badge-ok { background: rgba(52,211,153,0.16); color: var(--emerald); }
  .badge-warn { background: rgba(251,191,36,0.16); color: var(--amber); }
  .badge-neg { background: rgba(251,113,133,0.16); color: var(--rose); }
  .badge-cold { background: rgba(56,189,248,0.16); color: var(--accent); }
  svg { width: 100%; height: 220px; display: block; }
  .legend { display: flex; gap: 16px; font-size: 12px; color: var(--muted); }
  .dot { display: inline-block; width: 9px; height: 9px; border-radius: 50%; margin-right: 6px; }
  .controls { display: flex; gap: 8px; margin-bottom: 10px; }
  button { background: var(--surface-hi); color: var(--text); border: 1px solid var(--border); border-radius: 8px; padding: 5px 12px; cursor: pointer; font-size: 12px; }
  button.active { border-color: var(--accent); color: var(--accent); }
</style>
</head>
<body>
<div class="wrap">
  <h1>Git Good Simulation Report</h1>
  <div class="sub">${esc(summary.sourceFormat)} &middot; ${esc(summary.dateRangeStart ?: "n/a")} to ${esc(summary.dateRangeEnd ?: "n/a")} &middot; ${summary.totalWorkoutDays} workout days &middot; ${summary.totalBodyweightEntries} bodyweight entries (${summary.ignoredNonBodyweightRows} non-BW rows ignored)</div>

  <div class="grid">
    <div class="card"><div class="kpi-label">Total XP</div><div class="kpi-val">${summary.totalXp}</div><div class="kpi-sub">Lifetime Lv.${summary.finalLifetimeAthleteLevel} &middot; ${esc(summary.currentSeasonId)} Lv.${summary.finalCurrentSeasonAthleteLevel}</div></div>
    <div class="card"><div class="kpi-label">Effort vs Nominal</div><div class="kpi-val">${fmt(summary.effortXpSharePct)}% / ${fmt(summary.nominalXpSharePct)}%</div><div class="kpi-sub">A: ${summary.bucketAXp} &middot; B: ${summary.bucketBXp}</div></div>
    <div class="card"><div class="kpi-label">Anchor Prediction MAE</div><div class="kpi-val">${fmtOpt(summary.overallAnchorMaeKg)} kg</div><div class="kpi-sub">Bias: ${fmtOptSigned(summary.overallAnchorBiasKg)} kg &middot; Rep MAE: ${fmtOpt(summary.overallReactiveMae)}</div></div>
    <div class="card"><div class="kpi-label">Volume &amp; PRs</div><div class="kpi-val">${summary.totalWorkingSets}</div><div class="kpi-sub">${summary.totalWarmupSets} warmup &middot; ${summary.totalPrSets} PRs &middot; ${summary.totalAutoFailureSets} auto-[F]</div></div>
  </div>

  <div class="card">
    <h2>XP Split (Bucket A Effort vs Bucket B Nominal)</h2>
    <div class="bar-track">
      <div class="bar-a" style="width:${fmt(summary.effortXpSharePct)}%"></div>
      <div class="bar-b" style="width:${fmt(summary.nominalXpSharePct)}%"></div>
    </div>
    <div class="legend">
      <span><span class="dot" style="background:var(--accent)"></span>Bucket A Effort: ${summary.bucketAXp} XP (${fmt(summary.effortXpSharePct)}%)</span>
      <span><span class="dot" style="background:var(--amber)"></span>Bucket B Nominal: ${summary.bucketBXp} XP (${fmt(summary.nominalXpSharePct)}%)</span>
    </div>
  </div>

  <div class="card">
    <h2>Level &amp; Cumulative XP Curve</h2>
    <div class="controls">
      <button id="btn-xp" class="active" onclick="drawCurve('xp')">Cumulative Lifetime XP</button>
      <button id="btn-lvl" onclick="drawCurve('lvl')">Lifetime Athlete Level</button>
      <button id="btn-slvl" onclick="drawCurve('slvl')">Seasonal Athlete Level</button>
    </div>
    <svg id="curve-svg" viewBox="0 0 960 220" preserveAspectRatio="none"></svg>
  </div>

  <div class="two-col">
    <div class="card">
      <h2>Prediction Error by Tier</h2>
      <table><thead><tr><th>Tier</th><th>n</th><th>Anchor MAE</th><th>Bias</th><th>Rep MAE</th></tr></thead><tbody>$tierRows</tbody></table>
    </div>
    <div class="card">
      <h2>Prediction Error by Rep Range</h2>
      <table><thead><tr><th>Range</th><th>n</th><th>Anchor MAE</th><th>Bias</th><th>Rep MAE</th></tr></thead><tbody>$repRows</tbody></table>
    </div>
  </div>

  <div class="card">
    <h2>Muscle Status Snapshot (${summary.coldStartExitedCount}/9 Exited Cold Start &middot; ${summary.warningMuscleCount} Warning &middot; ${summary.neglectedMuscleCount} Neglected)</h2>
    <table><thead><tr><th>Muscle</th><th>Level</th><th>Cap 42d</th><th>Acute 7d</th><th>Freshness</th><th>Neglect Ratio</th><th>Status</th></tr></thead><tbody>$muscleRows</tbody></table>
  </div>

  <div class="card">
    <h2>Top Calibration Drift (Top 20 Tuples by Session Count)</h2>
    <table><thead><tr><th>Exercise</th><th>Sessions</th><th>k_e</th><th>Delta vs 0.14</th><th>Mean s_em</th><th>Max Dev</th></tr></thead><tbody>$calibRows</tbody></table>
  </div>
</div>
<script>
const SIM = $embeddedData;
function drawCurve(mode) {
  ['xp','lvl','slvl'].forEach(k => document.getElementById('btn-'+k).classList.toggle('active', k === mode));
  const svg = document.getElementById('curve-svg');
  const pts = SIM.levelCurve || [];
  if (!pts.length) { svg.innerHTML = '<text x="20" y="110" fill="#8B9BB0" font-size="14">No ledger data</text>'; return; }
  const vals = pts.map(p => mode === 'xp' ? p.cumulativeLifetimeXp : mode === 'lvl' ? p.lifetimeAthleteLevel : p.seasonalAthleteLevel);
  const maxV = Math.max(1, ...vals);
  const w = 960, h = 220, pad = 24;
  const coords = vals.map((v, i) => {
    const x = pad + (pts.length === 1 ? 0 : (i / (pts.length - 1)) * (w - pad * 2));
    const y = h - pad - (v / maxV) * (h - pad * 2);
    return x.toFixed(1) + ',' + y.toFixed(1);
  });
  const stroke = mode === 'xp' ? '#38BDF8' : mode === 'lvl' ? '#34D399' : '#FBBF24';
  const area = pad + ',' + (h - pad) + ' ' + coords.join(' ') + ' ' + (w - pad) + ',' + (h - pad);
  svg.innerHTML =
    '<line x1="'+pad+'" y1="'+(h-pad)+'" x2="'+(w-pad)+'" y2="'+(h-pad)+'" stroke="#253244" />' +
    '<polygon points="'+area+'" fill="'+stroke+'" fill-opacity="0.14" />' +
    '<polyline fill="none" stroke="'+stroke+'" stroke-width="2.5" points="'+coords.join(' ')+'" />' +
    '<text x="'+pad+'" y="16" fill="#8B9BB0" font-size="12">Max: '+maxV+'</text>' +
    '<text x="'+pad+'" y="'+(h-6)+'" fill="#8B9BB0" font-size="11">'+pts[0].date+'</text>' +
    '<text x="'+(w-pad-80)+'" y="'+(h-6)+'" fill="#8B9BB0" font-size="11">'+pts[pts.length-1].date+'</text>';
}
drawCurve('xp');
</script>
</body>
</html>"""
  }

  private fun esc(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

  private fun fmt(v: Double): String = String.format("%.2f", max(0.0, v))
  private fun fmtSigned(v: Double): String = String.format("%+.2f", v)
  private fun fmtOpt(v: Double?): String = v?.let { String.format("%.2f", it) } ?: "n/a"
  private fun fmtOptSigned(v: Double?): String = v?.let { String.format("%+.2f", it) } ?: "n/a"
}
