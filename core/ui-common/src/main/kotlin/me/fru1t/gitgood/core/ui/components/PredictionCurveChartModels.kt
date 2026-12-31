package me.fru1t.gitgood.core.ui.components

import androidx.compose.runtime.Immutable
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

/** Continuous coordinate on a rendered prediction or baseline curve. */
@Immutable
data class CurvePlotPoint(
  val x: Float,
  val y: Float,
)

/** Individual session set marker overlaid on [PredictionCurveChart]. */
@Immutable
data class CurveScatterPoint(
  val x: Float,
  val y: Float,
  val style: CurveScatterStyle,
)

/** Visual semantics for scatter dots rendered on top of [PredictionCurveChart]. */
enum class CurveScatterStyle {
  /** Gold fill with dark canvas outline for today's working sets on Debrief. */
  TODAY_HIGHLIGHT,

  /** Hollow slate ring for prior-session working sets on Debrief. */
  PRIOR_HISTORY,

  /** Commit green fill with dark canvas outline for completed sets in Exercise Scrim. */
  COMPLETED_SET,

  /** Legendary amber fill with dark canvas outline for remaining planned sets in Exercise Scrim. */
  PLANNED_SET,
}

/** Explicit X-axis tick coordinate and label rendered along the bottom axis. */
@Immutable
data class CurveAxisTick(
  val value: Float,
  val label: String,
)

/**
 * UI-ready render payload for [PredictionCurveChart], decoupling charting mechanics from domain
 * units and measurement profiles.
 */
@Immutable
data class PredictionCurveChartData(
  val xMin: Float,
  val xMax: Float,
  val xUnitLabel: String,
  val yUnitLabel: String,
  val xTicks: List<CurveAxisTick>,
  val updatedCurve: List<CurvePlotPoint>,
  val priorCurve: List<CurvePlotPoint> = emptyList(),
  val scatterPoints: List<CurveScatterPoint> = emptyList(),
  val yValueFormatter: (Float) -> String = ::formatDefaultCurveTick,
  val invertYAxis: Boolean = false,
)

internal data class ChartYAxisLayout(
  val yMin: Float,
  val yMax: Float,
  val ticks: List<Float>,
)

/** Formats scalar Y-axis tick values without trailing `.0` noise for clean integer steps. */
fun formatDefaultCurveTick(value: Float): String {
  if (!value.isFinite()) return "0"
  val normalized = if (abs(value) < 1e-5f) 0f else value
  if (abs(normalized - normalized.roundToInt()) < 0.005f) {
    return normalized.roundToInt().toString()
  }
  val tenths = normalized * 10f
  if (abs(tenths - tenths.roundToInt()) < 0.05f) {
    return String.format(Locale.US, "%.1f", normalized)
  }
  return String.format(Locale.US, "%.2f", normalized).trimEnd('0').trimEnd('.')
}

/**
 * Selects clean human-readable axis tick intervals (`1, 2, 2.5, 5, 10 × 10^n`) inside `[minVal, maxVal]`
 * closest to [targetCount].
 */
internal fun computeNiceAxisTicks(
  minVal: Float,
  maxVal: Float,
  targetCount: Int = 4,
): List<Float> {
  if (!minVal.isFinite() || !maxVal.isFinite()) return listOf(0f, 50f, 100f)
  val lo = minOf(minVal, maxVal)
  val hi = maxOf(minVal, maxVal)
  val range = hi - lo
  if (range < 1e-4f) {
    val center = if (abs(lo) < 1e-5f) 0f else lo
    return listOf(center)
  }

  val clampedTarget = targetCount.coerceIn(2, 8)
  val desiredIntervals = (clampedTarget - 1).coerceAtLeast(1)
  val roughStep = (range / desiredIntervals).toDouble()
  val magnitude = 10.0.pow(floor(log10(roughStep)))
  val candidateMultipliers = listOf(0.5, 1.0, 2.0, 2.5, 5.0, 10.0, 20.0)

  var bestTicks: List<Float>? = null
  var bestScore = Double.MAX_VALUE

  for (multiplier in candidateMultipliers) {
    val step = multiplier * magnitude
    if (step <= 0.0 || !step.isFinite()) continue
    val firstIndex = ceil((lo / step) - 1e-6).toInt()
    val lastIndex = floor((hi / step) + 1e-6).toInt()
    val count = lastIndex - firstIndex + 1
    if (count < 2 || count > 8) continue

    val countDelta = abs(count - clampedTarget).toDouble()
    val rangePenalty = if (count < 3) 0.6 else 0.0
    val score = countDelta + rangePenalty + step * 1e-9
    if (score < bestScore) {
      bestScore = score
      bestTicks = (firstIndex..lastIndex).map { idx ->
        val raw = (idx * step).toFloat()
        if (abs(raw) < 1e-5f) 0f else raw
      }
    }
  }

  if (bestTicks != null) return bestTicks

  val fallbackStep = range / desiredIntervals
  return (0..desiredIntervals).map { i ->
    val raw = lo + i * fallbackStep
    if (abs(raw) < 1e-5f) 0f else raw
  }
}

/** Computes padded Y-axis domain bounds and clean tick coordinates covering all curves and dots. */
internal fun computeChartYAxisLayout(
  data: PredictionCurveChartData,
  targetTickCount: Int = 4,
): ChartYAxisLayout {
  val allY = buildList {
    data.updatedCurve.forEach { if (it.y.isFinite()) add(it.y) }
    data.priorCurve.forEach { if (it.y.isFinite()) add(it.y) }
    data.scatterPoints.forEach { if (it.y.isFinite()) add(it.y) }
  }
  if (allY.isEmpty()) {
    return ChartYAxisLayout(
      yMin = 0f,
      yMax = 100f,
      ticks = listOf(0f, 25f, 50f, 75f, 100f),
    )
  }

  val rawMin = allY.min()
  val rawMax = allY.max()
  val span = rawMax - rawMin
  val (yLo, yHi) = if (span < 1e-4f) {
    if (abs(rawMax) < 1e-4f) {
      0f to 10f
    } else {
      val pad = (abs(rawMax) * 0.18f).coerceAtLeast(2f)
      val lo = if (rawMin >= 0f) (rawMin - pad).coerceAtLeast(0f) else rawMin - pad
      lo to (rawMax + pad)
    }
  } else {
    val lo = if (rawMin >= 0f) (rawMin - span * 0.12f).coerceAtLeast(0f) else rawMin - span * 0.12f
    lo to (rawMax + span * 0.12f)
  }

  val ticks = computeNiceAxisTicks(yLo, yHi, targetCount = targetTickCount)
  val finalMin = minOf(yLo, ticks.firstOrNull() ?: yLo)
  val finalMax = maxOf(yHi, ticks.lastOrNull() ?: yHi)
  return ChartYAxisLayout(
    yMin = finalMin,
    yMax = if (finalMax > finalMin) finalMax else finalMin + 1f,
    ticks = ticks,
  )
}
