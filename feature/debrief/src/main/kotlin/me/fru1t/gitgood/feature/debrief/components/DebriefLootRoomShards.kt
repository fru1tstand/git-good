package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

/** Burst shard definition mirroring `design-prototype/index.html` L10601–10608. */
internal data class SeasonBarShardSpec(
  val leftFraction: Float,
  val deltaXDp: Float,
  val deltaYDp: Float,
  val color: Color,
)

/** Keyframe transform output mirroring CSS `@keyframes barGlowExplode` (`index.html` L193–198). */
internal data class BarExplodeTransform(
  val scaleY: Float,
  val translationXFraction: Float,
  val alpha: Float,
  val glowStrength: Float,
)

internal val SEASON_BAR_SHARDS: List<SeasonBarShardSpec> = listOf(
  SeasonBarShardSpec(0.12f, -24f, -34f, Color.White),
  SeasonBarShardSpec(0.26f, -12f, -44f, Color(0xFFFDE047)),
  SeasonBarShardSpec(0.42f, 6f, -38f, Color(0xFF38BDF8)),
  SeasonBarShardSpec(0.56f, 14f, -48f, Color.White),
  SeasonBarShardSpec(0.72f, 20f, -36f, Color(0xFFFBBF24)),
  SeasonBarShardSpec(0.86f, 32f, -32f, Color(0xFF22C55E)),
  SeasonBarShardSpec(0.34f, -18f, 24f, Color(0xFFFDE047)),
  SeasonBarShardSpec(0.66f, 18f, 22f, Color.White),
)

internal val BAR_EXPLODE_EASE = CubicBezierEasing(0.32f, 0.08f, 0.24f, 1f)
private val SHARD_BURST_EASE = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * Evaluates the `barGlowExplode` transform at normalized [progress] in `0f..1f`:
 * - `0.00 -> 0.38`: vertical swell (`1.0 -> 2.1`) and white/gold peak flash
 * - `0.38 -> 0.70`: sweep starts right (`0 -> 0.14`) as height settles (`2.1 -> 1.3`)
 * - `0.70 -> 1.00`: explodes out right (`0.14 -> 1.15`) and fades to `0`
 */
internal fun evaluateBarExplodeOut(progress: Float): BarExplodeTransform {
  val p = progress.coerceIn(0f, 1f)
  return when {
    p <= 0.38f -> {
      val t = p / 0.38f
      BarExplodeTransform(
        scaleY = 1f + 1.1f * t,
        translationXFraction = 0f,
        alpha = 1f,
        glowStrength = 0.4f + 0.6f * t,
      )
    }
    p <= 0.70f -> {
      val t = (p - 0.38f) / 0.32f
      BarExplodeTransform(
        scaleY = 2.1f - 0.8f * t,
        translationXFraction = 0.14f * t,
        alpha = 1f - 0.15f * t,
        glowStrength = 1f - 0.25f * t,
      )
    }
    else -> {
      val t = (p - 0.70f) / 0.30f
      BarExplodeTransform(
        scaleY = 1.3f - 0.45f * t,
        translationXFraction = 0.14f + 1.01f * t,
        alpha = (0.85f * (1f - t)).coerceIn(0f, 1f),
        glowStrength = (0.75f * (1f - t)).coerceIn(0f, 1f),
      )
    }
  }
}

/** Staggers each shard across the normalized `0f..1f` burst progress so all shards finish by `1f`. */
internal fun evaluateShardProgress(
  rawProgress: Float,
  index: Int,
  totalCount: Int = SEASON_BAR_SHARDS.size,
): Float {
  val staggerStep = 0.025f
  val activeSpan = (1f - (totalCount - 1).coerceAtLeast(0) * staggerStep).coerceAtLeast(0.2f)
  val start = index.coerceAtLeast(0) * staggerStep
  return ((rawProgress.coerceIn(0f, 1f) - start) / activeSpan).coerceIn(0f, 1f)
}

/** Renders the 8 glowing burst shards erupting across the full width of the Season XP bar. */
@Composable
internal fun SeasonBarExplosionShards(rawProgress: Float) {
  val density = LocalDensity.current
  BoxWithConstraints(
    modifier = Modifier
      .fillMaxWidth()
      .height(10.dp)
      .testTag("debrief_loot_room_season_shards"),
  ) {
    val trackWidthPx = constraints.maxWidth.toFloat()
    SEASON_BAR_SHARDS.forEachIndexed { idx, spec ->
      val local = evaluateShardProgress(rawProgress, idx)
      val eased = SHARD_BURST_EASE.transform(local)
      val scale = 1.1f + (0.15f - 1.1f) * eased
      val alpha = (1f - eased).coerceIn(0f, 1f)
      Box(
        modifier = Modifier
          .align(Alignment.CenterStart)
          .graphicsLayer {
            translationX = (trackWidthPx * spec.leftFraction) +
              with(density) { (spec.deltaXDp * eased).dp.toPx() }
            translationY = with(density) { (spec.deltaYDp * eased).dp.toPx() }
            scaleX = scale
            scaleY = scale
            rotationZ = eased * 140f
            this.alpha = alpha
          }
          .size(8.dp)
          .drawBehind {
            drawCircle(
              brush = Brush.radialGradient(
                colors = listOf(Color.White.copy(alpha = 0.85f), spec.color.copy(alpha = 0.4f), Color.Transparent),
                radius = size.maxDimension * 1.4f,
              ),
              radius = size.maxDimension * 1.4f,
            )
          }
          .clip(RoundedCornerShape(2.dp))
          .background(spec.color),
      )
    }
  }
}
