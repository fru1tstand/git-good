package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Compose Canvas plotting the `1–30r` projection curve and today's completed/planned scatter points. */
@Composable
internal fun ScrimProjectionCurveCanvas(
  curvePoints: List<ScrimProjectionRowUi>,
  scatterPoints: List<ScrimScatterPointUi>,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val parsedCurve = curvePoints.map { pt ->
    pt.reactive.coerceIn(1, 30) to resolveNumericValue(pt.projectedAnchorValue, pt.projectedAnchorLabel)
  }.sortedBy { it.first }
  val parsedScatter = scatterPoints.map { pt ->
    Triple(
      pt.reactive.coerceIn(1, 30),
      resolveNumericValue(pt.rawAnchorValue, pt.anchorLabel),
      pt.isCompleted,
    )
  }
  val maxY = (parsedCurve.map { it.second } + parsedScatter.map { it.second } + listOf(10.0))
    .maxOrNull()
    ?.times(1.12)
    ?.coerceAtLeast(1.0)
    ?: 100.0

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Canvas(
      modifier = Modifier
        .fillMaxWidth()
        .height(126.dp)
        .testTag("scrim_projection_canvas"),
    ) {
      val padLeft = 10.dp.toPx()
      val padRight = 10.dp.toPx()
      val padTop = 10.dp.toPx()
      val padBottom = 10.dp.toPx()
      val plotW = (size.width - padLeft - padRight).coerceAtLeast(1f)
      val plotH = (size.height - padTop - padBottom).coerceAtLeast(1f)

      fun toOffset(reps: Int, value: Double): Offset {
        val x = padLeft + ((reps.coerceIn(1, 30) - 1) / 29f) * plotW
        val y = padTop + plotH - ((value.coerceAtLeast(0.0) / maxY).toFloat().coerceIn(0f, 1f) * plotH)
        return Offset(x, y)
      }

      // Subtle dashed horizontal grid lines
      val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
      listOf(0.25f, 0.50f, 0.75f, 1.0f).forEach { frac ->
        val y = padTop + plotH * (1f - frac)
        drawLine(
          color = colors.border,
          start = Offset(padLeft, y),
          end = Offset(padLeft + plotW, y),
          strokeWidth = 1.dp.toPx(),
          pathEffect = dash,
        )
      }

      if (parsedCurve.size >= 2) {
        val linePath = Path()
        val fillPath = Path()
        parsedCurve.forEachIndexed { idx, (r, v) ->
          val pt = toOffset(r, v)
          if (idx == 0) {
            linePath.moveTo(pt.x, pt.y)
            fillPath.moveTo(pt.x, padTop + plotH)
            fillPath.lineTo(pt.x, pt.y)
          } else {
            linePath.lineTo(pt.x, pt.y)
            fillPath.lineTo(pt.x, pt.y)
          }
        }
        val lastPt = toOffset(parsedCurve.last().first, parsedCurve.last().second)
        fillPath.lineTo(lastPt.x, padTop + plotH)
        fillPath.close()

        drawPath(path = fillPath, color = colors.xp.copy(alpha = 0.14f))
        drawPath(
          path = linePath,
          color = colors.xp,
          style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      } else if (parsedCurve.size == 1) {
        val pt = toOffset(parsedCurve.first().first, parsedCurve.first().second)
        drawCircle(color = colors.xp, radius = 4.dp.toPx(), center = pt)
      }

      // Today's scatter dots (green = completed, amber = planned)
      parsedScatter.forEach { (r, v, completed) ->
        val pt = toOffset(r, v)
        val dotColor = if (completed) colors.commit else colors.legendary
        drawCircle(color = colors.canvas, radius = 5.dp.toPx(), center = pt)
        drawCircle(color = dotColor, radius = 3.6.dp.toPx(), center = pt)
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      listOf("1r", "10r", "20r", "30r").forEach { tick ->
        Text(text = tick, style = typography.monoMicro, color = colors.inkMuted)
      }
    }
  }
}

private fun resolveNumericValue(raw: Double, label: String): Double {
  if (raw > 0.0 && raw.isFinite()) return raw
  val match = Regex("""-?\d+(\.\d+)?""").find(label)
  return match?.value?.toDoubleOrNull() ?: 0.0
}
