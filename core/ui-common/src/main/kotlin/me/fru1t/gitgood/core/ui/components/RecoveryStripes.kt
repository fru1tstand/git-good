package me.fru1t.gitgood.core.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sqrt
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.theme.GitGoodColors

private const val SQRT_2: Float = 1.4142135f

/**
 * Draws repeating `-45deg` diagonal stripes matching CSS:
 * `repeating-linear-gradient(-45deg, stripeColor 0..stripeWidth, baseColor stripeWidth..period)`.
 *
 * Uses [drawWithCache] and clipped `drawLine` segments (slope `-1`, bottom-left to top-right)
 * so rendering stays allocation-free and identical on hardware and Robolectric.
 */
fun Modifier.diagonalStripes(
  stripeColor: Color,
  baseColor: Color = Color.Transparent,
  stripeWidth: Dp = 4.dp,
  gapWidth: Dp = 4.dp,
): Modifier = drawWithCache {
  val stripePx = stripeWidth.toPx().coerceAtLeast(1f)
  val gapPx = gapWidth.toPx().coerceAtLeast(0f)
  val periodAlongAxis = (stripePx + gapPx) * SQRT_2
  val halfStroke = stripePx / 2f
  val totalSpan = size.width + size.height

  onDrawBehind {
    if (baseColor.alpha > 0f) {
      drawRect(color = baseColor)
    }
    clipRect {
      var d = -periodAlongAxis
      while (d <= totalSpan + periodAlongAxis) {
        val xCenter = d + halfStroke * SQRT_2
        drawLine(
          color = stripeColor,
          start = Offset(x = xCenter - size.height, y = size.height),
          end = Offset(x = xCenter, y = 0f),
          strokeWidth = stripePx,
        )
        d += periodAlongAxis
      }
    }
  }
}

/**
 * Applies the canonical `-45deg` recovery band stripes matching `.stripe-deload`,
 * `.stripe-injury`, and `.stripe-vacation` (`design-prototype/index.html` L382-390).
 */
fun Modifier.recoveryStripes(
  type: RecoveryWindowType,
  colors: GitGoodColors,
  stripeWidth: Dp = 4.dp,
  gapWidth: Dp = 4.dp,
): Modifier {
  val (stripeColor, baseColor) = when (type) {
    RecoveryWindowType.DELOAD -> colors.deload.copy(alpha = 0.20f) to colors.deload.copy(alpha = 0.04f)
    RecoveryWindowType.INJURY -> colors.injury.copy(alpha = 0.24f) to colors.injury.copy(alpha = 0.05f)
    RecoveryWindowType.VACATION -> colors.vacation.copy(alpha = 0.24f) to colors.vacation.copy(alpha = 0.05f)
  }
  return diagonalStripes(
    stripeColor = stripeColor,
    baseColor = baseColor,
    stripeWidth = stripeWidth,
    gapWidth = gapWidth,
  )
}

/** Fallback neutral `-45deg` diagonal stripe style for layoff/re-entry banners. */
fun Modifier.layoffStripes(
  colors: GitGoodColors,
  stripeWidth: Dp = 4.dp,
  gapWidth: Dp = 4.dp,
): Modifier = diagonalStripes(
  stripeColor = colors.layoff.copy(alpha = 0.16f),
  baseColor = colors.layoff.copy(alpha = 0.03f),
  stripeWidth = stripeWidth,
  gapWidth = gapWidth,
)

/** Convenience helper returning the exact [sqrt] constant if needed externally is avoided; kept internal. */
internal fun diagonalPeriodPx(stripePx: Float, gapPx: Float): Float =
  (stripePx + gapPx) * sqrt(2f)
