package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val textMeasurer = rememberTextMeasurer()

  val yLayout = remember(data) { computeChartYAxisLayout(data) }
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

  val semanticDesc = remember(data.yUnitLabel, data.xUnitLabel) {
    listOf(data.yUnitLabel, data.xUnitLabel).filter { it.isNotBlank() }.joinToString(" vs ")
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

    drawChartGridAndAxes(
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

    drawCurvesAndFill(
      colors = colors,
      curveColor = curveColor,
      priorCurve = data.priorCurve,
      updatedCurve = data.updatedCurve,
      padTop = padTop,
      plotH = plotH,
      xToPx = ::xToPx,
      yToPx = ::yToPx,
    )

    drawScatterPoints(
      colors = colors,
      scatterPoints = data.scatterPoints,
      xToPx = ::xToPx,
      yToPx = ::yToPx,
    )
  }
}

private fun DrawScope.drawChartGridAndAxes(
  colors: GitGoodColors,
  padLeft: Float,
  padTop: Float,
  plotW: Float,
  plotH: Float,
  yTickMeasured: List<Pair<Float, TextLayoutResult>>,
  xTickMeasured: List<Pair<Float, TextLayoutResult>>,
  yUnitMeasured: TextLayoutResult?,
  xUnitMeasured: TextLayoutResult?,
  lastXTickHalfW: Float,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
) {
  val gridDash = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
  val notchLen = 3.dp.toPx()
  val plotBottom = padTop + plotH
  val plotRight = padLeft + plotW

  yTickMeasured.forEach { (value, measured) ->
    val yPx = yToPx(value)
    drawLine(colors.border.copy(alpha = 0.55f), Offset(padLeft, yPx), Offset(plotRight, yPx), 1.dp.toPx(), pathEffect = gridDash)
    drawLine(colors.borderStrong.copy(alpha = 0.8f), Offset(padLeft - notchLen, yPx), Offset(padLeft, yPx), 1.dp.toPx())
    val labelX = (padLeft - 5.dp.toPx() - measured.size.width).coerceAtLeast(0f)
    drawText(textLayoutResult = measured, topLeft = Offset(labelX, yPx - measured.size.height / 2f))
  }

  var lastTickRightPx = Float.NEGATIVE_INFINITY
  val minTickGapPx = 4.dp.toPx()
  xTickMeasured.forEach { (value, measured) ->
    val xPx = xToPx(value)
    drawLine(colors.border.copy(alpha = 0.45f), Offset(xPx, padTop), Offset(xPx, plotBottom), 1.dp.toPx(), pathEffect = gridDash)
    drawLine(colors.borderStrong.copy(alpha = 0.8f), Offset(xPx, plotBottom), Offset(xPx, plotBottom + notchLen), 1.dp.toPx())
    val labelLeft = (xPx - measured.size.width / 2f).coerceAtLeast(0f)
    if (labelLeft >= lastTickRightPx + minTickGapPx) {
      drawText(textLayoutResult = measured, topLeft = Offset(labelLeft, plotBottom + notchLen + 2.dp.toPx()))
      lastTickRightPx = labelLeft + measured.size.width
    }
  }

  val axisColor = colors.borderStrong.copy(alpha = 0.85f)
  drawLine(axisColor, Offset(padLeft, padTop), Offset(padLeft, plotBottom), 1.dp.toPx())
  drawLine(axisColor, Offset(padLeft, plotBottom), Offset(plotRight, plotBottom), 1.dp.toPx())

  yUnitMeasured?.let { drawText(textLayoutResult = it, topLeft = Offset(0f, 0f)) }
  xUnitMeasured?.let {
    val unitX = (plotRight + lastXTickHalfW + 6.dp.toPx()).coerceAtMost((size.width - it.size.width).coerceAtLeast(0f))
    drawText(textLayoutResult = it, topLeft = Offset(unitX, plotBottom + notchLen + 2.dp.toPx()))
  }
}

