package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ScrubbableSparkline(
  values: List<Float>,
  scrubIndex: Int?,
  onScrubIndexChange: (Int?) -> Unit,
  onTap: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val lineColor = colors.commitHi
  val gradientTop = colors.commit.copy(alpha = 0.28f)
  val dotColor = colors.xp
  val strokeBg = colors.canvas

  Box(
    modifier = modifier
      .pointerInput(values) {
        detectHorizontalDragGestures(
          onDragStart = { offset ->
            onScrubIndexChange(resolveSparklineIndex(offset.x, size.width.toFloat(), values.size))
          },
          onHorizontalDrag = { change, _ ->
            change.consume()
            onScrubIndexChange(resolveSparklineIndex(change.position.x, size.width.toFloat(), values.size))
          },
          onDragEnd = { onScrubIndexChange(null) },
          onDragCancel = { onScrubIndexChange(null) },
        )
      }
      .pointerInput(onTap) {
        detectTapGestures(onTap = { onTap() })
      },
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val minVal = values.minOrNull() ?: return@Canvas
      val maxVal = values.maxOrNull() ?: return@Canvas
      val range = (maxVal - minVal).takeIf { it > 0.001f } ?: 1f
      val padX = 5.dp.toPx()
      val padY = 6.dp.toPx()
      val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
      val usableH = (size.height - padY * 2f).coerceAtLeast(1f)
      val bottomY = size.height - padY
      val stepX = usableW / (values.size - 1).coerceAtLeast(1)

      val points = values.mapIndexed { idx, value ->
        val x = padX + idx * stepX
        val norm = if (maxVal - minVal > 0.001f) (value - minVal) / range else 0.5f
        Offset(x, bottomY - norm * usableH)
      }

      val linePath = Path()
      val fillPath = Path()
      points.forEachIndexed { idx, pt ->
        if (idx == 0) {
          linePath.moveTo(pt.x, pt.y)
          fillPath.moveTo(pt.x, bottomY)
          fillPath.lineTo(pt.x, pt.y)
        } else {
          linePath.lineTo(pt.x, pt.y)
          fillPath.lineTo(pt.x, pt.y)
        }
      }
      fillPath.lineTo(points.last().x, bottomY)
      fillPath.close()

      drawPath(
        path = fillPath,
        brush = Brush.verticalGradient(
          colors = listOf(gradientTop, Color.Transparent),
          startY = padY,
          endY = bottomY,
        ),
      )
      drawPath(
        path = linePath,
        color = lineColor,
        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
      )

      val activeIdx = scrubIndex?.takeIf { it in points.indices }
      if (activeIdx != null) {
        val activePt = points[activeIdx]
        drawLine(
          color = dotColor,
          start = Offset(activePt.x, padY),
          end = Offset(activePt.x, bottomY),
          strokeWidth = 1.2.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 2.dp.toPx())),
        )
      }

      points.forEachIndexed { idx, pt ->
        val isActive = activeIdx == idx
        val isLast = activeIdx == null && idx == points.lastIndex
        val radius = when {
          isActive -> 5.dp.toPx()
          isLast -> 3.5.dp.toPx()
          else -> 2.6.dp.toPx()
        }
        val fill = if (isActive || isLast) dotColor else lineColor
        val ringWidth = if (isActive || isLast) 1.2.dp.toPx() else 1.dp.toPx()
        drawCircle(color = fill, radius = radius, center = pt)
        drawCircle(color = strokeBg, radius = radius, center = pt, style = Stroke(width = ringWidth))
      }
    }
  }
}

internal fun resolveSparklineIndex(
  xPx: Float,
  widthPx: Float,
  count: Int,
): Int? {
  if (count <= 0 || widthPx <= 0f) return null
  if (count == 1) return 0
  val fraction = (xPx / widthPx).coerceIn(0f, 1f)
  return (fraction * (count - 1)).roundToInt().coerceIn(0, count - 1)
}
