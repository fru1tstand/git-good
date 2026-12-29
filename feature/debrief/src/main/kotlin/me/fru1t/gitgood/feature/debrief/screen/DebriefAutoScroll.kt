package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.animation.core.tween
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import kotlin.coroutines.coroutineContext
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.isActive
import me.fru1t.gitgood.feature.debrief.components.SKILL_EASE

internal data class AnchorBounds(
  val topInContentPx: Float,
  val heightPx: Float,
)

/** Plain mutable coordinate registry for smooth auto-scroll without triggering recompositions. */
internal class DebriefScrollAnchors {
  var viewportHeightPx: Int = 0
  var viewportCoords: LayoutCoordinates? = null
  private val items = mutableMapOf<String, AnchorBounds>()

  fun register(key: String, coords: LayoutCoordinates, scrollValuePx: Int) {
    val vp = viewportCoords ?: return
    if (!vp.isAttached || !coords.isAttached) return
    val topInContent = vp.localPositionOf(coords, Offset.Zero).y + scrollValuePx
    items[key] = AnchorBounds(
      topInContentPx = topInContent,
      heightPx = coords.size.height.toFloat(),
    )
  }

  fun get(key: String): AnchorBounds? = items[key]

  fun clearItems() {
    items.clear()
  }
}

internal fun Modifier.debriefScrollAnchor(
  key: String,
  anchors: DebriefScrollAnchors?,
  scrollValue: () -> Int,
): Modifier = if (anchors == null) {
  this
} else {
  onGloballyPositioned { coords ->
    anchors.register(key = key, coords = coords, scrollValuePx = scrollValue())
  }
}

internal fun Modifier.cancelAutoScrollOnPointerTouch(
  replayKey: Int,
  intro: DebriefIntroState,
): Modifier = pointerInput(replayKey, intro) {
  awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
    intro.autoScrollCancelled = true
  }
}

@Composable
internal fun ObserveManualScrollDrag(
  scrollState: ScrollState,
  replayKey: Int,
  onUserDrag: () -> Unit,
) {
  LaunchedEffect(scrollState, replayKey) {
    scrollState.interactionSource.interactions.collect { interaction ->
      if (interaction is DragInteraction.Start) {
        onUserDrag()
      }
    }
  }
}

/**
 * Waits for the anchored card's expand animation to settle, then glides downward so the card
 * is vertically centered in the viewport. Yields permanently if the user touches/drags.
 */
internal suspend fun centerScrollToAnchor(
  key: String,
  anchors: DebriefScrollAnchors,
  scrollState: ScrollState,
  state: DebriefIntroState,
  settleMaxFrames: Int = 14,
) {
  if (state.autoScrollCancelled || state.introSkipped) return

  var lastHeight = -1f
  var lastMaxValue = -1
  var stableFrames = 0
  for (frame in 0 until settleMaxFrames) {
    withFrameNanos {}
    if (state.autoScrollCancelled || state.introSkipped) return
    val current = anchors.get(key)
    val maxVal = scrollState.maxValue
    if (current != null && current.heightPx > 0f) {
      if (abs(current.heightPx - lastHeight) < 1f && maxVal == lastMaxValue) {
        stableFrames++
        if (stableFrames >= 2) break
      } else {
        stableFrames = 0
      }
      lastHeight = current.heightPx
      lastMaxValue = maxVal
    }
  }

  if (state.autoScrollCancelled || state.introSkipped) return
  val viewport = anchors.viewportHeightPx.toFloat()
  if (viewport <= 0f) return
  val bounds = anchors.get(key) ?: return
  if (bounds.heightPx <= 0f) return

  val desired = (bounds.topInContentPx + bounds.heightPx / 2f - viewport / 2f).roundToInt()
  val targetScroll = desired.coerceIn(0, scrollState.maxValue)
  if (targetScroll <= scrollState.value) return

  try {
    scrollState.animateScrollTo(
      value = targetScroll,
      animationSpec = tween(durationMillis = 280, easing = SKILL_EASE),
    )
  } catch (ce: CancellationException) {
    if (!coroutineContext.isActive) throw ce
    state.autoScrollCancelled = true
  }
}
