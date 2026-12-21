package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

/**
 * 9-axis Nonagon radar plotting normalized muscle scores (`0.0..2.0x`) against the dashed
 * `1.0x` target ring, with optional [beforeScores] ghost polygon for Debrief comparisons.
 *
 * Supports both compact `34.dp` mini preview mode and interactive `~210.dp` full mode.
 */
@Composable
fun NonagonRadar(
  scores: Map<MajorMuscleGroup, Float>,
  modifier: Modifier = Modifier,
  beforeScores: Map<MajorMuscleGroup, Float>? = null,
  readinessByMuscle: Map<MajorMuscleGroup, Float> = emptyMap(),
  neglectedMuscles: Set<MajorMuscleGroup> = emptySet(),
  highlightedMuscles: Set<MajorMuscleGroup> = emptySet(),
  morphProgress: Float = 1f,
  mini: Boolean = false,
  size: Dp = if (mini) 34.dp else 210.dp,
  showLegend: Boolean = !mini,
  onAxisClick: ((MajorMuscleGroup) -> Unit)? = null,
  tagPrefix: String = "nonagon_radar",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val muscles = MajorMuscleGroup.entries
  val clampedMorph = morphProgress.coerceIn(0f, 1f)

  val spinTransition = rememberInfiniteTransition(label = "nonagon_hud_spin")
  val outerRingDeg by spinTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 24_000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "nonagon_outer_ring_deg",
  )

  val animatedScores = muscles.map { muscle ->
    val rawAfter = (scores[muscle] ?: 0f).coerceIn(0f, MAX_SCORE)
    val rawBefore = (beforeScores?.get(muscle) ?: rawAfter).coerceIn(0f, MAX_SCORE)
    val target = if (beforeScores != null) {
      rawBefore + (rawAfter - rawBefore) * clampedMorph
    } else {
      rawAfter
    }
    val animated by animateFloatAsState(
      targetValue = target,
      animationSpec = tween(durationMillis = 360),
      label = "nonagon_${muscle.name}",
    )
    animated
  }

  Column(
    modifier = modifier.testTag(tagPrefix),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(
      modifier = Modifier
        .size(size)
        .semantics { contentDescription = "9-Muscle Balance Nonagon Radar" },
      contentAlignment = Alignment.Center,
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val cx = this.size.width / 2f
        val cy = this.size.height / 2f
        val maxR = if (mini) this.size.minDimension * 0.42f else this.size.minDimension * 0.31f
        val targetR = maxR * TARGET_RING_RATIO

        val outerPath = polygonPath(cx, cy, muscles.size) { maxR }
        if (!mini) {
          rotate(degrees = outerRingDeg, pivot = Offset(cx, cy)) {
            drawCircle(
              color = colors.xp.copy(alpha = 0.22f),
              radius = maxR + 6.dp.toPx(),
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

        if (!mini) {
          muscles.indices.forEach { i ->
            val end = vertexOffset(cx, cy, maxR, i, muscles.size)
            drawLine(
              color = Color(0xFF1B2537),
              start = Offset(cx, cy),
              end = end,
              strokeWidth = 1.dp.toPx(),
            )
          }
        }

        val targetPath = polygonPath(cx, cy, muscles.size) { targetR }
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

        if (beforeScores != null) {
          val beforePath = polygonPath(cx, cy, muscles.size) { i ->
            val raw = (beforeScores[muscles[i]] ?: 0f).coerceIn(0f, MAX_SCORE)
            scoreToRadius(raw, maxR)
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
          scoreToRadius(animatedScores[i], maxR)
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

        if (!mini) {
          muscles.forEachIndexed { i, muscle ->
            val r = scoreToRadius(animatedScores[i], maxR)
            val pt = vertexOffset(cx, cy, r, i, muscles.size)
            val style = ReadinessStyle.from(
              readinessPct = readinessByMuscle[muscle] ?: 100f,
              isNeglected = muscle in neglectedMuscles,
            )
            val isHighlighted = muscle in highlightedMuscles
            if (isHighlighted && clampedMorph > 0.2f) {
              drawCircle(
                color = style.stroke.copy(alpha = 0.28f),
                radius = 7.dp.toPx(),
                center = pt,
              )
            }
            drawCircle(
              color = style.stroke,
              radius = if (isHighlighted) 4.4.dp.toPx() else 3.8.dp.toPx(),
              center = pt,
            )
            drawCircle(
              color = colors.canvas,
              radius = if (isHighlighted) 4.4.dp.toPx() else 3.8.dp.toPx(),
              center = pt,
              style = Stroke(width = 1.2.dp.toPx()),
            )
          }
        }
      }

      if (!mini) {
        val density = LocalDensity.current
        val labelRadiusPx = with(density) { (size * 0.43f).toPx() }
        muscles.forEachIndexed { i, muscle ->
          val angle = (2.0 * PI * i) / muscles.size - PI / 2.0
          val dx = (labelRadiusPx * cos(angle)).roundToInt()
          val dy = (labelRadiusPx * sin(angle)).roundToInt()
          val isNeglected = muscle in neglectedMuscles
          val labelModifier = Modifier
            .offset { IntOffset(dx, dy) }
            .clip(RoundedCornerShape(GitGoodRadii.xs))
            .then(
              if (onAxisClick != null) {
                Modifier.clickable(role = Role.Button) { onAxisClick(muscle) }
              } else {
                Modifier
              },
            )
            .padding(horizontal = 3.dp, vertical = 1.dp)
            .testTag("${tagPrefix}_axis_${muscle.name.lowercase()}")

          Text(
            text = muscle.shortLabel,
            style = typography.monoMicro,
            color = if (isNeglected) colors.neglectedInk else colors.roughDayInk,
            textAlign = TextAlign.Center,
            modifier = labelModifier,
          )
        }
      }
    }

    if (showLegend && !mini) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LegendSwatch(label = "Actual 42d", color = colors.xp)
        LegendSwatch(label = "Target 1.0×", color = colors.xp.copy(alpha = 0.55f))
        if (beforeScores != null) {
          LegendSwatch(label = "Before", color = colors.inkSecondary)
        }
      }
    }
  }
}

@Composable
private fun LegendSwatch(label: String, color: Color) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Box(
      modifier = Modifier
        .width(10.dp)
        .height(2.dp)
        .background(color),
    )
    Text(
      text = label,
      style = GitGoodTheme.typography.monoMicro,
      color = GitGoodTheme.colors.inkSecondary,
    )
  }
}

private fun scoreToRadius(score: Float, maxR: Float): Float =
  ((score / MAX_SCORE) * maxR * 1.05f).coerceIn(maxR * 0.08f, maxR)

private fun vertexOffset(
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

private fun polygonPath(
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

private const val MAX_SCORE: Float = 2.0f
private const val TARGET_RING_RATIO: Float = 0.54f
