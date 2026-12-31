package me.fru1t.gitgood.core.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodColors

internal fun DrawScope.drawObsidianChartGridAndAxes(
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
    drawLine(
      color = colors.border.copy(alpha = 0.55f),
      start = Offset(padLeft, yPx),
      end = Offset(plotRight, yPx),
      strokeWidth = 1.dp.toPx(),
      pathEffect = gridDash,
    )
    drawLine(
      color = colors.borderStrong.copy(alpha = 0.8f),
      start = Offset(padLeft - notchLen, yPx),
      end = Offset(padLeft, yPx),
      strokeWidth = 1.dp.toPx(),
    )
    val labelX = (padLeft - 5.dp.toPx() - measured.size.width).coerceAtLeast(0f)
    drawText(textLayoutResult = measured, topLeft = Offset(labelX, yPx - measured.size.height / 2f))
  }

  var lastTickRightPx = Float.NEGATIVE_INFINITY
  val minTickGapPx = 4.dp.toPx()
  xTickMeasured.forEach { (value, measured) ->
    val xPx = xToPx(value)
    drawLine(
      color = colors.border.copy(alpha = 0.45f),
      start = Offset(xPx, padTop),
      end = Offset(xPx, plotBottom),
      strokeWidth = 1.dp.toPx(),
      pathEffect = gridDash,
    )
    drawLine(
      color = colors.borderStrong.copy(alpha = 0.8f),
      start = Offset(xPx, plotBottom),
      end = Offset(xPx, plotBottom + notchLen),
      strokeWidth = 1.dp.toPx(),
    )
    val maxLabelLeft = (size.width - measured.size.width).coerceAtLeast(0f)
    val labelLeft = (xPx - measured.size.width / 2f).coerceIn(0f, maxLabelLeft)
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
    val unitX = (plotRight + lastXTickHalfW + 6.dp.toPx())
      .coerceAtMost((size.width - it.size.width).coerceAtLeast(0f))
    drawText(textLayoutResult = it, topLeft = Offset(unitX, plotBottom + notchLen + 2.dp.toPx()))
  }
}

internal fun DrawScope.drawObsidianCurvesAndFill(
  primaryColor: Color,
  referenceColor: Color,
  primaryCurve: List<LineChartPoint>,
  referenceCurve: List<LineChartPoint>,
  showAreaFill: Boolean,
  padTop: Float,
  plotH: Float,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
) {
  val plotBottom = padTop + plotH
  if (primaryCurve.size >= 2) {
    val linePath = buildObsidianPolylinePath(primaryCurve, xToPx, yToPx)
    if (showAreaFill) {
      val fillPath = Path().apply {
        moveTo(xToPx(primaryCurve.first().x), plotBottom)
        primaryCurve.forEach { pt -> lineTo(xToPx(pt.x), yToPx(pt.y)) }
        lineTo(xToPx(primaryCurve.last().x), plotBottom)
        close()
      }
      drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
          colors = listOf(primaryColor.copy(alpha = 0.22f), primaryColor.copy(alpha = 0.02f)),
          startY = padTop,
          endY = plotBottom,
        ),
      )
    }
    drawObsidianReferenceCurve(referenceColor, referenceCurve, xToPx, yToPx)
    drawPath(
      path = linePath,
      color = primaryColor,
      style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
  } else {
    drawObsidianReferenceCurve(referenceColor, referenceCurve, xToPx, yToPx)
    primaryCurve.singleOrNull()?.let { pt ->
      drawCircle(color = primaryColor, radius = 4.dp.toPx(), center = Offset(xToPx(pt.x), yToPx(pt.y)))
    }
  }
}

private fun DrawScope.drawObsidianReferenceCurve(
  referenceColor: Color,
  referenceCurve: List<LineChartPoint>,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
) {
  if (referenceCurve.size < 2) return
  drawPath(
    path = buildObsidianPolylinePath(referenceCurve, xToPx, yToPx),
    color = referenceColor,
    style = Stroke(
      width = 1.6.dp.toPx(),
      cap = StrokeCap.Round,
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
    ),
  )
}

internal fun DrawScope.drawObsidianScatterPoints(
  colors: GitGoodColors,
  scatterPoints: List<LineChartScatterPoint>,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
) {
  // Draw hollow historical rings beneath filled markers so highlighted/latest points never hide.
  val ordered = scatterPoints.sortedBy { if (it.style == LineChartScatterStyle.HOLLOW) 0 else 1 }
  ordered.forEach { pt ->
    val center = Offset(xToPx(pt.x), yToPx(pt.y))
    if (pt.style == LineChartScatterStyle.HOLLOW) {
      drawCircle(color = colors.card, radius = 3.2.dp.toPx(), center = center)
      drawCircle(
        color = colors.inkSecondary.copy(alpha = 0.78f),
        radius = 3.2.dp.toPx(),
        center = center,
        style = Stroke(width = 1.5.dp.toPx()),
      )
    } else {
      val (outerDp, innerDp, fill) = when (pt.style) {
        LineChartScatterStyle.HIGHLIGHT -> Triple(5.dp, 3.8.dp, colors.legendaryHi)
        LineChartScatterStyle.COMMIT -> Triple(4.8.dp, 3.6.dp, colors.commit)
        LineChartScatterStyle.PLANNED -> Triple(4.8.dp, 3.6.dp, colors.legendary)
        LineChartScatterStyle.ACCENT -> Triple(5.dp, 3.8.dp, colors.xpHi)
        LineChartScatterStyle.HOLLOW -> error("Handled above")
      }
      drawCircle(color = colors.canvas, radius = outerDp.toPx(), center = center)
      drawCircle(color = fill, radius = innerDp.toPx(), center = center)
    }
  }
}

private fun buildObsidianPolylinePath(
  points: List<LineChartPoint>,
  xToPx: (Float) -> Float,
  yToPx: (Float) -> Float,
): Path = Path().apply {
  points.forEachIndexed { idx, pt ->
    val px = xToPx(pt.x)
    val py = yToPx(pt.y)
    if (idx == 0) moveTo(px, py) else lineTo(px, py)
  }
}
