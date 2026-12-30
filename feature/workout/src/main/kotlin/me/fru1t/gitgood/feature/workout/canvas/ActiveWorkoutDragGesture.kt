package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerInputChange
import kotlinx.coroutines.CoroutineScope
import me.fru1t.gitgood.core.ui.components.HOLD_DRAG_ENGAGE_MS
import me.fru1t.gitgood.core.ui.components.awaitHoldOrDrag as sharedAwaitHoldOrDrag

internal const val HOLD_ENGAGE_MS = HOLD_DRAG_ENGAGE_MS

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
  pressInteractionSource: MutableInteractionSource? = null,
) {
  sharedAwaitHoldOrDrag(
    down = down,
    slopPx = slopPx,
    scope = scope,
    onHoldEngaged = onHoldEngaged,
    onMove = onMove,
    onReleaseOrCancel = onReleaseOrCancel,
    pressInteractionSource = pressInteractionSource,
  )
}
