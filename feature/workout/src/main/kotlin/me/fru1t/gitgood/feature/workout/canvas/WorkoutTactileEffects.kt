package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal const val PR_ANTICIPATE_CYCLE_MS = 2800
internal const val PR_GLOW_HALF_CYCLE_MS = 1100
internal const val PR_BURST_DURATION_MS = 1250
internal const val PR_CRACK_DURATION_MS = 550

private val EaseInOutCss = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val EaseOutCss = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val PrBurstEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val PulseEasing = CubicBezierEasing(0.4f, 0f, 0.6f, 1f)

private val ZeroFloatState: State<Float> = mutableFloatStateOf(0f)
private val OneFloatState: State<Float> = mutableFloatStateOf(1f)

internal val PrAnticipationGradientColors = listOf(
  Color(0xFF1D1811),
  Color(0xFF121721),
  Color(0xFF1C170F),
)

private val PrBurstBorderColor = Color(0xFFFEF3C7)

/** Deferred animated states for uncompleted PR-flagged rows (read only in draw/layer phases). */
@Immutable
internal data class PrAnticipationState(
  val offsetXDp: State<Float> = ZeroFloatState,
  val rotationDeg: State<Float> = ZeroFloatState,
  val glowProgress: State<Float> = ZeroFloatState,
)

/** Returns periodic PR anticipation tremble (`2.8s`) and breathing glow (`2.2s`), or idle defaults when disabled. */
@Composable
internal fun rememberPrAnticipationState(enabled: Boolean): PrAnticipationState {
  if (!enabled) return PrAnticipationState()

  val infinite = rememberInfiniteTransition(label = "pr_anticipation")
  val offsetXDp = infinite.animateFloat(
    initialValue = 0f,
    targetValue = 0f,
    animationSpec = infiniteRepeatable(
      animation = keyframes {
        durationMillis = PR_ANTICIPATE_CYCLE_MS
        0f at 0 using EaseInOutCss
        0f at 2296 using EaseInOutCss
        -1.5f at 2380 using EaseInOutCss
        1.5f at 2492 using EaseInOutCss
        -1f at 2604 using EaseInOutCss
        1f at 2716 using EaseInOutCss
        0f at PR_ANTICIPATE_CYCLE_MS
      },
      repeatMode = RepeatMode.Restart,
    ),
    label = "pr_anticipate_offset_x",
  )
  val rotationDeg = infinite.animateFloat(
    initialValue = 0f,
    targetValue = 0f,
    animationSpec = infiniteRepeatable(
      animation = keyframes {
        durationMillis = PR_ANTICIPATE_CYCLE_MS
        0f at 0 using EaseInOutCss
        0f at 2296 using EaseInOutCss
        -0.35f at 2380 using EaseInOutCss
        0.35f at 2492 using EaseInOutCss
        -0.2f at 2604 using EaseInOutCss
        0.2f at 2716 using EaseInOutCss
        0f at PR_ANTICIPATE_CYCLE_MS
      },
      repeatMode = RepeatMode.Restart,
    ),
    label = "pr_anticipate_rotation",
  )
  val glowProgress = infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = PR_GLOW_HALF_CYCLE_MS, easing = EaseInOutCss),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "pr_glow_progress",
  )
  return PrAnticipationState(offsetXDp = offsetXDp, rotationDeg = rotationDeg, glowProgress = glowProgress)
}

/** Draws a soft breathing golden halo behind PR-ready rows without recomposing on each frame. */
internal fun Modifier.prAnticipationHalo(
  enabled: Boolean,
  glowProgress: State<Float>,
  cornerRadius: Dp,
  baseColor: Color,
): Modifier = if (!enabled) this else drawBehind {
  val g = glowProgress.value
  val radiusPx = cornerRadius.toPx()
  val maxSpreadPx = lerpFloat(4.dp.toPx(), 7.dp.toPx(), g)
  val baseAlpha = lerpFloat(0.14f, 0.28f, g)
  listOf(0.35f to 0.55f, 0.70f to 0.30f, 1.0f to 0.15f).forEach { (spreadFraction, alphaWeight) ->
    val spread = maxSpreadPx * spreadFraction
    drawRoundRect(
      color = baseColor.copy(alpha = baseAlpha * alphaWeight),
      topLeft = Offset(-spread, -spread),
      size = Size(size.width + spread * 2f, size.height + spread * 2f),
      cornerRadius = CornerRadius(radiusPx + spread, radiusPx + spread),
    )
  }
}

/** Draws the breathing `1dp -> 1.5dp` gold border in draw phase without recomposing the row. */
internal fun Modifier.prAnticipationBorder(
  enabled: Boolean,
  glowProgress: State<Float>,
  cornerRadius: Dp,
  baseColor: Color,
  highlightColor: Color,
): Modifier = if (!enabled) this else drawWithContent {
  drawContent()
  val g = glowProgress.value
  val strokePx = lerpFloat(1.dp.toPx(), 1.5.dp.toPx(), g)
  val halfStroke = strokePx / 2f
  val innerRadius = (cornerRadius.toPx() - halfStroke).coerceAtLeast(0f)
  drawRoundRect(
    color = lerp(baseColor.copy(alpha = 0.42f), highlightColor.copy(alpha = 0.78f), g),
    topLeft = Offset(halfStroke, halfStroke),
    size = Size(size.width - strokePx, size.height - strokePx),
    cornerRadius = CornerRadius(innerRadius, innerRadius),
    style = Stroke(width = strokePx),
  )
}

/** Deferred progress states for PR completion pill burst (`1.25s`) and golden row crack (`0.55s`). */
@Immutable
internal data class PrCompletionBurstState(
  val burstProgress: State<Float> = ZeroFloatState,
  val crackProgress: State<Float> = ZeroFloatState,
)

