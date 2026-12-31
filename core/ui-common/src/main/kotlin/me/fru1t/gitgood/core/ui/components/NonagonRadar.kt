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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * 9-axis Nonagon radar plotting raw 42-day muscle capacity shares (`0%..100%`) on a fixed
 * logarithmic scale (`22% -> 75% radius`) against the asymmetric [targetShares] polygon, with
 * optional [beforeShares] ghost polygon for Debrief comparisons.
 *
 * Supports both compact `34.dp` mini preview mode and interactive `~210.dp` full mode.
 */
@Composable
fun NonagonRadar(
  shares: Map<MajorMuscleGroup, Float>,
  modifier: Modifier = Modifier,
  targetShares: Map<MajorMuscleGroup, Float> = defaultNonagonTargetShares(),
  beforeShares: Map<MajorMuscleGroup, Float>? = null,
  readinessByMuscle: Map<MajorMuscleGroup, Float> = emptyMap(),
  neglectedMuscles: Set<MajorMuscleGroup> = emptySet(),
  highlightedMuscles: Set<MajorMuscleGroup> = emptySet(),
  morphProgress: Float = 1f,
  mini: Boolean = false,
  size: Dp = if (mini) 34.dp else 210.dp,
  showLegend: Boolean = !mini,
  actualLegendLabel: String = "Actual 42d",
  onAxisClick: ((MajorMuscleGroup) -> Unit)? = null,
  tagPrefix: String = "nonagon_radar",
  detailAlpha: Float = 1f,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val muscles = MajorMuscleGroup.entries
  val clampedMorph = morphProgress.coerceIn(0f, 1f)
  val clampedDetail = detailAlpha.coerceIn(0f, 1f)

  val spinTransition = rememberInfiniteTransition(label = "nonagon_hud_spin")
  val outerRingDegState = spinTransition.animateFloat(
    initialValue = 0f,
    targetValue = 360f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 24_000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = "nonagon_outer_ring_deg",
  )

  val animatedShares = if (beforeShares != null) {
    muscles.map { muscle ->
      val rawAfter = (shares[muscle] ?: 0f).coerceIn(0f, 1f)
      val rawBefore = (beforeShares[muscle] ?: rawAfter).coerceIn(0f, 1f)
      rawBefore + (rawAfter - rawBefore) * clampedMorph
    }
  } else {
    muscles.map { muscle ->
      val rawAfter = (shares[muscle] ?: 0f).coerceIn(0f, 1f)
      val animated by animateFloatAsState(
        targetValue = rawAfter,
        animationSpec = tween(durationMillis = 360),
        label = "nonagon_${muscle.name}",
      )
      animated
    }
  }

  Column(
    modifier = modifier.testTag(tagPrefix),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (mini) {
      Canvas(
        modifier = Modifier
          .size(size)
          .semantics { contentDescription = "9-Muscle Balance Nonagon Radar" },
      ) {
        drawNonagonRadarCanvas(
          muscles = muscles,
          maxR = this.size.minDimension * 0.38f,
          colors = colors,
          mini = true,
          outerRingDegState = outerRingDegState,
          targetShares = targetShares,
          beforeShares = beforeShares,
          animatedShares = animatedShares,
          readinessByMuscle = readinessByMuscle,
          neglectedMuscles = neglectedMuscles,
          highlightedMuscles = highlightedMuscles,
          clampedMorph = clampedMorph,
        )
      }
    } else {
      val layoutRadiusHolder = remember { object { var maxR = 0f } }
      val gapPx = remember(density) { with(density) { 6.dp.toPx() } }
      val fallbackSizePx = remember(density, size) { with(density) { size.roundToPx() } }

      Layout(
        modifier = Modifier
          .size(size)
          .semantics { contentDescription = "9-Muscle Balance Nonagon Radar" }
          .drawBehind {
            drawNonagonRadarCanvas(
              muscles = muscles,
              maxR = layoutRadiusHolder.maxR,
              colors = colors,
              mini = false,
              outerRingDegState = outerRingDegState,
              targetShares = targetShares,
              beforeShares = beforeShares,
              animatedShares = animatedShares,
              readinessByMuscle = readinessByMuscle,
              neglectedMuscles = neglectedMuscles,
              highlightedMuscles = highlightedMuscles,
              clampedMorph = clampedMorph,
              detailAlpha = clampedDetail,
            )
          },
        content = {
          muscles.forEach { muscle ->
            val isNeglected = muscle in neglectedMuscles
            Text(
              text = muscle.shortLabel,
              style = typography.monoMicro,
              color = if (isNeglected) colors.neglectedInk else colors.roughDayInk,
              textAlign = TextAlign.Center,
              modifier = Modifier
                .graphicsLayer { alpha = clampedDetail }
                .clip(RoundedCornerShape(GitGoodRadii.xs))
                .then(
                  if (onAxisClick != null) {
                    Modifier.clickable(enabled = clampedDetail > 0.5f, role = Role.Button) {
                      onAxisClick(muscle)
                    }
                  } else {
                    Modifier
                  },
                )
                .padding(horizontal = 3.dp, vertical = 1.dp)
                .testTag("${tagPrefix}_axis_${muscle.name.lowercase()}"),
            )
          }
        },
      ) { measurables, constraints ->
        val boxW = if (constraints.hasBoundedWidth) constraints.maxWidth else fallbackSizePx
        val boxH = if (constraints.hasBoundedHeight) constraints.maxHeight else fallbackSizePx
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        val cx = boxW / 2f
        val cy = boxH / 2f

        var rText = min(cx, cy)
        placeables.forEachIndexed { i, p ->
          val angle = (2.0 * PI * i) / muscles.size - PI / 2.0
          val cosA = cos(angle).toFloat()
          val sinA = sin(angle).toFloat()
          val halfW = p.width / 2f
          val halfH = p.height / 2f
          if (abs(cosA) >= 1e-3f) {
            val availX = if (cosA > 0f) boxW - cx - halfW else cx - halfW
            rText = min(rText, availX / abs(cosA))
          }
          if (abs(sinA) >= 1e-3f) {
            val availY = if (sinA > 0f) boxH - cy - halfH else cy - halfH
            rText = min(rText, availY / abs(sinA))
          }
        }
        rText = rText.coerceAtLeast(1f)

        var maxVertexR = rText
        placeables.forEachIndexed { i, p ->
          val angle = (2.0 * PI * i) / muscles.size - PI / 2.0
          val radialHalf = 0.5f * (p.width * abs(cos(angle).toFloat()) + p.height * abs(sin(angle).toFloat()))
          maxVertexR = min(maxVertexR, rText - radialHalf - gapPx)
        }
        layoutRadiusHolder.maxR = (maxVertexR / NONAGON_MAX_OVERFLOW_RATIO).coerceAtLeast(1f)

        layout(boxW, boxH) {
          placeables.forEachIndexed { i, p ->
            val angle = (2.0 * PI * i) / muscles.size - PI / 2.0
            val rawX = (cx + rText * cos(angle).toFloat() - p.width / 2f).roundToInt()
            val rawY = (cy + rText * sin(angle).toFloat() - p.height / 2f).roundToInt()
            p.placeRelative(
              x = rawX.coerceIn(0, (boxW - p.width).coerceAtLeast(0)),
              y = rawY.coerceIn(0, (boxH - p.height).coerceAtLeast(0)),
            )
          }
        }
      }
    }

    if (showLegend && !mini) {
      Row(
        modifier = Modifier.graphicsLayer { alpha = clampedDetail },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LegendSwatch(label = actualLegendLabel, color = colors.xp)
        LegendSwatch(label = "Target", color = colors.xp.copy(alpha = 0.55f))
        if (beforeShares != null) {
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
