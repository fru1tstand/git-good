package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp

/**
 * Shared progress bar highlighting the newly earned XP delta segment (`beforeFraction..afterFraction`)
 * with a soft luminous halo and leading-edge spark, or radiant overflow fill when [leveledUp].
 */
@Composable
internal fun GlowingDeltaXpBar(
  beforeFraction: Float,
  afterFraction: Float,
  leveledUp: Boolean,
  baseColor: Color,
  addedColors: List<Color>,
  glowColor: Color,
  trackColor: Color,
  heightDp: Int,
  trackBorderColor: Color = Color.Transparent,
  baseColors: List<Color>? = null,
  modifier: Modifier = Modifier,
) {
  val before = beforeFraction.coerceIn(0f, 1f)
  val after = afterFraction.coerceIn(0f, 1f)
  val safeAdded = if (addedColors.size >= 2) {
    addedColors
  } else {
    val fallback = addedColors.firstOrNull() ?: glowColor
    listOf(fallback, glowColor)
  }
  val safeBaseColors = baseColors?.takeIf { it.size >= 2 }?.map { it.copy(alpha = 0.90f) }

  Canvas(
    modifier = modifier
      .fillMaxWidth()
      .height(heightDp.dp),
  ) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return@Canvas
    val radius = CornerRadius(h / 2f, h / 2f)
    val haloPad = (h * 0.45f).coerceAtLeast(2.dp.toPx())
    val trackClip = Path().apply { addRoundRect(RoundRect(0f, 0f, w, h, radius)) }

    drawRoundRect(color = trackColor, cornerRadius = radius)
    if (trackBorderColor != Color.Transparent) {
      drawRoundRect(
        color = trackBorderColor,
        cornerRadius = radius,
        style = Stroke(width = 1.dp.toPx()),
      )
    }

    if (leveledUp) {
      val endX = (w * maxOf(0.04f, after)).coerceIn(1f, w)
      drawRoundRect(
        brush = Brush.verticalGradient(
          colors = listOf(Color.Transparent, glowColor.copy(alpha = 0.42f), Color.Transparent),
          startY = -haloPad,
          endY = h + haloPad,
        ),
        topLeft = Offset(0f, -haloPad),
        size = Size(endX, h + haloPad * 2f),
        cornerRadius = CornerRadius(radius.x + haloPad, radius.y + haloPad),
      )
      clipPath(trackClip) {
        drawRoundRect(
          brush = Brush.horizontalGradient(colors = safeAdded, startX = 0f, endX = maxOf(1f, endX)),
          topLeft = Offset.Zero,
          size = Size(endX, h),
          cornerRadius = radius,
        )
      }
      drawCircle(
        color = Color.White.copy(alpha = 0.92f),
        radius = (h * 0.42f).coerceAtLeast(2.dp.toPx()),
        center = Offset((endX - h * 0.25f).coerceAtLeast(h * 0.3f), h / 2f),
      )
      return@Canvas
    }

    if (after <= before) {
      if (after > 0f) {
        val fillX = (w * after).coerceIn(1f, w)
        clipPath(trackClip) {
          if (safeBaseColors != null) {
            drawRoundRect(
              brush = Brush.horizontalGradient(colors = safeBaseColors, startX = 0f, endX = fillX),
              topLeft = Offset.Zero,
              size = Size(fillX, h),
              cornerRadius = radius,
            )
          } else {
            drawRoundRect(
              color = baseColor.copy(alpha = 0.90f),
              topLeft = Offset.Zero,
              size = Size(fillX, h),
              cornerRadius = radius,
            )
          }
        }
      }
      return@Canvas
    }

    val beforeX = (w * before).coerceIn(0f, w)
    val afterX = (w * after).coerceIn((beforeX + 1f).coerceAtMost(w), w)
    val deltaW = (afterX - beforeX).coerceAtLeast(1f)
    val haloRadius = CornerRadius(h / 2f + haloPad, h / 2f + haloPad)

    drawRoundRect(
      brush = Brush.verticalGradient(
        colors = listOf(Color.Transparent, glowColor.copy(alpha = 0.36f), Color.Transparent),
        startY = -haloPad,
        endY = h + haloPad,
      ),
      topLeft = Offset((beforeX - haloPad * 0.35f).coerceAtLeast(0f), -haloPad),
      size = Size((deltaW + haloPad * 0.5f).coerceAtMost(w), h + haloPad * 2f),
      cornerRadius = haloRadius,
    )
    val fillClip = Path().apply { addRoundRect(RoundRect(0f, 0f, afterX, h, radius)) }
    clipPath(fillClip) {
      if (beforeX > 0f) {
        if (safeBaseColors != null) {
          drawRect(
            brush = Brush.horizontalGradient(colors = safeBaseColors, startX = 0f, endX = beforeX),
            topLeft = Offset.Zero,
            size = Size(beforeX, h),
          )
        } else {
          drawRect(
            color = baseColor.copy(alpha = 0.90f),
            topLeft = Offset.Zero,
            size = Size(beforeX, h),
          )
        }
      }
      drawRect(
        brush = Brush.horizontalGradient(
          colors = safeAdded,
          startX = beforeX,
          endX = maxOf(beforeX + 1f, afterX),
        ),
        topLeft = Offset(beforeX, 0f),
        size = Size(deltaW, h),
      )
      if (beforeX > 0f) {
        val seamW = 1.5.dp.toPx()
        drawRect(
          color = glowColor.copy(alpha = 0.85f),
          topLeft = Offset((beforeX - seamW * 0.5f).coerceAtLeast(0f), 0f),
          size = Size(seamW, h),
        )
      }
    }
    drawCircle(
      color = Color.White.copy(alpha = 0.92f),
      radius = (h * 0.42f).coerceAtLeast(2.dp.toPx()),
      center = Offset((afterX - h * 0.25f).coerceAtLeast(beforeX + 1f), h / 2f),
    )
  }
}
