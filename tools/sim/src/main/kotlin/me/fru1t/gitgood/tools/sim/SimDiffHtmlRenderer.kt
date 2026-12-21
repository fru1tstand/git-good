package me.fru1t.gitgood.tools.sim

import kotlinx.serialization.json.Json

/**
 * Generates a self-contained Obsidian Forge dark-themed HTML A/B diff report (`diff.html`)
 * comparing baseline `XpEconomyConfig.Default` against an override JSON config.
 */
internal object SimDiffHtmlRenderer {

  private val compactJson = Json { encodeDefaults = true }

  fun render(diff: SimDiffReport): String {
    val embedded = compactJson.encodeToString(SimDiffReport.serializer(), diff)
      .replace("</", "<\\/")

    val rows = listOf(
      Triple("Total XP", diff.baseline.totalXp.toString(), "${diff.modified.totalXp} (${fmtSignedInt(diff.deltaTotalXp)})"),
      Triple("Bucket A (Effort)", diff.baseline.bucketAXp.toString(), "${diff.modified.bucketAXp} (${fmtSignedInt(diff.deltaBucketAXp)})"),
      Triple("Bucket B (Nominal)", diff.baseline.bucketBXp.toString(), "${diff.modified.bucketBXp} (${fmtSignedInt(diff.deltaBucketBXp)})"),
      Triple("Effort Share %", "${fmt(diff.baseline.effortXpSharePct)}%", "${fmt(diff.modified.effortXpSharePct)}% (${fmtSigned(diff.deltaEffortSharePct)} pp)"),
      Triple("Lifetime Athlete Lv.", "Lv.${diff.baseline.finalLifetimeAthleteLevel}", "Lv.${diff.modified.finalLifetimeAthleteLevel} (${fmtSignedInt(diff.deltaLifetimeLevel)})"),
      Triple("Seasonal Athlete Lv.", "Lv.${diff.baseline.finalCurrentSeasonAthleteLevel}", "Lv.${diff.modified.finalCurrentSeasonAthleteLevel} (${fmtSignedInt(diff.deltaCurrentSeasonLevel)})"),
      Triple("Neglected Muscles", diff.baseline.neglectedMuscleCount.toString(), "${diff.modified.neglectedMuscleCount} (${fmtSignedInt(diff.deltaNeglectedCount)})"),
    ).joinToString("\n") { (metric, base, mod) ->
      "<tr><td>${esc(metric)}</td><td>${esc(base)}</td><td>${esc(mod)}</td></tr>"
    }

    val keysHtml = diff.overriddenKeys.joinToString(", ") { "<code>${esc(it)}</code>" }.ifEmpty { "<em>(none)</em>" }

    return """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>Git Good XpEconomyConfig A/B Diff</title>
<style>
  :root { --canvas:#0A0E14; --surface:#111822; --border:#253244; --text:#E6EDF3; --muted:#8B9BB0; --base:#8B9BB0; --mod:#38BDF8; --amber:#FBBF24; }
  * { box-sizing:border-box; }
  body { margin:0; font-family:ui-sans-serif,system-ui,sans-serif; background:var(--canvas); color:var(--text); padding:24px; }
  .wrap { max-width:1100px; margin:0 auto; }
  h1 { margin:0 0 6px; font-size:24px; }
  h2 { margin:0 0 12px; font-size:16px; }
  .sub { color:var(--muted); font-size:13px; margin-bottom:18px; }
  .card { background:var(--surface); border:1px solid var(--border); border-radius:12px; padding:16px; margin-bottom:16px; }
  table { width:100%; border-collapse:collapse; font-size:13px; }
  th, td { padding:9px 10px; border-bottom:1px solid var(--border); text-align:left; }
  th { color:var(--muted); font-size:11px; text-transform:uppercase; letter-spacing:0.06em; }
  code { background:#182230; padding:2px 6px; border-radius:4px; color:var(--mod); }
  svg { width:100%; height:240px; display:block; }
  .note { color:var(--amber); font-size:12px; }
</style>
</head>
<body>
<div class="wrap">
  <h1>XpEconomyConfig A/B Diff</h1>
  <div class="sub">Override: ${esc(diff.configOverridePath)} &middot; Keys: $keysHtml</div>
  <div class="card">
    <h2>Summary Delta</h2>
    <table><thead><tr><th>Metric</th><th>Baseline (Default)</th><th>Modified (Delta)</th></tr></thead><tbody>$rows</tbody></table>
    <p class="note">${esc(diff.note)}</p>
  </div>
  <div class="card">
    <h2>Cumulative Lifetime XP Overlay (Dashed = Baseline, Solid = Modified)</h2>
    <svg id="diff-svg" viewBox="0 0 960 240" preserveAspectRatio="none"></svg>
  </div>
</div>
<script>
const DIFF = $embedded;
const svg = document.getElementById('diff-svg');
const bPts = DIFF.baseline.levelCurve || [];
const mPts = DIFF.modified.levelCurve || [];
const n = Math.max(bPts.length, mPts.length);
if (!n) {
  svg.innerHTML = '<text x="20" y="120" fill="#8B9BB0" font-size="14">No ledger data</text>';
} else {
  const maxV = Math.max(1, ...bPts.map(p => p.cumulativeLifetimeXp), ...mPts.map(p => p.cumulativeLifetimeXp));
  const w = 960, h = 240, pad = 26;
  const toLine = (pts) => pts.map((p, i) => {
    const x = pad + (pts.length === 1 ? 0 : (i / (pts.length - 1)) * (w - pad * 2));
    const y = h - pad - (p.cumulativeLifetimeXp / maxV) * (h - pad * 2);
    return x.toFixed(1) + ',' + y.toFixed(1);
  }).join(' ');
  svg.innerHTML =
    '<line x1="'+pad+'" y1="'+(h-pad)+'" x2="'+(w-pad)+'" y2="'+(h-pad)+'" stroke="#253244" />' +
    '<polyline fill="none" stroke="#8B9BB0" stroke-width="2" stroke-dasharray="6,4" points="'+toLine(bPts)+'" />' +
    '<polyline fill="none" stroke="#38BDF8" stroke-width="2.5" points="'+toLine(mPts)+'" />' +
    '<text x="'+pad+'" y="16" fill="#8B9BB0" font-size="12">Max XP: '+maxV+'</text>';
}
</script>
</body>
</html>"""
  }

  private fun esc(s: String): String =
    s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

  private fun fmt(v: Double): String = String.format("%.2f", v)
  private fun fmtSigned(v: Double): String = String.format("%+.2f", v)
  private fun fmtSignedInt(v: Int): String = if (v >= 0) "+$v" else "$v"
}
