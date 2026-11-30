package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ConfirmationDialog

@Composable
internal fun DeleteCommitConfirmationDialog(
  isClosedSeason: Boolean,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val seasonNotice = if (isClosedSeason) {
    " Because this commit is in a closed season, Lifetime XP & Levels will update while archived seasonal levels remain intact."
  } else {
    " XP, levels, capacity, and any eligible active Branch Cycle state will be recalculated."
  }
  ConfirmationDialog(
    title = "Delete Commit Permanently?",
    body = "This hard-deletes the commit and its sets while appending reversing XP ledger deltas.$seasonNotice",
    confirmLabel = "Delete Commit",
    dismissLabel = "Cancel",
    isDestructive = true,
    onConfirm = onConfirm,
    onDismiss = onDismiss,
    tagPrefix = "commit_delete_dialog",
  )
}

@Composable
internal fun CopyCommitConflictDialog(
  onResumeCurrentWorkout: () -> Unit,
  onDiscardAndCopy: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("commit_copy_conflict_dialog"),
    title = {
      Text(
        text = "Active Workout Exists",
        modifier = Modifier.testTag("commit_copy_conflict_title"),
      )
    },
    text = {
      Text(
        text = "You already have an active workout draft. Resume your current workout or discard it and copy this commit to today?",
        modifier = Modifier.testTag("commit_copy_conflict_body"),
      )
    },
    confirmButton = {
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = onResumeCurrentWorkout,
          modifier = Modifier.testTag("commit_copy_conflict_resume"),
        ) {
          Text(text = "Resume Current Workout")
        }
        Button(
          onClick = onDiscardAndCopy,
          modifier = Modifier.testTag("commit_copy_conflict_discard_and_copy"),
        ) {
          Text(text = "Discard & Copy")
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.testTag("commit_copy_conflict_cancel"),
      ) {
        Text(text = "Cancel")
      }
    },
  )
}