/** Drives one-shot `prFlyBurst` and `prRowCrack` animations only while [isBursting] is true. */
@Composable
internal fun rememberPrCompletionBurstState(
  isBursting: Boolean,
  onFinished: () -> Unit = {},
): PrCompletionBurstState {
  if (!isBursting) return PrCompletionBurstState()

  val burstAnim = remember { Animatable(0f) }
  val crackAnim = remember { Animatable(0f) }
  val currentOnFinished by rememberUpdatedState(onFinished)
  LaunchedEffect(Unit) {
    burstAnim.snapTo(0f)
    crackAnim.snapTo(0f)
    val burstJob = launch { burstAnim.animateTo(1f, tween(PR_BURST_DURATION_MS, easing = PrBurstEasing)) }
    val crackJob = launch { crackAnim.animateTo(1f, tween(PR_CRACK_DURATION_MS, easing = EaseOutCss)) }
    burstJob.join()
    crackJob.join()
    currentOnFinished()
  }
  return PrCompletionBurstState(burstProgress = burstAnim.asState(), crackProgress = crackAnim.asState())
}

/** Applies the brief `prRowCrack` scale pop (`1.0 -> 1.022 -> 1.0`) and golden ring flash. */
internal fun Modifier.prRowCrackEffect(
  crackProgress: State<Float>,
  active: Boolean,
  cornerRadius: Dp,
  highlightColor: Color,
): Modifier = if (!active) this else graphicsLayer {
  val scale = 1f + 0.022f * evalCrackPeak(crackProgress.value)
  scaleX = scale
  scaleY = scale
}
  .drawBehind {
    val peak = evalCrackPeak(crackProgress.value)
    if (peak <= 0f) return@drawBehind
    val radiusPx = cornerRadius.toPx()
    val maxSpread = 8.dp.toPx() * peak
    val glowAlpha = 0.45f * peak
    listOf(0.55f to 0.6f, 1.0f to 0.35f).forEach { (spreadFraction, weight) ->
      val spread = maxSpread * spreadFraction
      drawRoundRect(
        color = highlightColor.copy(alpha = glowAlpha * weight),
        topLeft = Offset(-spread, -spread),
        size = Size(size.width + spread * 2f, size.height + spread * 2f),
        cornerRadius = CornerRadius(radiusPx + spread, radiusPx + spread),
      )
    }
  }
  .drawWithContent {
    drawContent()
    val peak = evalCrackPeak(crackProgress.value)
    if (peak <= 0f) return@drawWithContent
    val strokePx = 2.dp.toPx()
    val halfStroke = strokePx / 2f
    val radiusPx = cornerRadius.toPx()
    drawRoundRect(
      color = highlightColor.copy(alpha = peak),
      topLeft = Offset(-halfStroke, -halfStroke),
      size = Size(size.width + strokePx, size.height + strokePx),
      cornerRadius = CornerRadius(radiusPx + halfStroke, radiusPx + halfStroke),
      style = Stroke(width = strokePx),
    )
  }

/** Floating gold `PR!` celebration pill following the `prFlyBurst` trajectory. */
@Composable
internal fun PrCompletionBurstPill(
  setId: String,
  burstProgress: State<Float>,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.full),
    color = colors.legendaryHi,
    contentColor = colors.inkInverse,
    border = BorderStroke(1.dp, PrBurstBorderColor),
    shadowElevation = 8.dp,
    modifier = modifier
      .graphicsLayer {
        val p = burstProgress.value.coerceIn(0f, 1f)
        alpha = evalPrBurst(p, 0f, 1f, 1f, 0f)
        translationY = evalPrBurst(p, 6f, -18f, -34f, -52f).dp.toPx()
        val s = evalPrBurst(p, 0.6f, 1.25f, 1.05f, 0.9f)
        scaleX = s
        scaleY = s
        rotationZ = evalPrBurst(p, -8f, 4f, -2f, 0f)
      }
      .testTag("workout_set_${setId}_pr_burst"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GitGoodIcon(GitGoodIconType.BOLT, contentDescription = null, tint = colors.inkInverse, size = 14.dp)
      Text("PR!", style = typography.bodyMd.copy(fontWeight = FontWeight.ExtraBold), color = colors.inkInverse)
    }
  }
}

/** Returns deferred pulsing dot alpha (`1.0 -> 0.45 -> 1.0`, `2s` cycle) only when [isLive] is true. */
@Composable
internal fun rememberLiveDotAlpha(isLive: Boolean): State<Float> {
  if (!isLive) return OneFloatState
  val infinite = rememberInfiniteTransition(label = "workout_live_dot")
  return infinite.animateFloat(
    initialValue = 1f,
    targetValue = 0.45f,
    animationSpec = infiniteRepeatable(
      animation = tween(durationMillis = 1000, easing = PulseEasing),
      repeatMode = RepeatMode.Reverse,
    ),
    label = "workout_live_dot_alpha",
  )
}

private fun evalCrackPeak(crackProgress: Float): Float = if (crackProgress <= 0.25f) {
  (crackProgress / 0.25f).coerceIn(0f, 1f)
} else {
  (1f - (crackProgress - 0.25f) / 0.75f).coerceIn(0f, 1f)
}

private fun evalPrBurst(p: Float, v0: Float, v22: Float, v68: Float, v100: Float): Float = when {
  p < 0.22f -> lerpFloat(v0, v22, p / 0.22f)
  p < 0.68f -> lerpFloat(v22, v68, (p - 0.22f) / 0.46f)
  else -> lerpFloat(v68, v100, (p - 0.68f) / 0.32f)
}

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
  start + (stop - start) * fraction
