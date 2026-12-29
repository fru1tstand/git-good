package me.fru1t.gitgood.core.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val DISMISS_VELOCITY_THRESHOLD_PX_PER_SEC = 900f

/** Semantic dismiss behavior for [ModalScrimScaffold], driving default button label and drag-handle hint. */
enum class ScrimDismissBehavior(
  val defaultDismissLabel: String,
  val defaultDragHandleHint: String,
) {
  CLOSE(defaultDismissLabel = "Close", defaultDragHandleHint = "Swipe down to close"),
  CANCEL(defaultDismissLabel = "Close", defaultDragHandleHint = "Swipe down to cancel"),
  SAVE(defaultDismissLabel = "Save", defaultDragHandleHint = "Swipe down to save"),
}

/**
 * Top drag handle for [ModalScrimScaffold] with optional helper [hint] text (e.g.
 * `"Swipe down to save"`).
 */
@Composable
internal fun ScrimDragHandle(
  dragOffsetY: Animatable<Float, AnimationVector1D>,
  dismissThresholdPx: Float,
  isDismissing: Boolean,
  scope: CoroutineScope,
  onDismiss: () -> Unit,
  onSnapBack: () -> Unit,
  hint: String? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val currentThresholdPx by rememberUpdatedState(dismissThresholdPx)
  val currentIsDismissing by rememberUpdatedState(isDismissing)
  val currentOnDismiss by rememberUpdatedState(onDismiss)
  val currentOnSnapBack by rememberUpdatedState(onSnapBack)

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("scrim_drag_handle")
      .pointerInput(Unit) {
        val velocityTracker = VelocityTracker()
        detectVerticalDragGestures(
          onDragStart = { velocityTracker.resetTracking() },
          onVerticalDrag = { change, dragAmount ->
            if (currentIsDismissing) return@detectVerticalDragGestures
            velocityTracker.addPosition(change.uptimeMillis, change.position)
            val nextOffset = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
            if (nextOffset > 0f || dragOffsetY.value > 0f) change.consume()
            scope.launch { dragOffsetY.snapTo(nextOffset) }
          },
          onDragCancel = { currentOnSnapBack() },
          onDragEnd = {
            if (currentIsDismissing) return@detectVerticalDragGestures
            val velocityY = velocityTracker.calculateVelocity().y
            val shouldDismiss = dragOffsetY.value >= currentThresholdPx ||
              (velocityY >= DISMISS_VELOCITY_THRESHOLD_PX_PER_SEC && dragOffsetY.value > 12f)
            if (shouldDismiss) currentOnDismiss() else currentOnSnapBack()
          },
        )
      }
      .padding(top = 2.dp, bottom = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Box(
        modifier = Modifier
          .width(36.dp)
          .height(4.dp)
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(colors.borderStrong),
      )
      if (hint != null) {
        Text(
          text = hint,
          style = typography.monoMicro,
          color = colors.inkMuted.copy(alpha = 0.72f),
          modifier = Modifier.testTag("scrim_drag_handle_hint"),
        )
      }
    }
  }
}
