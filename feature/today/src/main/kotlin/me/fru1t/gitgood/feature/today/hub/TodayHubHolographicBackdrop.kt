package me.fru1t.gitgood.feature.today.hub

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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val TWO_PI = (2.0 * PI).toFloat()
private const val PI_F = PI.toFloat()

/**
 * Slow-motion holographic foil backdrop for [UnifiedCharacterCard].
 *
 * Animated [State] values are read strictly inside [Modifier.drawBehind] so continuous frames
 * never trigger recompositions of the character card hierarchy.
 */
@Composable
internal fun TodayHubHolographicBackdrop(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = GitGoodRadii.lg,
) {
  val colors = GitGoodTheme.colors
  val transition = rememberInfiniteTransition(label = "today_character_holo_backdrop")

  // Pairwise coprime periods (15s, 17s, 19s, 23s) keep motion hypnotic without obvious repeats.
  val auroraPhaseA = transition.rememberHoloPhase(durationMs = 17_000, label = "holo_aurora_a")
  val auroraPhaseB = transition.rememberHoloPhase(durationMs = 23_000, label = "holo_aurora_b")
  val sheenPhase = transition.rememberHoloPhase(durationMs = 15_000, label = "holo_sheen_sweep")
  val rimPhase = transition.rememberHoloPhase(durationMs = 19_000, label = "holo_rim_glint")

  Spacer(
    modifier = modifier
      .clip(RoundedCornerShape(cornerRadius))
      .testTag("today_character_holo_backdrop")
      .drawBehind {
        if (size.width <= 0f || size.height <= 0f) return@drawBehind
        drawHolographicBackdrop(
          colors = colors,
          cornerRadiusPx = cornerRadius.toPx(),
          phaseA = auroraPhaseA.value,
          phaseB = auroraPhaseB.value,
          sheenPhase = sheenPhase.value,
          rimPhase = rimPhase.value,
        )
      },
  )
}

@Composable
private fun InfiniteTransition.rememberHoloPhase(
  durationMs: Int,
  label: String,
): State<Float> = animateFloat(
  initialValue = 0f,
  targetValue = 1f,
  animationSpec = infiniteRepeatable(
    animation = tween(durationMillis = durationMs, easing = LinearEasing),
    repeatMode = RepeatMode.Restart,
  ),
  label = label,
)

private fun DrawScope.drawHolographicBackdrop(
  colors: GitGoodColors,
  cornerRadiusPx: Float,
  phaseA: Float,
  phaseB: Float,
  sheenPhase: Float,
  rimPhase: Float,
) {
  val w = size.width
  val h = size.height
  val maxDim = max(w, h)
  val angleA = phaseA * TWO_PI
  val angleB = phaseB * TWO_PI
  val angleRim = rimPhase * TWO_PI

  // 1. Anodized obsidian base depth so holographic refractions stay crisp behind foreground HUD.
  drawRect(
    brush = Brush.verticalGradient(
      0.0f to colors.card,
      0.42f to colors.elevated.copy(alpha = 0.42f),
      1.0f to colors.canvas.copy(alpha = 0.90f),
    ),
  )

  // 2. Slow-drifting radial aurora / nebula glows strictly using Obsidian Forge accent tokens.
  drawAuroraGlow(
    center = Offset(w * (0.28f + 0.24f * cos(angleA)), h * (0.24f + 0.18f * sin(angleB))),
    radius = maxDim * 0.68f,
    coreColor = colors.xp.copy(alpha = 0.145f),
    midColor = colors.xpHi.copy(alpha = 0.055f),
  )
  drawAuroraGlow(
    center = Offset(w * (0.74f + 0.22f * cos(angleB + 1.9f)), h * (0.34f + 0.22f * sin(angleA + 0.8f))),
    radius = maxDim * 0.64f,
    coreColor = colors.failure.copy(alpha = 0.135f),
    midColor = colors.supersetSlotB.copy(alpha = 0.050f),
  )
  drawAuroraGlow(
    center = Offset(w * (0.56f + 0.26f * sin(angleA + 2.6f)), h * (0.74f + 0.16f * cos(angleB + 1.1f))),
    radius = maxDim * 0.62f,
    coreColor = colors.modifier.copy(alpha = 0.125f),
    midColor = colors.commit.copy(alpha = 0.045f),
  )
  drawAuroraGlow(
    center = Offset(w * (0.22f + 0.24f * cos(angleRim + 3.4f)), h * (0.64f + 0.20f * sin(angleB + 2.3f))),
    radius = maxDim * 0.56f,
    coreColor = colors.cardio.copy(alpha = 0.095f),
    midColor = colors.supersetSlotD.copy(alpha = 0.038f),
  )
  drawAuroraGlow(
    center = Offset(w * (0.52f + 0.28f * cos(angleRim + 0.6f)), h * (0.46f + 0.20f * sin(angleA + 3.7f))),
    radius = maxDim * 0.48f,
    coreColor = colors.legendary.copy(alpha = 0.075f),
    midColor = colors.legendaryHi.copy(alpha = 0.028f),
  )

  // 3. Staggered continuous diagonal prismatic foil light bands (seamless sin envelope).
  val primaryBandPos = drawPrismaticLightBand(colors, sheenPhase, intensity = 1.0f, invertSpectrum = false)
  val secondaryBandPos = drawPrismaticLightBand(colors, (sheenPhase + 0.5f) % 1f, intensity = 0.72f, invertSpectrum = true)

  // 4. Fine holographic micro-diffraction lines catching the drifting prismatic sheen.
  drawHolographicMicroDiffraction(colors, primaryBandPos, secondaryBandPos)

  // 5. Animated prismatic rim glint along the rounded card perimeter.
  drawPrismaticRimSheen(colors, cornerRadiusPx, angleRim)
}

