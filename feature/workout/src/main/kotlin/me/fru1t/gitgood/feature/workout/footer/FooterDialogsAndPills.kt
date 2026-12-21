package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TimerModePill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = if (selected) colors.interactive else colors.canvas,
    border = BorderStroke(1.dp, if (selected) colors.borderStrong else colors.border),
    modifier = modifier,
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.monoLabelSm,
      color = if (selected) colors.inkPrimary else colors.inkSecondary,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}

/** View 6 Back-Navigation Pause Confirmation Dialog intercepted on system Back press. */
@Composable
fun BackPauseConfirmationDialog(
  onConfirmPause: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ConfirmationDialog(
    title = "Pause & return to Hub?",
    body = "Your active draft is preserved. If a rest timer is running, the workout clock pauses when rest reaches 0:00.",
    onConfirm = onConfirmPause,
    onDismiss = onDismiss,
    confirmLabel = "Pause & Exit",
    dismissLabel = "Cancel",
    tagPrefix = "workout_back_pause_dialog",
    modifier = modifier,
  )
}

/** Destructive confirmation dialog before permanently discarding the uncommitted workout draft. */
@Composable
fun DiscardWorkoutConfirmationDialog(
  onConfirmDiscard: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ConfirmationDialog(
    title = "Discard Workout?",
    body = "All logged and planned sets in this uncommitted draft will be permanently deleted.",
    onConfirm = onConfirmDiscard,
    onDismiss = onDismiss,
    confirmLabel = "Discard",
    dismissLabel = "Cancel",
    isDestructive = true,
    tagPrefix = "workout_discard_dialog",
    modifier = modifier,
  )
}
