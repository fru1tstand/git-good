package me.fru1t.gitgood.feature.workout.canvas

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent

/** Handles asynchronous draft, timer, completion, and finish/discard commands for [ActiveWorkoutViewModel]. */
internal class ActiveWorkoutCommandHandler(
  private val scope: CoroutineScope,
  private val completeSetUseCase: CompleteSetUseCase,
  private val mutateDraftUseCase: MutateDraftUseCase,
  private val finishWorkoutUseCase: FinishWorkoutUseCase,
  private val timerServiceController: TimerServiceController,
  private val preferencesStore: PreferencesStore,
  private val dispatchers: DispatcherProvider,
  private val flagsFlow: MutableStateFlow<CanvasInteractionFlags>,
  private val effects: MutableSharedFlow<ActiveWorkoutUiEffect>,
  private val latestDraft: () -> ActiveDraftState?,
  private val onNotificationPermissionNeeded: () -> Unit,
  private val onPendingScrimSection: (String) -> Unit,
) {
  private var undoExpiryJob: Job? = null
  private var optimisticSeq: Long = 0L

  fun handleFooterEvent(event: FooterUiEvent) {
    when (event) {
      FooterUiEvent.OpenDrawer -> flagsFlow.update { it.copy(isDrawerOpen = true) }
      FooterUiEvent.CloseDrawer -> flagsFlow.update { it.copy(isDrawerOpen = false) }
      FooterUiEvent.DoneClicked, FooterUiEvent.FinishEarlyClicked -> finishWorkout()
      is FooterUiEvent.EffortSliderCommitted -> runMutation { mutateDraftUseCase.setEffortSlider(event.value0to10) }
      FooterUiEvent.ToggleSetCountMode -> toggleSetCountMode()
      FooterUiEvent.ResetManualPins -> {
        flagsFlow.update { it.copy(pendingTargetPropagation = null) }
        runMutation { mutateDraftUseCase.resetManualPins() }
      }
      is FooterUiEvent.SelectTimerMode -> when (event.mode) {
        TimerMode.REST_COUNTDOWN -> timerServiceController.pauseStopwatch()
        TimerMode.STOPWATCH -> timerServiceController.startStopwatch()
      }
      is FooterUiEvent.AdjustRestSeconds -> timerServiceController.adjustRest(event.deltaSec)
      FooterUiEvent.StartManualRest -> startManualRest()
      FooterUiEvent.SkipRest -> timerServiceController.skipRest()
      FooterUiEvent.ToggleStopwatch ->
        if (timerServiceController.timerState.value.stopwatchRunning) timerServiceController.pauseStopwatch()
        else timerServiceController.startStopwatch()
      FooterUiEvent.ResetStopwatch -> timerServiceController.resetStopwatch()
      FooterUiEvent.PauseAndReturnToHub -> pauseAndExit()
      FooterUiEvent.DismissPauseDialog -> flagsFlow.update { it.copy(isPauseDialogVisible = false) }
      FooterUiEvent.RequestDiscardWorkout -> flagsFlow.update { it.copy(isDiscardConfirmVisible = true) }
      FooterUiEvent.DismissDiscardConfirm -> flagsFlow.update { it.copy(isDiscardConfirmVisible = false) }
      FooterUiEvent.ConfirmDiscardWorkout -> discardWorkout()
    }
  }

  fun handleEntryEvent(event: SetEntryUiEvent) {
    when (event) {
      SetEntryUiEvent.Dismiss -> flagsFlow.update { it.copy(overlayTarget = null) }
      is SetEntryUiEvent.SaveMetrics -> saveMetrics(event)
      is SetEntryUiEvent.SavePlannedTarget -> savePlannedTarget(event)
      is SetEntryUiEvent.ToggleAttribute -> runMutation { mutateDraftUseCase.toggleSetAttribute(event.setId, event.attribute) }
      is SetEntryUiEvent.ToggleCutShort -> runMutation { mutateDraftUseCase.setExerciseCutShort(event.draftExerciseId, event.cutShort) }
      is SetEntryUiEvent.SaveNote -> {
        flagsFlow.update { it.copy(overlayTarget = null) }
        runMutation { mutateDraftUseCase.setSetNote(event.setId, event.note) }
      }
    }
  }

  fun toggleSetCountMode() {
    val next = if (latestDraft()?.setCountMode == DraftSetCountMode.FIXED_3) DraftSetCountMode.AUTO else DraftSetCountMode.FIXED_3
    runMutation { mutateDraftUseCase.setSetCountMode(next) }
  }

  fun addMuscleSlot(muscle: MajorMuscleGroup) = runMutation { mutateDraftUseCase.addMuscleSlot(muscle) }

  fun removeMuscleSlot(slotId: String) = runMutation { mutateDraftUseCase.removeMuscleSlot(slotId) }

  fun fillMuscleSlot(slotId: String, exerciseId: String?) =
    runMutation { mutateDraftUseCase.fillMuscleSlot(slotId, exerciseId) }

  fun completeAsPlanned(setId: String) {
    val seq = ++optimisticSeq
    flagsFlow.update { ActiveWorkoutOptimisticHelper.markOptimisticComplete(it, setId, seq) }
    scope.launch(dispatchers.main) {
      when (val res = completeSetUseCase.completeAsPlanned(setId)) {
        is AppResult.Ok -> {
          if (res.value.triggeredDraftActivation || res.value.restSecondsToStart != null) {
            onNotificationPermissionNeeded()
          }
        }
        is AppResult.Err -> {
          flagsFlow.update { ActiveWorkoutOptimisticHelper.rollbackOptimisticComplete(it, setId) }
          postError(res.error)
        }
      }
    }
  }

  fun uncompleteSet(setId: String) {
    flagsFlow.update { ActiveWorkoutOptimisticHelper.markOptimisticUncomplete(it, setId) }
    scope.launch(dispatchers.main) {
      val res = completeSetUseCase.uncomplete(setId)
      if (res is AppResult.Err) {
        flagsFlow.update { ActiveWorkoutOptimisticHelper.rollbackOptimisticUncomplete(it, setId) }
        postError(res.error)
      }
    }
  }

  fun deleteSet(setId: String) {
    flagsFlow.update { it.copy(pendingTargetPropagation = null) }
    scope.launch(dispatchers.main) {
      when (val res = mutateDraftUseCase.deleteSetWithUndo(setId)) {
        is AppResult.Ok -> {
          val token = res.value
          flagsFlow.update { it.copy(pendingUndoToken = token) }
          effects.tryEmit(ActiveWorkoutUiEffect.ShowUndoDeleteSnackbar(setId, "Set deleted"))
          undoExpiryJob?.cancel()
          undoExpiryJob = scope.launch(dispatchers.main) {
            delay(5_000L)
            flagsFlow.update { cur ->
              if (cur.pendingUndoToken?.id == token.id) cur.copy(pendingUndoToken = null) else cur
            }
          }
        }
        is AppResult.Err -> postError(res.error)
      }
    }
  }

  fun undoDeleteSet() {
    val token = flagsFlow.value.pendingUndoToken ?: return
    clearPendingUndo()
    runMutation { mutateDraftUseCase.restoreDeletedSet(token) }
  }

  fun clearPendingUndo() {
    undoExpiryJob?.cancel()
    flagsFlow.update { it.copy(pendingUndoToken = null) }
  }

  fun handleExerciseSelected(exerciseId: String) {
    scope.launch(dispatchers.main) {
      when (val res = mutateDraftUseCase.addExerciseSection(exerciseId)) {
        is AppResult.Ok -> {
          val sectionId = res.value
          val existingExId = latestDraft()?.sections
            ?.firstOrNull { it.sectionId == sectionId }
            ?.exercises?.firstOrNull()?.draftExerciseId
          if (existingExId != null) {
            effects.tryEmit(ActiveWorkoutUiEffect.OpenExerciseScrim(existingExId))
          } else {
            onPendingScrimSection(sectionId)
          }
        }
        is AppResult.Err -> postError(res.error)
      }
    }
  }

  fun pauseAndExit() {
    flagsFlow.update { it.copy(isPauseDialogVisible = false, isDrawerOpen = false) }
    timerServiceController.pauseForHub()
    effects.tryEmit(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub))
  }

  fun finishWorkout() {
    if ((latestDraft()?.completedSetRowsCount ?: 0) < 1) {
      flagsFlow.update { it.copy(statusMessage = "Complete at least 1 set before finishing.") }
      return
    }
    if (flagsFlow.value.isCommitting) return
    flagsFlow.update { it.copy(isCommitting = true, isDrawerOpen = false) }
    scope.launch(dispatchers.main) {
      when (val res = finishWorkoutUseCase.finish()) {
        is AppResult.Ok -> {
          flagsFlow.update { it.copy(isCommitting = false) }
          effects.tryEmit(
            ActiveWorkoutUiEffect.NavigateTo(
              NavRoute.Debrief(res.value.commitId, res.value.segmentId, DebriefLaunchMode.LIVE),
            ),
          )
        }
        is AppResult.Err -> {
          flagsFlow.update { it.copy(isCommitting = false) }
          postError(res.error)
        }
      }
    }
  }

  fun runMutation(block: suspend () -> AppResult<*>) {
    scope.launch(dispatchers.main) {
      val res = block()
      if (res is AppResult.Err) postError(res.error)
    }
  }

  private fun saveMetrics(event: SetEntryUiEvent.SaveMetrics) {
    scope.launch(dispatchers.main) {
      val result: AppResult<*> = if (event.isCustomAchievedCompletion) {
        completeSetUseCase.completeWithCustom(
          event.setId, event.anchorValue, event.reactiveValue, event.leftReactive, event.rightReactive,
        ).also { res ->
          if (res is AppResult.Ok && (res.value.triggeredDraftActivation || res.value.restSecondsToStart != null)) {
            onNotificationPermissionNeeded()
          }
        }
      } else {
        mutateDraftUseCase.editSetMetrics(event.setId, ActiveWorkoutMutationHelpers.buildMetricPatch(latestDraft(), event))
      }
      when (result) {
        is AppResult.Ok -> flagsFlow.update { it.copy(overlayTarget = null) }
        is AppResult.Err -> postError(result.error)
      }
    }
  }

  private fun savePlannedTarget(event: SetEntryUiEvent.SavePlannedTarget) {
    scope.launch(dispatchers.main) {
      val result = mutateDraftUseCase.savePlannedSetTarget(
        event.setId, event.anchorValue, event.reactiveValue,
        event.leftReactive, event.rightReactive, event.pinAnchor, event.pinReactive,
      )
      when (result) {
        is AppResult.Ok -> {
          val pending = if (event.pinAnchor || event.pinReactive) {
            ActiveWorkoutOptimisticHelper.buildPendingPropagation(latestDraft(), event)
          } else {
            null
          }
          flagsFlow.update { it.copy(overlayTarget = null, pendingTargetPropagation = pending) }
        }
        is AppResult.Err -> postError(result.error)
      }
    }
  }

  fun applyTargetPropagation() {
    val pending = flagsFlow.value.pendingTargetPropagation ?: return
    flagsFlow.update { it.copy(pendingTargetPropagation = null) }
    runMutation {
      mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
        pending.sourceSetId, pending.anchorValue, pending.reactiveValue,
        pending.leftReactive, pending.rightReactive, pending.pinAnchor, pending.pinReactive,
      )
    }
  }

  fun dismissTargetPropagation() = flagsFlow.update { it.copy(pendingTargetPropagation = null) }

  private fun startManualRest() {
    scope.launch(dispatchers.main) {
      val restSec = preferencesStore.getPreferences().defaultRestSeconds
      onNotificationPermissionNeeded()
      timerServiceController.startRestTimer(restSec)
    }
  }

  private fun discardWorkout() {
    flagsFlow.update { it.copy(isDiscardConfirmVisible = false, isDrawerOpen = false) }
    scope.launch(dispatchers.main) {
      when (val res = mutateDraftUseCase.discardDraft()) {
        is AppResult.Ok -> effects.tryEmit(ActiveWorkoutUiEffect.NavigateTo(NavRoute.TodayHub))
        is AppResult.Err -> postError(res.error)
      }
    }
  }

  private fun postError(error: AppError) =
    flagsFlow.update { it.copy(statusMessage = ActiveWorkoutMutationHelpers.formatAppError(error)) }
}
