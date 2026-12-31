package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.CurveAxisTick
import me.fru1t.gitgood.core.ui.components.CurvePlotPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterPoint
import me.fru1t.gitgood.core.ui.components.CurveScatterStyle
import me.fru1t.gitgood.core.ui.components.PredictionCurveChart
import me.fru1t.gitgood.core.ui.components.PredictionCurveChartData
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Shared [PredictionCurveChart] plotting the `1–30` projection curve and today's completed/planned scatter points. */
@Composable
internal fun ScrimProjectionCurveCanvas(
  curvePoints: List<ScrimProjectionRowUi>,
  scatterPoints: List<ScrimScatterPointUi>,
  modifier: Modifier = Modifier,
  xUnitLabel: String = "reps",
  yUnitLabel: String = "lb",
) {
  val colors = GitGoodTheme.colors
  val parsedCurve = remember(curvePoints) {
    curvePoints
      .map { pt ->
        CurvePlotPoint(
          x = pt.reactive.coerceIn(1, 30).toFloat(),
          y = resolveNumericValue(pt.projectedAnchorValue, pt.projectedAnchorLabel).toFloat(),
        )
      }
      .sortedBy { it.x }
  }
  val parsedScatter = remember(scatterPoints) {
    scatterPoints.map { pt ->
      CurveScatterPoint(
        x = pt.reactive.coerceIn(1, 30).toFloat(),
        y = resolveNumericValue(pt.rawAnchorValue, pt.anchorLabel).toFloat(),
        style = if (pt.isCompleted) CurveScatterStyle.COMPLETED_SET else CurveScatterStyle.PLANNED_SET,
      )
    }
  }
  val xTicks = remember {
    listOf(1, 5, 10, 15, 20, 30).map { CurveAxisTick(it.toFloat(), it.toString()) }
  }
  val chartData = remember(parsedCurve, parsedScatter, xUnitLabel, yUnitLabel, xTicks) {
    PredictionCurveChartData(
      xMin = 1f,
      xMax = 30f,
      xUnitLabel = xUnitLabel,
      yUnitLabel = yUnitLabel,
      xTicks = xTicks,
      updatedCurve = parsedCurve,
      scatterPoints = parsedScatter,
    )
  }

  PredictionCurveChart(
    data = chartData,
    curveColor = colors.xp,
    modifier = modifier
      .fillMaxWidth()
      .testTag("scrim_projection_canvas"),
    chartHeight = 128.dp,
  )
}

private fun resolveNumericValue(raw: Double, label: String): Double {
  if (raw > 0.0 && raw.isFinite()) return raw
  val match = Regex("""-?\d+(\.\d+)?""").find(label)
  return match?.value?.toDoubleOrNull() ?: 0.0
}
