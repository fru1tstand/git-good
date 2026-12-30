package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.InfiniteTransition
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Ambient HUD backdrop rendering `2..10` dimmed, spinning 2D & projected 3D geometric
 * wireframes drifting in varied directions with multi-depth scroll parallax.
 *
 * All [State] and [scrollOffsetPx] values are read strictly inside [Modifier.drawBehind] so
 * continuous animation frames never trigger parent recompositions.
 */
@Composable
fun FloatingGeometricBackdrop(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = GitGoodRadii.lg,
  shapeCount: Int = 7,
  seed: Int = 42,
  scrollOffsetPx: () -> Float = { 0f },
  testTag: String = "floating_geometric_backdrop",
) {
  val colors = GitGoodTheme.colors
  val count = shapeCount.coerceIn(2, 10)
  val shapes = remember(count, seed) { buildFloatingShapes(count, seed) }
  val transition = rememberInfiniteTransition(label = "floating_geometric_backdrop")
  val windowTopY = remember { mutableFloatStateOf(Float.NaN) }

  val phaseA = transition.rememberGeoPhase(durationMs = 19_000, label = "geo_phase_a")
  val phaseB = transition.rememberGeoPhase(durationMs = 29_000, label = "geo_phase_b")
  val phaseC = transition.rememberGeoPhase(durationMs = 37_000, label = "geo_phase_c")

  Spacer(
    modifier = modifier
      .clip(RoundedCornerShape(cornerRadius))
      .onGloballyPositioned { coords ->
        if (coords.isAttached) {
          windowTopY.floatValue = coords.positionInWindow().y
        }
      }
      .testTag(testTag)
      .drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        val topY = windowTopY.floatValue
        val scroll = (if (topY.isFinite()) -topY else 0f) + scrollOffsetPx()
        val pA = phaseA.value
        val pB = phaseB.value
        val pC = phaseC.value
        shapes.forEach { spec ->
          val phase = when (spec.clockIndex) {
            0 -> pA
            1 -> pB
            else -> pC
          }
          drawFloatingShape(
            spec = spec,
            phase = phase,
            scrollOffsetPx = scroll,
            baseColor = spec.accent.resolveColor(colors),
          )
        }
      },
  )
}

@Composable
private fun InfiniteTransition.rememberGeoPhase(durationMs: Int, label: String): State<Float> =
  animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = durationMs, easing = LinearEasing),
      repeatMode = RepeatMode.Restart,
    ),
    label = label,
  )
