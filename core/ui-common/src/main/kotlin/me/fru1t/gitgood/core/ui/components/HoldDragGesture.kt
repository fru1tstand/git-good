package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Duration in milliseconds that a pointer must stay within touch slop to engage drag reorder. */
const val HOLD_DRAG_ENGAGE_MS: Long = 260L

/**
 * Shared 260ms stationary hold-to-drag gesture loop. Uses `Animatable` + `tween` so Robolectric
 * `MonotonicFrameClock` advances cleanly during tests, and yields immediately if the pointer
 * moves beyond [slopPx] before hold engages.
 *
 * When [pressInteractionSource] is provided and [down] is not consumed by a child interactive
 * control, emits [PressInteraction.Press] on entry and synchronously emits
 * [PressInteraction.Cancel] (on drag engage, slop exceed, or cancellation) or
 * [PressInteraction.Release] (on clean tap release before hold engages).
 */
suspend fun AwaitPointerEventScope.awaitHoldOrDrag(
  down: PointerInputChange,
  slopPx: Float,
  scope: CoroutineScope,
  onHoldEngaged: (PointerInputChange) -> Boolean,
  onMove: (PointerInputChange) -> Unit,
  onReleaseOrCancel: () -> Unit,
  pressInteractionSource: MutableInteractionSource? = null,
) {
  var engaged = false
  var latestChange = down
  val press = if (pressInteractionSource != null && !down.isConsumed) {
    PressInteraction.Press(down.position).also { p ->
      scope.launch { pressInteractionSource.emit(p) }
    }
  } else {
    null
  }
  var pressEnded = false
  fun finishPress(released: Boolean) {
    if (press != null && !pressEnded) {
      pressEnded = true
      scope.launch {
        pressInteractionSource?.emit(
          if (released) PressInteraction.Release(press) else PressInteraction.Cancel(press),
        )
      }
    }
  }

  val holdGate = Animatable(0f)
  val holdJob = scope.launch {
    holdGate.animateTo(1f, tween(durationMillis = HOLD_DRAG_ENGAGE_MS.toInt(), easing = LinearEasing))
    engaged = onHoldEngaged(latestChange)
    if (engaged) finishPress(released = false)
  }
  try {
    while (true) {
      val event = awaitPointerEvent()
      val change = event.changes.firstOrNull { it.id == down.id } ?: break
      latestChange = change
      if (!change.pressed) {
        if (engaged) change.consume() else finishPress(released = true)
        break
      }
      if (!engaged) {
        if ((change.position - down.position).getDistance() > slopPx) {
          holdJob.cancel()
          finishPress(released = false)
          break
        }
      } else {
        change.consume()
        onMove(change)
      }
    }
  } finally {
    holdJob.cancel()
    finishPress(released = false)
    if (engaged) onReleaseOrCancel()
  }
}
