package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared Obsidian Forge line chart supporting continuous primary curves with optional vertical area
 * fill, dashed reference curves, dynamic nice Y-axis ticks, X-axis collision-guarded ticks, unit
 * badges, and layered scatter points.
 */
@Composable
fun ObsidianLineChart(
  data: ObsidianLineChartData,
  primaryColor: Color,
  modifier: Modifier = Modifier,
  chartHeight: Dp = 128.dp,
  referenceColor: Color = GitGoodTheme.colors.inkMuted.copy(alpha = 0.78f),
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val textMeasurer = rememberTextMeasurer()

  val yLayout = remember(data) { computeObsidianChartYAxisLayout(data) }
  val yTickLabels = remember(yLayout, data.yValueFormatter) {
    yLayout.ticks.map { tick -> tick to data.yValueFormatter(tick) }
  }

  val tickStyle = typography.monoMicro.copy(color = colors.inkMuted)
  val unitStyle = typography.micro.copy(color = colors.inkSecondary)

  val yUnitMeasured = remember(data.yUnitLabel, unitStyle) {
    data.yUnitLabel.takeIf { it.isNotBlank() }?.let { textMeasurer.measure(it, style = unitStyle) }
  }
  val xUnitMeasured = remember(data.xUnitLabel, unitStyle) {
    data.xUnitLabel.takeIf { it.isNotBlank() }?.let { textMeasurer.measure(it, style = unitStyle) }
  }
  val yTickMeasured = remember(yTickLabels, tickStyle) {
    yTickLabels.map { (value, label) -> value to textMeasurer.measure(label, style = tickStyle) }
  }
  val xTickMeasured = remember(data.xTicks, tickStyle) {
    data.xTicks.map { tick -> tick.value to textMeasurer.measure(tick.label, style = tickStyle) }
  }

  val semanticDesc = remember(data.semanticDescription, data.yUnitLabel, data.xUnitLabel) {
    data.semanticDescription?.takeIf { it.isNotBlank() }
      ?: listOf(data.yUnitLabel, data.xUnitLabel).filter { it.isNotBlank() }.joinToString(" vs ")
  }

  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(chartHeight)
      .semantics {
        if (semanticDesc.isNotBlank()) contentDescription = semanticDesc
      },
  ) {
    val maxYTickW = yTickMeasured.maxOfOrNull { it.second.size.width.toFloat() } ?: 0f
    val yTickHalfH = (yTickMeasured.firstOrNull()?.second?.size?.height?.toFloat() ?: 12.dp.toPx()) / 2f
    val yUnitH = yUnitMeasured?.size?.height?.toFloat() ?: 0f
    val xTickH = xTickMeasured.maxOfOrNull { it.second.size.height.toFloat() } ?: 0f
    val xUnitW = xUnitMeasured?.size?.width?.toFloat() ?: 0f
    val lastXTickHalfW = (xTickMeasured.lastOrNull()?.second?.size?.width?.toFloat() ?: 0f) / 2f

    val padLeft = (maxYTickW + 7.dp.toPx()).coerceAtLeast(18.dp.toPx())
    val padTop = (yUnitH + yTickHalfH + 4.dp.toPx()).coerceAtLeast(14.dp.toPx())
    val padBottom = (3.dp.toPx() + 3.dp.toPx() + xTickH + 2.dp.toPx()).coerceAtLeast(18.dp.toPx())
    val padRight = if (xUnitW > 0f) {
      lastXTickHalfW + 6.dp.toPx() + xUnitW + 2.dp.toPx()
    } else {
      lastXTickHalfW + 6.dp.toPx()
    }

    val plotW = (size.width - padLeft - padRight).coerceAtLeast(1f)
    val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)
    val xSpan = (data.xMax - data.xMin).let { if (it > 1e-5f) it else 1f }
    val ySpan = (yLayout.yMax - yLayout.yMin).let { if (it > 1e-5f) it else 1f }

    fun xToPx(x: Float): Float =
      padLeft + ((x - data.xMin) / xSpan).coerceIn(0f, 1f) * plotW

    fun yToPx(y: Float): Float {
      val frac = ((y - yLayout.yMin) / ySpan).coerceIn(0f, 1f)
      return if (data.invertYAxis) padTop + frac * plotH else padTop + plotH - frac * plotH
    }

    drawObsidianChartGridAndAxes(
      colors = colors,
      padLeft = padLeft,
      padTop = padTop,
      plotW = plotW,
      plotH = plotH,
      yTickMeasured = yTickMeasured,
      xTickMeasured = xTickMeasured,
      yUnitMeasured = yUnitMeasured,
      xUnitMeasured = xUnitMeasured,
      lastXTickHalfW = lastXTickHalfW,
      xToPx = ::xToPx,
      yToPx = ::yToPx,
    )

    drawObsidianCurvesAndFill(
      primaryColor = primaryColor,
      referenceColor = referenceColor,
      primaryCurve = data.primaryCurve,
      referenceCurve = data.referenceCurve,
      showAreaFill = data.showAreaFill,
      padTop = padTop,
      plotH = plotH,
      xToPx = ::xToPx,
      yToPx = ::yToPx,
    )

    drawObsidianScatterPoints(
      colors = colors,
      scatterPoints = data.scatterPoints,
      xToPx = ::xToPx,
      yToPx = ::yToPx,
    )
  }
}