private fun DrawScope.drawCurvesAndFill(
  colors: GitGoodColors,
  curveColor: Color,
  priorCurve: List<CurvePlotPoint>,
  updatedCurve: List<CurvePlotPoint>,
  padTop: Float,
  plotH: Float,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
) {
  val plotBottom = padTop + plotH
  if (updatedCurve.size >= 2) {
    val linePath = buildPolylinePath(updatedCurve, xToPx, yToPx)
    val fillPath = Path().apply {
      moveTo(xToPx(updatedCurve.first().x), plotBottom)
      updatedCurve.forEach { pt -> lineTo(xToPx(pt.x), yToPx(pt.y)) }
      lineTo(xToPx(updatedCurve.last().x), plotBottom)
      close()
    }
    drawPath(
      path = fillPath,
      brush = Brush.verticalGradient(
        colors = listOf(curveColor.copy(alpha = 0.22f), curveColor.copy(alpha = 0.02f)),
        startY = padTop,
        endY = plotBottom,
      ),
    )
    drawPriorDashedCurve(colors, priorCurve, xToPx, yToPx)
    drawPath(
      path = linePath,
      color = curveColor,
      style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
  } else {
    drawPriorDashedCurve(colors, priorCurve, xToPx, yToPx)
    updatedCurve.singleOrNull()?.let { pt ->
      drawCircle(color = curveColor, radius = 4.dp.toPx(), center = Offset(xToPx(pt.x), yToPx(pt.y)))
    }
  }
}

private fun DrawScope.drawPriorDashedCurve(
  colors: GitGoodColors,
  priorCurve: List<CurvePlotPoint>,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
) {
  if (priorCurve.size < 2) return
  drawPath(
    path = buildPolylinePath(priorCurve, xToPx, yToPx),
    color = colors.inkMuted.copy(alpha = 0.78f),
    style = Stroke(
      width = 1.6.dp.toPx(),
      cap = StrokeCap.Round,
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
    ),
  )
}

private fun DrawScope.drawScatterPoints(
  colors: GitGoodColors,
  scatterPoints: List<CurveScatterPoint>,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
) {
  // Draw historical dots beneath highlighted / today dots so current-session sets never hide.
  val ordered = scatterPoints.sortedBy { if (it.style == CurveScatterStyle.PRIOR_HISTORY) 0 else 1 }
  ordered.forEach { pt ->
    val center = Offset(xToPx(pt.x), yToPx(pt.y))
    if (pt.style == CurveScatterStyle.PRIOR_HISTORY) {
      drawCircle(color = colors.card, radius = 3.2.dp.toPx(), center = center)
      drawCircle(
        color = colors.inkSecondary.copy(alpha = 0.78f),
        radius = 3.2.dp.toPx(),
        center = center,
        style = Stroke(width = 1.5.dp.toPx()),
      )
    } else {
      val (outerDp, innerDp, fill) = when (pt.style) {
        CurveScatterStyle.TODAY_HIGHLIGHT -> Triple(5.dp, 3.8.dp, colors.legendaryHi)
        CurveScatterStyle.COMPLETED_SET -> Triple(4.8.dp, 3.6.dp, colors.commit)
        CurveScatterStyle.PLANNED_SET -> Triple(4.8.dp, 3.6.dp, colors.legendary)
        CurveScatterStyle.PRIOR_HISTORY -> error("Handled above")
      }
      drawCircle(color = colors.canvas, radius = outerDp.toPx(), center = center)
      drawCircle(color = fill, radius = innerDp.toPx(), center = center)
    }
  }
}

private fun buildPolylinePath(
  points: List<CurvePlotPoint>,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
): Path = Path().apply {
  points.forEachIndexed { idx, pt ->
    val px = xToPx(pt.x)
    val py = yToPx(pt.y)
    if (idx == 0) moveTo(px, py) else lineTo(px, py)
  }
}
