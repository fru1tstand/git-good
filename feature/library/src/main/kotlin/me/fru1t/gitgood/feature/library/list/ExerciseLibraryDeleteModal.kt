package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun DeleteExerciseModal(
  modal: DeleteModalState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  when (modal) {
    is DeleteModalState.BlockedHasCommits -> {
      ModalScrimScaffold(
        title = "Cannot Delete \"${modal.exerciseName}\"",
        dismissBehavior = ScrimDismissBehavior.CLOSE,
        onDismiss = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
        modifier = Modifier.testTag("library_delete_blocked_modal"),
        footer = {
          ObsidianActionButton(
            label = "Close",
            onClick = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
            size = ObsidianButtonSize.CARD,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("library_delete_blocked_dismiss"),
          )
        },
      ) {
        Text(
          text = "This exercise is referenced by ${modal.commitCount} logged commit(s). " +
            "Hard delete is blocked to protect workout history. Hide it or merge it instead.",
          style = typography.bodyMd,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("library_delete_blocked_reason"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ObsidianActionButton(
            label = "Hide Instead",
            onClick = { onEvent(ExerciseLibraryUiEvent.DeleteBlockedHideClicked(modal.exerciseId)) },
            size = ObsidianButtonSize.CARD,
            modifier = Modifier
              .weight(1f)
              .testTag("library_delete_blocked_hide_button"),
          )
          ObsidianActionButton(
            label = "Merge Instead",
            onClick = { onEvent(ExerciseLibraryUiEvent.DeleteBlockedMergeClicked(modal.exerciseId)) },
            size = ObsidianButtonSize.CARD,
            colors = ObsidianActionButtonDefaults.softAccent(),
            modifier = Modifier
              .weight(1f)
              .testTag("library_delete_blocked_merge_button"),
          )
        }
      }
    }

    is DeleteModalState.NeedsTemplateReplacement -> {
      ModalScrimScaffold(
        title = "Replace in ${modal.templateCount} Template(s)",
        dismissBehavior = ScrimDismissBehavior.CLOSE,
        onDismiss = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
        modifier = Modifier.testTag("library_delete_replacement_modal"),
        footer = {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ObsidianActionButton(
              label = "Cancel",
              onClick = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
              size = ObsidianButtonSize.CARD,
              modifier = Modifier
                .weight(1f)
                .testTag("library_delete_replacement_cancel"),
            )
            ObsidianActionButton(
              label = if (modal.isDeleting) "Deleting..." else "Replace & Delete",
              onClick = { onEvent(ExerciseLibraryUiEvent.ConfirmDeleteClicked) },
              enabled = modal.selectedReplacementId != null && !modal.isDeleting,
              size = ObsidianButtonSize.CARD,
              colors = ObsidianActionButtonDefaults.destructiveSoft(),
              modifier = Modifier
                .weight(1f)
                .testTag("library_delete_replacement_confirm"),
            )
          }
        },
      ) {
        Text(
          text = "\"${modal.exerciseName}\" has 0 commits but is used in ${modal.templateCount} workout template(s). " +
            "Choose a replacement exercise before deleting:",
          style = typography.bodyMd,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("library_delete_replacement_prompt"),
        )
        modal.replacementCandidates.take(20).forEach { candidate ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onEvent(ExerciseLibraryUiEvent.DeleteReplacementSelected(candidate.id)) }
              .testTag("library_delete_replacement_option_${candidate.id}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = modal.selectedReplacementId == candidate.id,
              onClick = { onEvent(ExerciseLibraryUiEvent.DeleteReplacementSelected(candidate.id)) },
            )
            Text(text = candidate.canonicalName, style = typography.bodyMd, color = colors.inkPrimary)
          }
        }
        if (modal.errorMessage != null) {
          Text(
            text = modal.errorMessage,
            style = typography.labelSm,
            color = colors.destructive,
            modifier = Modifier.testTag("library_delete_error"),
          )
        }
      }
    }

    is DeleteModalState.ConfirmImmediate -> {
      ConfirmationDialog(
        title = "Delete \"${modal.exerciseName}\"?",
        body = "This exercise has 0 commits and 0 template references. Deleting removes it permanently.",
        confirmLabel = if (modal.isDeleting) "Deleting..." else "Delete",
        isDestructive = true,
        tagPrefix = "library_delete_confirm_dialog",
        onConfirm = { onEvent(ExerciseLibraryUiEvent.ConfirmDeleteClicked) },
        onDismiss = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
      )
    }
  }
}
