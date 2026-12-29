package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Shared horizontal target-marker balance track canvas (`ADR-020`). */
@Composable
fun HorizontalBalanceBarCanvas(
  actualFraction: Float,
  targetFraction: Float,
  barColor: Color,
  showTargetMarker: Boolean,
  barHeight: Dp,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val canvasHeight = barHeight + 2.dp
  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(canvasHeight),
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val barTop = 1.dp.toPx()
      val trackH = barHeight.toPx().coerceAtLeast(1f)
      val radius = CornerRadius(trackH / 2f, trackH / 2f)
      drawRoundRect(
        color = colors.canvas,
        topLeft = Offset(0f, barTop),
        size = Size(size.width, trackH),
        cornerRadius = radius,
      )
      drawRoundRect(
        color = colors.border,
        topLeft = Offset(0f, barTop),
        size = Size(size.width, trackH),
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx()),
      )
      val fillW = size.width * actualFraction.coerceIn(0f, 1f)
      if (fillW > 0.5f && barColor.alpha > 0f) {
        drawRoundRect(
          color = barColor,
          topLeft = Offset(0f, barTop),
          size = Size(fillW, trackH),
          cornerRadius = radius,
        )
      }
      if (showTargetMarker) {
        val markerX = (size.width * targetFraction.coerceIn(0f, 1f))
          .coerceIn(1.dp.toPx(), (size.width - 1.dp.toPx()).coerceAtLeast(1.dp.toPx()))
        drawLine(
          color = colors.inkPrimary.copy(alpha = 0.85f),
          start = Offset(markerX, 0f),
          end = Offset(markerX, size.height),
          strokeWidth = 2.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }
    }
  }
}

@Composable
internal fun DeltaShiftBarCanvas(
  beforeFraction: Float,
  animatedFraction: Float,
  isGain: Boolean,
  isLoss: Boolean,
  accentColor: Color,
  barHeight: Dp,
) {
  val colors = GitGoodTheme.colors
  val canvasHeight = barHeight + 4.dp
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(canvasHeight),
  ) {
    Canvas(modifier = Modifier.matchParentSize()) {
      val barTop = 2.dp.toPx()
      val trackH = barHeight.toPx().coerceAtLeast(1f)
      val radius = CornerRadius(trackH / 2f, trackH / 2f)
      val beforeW = size.width * beforeFraction.coerceIn(0f, 1f)
      val animW = size.width * animatedFraction.coerceIn(0f, 1f)

      drawRoundRect(
        color = colors.canvas,
        topLeft = Offset(0f, barTop),
        size = Size(size.width, trackH),
        cornerRadius = radius,
      )
      drawRoundRect(
        color = colors.border,
        topLeft = Offset(0f, barTop),
        size = Size(size.width, trackH),
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx()),
      )

      when {
        isGain -> {
          val baseW = animW.coerceAtMost(beforeW)
          if (baseW > 0.5f) {
            drawRoundRect(
              color = accentColor.copy(alpha = 0.72f),
              topLeft = Offset(0f, barTop),
              size = Size(baseW, trackH),
              cornerRadius = radius,
            )
          }
          val gainW = (animW - beforeW).coerceAtLeast(0f)
          if (gainW > 0.5f) {
            val auraPad = 2.dp.toPx()
            drawRoundRect(
              brush = Brush.horizontalGradient(
                0f to accentColor.copy(alpha = 0.16f),
                0.6f to accentColor.copy(alpha = 0.42f),
                1f to colors.inkPrimary.copy(alpha = 0.28f),
                startX = beforeW,
                endX = animW,
              ),
              topLeft = Offset((beforeW - 1.dp.toPx()).coerceAtLeast(0f), barTop - auraPad),
              size = Size((gainW + 3.dp.toPx()).coerceAtMost(size.width - beforeW + 1.dp.toPx()), trackH + auraPad * 2f),
              cornerRadius = CornerRadius((trackH + auraPad * 2f) / 2f, (trackH + auraPad * 2f) / 2f),
            )
            drawRoundRect(
              brush = Brush.horizontalGradient(
                0f to accentColor,
                1f to lerp(accentColor, colors.inkPrimary, 0.38f),
                startX = beforeW,
                endX = animW,
              ),
              topLeft = Offset(beforeW, barTop),
              size = Size(gainW, trackH),
              cornerRadius = CornerRadius(trackH / 3f, trackH / 3f),
            )
            drawLine(
              color = colors.inkPrimary.copy(alpha = 0.55f),
              start = Offset(beforeW, barTop + 0.75.dp.toPx()),
              end = Offset(animW, barTop + 0.75.dp.toPx()),
              strokeWidth = 1.dp.toPx(),
              cap = StrokeCap.Round,
            )
          }
        }
        isLoss -> {
          if (animW > 0.5f) {
            drawRoundRect(
              color = colors.inkMuted.copy(alpha = 0.65f),
              topLeft = Offset(0f, barTop),
              size = Size(animW, trackH),
              cornerRadius = radius,
            )
          }
          val lostW = (beforeW - animW).coerceAtLeast(0f)
          if (lostW > 0.5f) {
            drawRoundRect(
              color = colors.inkMuted.copy(alpha = 0.18f),
              topLeft = Offset(animW, barTop),
              size = Size(lostW, trackH),
              cornerRadius = CornerRadius(trackH / 3f, trackH / 3f),
            )
            drawRoundRect(
              color = colors.inkSecondary.copy(alpha = 0.42f),
              topLeft = Offset(animW, barTop),
              size = Size(lostW, trackH),
              cornerRadius = CornerRadius(trackH / 3f, trackH / 3f),
              style = Stroke(
                width = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
              ),
            )
          }
        }
        animW > 0.5f -> {
          drawRoundRect(
            color = accentColor.copy(alpha = 0.65f),
            topLeft = Offset(0f, barTop),
            size = Size(animW, trackH),
            cornerRadius = radius,
          )
        }
      }

      if (beforeFraction > 0f || isGain || isLoss) {
        val markerX = beforeW.coerceIn(1.dp.toPx(), (size.width - 1.dp.toPx()).coerceAtLeast(1.dp.toPx()))
        drawLine(
          color = colors.inkPrimary.copy(alpha = 0.85f),
          start = Offset(markerX, 0f),
          end = Offset(markerX, size.height),
          strokeWidth = 1.5.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }
    }
  }
}
