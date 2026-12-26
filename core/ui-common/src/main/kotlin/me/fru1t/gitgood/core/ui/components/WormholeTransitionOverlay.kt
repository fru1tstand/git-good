package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Themed Wormhole Rift transition variants matching the 4 Today Hub CTA states. */
enum class WormholeTransitionKind {
  START_WORKOUT,
  RESUME_WORKOUT,
  FAST_FORWARD,
  DEBRIEF,
}

@Immutable
data class ActiveWormholeTransition(
  val id: Long,
  val kind: WormholeTransitionKind,
  val onMidpointSwap: () -> Unit,
)

/**
 * Coordinates the edge-to-edge Wormhole Rift transition overlay across the root [NavHost],
 * invoking `onMidpointSwap` at the 380ms midpoint while the rift banner is fully open.
 */
@Stable
class WormholeTransitionController {
  private var nextId by mutableLongStateOf(1L)
  var activeTransition by mutableStateOf<ActiveWormholeTransition?>(null)
    private set

  fun trigger(
    kind: WormholeTransitionKind,
    onMidpointSwap: () -> Unit,
  ) {
    val id = nextId++
    activeTransition = ActiveWormholeTransition(
      id = id,
      kind = kind,
      onMidpointSwap = onMidpointSwap,
    )
  }

  internal fun clear(id: Long) {
    if (activeTransition?.id == id) {
      activeTransition = null
    }
  }
}

val LocalWormholeTransitionController = compositionLocalOf<WormholeTransitionController?> { null }

@Composable
fun rememberWormholeTransitionController(): WormholeTransitionController =
  remember { WormholeTransitionController() }

private const val TOTAL_TRANSITION_MS = 1090L
private const val TEXT_WIPE_START_MS = 218L // 20% of 1090ms
private const val TEXT_WIPE_DURATION_MS = 654L // 20% -> 80% (ends at 872ms)

/**
 * Edge-to-edge taut rubber-band Wormhole Rift transition banner:
 * - Rip open (`155ms`) -> vibrating energy lips + 2-layer parallax wind icons + paper wind-smack title (`20%..80%`)
 * - Midpoint route swap at `380ms` underneath the open rift
 * - Snap shut (`870ms..1090ms`) with razor-thin horizontal energy flash line.
 */
@Composable
fun WormholeTransitionOverlay(
  controller: WormholeTransitionController,
  modifier: Modifier = Modifier,
) {
  val active = controller.activeTransition ?: return
  val config = remember(active.kind) { active.kind.toVisualConfig() }

  val backdropAlpha = remember(active.id) { Animatable(0f) }
  val riftHeightFraction = remember(active.id) { Animatable(0f) }
  val paperProgress = remember(active.id) { Animatable(0f) }
  val snapFlashAlpha = remember(active.id) { Animatable(0f) }

  LaunchedEffect(active.id) {
    val openEase = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val closeEase = CubicBezierEasing(0.7f, 0f, 0.84f, 0f)
    val paperEase = CubicBezierEasing(0.22f, 0.61f, 0.36f, 1f)

    launch { backdropAlpha.animateTo(0.78f, tween(140)) }
    launch { riftHeightFraction.animateTo(1f, tween(160, easing = openEase)) }
    launch {
      delay(TEXT_WIPE_START_MS)
      paperProgress.animateTo(1f, tween(TEXT_WIPE_DURATION_MS.toInt(), easing = paperEase))
    }

    delay(380L)
    active.onMidpointSwap()

    delay(490L)
    launch { backdropAlpha.animateTo(0f, tween(200)) }
    launch { riftHeightFraction.animateTo(0f, tween(150, easing = closeEase)) }
    launch {
      snapFlashAlpha.snapTo(0.95f)
      snapFlashAlpha.animateTo(0f, tween(220))
    }

    delay(TOTAL_TRANSITION_MS - 380L - 490L + 10L)
    controller.clear(active.id)
  }

  val infinite = rememberInfiniteTransition(label = "wormhole_wind")
  val windClock by infinite.animateFloat(
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(720, easing = LinearEasing), RepeatMode.Restart),
    label = "wormhole_wind_clock",
  )
  val lipPhase by infinite.animateFloat(
    initialValue = -1f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(70, easing = LinearEasing), RepeatMode.Reverse),
    label = "wormhole_lip_vibe",
  )

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .testTag("wormhole_transition_overlay"),
    contentAlignment = Alignment.Center,
  ) {
    val maxWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)

    Box(
      modifier = Modifier
        .fillMaxSize()
        .background(Color(0xFF04060B).copy(alpha = backdropAlpha.value)),
    )

    if (riftHeightFraction.value > 0.01f) {
      WormholeRiftBanner(
        config = config,
        riftHeightFraction = riftHeightFraction.value,
        windClock = windClock,
        lipPhase = lipPhase,
        paperProgress = paperProgress.value,
        maxWidthPx = maxWidthPx,
      )
    }

    if (snapFlashAlpha.value > 0.01f) {
      WormholeSnapFlashLine(
        config = config,
        snapFlashAlpha = snapFlashAlpha.value,
      )
    }
  }
}
