package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.sin
import kotlinx.coroutines.launch

/**
 * Compatibility overload accepting a static [lidOpenAmt] float (e.g. `1f` inside the Loot Room)
 * and delegating to the deferred-read [DebriefLootChest3D] variant.
 */
@Composable
internal fun DebriefLootChest3D(
  lidOpenAmt: Float,
  primed: Boolean,
  size: Dp = 156.dp,
  spitKey: Int = 0,
  modifier: Modifier = Modifier,
) {
  DebriefLootChest3D(
    lidOpenAmtProvider = { lidOpenAmt },
    primed = primed,
    size = size,
    spitKey = spitKey,
    modifier = modifier,
  )
}

/**
 * Futuristic 3D Isometric Titanium Vault Loot Chest with:
 * - Deferred idle hover breathe (`-4.dp` hover, `1.0 -> 1.022` scale, pedestal aura pulse)
 * - Interactive hologram lid dissolution (`0f -> 0.56f -> 1f`) into plasma cone & matrix beams
 * - Primed excited shake + pulsing white ring when held to full charge
 * - Detached glow halo pulse + squash-and-stretch recoil whenever [spitKey] increments.
 *
 * All infinite transition & animatable reads are deferred into `graphicsLayer {}` / `Canvas {}`
 * so Robolectric tests never stall on composition-phase infinite loops.
 */
@Composable
internal fun DebriefLootChest3D(
  lidOpenAmtProvider: () -> Float,
  primed: Boolean,
  size: Dp = 156.dp,
  spitKey: Int = 0,
  modifier: Modifier = Modifier,
) {
  val hoverPx = with(LocalDensity.current) { 4.dp.toPx() }
  val infinite = rememberInfiniteTransition(label = "loot_chest_3d")
  val idleBounceState = infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
    label = "chest_idle_bounce",
  )
  val shakePhaseState = infinite.animateFloat(
    initialValue = 0f,
    targetValue = 6.283f,
    animationSpec = infiniteRepeatable(tween(260, easing = LinearEasing), RepeatMode.Restart),
    label = "chest_excited_shake",
  )
  val matrixClockState = infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Restart),
    label = "chest_matrix_beams",
  )
  val pingPhaseState = infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(
      tween(1100, easing = CubicBezierEasing(0f, 0f, 0.2f, 1f)),
      RepeatMode.Restart,
    ),
    label = "chest_primed_ping",
  )

  val recoilScaleX = remember { Animatable(1f) }
  val recoilScaleY = remember { Animatable(1f) }
  val recoilTy = remember { Animatable(0f) }
  val haloPulseScale = remember { Animatable(1f) }

  LaunchedEffect(spitKey) {
    if (spitKey <= 0) return@LaunchedEffect
    val ease = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
    launch {
      recoilScaleX.snapTo(1f)
      recoilScaleX.animateTo(1.13f, tween(95, easing = ease))
      recoilScaleX.animateTo(0.95f, tween(110, easing = ease))
      recoilScaleX.animateTo(1f, tween(140, easing = ease))
    }
    launch {
      recoilScaleY.snapTo(1f)
      recoilScaleY.animateTo(0.87f, tween(95, easing = ease))
      recoilScaleY.animateTo(1.08f, tween(110, easing = ease))
      recoilScaleY.animateTo(1f, tween(140, easing = ease))
    }
    launch {
      recoilTy.snapTo(0f)
      recoilTy.animateTo(6f, tween(95))
      recoilTy.animateTo(-7f, tween(110))
      recoilTy.animateTo(0f, tween(140))
    }
    launch {
      haloPulseScale.snapTo(1f)
      haloPulseScale.animateTo(1.42f, tween(160, easing = ease))
      haloPulseScale.animateTo(1f, tween(280, easing = ease))
    }
  }

  Box(
    modifier = modifier.size(width = size, height = size * 0.88f),
    contentAlignment = Alignment.Center,
  ) {
    // Detached radiating white-cyan glow halo (all animated reads deferred to graphicsLayer)
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          val clamped = lidOpenAmtProvider().coerceIn(0f, 1f)
          val strength = when {
            primed -> 1f
            clamped >= 0.95f -> 0.72f
            else -> (clamped * 1.35f).coerceIn(0f, 1f)
          }
          scaleX = haloPulseScale.value * 1.45f
          scaleY = haloPulseScale.value * 1.45f
          alpha = if (strength > 0.04f) strength else 0f
        },
    ) {
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Color.White.copy(alpha = 0.65f),
            Color(0xFFE0F2FE).copy(alpha = 0.34f),
            Color(0xFF38BDF8).copy(alpha = 0.12f),
            Color.Transparent,
          ),
          center = center,
          radius = this.size.minDimension * 0.65f,
        ),
        radius = this.size.minDimension * 0.65f,
        center = center,
      )
    }

    // Expanding pulse ring when locked primed
    if (primed) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val ping = pingPhaseState.value
        val r = this.size.minDimension * (0.44f + ping * 0.36f)
        drawCircle(
          color = Color.White.copy(alpha = (1f - ping) * 0.85f),
          radius = r,
          center = center,
          style = Stroke(width = 2.dp.toPx()),
        )
      }
    }

    // Isometric 3D Titanium Vault + Dissolving Wireframe Hologram Lid + Rising Matrix Beams
    Canvas(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          val clamped = lidOpenAmtProvider().coerceIn(0f, 1f)
          val idle = idleBounceState.value
          val shake = shakePhaseState.value
          val idleScale = 1f + idle * 0.022f
          translationX = if (primed) sin(shake * 2f) * 5.5f else 0f
          translationY = when {
            spitKey > 0 -> recoilTy.value
            primed -> sin(shake * 3f) * 3.5f
            clamped == 0f -> -idle * hoverPx
            else -> 0f
          }
          rotationZ = if (primed) sin(shake * 2f) * 3.4f else 0f
          scaleX = when {
            spitKey > 0 -> recoilScaleX.value
            primed -> 1.07f
            clamped == 0f -> idleScale
            else -> 1f
          }
          scaleY = when {
            spitKey > 0 -> recoilScaleY.value
            primed -> 1.07f
            clamped == 0f -> idleScale
            else -> 1f
          }
        },
    ) {
      val clamped = lidOpenAmtProvider().coerceIn(0f, 1f)
      val dissolveAmt = (clamped * 1.7f).coerceIn(0f, 1f)
      val holoLidOpacity = if (clamped >= 0.95f) 0.08f else (1f - dissolveAmt * 0.82f).coerceAtLeast(0.14f)
      val whiteGlowStrength = when {
        primed -> 1f
        clamped >= 0.95f -> 0.72f
        else -> (clamped * 1.35f).coerceIn(0f, 1f)
      }
      drawIsometricLootChest(
        clamped = clamped,
        dissolveAmt = dissolveAmt,
        holoLidOpacity = holoLidOpacity,
        whiteGlowStrength = whiteGlowStrength,
        primed = primed,
        matrixClock = matrixClockState.value,
        idlePulse = idleBounceState.value,
      )
    }
  }
}
