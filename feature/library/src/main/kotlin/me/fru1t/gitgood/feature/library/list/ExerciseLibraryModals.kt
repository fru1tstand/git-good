package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ConfirmationDialog

@Composable
internal fun MergeExerciseModal(
  modal: MergeModalState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  val filteredTargets = modal.candidates.filter { candidate ->
    val q = modal.targetQuery.trim().lowercase()
    q.isEmpty() || candidate.canonicalName.lowercase().contains(q)
  }
  val preview = modal.preview
  val confirmEnabled = preview != null && preview.reactiveCompatible && !modal.isPreviewLoading && !modal.isMerging

  AlertDialog(
    onDismissRequest = { onEvent(ExerciseLibraryUiEvent.DismissMergeModal) },
    modifier = Modifier.testTag("library_merge_modal"),
    title = { Text(text = "Merge \"${modal.sourceName}\"") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (modal.isPreviewLoading) {
          Text(text = "Checking merge compatibility...", modifier = Modifier.testTag("library_merge_preview_loading"))
        }
        if (preview != null) {
          OutlinedCard(modifier = Modifier.fillMaxWidth().testTag("library_merge_preview_card")) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
              Text(text = "Target: ${preview.targetName}")
              Text(
                text = "Impact: ${preview.historicalSetCount} historical sets · " +
                  "${preview.affectedTemplateCount} templates affected",
              )
              if (!preview.reactiveCompatible) {
                Text(
                  text = preview.blockingReason
                    ?: "Blocked: Reactive metrics are incompatible and cannot be merged.",
                  modifier = Modifier.testTag("library_merge_reactive_blocked_error"),
                )
              }
              if (preview.calibrationResetWarning) {
                Text(
                  text = "Warning: Anchor unit classes differ — target calibration will reset.",
                  modifier = Modifier.testTag("library_merge_calibration_warning"),
                )
              }
            }
          }
        }
        if (modal.errorMessage != null) {
          Text(text = modal.errorMessage, modifier = Modifier.testTag("library_merge_submit_error"))
        }
        Text(text = "Select target exercise to receive all commits, drafts, and templates:")
        OutlinedTextField(
          value = modal.targetQuery,
          onValueChange = { onEvent(ExerciseLibraryUiEvent.MergeTargetQueryChanged(it)) },
          label = { Text(text = "Filter target exercises") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("library_merge_target_search"),
        )
        filteredTargets.take(15).forEach { candidate ->
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .clickable { onEvent(ExerciseLibraryUiEvent.MergeTargetSelected(candidate.id)) }
              .padding(vertical = 4.dp)
              .testTag("library_merge_candidate_${candidate.id}"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            RadioButton(
              selected = modal.selectedTargetId == candidate.id,
              onClick = { onEvent(ExerciseLibraryUiEvent.MergeTargetSelected(candidate.id)) },
            )
            Column {
              Text(text = candidate.canonicalName)
              Text(text = "${candidate.familyName} · ${candidate.equipmentLabel}")
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onEvent(ExerciseLibraryUiEvent.ConfirmMergeClicked) },
        enabled = confirmEnabled,
        modifier = Modifier.testTag("library_merge_confirm_button"),
      ) {
        Text(text = if (modal.isMerging) "Merging..." else "Confirm Merge")
      }
    },
    dismissButton = {
      TextButton(
        onClick = { onEvent(ExerciseLibraryUiEvent.DismissMergeModal) },
        modifier = Modifier.testTag("library_merge_cancel_button"),
      ) {
        Text(text = "Cancel")
      }
    },
  )
}

@Composable
internal fun DeleteExerciseModal(
  modal: DeleteModalState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  when (modal) {
    is DeleteModalState.BlockedHasCommits -> {
      AlertDialog(
        onDismissRequest = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
        modifier = Modifier.testTag("library_delete_blocked_modal"),
        title = { Text(text = "Cannot Delete \"${modal.exerciseName}\"") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "This exercise is referenced by ${modal.commitCount} logged commit(s). " +
                "Hard delete is blocked to protect workout history. Hide it or merge it instead.",
              modifier = Modifier.testTag("library_delete_blocked_reason"),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onEvent(ExerciseLibraryUiEvent.DeleteBlockedHideClicked(modal.exerciseId)) },
                modifier = Modifier.testTag("library_delete_blocked_hide_button"),
              ) {
                Text(text = "Hide Instead")
              }
              Button(
                onClick = { onEvent(ExerciseLibraryUiEvent.DeleteBlockedMergeClicked(modal.exerciseId)) },
                modifier = Modifier.testTag("library_delete_blocked_merge_button"),
              ) {
                Text(text = "Merge Instead")
              }
            }
          }
        },
        confirmButton = {
          TextButton(
            onClick = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
            modifier = Modifier.testTag("library_delete_blocked_dismiss"),
          ) {
            Text(text = "Close")
          }
        },
      )
    }

    is DeleteModalState.NeedsTemplateReplacement -> {
      AlertDialog(
        onDismissRequest = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
        modifier = Modifier.testTag("library_delete_replacement_modal"),
        title = { Text(text = "Replace in ${modal.templateCount} Template(s)") },
        text = {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .heightIn(max = 360.dp)
              .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Text(
              text = "\"${modal.exerciseName}\" has 0 commits but is used in ${modal.templateCount} workout template(s). " +
                "Choose a replacement exercise before deleting:",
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
                Text(text = candidate.canonicalName)
              }
            }
            if (modal.errorMessage != null) {
              Text(text = modal.errorMessage, modifier = Modifier.testTag("library_delete_error"))
            }
          }
        },
        confirmButton = {
          Button(
            onClick = { onEvent(ExerciseLibraryUiEvent.ConfirmDeleteClicked) },
            enabled = modal.selectedReplacementId != null && !modal.isDeleting,
            modifier = Modifier.testTag("library_delete_replacement_confirm"),
          ) {
            Text(text = if (modal.isDeleting) "Deleting..." else "Replace & Delete")
          }
        },
        dismissButton = {
          TextButton(
            onClick = { onEvent(ExerciseLibraryUiEvent.DismissDeleteModal) },
            modifier = Modifier.testTag("library_delete_replacement_cancel"),
          ) {
            Text(text = "Cancel")
          }
        },
      )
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
