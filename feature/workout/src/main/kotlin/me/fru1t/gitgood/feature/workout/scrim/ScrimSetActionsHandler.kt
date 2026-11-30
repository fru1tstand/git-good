package me.fru1t.gitgood.feature.workout.scrim

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.contracts.workout.UnilateralSplitPatch

/**
 * Encapsulates set-row completions, dialog confirmations, attribute toggles, and undo-delete
 * mutations for [ExerciseScrimViewModel].
 */
internal class ScrimSetActionsHandler(
  private val mutateDraftUseCase: MutateDraftUseCase,
  private val completeSetUseCase: CompleteSetUseCase,
  private val timerServiceController: TimerServiceController,
  private val dispatchers: DispatcherProvider,
  private val scope: CoroutineScope,
  private val currentContent: () -> ExerciseScrimContent?,
  private val updateContent: ((ExerciseScrimContent) -> ExerciseScrimContent) -> Unit,
) {

  fun toggleSetComplete(setId: String) {
    val setUi = currentContent()?.todaySets?.firstOrNull { it.setId == setId } ?: return
    scope.launch(dispatchers.io) {
      if (setUi.isCompleted) {
        when (val res = completeSetUseCase.uncomplete(setId)) {
          is AppResult.Ok -> Unit
          is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
        }
      } else {
        when (val res = completeSetUseCase.completeAsPlanned(setId)) {
          is AppResult.Ok -> {
            val receipt = res.value
            if (receipt.triggeredDraftActivation) timerServiceController.startWorkoutTimer()
            receipt.restSecondsToStart?.let { timerServiceController.startRestTimer(it) }
          }

          is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
        }
      }
    }
  }

  fun openEditSetDialog(setId: String) {
    val setUi = currentContent()?.todaySets?.firstOrNull { it.setId == setId } ?: return
    updateContent {
      it.copy(
        editingSetMetrics = ScrimSetEditDialogState(
          setId = setId,
          anchorInput = setUi.rawAnchorValue?.toString().orEmpty(),
          reactiveInput = setUi.rawReactiveValue?.toString().orEmpty(),
          markCompleted = setUi.isCompleted,
        ),
      )
    }
  }

  fun confirmEditSetMetrics() {
    val content = currentContent() ?: return
    val dialog = content.editingSetMetrics ?: return
    val validation = ExerciseScrimUiMapper.validateManualInput(
      anchorText = dialog.anchorInput,
      reactiveText = dialog.reactiveInput,
      isBodyweightRelative = content.isBodyweightRelative,
    )
    if (!validation.isAddEnabled || validation.anchor == null || validation.reactive == null) {
      updateContent {
        it.copy(editingSetMetrics = dialog.copy(error = validation.error ?: "Enter valid anchor and reps."))
      }
      return
    }
    updateContent { it.copy(editingSetMetrics = null) }
    val patch = if (dialog.markCompleted) {
      MetricPatch(actualAnchor = validation.anchor, actualReactive = validation.reactive)
    } else {
      MetricPatch(plannedAnchor = validation.anchor, plannedReactive = validation.reactive)
    }
    runMutation { mutateDraftUseCase.editSetMetrics(dialog.setId, patch) }
  }

  fun toggleSetAttribute(setId: String, attribute: SetAttribute) {
    runMutation { mutateDraftUseCase.toggleSetAttribute(setId, attribute) }
  }

  fun openSetNoteDialog(setId: String) {
    val setUi = currentContent()?.todaySets?.firstOrNull { it.setId == setId } ?: return
    updateContent { it.copy(editingSetNote = ScrimSetNoteDialogState(setId, setUi.note.orEmpty())) }
  }

  fun confirmSetNote() {
    val dialog = currentContent()?.editingSetNote ?: return
    updateContent { it.copy(editingSetNote = null) }
    runMutation { mutateDraftUseCase.setSetNote(dialog.setId, dialog.noteInput.trim().ifEmpty { null }) }
  }

  fun openSetSplitDialog(setId: String) {
    val setUi = currentContent()?.todaySets?.firstOrNull { it.setId == setId } ?: return
    updateContent {
      it.copy(
        editingSetSplit = ScrimSetSplitDialogState(
          setId = setId,
          enabled = setUi.isUnilateralSplit,
          leftInput = setUi.leftReactive?.toString().orEmpty(),
          rightInput = setUi.rightReactive?.toString().orEmpty(),
        ),
      )
    }
  }

  fun confirmSetSplit() {
    val dialog = currentContent()?.editingSetSplit ?: return
    val left = if (dialog.enabled) dialog.leftInput.trim().toIntOrNull() else null
    val right = if (dialog.enabled) dialog.rightInput.trim().toIntOrNull() else null
    if (dialog.enabled && (left == null || left < 0 || right == null || right < 0)) {
      updateContent { it.copy(editingSetSplit = dialog.copy(error = "Enter whole numbers >= 0 for L and R.")) }
      return
    }
    updateContent { it.copy(editingSetSplit = null) }
    runMutation {
      mutateDraftUseCase.splitUnilateral(
        dialog.setId,
        UnilateralSplitPatch(enabled = dialog.enabled, leftReactive = left, rightReactive = right),
      )
    }
  }

  fun deleteSet(setId: String) {
    scope.launch(dispatchers.io) {
      when (val res = mutateDraftUseCase.deleteSetWithUndo(setId)) {
        is AppResult.Ok -> updateContent { it.copy(pendingUndoToken = res.value, bannerMessage = "Set deleted") }
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
      }
    }
  }

  fun undoDeleteSet() {
    val token = currentContent()?.pendingUndoToken ?: return
    updateContent { it.copy(pendingUndoToken = null, bannerMessage = null) }
    runMutation { mutateDraftUseCase.restoreDeletedSet(token) }
  }

  private fun runMutation(block: suspend () -> AppResult<*>) {
    scope.launch(dispatchers.io) {
      when (val res = block()) {
        is AppResult.Ok -> Unit
        is AppResult.Err -> showError(ExerciseScrimUiMapper.formatAppError(res.error))
      }
    }
  }

  private fun showError(message: String) {
    updateContent { it.copy(bannerMessage = message) }
  }
}
