package me.fru1t.gitgood.core.ui.components

import androidx.compose.runtime.Immutable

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

/** Formats scalar Y-axis tick values without trailing `.0` noise for clean integer steps. */
fun formatDefaultCurveTick(value: Float): String = formatDefaultChartTick(value)

/**
 * Selects clean human-readable axis tick intervals (`1, 2, 2.5, 5, 10 × 10^n`) inside `[minVal, maxVal]`
 * closest to [targetCount].
 */
internal fun computeNiceAxisTicks(
  minVal: Float,
  maxVal: Float,
  targetCount: Int = 4,
): List<Float> = computeNiceChartTicks(minVal, maxVal, targetCount)

/** Computes padded Y-axis domain bounds and clean tick coordinates covering all curves and dots. */
internal fun computeChartYAxisLayout(
  data: PredictionCurveChartData,
  targetTickCount: Int = 4,
): ChartYAxisLayout = computeObsidianChartYAxisLayout(data.toObsidianLineChartData(), targetTickCount)

internal fun PredictionCurveChartData.toObsidianLineChartData(): ObsidianLineChartData =
  ObsidianLineChartData(
    xMin = xMin,
    xMax = xMax,
    xUnitLabel = xUnitLabel,
    yUnitLabel = yUnitLabel,
    xTicks = xTicks.map { LineChartAxisTick(it.value, it.label) },
    primaryCurve = updatedCurve.map { LineChartPoint(it.x, it.y) },
    referenceCurve = priorCurve.map { LineChartPoint(it.x, it.y) },
    scatterPoints = scatterPoints.map { pt ->
      LineChartScatterPoint(
        x = pt.x,
        y = pt.y,
        style = when (pt.style) {
          CurveScatterStyle.TODAY_HIGHLIGHT -> LineChartScatterStyle.HIGHLIGHT
          CurveScatterStyle.PRIOR_HISTORY -> LineChartScatterStyle.HOLLOW
          CurveScatterStyle.COMPLETED_SET -> LineChartScatterStyle.COMMIT
          CurveScatterStyle.PLANNED_SET -> LineChartScatterStyle.PLANNED
        },
      )
    },
    yValueFormatter = yValueFormatter,
    invertYAxis = invertYAxis,
  )
