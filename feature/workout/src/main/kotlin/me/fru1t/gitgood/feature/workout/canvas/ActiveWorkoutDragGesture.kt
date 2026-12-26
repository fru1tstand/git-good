package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal const val HOLD_ENGAGE_MS = 260L

/**
 * Shared 260ms stationary hold-to-drag gesture loop used by both canvas item and set row
 * drag modifiers. Yields immediately if the pointer moves beyond [slopPx] before hold engages.
 */
internal suspend fun AwaitPointerEventScope.awaitHoldOrDrag(
  down: PointerInputChange,
  slopPx: Float,
  scope: CoroutineScope,
  onHoldEngaged: (PointerInputChange) -> Boolean,
  onMove: (PointerInputChange) -> Unit,
  onReleaseOrCancel: () -> Unit,
) {
  var engaged = false
  var latestChange = down
  val holdGate = Animatable(0f)
  val holdJob = scope.launch {
    holdGate.animateTo(1f, tween(durationMillis = HOLD_ENGAGE_MS.toInt(), easing = LinearEasing))
    engaged = onHoldEngaged(latestChange)
  }
  try {
    while (true) {
      val event = awaitPointerEvent()
      val change = event.changes.firstOrNull { it.id == down.id } ?: break
      latestChange = change
      if (!change.pressed) {
        if (engaged) change.consume()
        break
      }
      if (!engaged) {
        if ((change.position - down.position).getDistance() > slopPx) {
          holdJob.cancel()
          break
        }
      } else {
        change.consume()
        onMove(change)
      }
    }
  } finally {
    holdJob.cancel()
    if (engaged) onReleaseOrCancel()
  }
}
