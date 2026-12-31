package me.fru1t.gitgood.core.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared prediction & calibration curve chart rendered in Obsidian Forge styling with dynamic
 * Y-axis ticks, unit badges, faded dashed gridlines, optional dashed prior curve, solid updated
 * curve with vertical gradient fill, and layered scatter points.
 */
@Composable
fun PredictionCurveChart(
  data: PredictionCurveChartData,
  curveColor: Color,
  modifier: Modifier = Modifier,
  chartHeight: Dp = 128.dp,
) {
  val chartData = remember(data) { data.toObsidianLineChartData() }
  ObsidianLineChart(
    data = chartData,
    primaryColor = curveColor,
    modifier = modifier,
    chartHeight = chartHeight,
  )
}
