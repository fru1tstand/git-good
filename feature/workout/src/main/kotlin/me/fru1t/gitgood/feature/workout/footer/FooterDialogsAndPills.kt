package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TimerModePill(
  icon: GitGoodIconType,
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val tint = if (selected) colors.inkPrimary else colors.inkSecondary
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = if (selected) colors.interactive else colors.canvas,
    border = BorderStroke(1.dp, if (selected) colors.borderStrong else colors.border),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GitGoodIcon(icon = icon, contentDescription = null, tint = tint, size = 13.dp)
      Text(
        text = label,
        style = GitGoodTheme.typography.monoLabelSm,
        color = tint,
      )
    }
  }
}

/** View 6 3-button Pause-or-Finish dialog shown when Back is pressed with all planned work done. */
@Composable
fun BackPauseConfirmationDialog(
  onConfirmPause: () -> Unit,
  onConfirmComplete: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  isCommitting: Boolean = false,
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp),
      contentAlignment = Alignment.Center,
    ) {
      BackPauseConfirmationDialogContent(
        onConfirmPause = onConfirmPause,
        onConfirmComplete = onConfirmComplete,
        onDismiss = onDismiss,
        isCommitting = isCommitting,
        modifier = modifier.widthIn(max = 400.dp),
      )
    }
  }
}

@Composable
internal fun BackPauseConfirmationDialogContent(
  onConfirmPause: () -> Unit,
  onConfirmComplete: () -> Unit,
  onDismiss: () -> Unit,
  isCommitting: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.lg),
    color = colors.elevated,
    contentColor = colors.inkPrimary,
    border = BorderStroke(1.dp, colors.borderStrong),
    shadowElevation = 12.dp,
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_back_pause_dialog"),
  ) {
    Column(
      modifier = Modifier.padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "Pause or Finish?",
        style = typography.titleLg,
        color = colors.inkPrimary,
        modifier = Modifier.testTag("workout_back_pause_dialog_title"),
      )
      Text(
        text = "There's nothing left planned in this workout. Do you want to finish, or just pause it?",
        style = typography.bodyMd,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("workout_back_pause_dialog_body"),
      )
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        TextButton(
          onClick = onDismiss,
          colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
          modifier = Modifier.testTag("workout_back_pause_dialog_dismiss"),
        ) {
          Text(
            text = "Cancel",
            style = typography.labelSm,
            maxLines = 1,
            softWrap = false,
          )
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Button(
            onClick = onConfirmPause,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.resume,
              contentColor = colors.inkInverse,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.testTag("workout_back_pause_dialog_pause"),
          ) {
            Text(
              text = "Pause",
              style = typography.labelSm,
              maxLines = 1,
              softWrap = false,
            )
          }
          Button(
            onClick = onConfirmComplete,
            enabled = !isCommitting,
            shape = RoundedCornerShape(GitGoodRadii.sm),
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.commit,
              contentColor = colors.inkInverse,
              disabledContainerColor = colors.commitSoftFill,
              disabledContentColor = colors.inkMuted,
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            modifier = Modifier.testTag("workout_back_pause_dialog_complete"),
          ) {
            Text(
              text = if (isCommitting) "Saving…" else "Complete",
              style = typography.labelSm,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
      }
    }
  }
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