private fun DrawScope.drawAuroraGlow(center: Offset, radius: Float, coreColor: Color, midColor: Color) {
  val safeRadius = radius.coerceAtLeast(1f)
  drawCircle(
    brush = Brush.radialGradient(
      0.0f to coreColor,
      0.52f to midColor,
      1.0f to Color.Transparent,
      center = center,
      radius = safeRadius,
    ),
    radius = safeRadius,
    center = center,
  )
}

private fun DrawScope.drawPrismaticLightBand(
  colors: GitGoodColors,
  phase: Float,
  intensity: Float,
  invertSpectrum: Boolean,
): Float {
  val w = size.width
  val h = size.height
  val env = sin(phase * PI_F).coerceIn(0f, 1f) * intensity
  val bandPos = -0.35f + 1.70f * phase
  if (env <= 0.004f) return bandPos

  val cx = w * bandPos
  val cy = h * (0.14f + 0.72f * bandPos)
  val spanX = w * if (invertSpectrum) 0.48f else 0.42f
  val spanY = h * if (invertSpectrum) 0.22f else 0.26f
  val start = Offset(cx - spanX, cy - spanY)
  val end = Offset(cx + spanX, cy + spanY)

  val brush = if (!invertSpectrum) {
    Brush.linearGradient(
      0.00f to Color.Transparent,
      0.18f to colors.xp.copy(alpha = 0.095f * env),
      0.34f to colors.modifier.copy(alpha = 0.105f * env),
      0.48f to colors.inkPrimary.copy(alpha = 0.062f * env),
      0.60f to colors.failure.copy(alpha = 0.105f * env),
      0.74f to colors.cardio.copy(alpha = 0.088f * env),
      0.86f to colors.legendary.copy(alpha = 0.072f * env),
      1.00f to Color.Transparent,
      start = start,
      end = end,
    )
  } else {
    Brush.linearGradient(
      0.00f to Color.Transparent,
      0.20f to colors.legendary.copy(alpha = 0.075f * env),
      0.38f to colors.cardio.copy(alpha = 0.085f * env),
      0.50f to colors.xpHi.copy(alpha = 0.075f * env),
      0.66f to colors.failure.copy(alpha = 0.095f * env),
      0.84f to colors.commit.copy(alpha = 0.070f * env),
      1.00f to Color.Transparent,
      start = start,
      end = end,
    )
  }
  drawRect(brush = brush)
  return bandPos
}

private fun DrawScope.drawHolographicMicroDiffraction(
  colors: GitGoodColors,
  primaryBandPos: Float,
  secondaryBandPos: Float,
) {
  val w = size.width
  val h = size.height
  val diagStepPx = 14.dp.toPx().coerceAtLeast(8f)
  val strokePx = 0.75.dp.toPx()
  val totalSpan = w + h

  var d = 0f
  while (d <= totalSpan) {
    val normPos = d / totalSpan
    val p1 = (1f - abs(normPos - primaryBandPos) / 0.24f).coerceIn(0f, 1f)
    val p2 = (1f - abs(normPos - secondaryBandPos) / 0.24f).coerceIn(0f, 1f)
    val catchStrength = max(p1, p2 * 0.75f)
    val lineColor = if (catchStrength > 0.15f) {
      colors.xpHi.copy(alpha = 0.022f + 0.078f * catchStrength)
    } else {
      colors.borderStrong.copy(alpha = 0.045f)
    }
    val startX = (d - h).coerceAtLeast(0f)
    val endX = d.coerceAtMost(w)
    drawLine(
      color = lineColor,
      start = Offset(startX, (d - startX).coerceIn(0f, h)),
      end = Offset(endX, (d - endX).coerceIn(0f, h)),
      strokeWidth = strokePx,
    )
    d += diagStepPx
  }

  val scanStepPx = 20.dp.toPx().coerceAtLeast(12f)
  val scanColor = colors.inkPrimary.copy(alpha = 0.018f)
  var y = scanStepPx
  while (y < h) {
    drawLine(color = scanColor, start = Offset(0f, y), end = Offset(w, y), strokeWidth = strokePx)
    y += scanStepPx
  }
}

private fun DrawScope.drawPrismaticRimSheen(colors: GitGoodColors, cornerRadiusPx: Float, angleRim: Float) {
  val w = size.width
  val h = size.height
  val strokeWidth = 1.25.dp.toPx()
  val inset = strokeWidth * 0.6f
  if (w <= inset * 2f || h <= inset * 2f) return

  val dx = cos(angleRim) * w * 0.55f
  val dy = sin(angleRim) * h * 0.55f
  val center = Offset(w * 0.5f, h * 0.5f)
  val rimBrush = Brush.linearGradient(
    0.00f to colors.xp.copy(alpha = 0.34f),
    0.22f to colors.failure.copy(alpha = 0.22f),
    0.46f to colors.modifier.copy(alpha = 0.26f),
    0.68f to colors.cardio.copy(alpha = 0.20f),
    0.86f to colors.legendary.copy(alpha = 0.26f),
    1.00f to colors.xpHi.copy(alpha = 0.32f),
    start = Offset(center.x - dx, center.y - dy),
    end = Offset(center.x + dx, center.y + dy),
  )
  val innerRadius = (cornerRadiusPx - inset).coerceAtLeast(0f)
  drawRoundRect(
    brush = rimBrush,
    topLeft = Offset(inset, inset),
    size = Size(w - inset * 2f, h - inset * 2f),
    cornerRadius = CornerRadius(innerRadius, innerRadius),
    style = Stroke(width = strokeWidth),
  )
}
