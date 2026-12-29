package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.CubicBezierEasing

const val XP_COIN_FLIGHT_MS: Int = 680
val XpCoinFlightEasing = CubicBezierEasing(0.32f, 0.02f, 0.76f, 0.98f)
const val XP_COIN_ABSORPTION_PROGRESS: Float = 0.92f

/** Evaluates horizontal spread, parabolic upward-eject-then-drop, and impact fade. */
fun evaluateXpCoinOffset(
  progress: Float,
  cxPx: Float,
  cyPx: Float,
  dropDistPx: Float,
): Triple<Float, Float, Float> {
  val p = progress.coerceIn(0f, 1f)
  val dx = if (p < 0.40f) cxPx * (p / 0.40f) else cxPx * (1f - (p - 0.40f) / 0.60f)
  val dy = if (p < 0.16f) {
    cyPx * (p / 0.16f)
  } else {
    val t = (p - 0.16f) / 0.84f
    cyPx * (1f - t) + dropDistPx * (t * t)
  }
  val alpha = when {
    p < 0.12f -> p / 0.12f
    p > 0.92f -> ((1f - p) / 0.08f).coerceAtLeast(0f)
    else -> 1f
  }
  return Triple(dx, dy, alpha)
}
