package me.fru1t.gitgood.core.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val NONAGON_MAX_SCORE: Float = 2.0f
internal const val NONAGON_TARGET_RING_RATIO: Float = 0.54f

internal fun scoreToRadius(score: Float, maxR: Float): Float =
  ((score / NONAGON_MAX_SCORE) * maxR * 1.05f).coerceIn(maxR * 0.08f, maxR)

internal fun vertexOffset(
  cx: Float,
  cy: Float,
  radius: Float,
  index: Int,
  count: Int,
): Offset {
  val angle = (2.0 * PI * index) / count - PI / 2.0
  return Offset(
    x = cx + (radius * cos(angle)).toFloat(),
    y = cy + (radius * sin(angle)).toFloat(),
  )
}

internal fun polygonPath(
  cx: Float,
  cy: Float,
  count: Int,
  radiusForIndex: (Int) -> Float,
): Path = Path().apply {
  for (i in 0 until count) {
    val pt = vertexOffset(cx, cy, radiusForIndex(i), i, count)
    if (i == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
  }
  close()
}
