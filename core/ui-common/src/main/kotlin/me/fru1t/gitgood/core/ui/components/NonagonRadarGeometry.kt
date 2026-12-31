package me.fru1t.gitgood.core.ui.components

import androidx.compose.runtime.State
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

internal const val NONAGON_LOG_K: Float = 50f
internal const val NONAGON_REF_SHARE: Float = 0.22f
internal const val NONAGON_REF_RADIUS_RATIO: Float = 0.75f
internal val NONAGON_LOG_REF_DENOM: Float = ln(1f + NONAGON_LOG_K * NONAGON_REF_SHARE)
internal val NONAGON_MAX_OVERFLOW_RATIO: Float =
  NONAGON_REF_RADIUS_RATIO * (ln(1f + NONAGON_LOG_K) / NONAGON_LOG_REF_DENOM)

/** Fixed logarithmic mapping: 0% -> 0, 22% -> 0.75*maxR, 100% -> ~1.187*maxR (touches labels). */
internal fun shareToRadius(share: Float, maxR: Float): Float {
  val p = share.coerceIn(0f, 1f)
  if (p <= 0f || maxR <= 0f) return 0f
  return maxR * NONAGON_REF_RADIUS_RATIO * (ln(1f + NONAGON_LOG_K * p) / NONAGON_LOG_REF_DENOM)
}

/** Public default ADR-018 target share map (`LEGS = 0.22` .. `FOREARMS = 0.05`). */
fun defaultNonagonTargetShares(): Map<MajorMuscleGroup, Float> =
  MajorMuscleGroup.entries.associateWith { it.defaultNonagonShare.toFloat() }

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

internal fun DrawScope.drawNonagonRadarCanvas(
  muscles: List<MajorMuscleGroup>,
  maxR: Float,
  colors: GitGoodColors,
  mini: Boolean,
  outerRingDegState: State<Float>,
  targetShares: Map<MajorMuscleGroup, Float>,
  beforeShares: Map<MajorMuscleGroup, Float>?,
  animatedShares: List<Float>,
  readinessByMuscle: Map<MajorMuscleGroup, Float>,
  neglectedMuscles: Set<MajorMuscleGroup>,
  highlightedMuscles: Set<MajorMuscleGroup>,
  clampedMorph: Float,
  detailAlpha: Float = 1f,
) {
  val cx = size.width / 2f
  val cy = size.height / 2f
  val outerPath = polygonPath(cx, cy, muscles.size) { maxR }
  val safeDetail = detailAlpha.coerceIn(0f, 1f)

  if (!mini && safeDetail > 0.01f) {
    rotate(degrees = outerRingDegState.value, pivot = Offset(cx, cy)) {
      drawCircle(
        color = colors.xp.copy(alpha = 0.22f * safeDetail),
        radius = maxR + 3.dp.toPx(),
        center = Offset(cx, cy),
        style = Stroke(
          width = 1.dp.toPx(),
          pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f)),
        ),
      )
    }
  }
  drawPath(outerPath, color = Color(0xFF090D16))
  drawPath(
    path = outerPath,
    color = if (mini) colors.borderStrong else Color(0xFF263348),
    style = Stroke(width = if (mini) 1.dp.toPx() else 1.2.dp.toPx()),
  )

  if (!mini && safeDetail > 0.01f) {
    muscles.indices.forEach { i ->
      drawLine(
        color = Color(0xFF1B2537).copy(alpha = safeDetail),
        start = Offset(cx, cy),
        end = vertexOffset(cx, cy, maxR, i, muscles.size),
        strokeWidth = 1.dp.toPx(),
      )
    }
  }

  val targetPath = polygonPath(cx, cy, muscles.size) { i ->
    val target = targetShares[muscles[i]] ?: muscles[i].defaultNonagonShare.toFloat()
    shareToRadius(target, maxR)
  }
  drawPath(
    path = targetPath,
    color = colors.xp.copy(alpha = 0.45f),
    style = Stroke(
      width = if (mini) 0.8.dp.toPx() else 1.2.dp.toPx(),
      pathEffect = PathEffect.dashPathEffect(
        if (mini) floatArrayOf(3f, 3f) else floatArrayOf(6f, 6f),
      ),
    ),
  )

  if (beforeShares != null) {
    val beforePath = polygonPath(cx, cy, muscles.size) { i ->
      shareToRadius((beforeShares[muscles[i]] ?: 0f).coerceIn(0f, 1f), maxR)
    }
    drawPath(beforePath, color = colors.inkMuted.copy(alpha = 0.14f))
    drawPath(
      path = beforePath,
      color = colors.inkSecondary.copy(alpha = 0.65f),
      style = Stroke(
        width = 1.3.dp.toPx(),
        join = StrokeJoin.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 4f)),
      ),
    )
  }

  val actualPath = polygonPath(cx, cy, muscles.size) { i ->
    shareToRadius(animatedShares[i], maxR)
  }
  drawPath(actualPath, color = colors.xp.copy(alpha = if (mini) 0.34f else 0.22f))
  drawPath(
    path = actualPath,
    color = colors.xp,
    style = Stroke(
      width = if (mini) 1.4.dp.toPx() else 2.dp.toPx(),
      join = StrokeJoin.Round,
    ),
  )

  if (!mini && safeDetail > 0.01f) {
    muscles.forEachIndexed { i, muscle ->
      val pt = vertexOffset(cx, cy, shareToRadius(animatedShares[i], maxR), i, muscles.size)
      val style = ReadinessStyle.from(
        readinessPct = readinessByMuscle[muscle] ?: 100f,
        isNeglected = muscle in neglectedMuscles,
      )
      val isHighlighted = muscle in highlightedMuscles
      if (isHighlighted && clampedMorph > 0.2f) {
        drawCircle(color = style.stroke.copy(alpha = 0.28f * safeDetail), radius = 7.dp.toPx(), center = pt)
      }
      val dotRadius = if (isHighlighted) 4.4.dp.toPx() else 3.8.dp.toPx()
      drawCircle(color = style.stroke.copy(alpha = safeDetail), radius = dotRadius, center = pt)
      drawCircle(
        color = colors.canvas.copy(alpha = safeDetail),
        radius = dotRadius,
        center = pt,
        style = Stroke(width = 1.2.dp.toPx()),
      )
    }
  }
}
