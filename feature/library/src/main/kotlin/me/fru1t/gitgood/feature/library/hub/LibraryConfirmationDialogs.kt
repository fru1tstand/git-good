package me.fru1t.gitgood.feature.library.hub

import androidx.compose.runtime.Composable
import me.fru1t.gitgood.core.ui.ConfirmationDialog

/** Confirmation prompts for resetting a rotation cycle or deleting a rotation/workout. */
@Composable
internal fun LibraryConfirmationDialogs(
  confirmation: LibraryHubConfirmation?,
  onEvent: (LibraryHubUiEvent) -> Unit,
) {
  when (confirmation) {
    is LibraryHubConfirmation.ResetCycle -> {
      ConfirmationDialog(
        title = "Reset Rotation Cycle?",
        body = "Resetting '${confirmation.rotationName}' clears the current in-progress cycle with 0 Rotation " +
          "Completion Bonus XP and starts a fresh Pending cycle.",
        confirmLabel = "Reset Cycle",
        isDestructive = true,
        tagPrefix = "library_reset_cycle_dialog",
        onConfirm = { onEvent(LibraryHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(LibraryHubUiEvent.DismissConfirmation) },
      )
    }

    is LibraryHubConfirmation.SwitchActiveRotation -> {
      val workoutWord = if (confirmation.completedCount == 1) "workout" else "workouts"
      ConfirmationDialog(
        title = "Switch Active Rotation?",
        body = "Switching to '${confirmation.targetBranchName}' deletes all in-progress cycle progress on " +
          "'${confirmation.activeBranchName}' (${confirmation.completedCount} completed $workoutWord) with " +
          "0 Rotation Completion Bonus XP.",
        confirmLabel = "Switch Rotation",
        isDestructive = true,
        tagPrefix = "library_switch_rotation_dialog",
        onConfirm = { onEvent(LibraryHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(LibraryHubUiEvent.DismissConfirmation) },
      )
    }

    is LibraryHubConfirmation.DeactivateActiveRotation -> {
      val workoutWord = if (confirmation.completedCount == 1) "workout" else "workouts"
      ConfirmationDialog(
        title = "Deactivate Rotation?",
        body = "Deactivating '${confirmation.activeBranchName}' deletes all in-progress cycle progress " +
          "(${confirmation.completedCount} completed $workoutWord) with 0 Rotation Completion Bonus XP.",
        confirmLabel = "Deactivate",
        isDestructive = true,
        tagPrefix = "library_deactivate_rotation_dialog",
        onConfirm = { onEvent(LibraryHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(LibraryHubUiEvent.DismissConfirmation) },
      )
    }

    is LibraryHubConfirmation.DeleteRotation -> {
      ConfirmationDialog(
        title = "Delete Rotation?",
        body = "Delete '${confirmation.rotationName}'? Historical workout commits are preserved.",
        confirmLabel = "Delete",
        isDestructive = true,
        tagPrefix = "library_delete_rotation_dialog",
        onConfirm = { onEvent(LibraryHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(LibraryHubUiEvent.DismissConfirmation) },
      )
    }

    is LibraryHubConfirmation.DeleteWorkout -> {
      ConfirmationDialog(
        title = "Delete Workout?",
        body = "Delete '${confirmation.workoutName}'? Historical workout commits are preserved.",
        confirmLabel = "Delete",
        isDestructive = true,
        tagPrefix = "library_delete_workout_dialog",
        onConfirm = { onEvent(LibraryHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(LibraryHubUiEvent.DismissConfirmation) },
      )
    }

    null -> Unit
  }
}
