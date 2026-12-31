package me.fru1t.gitgood.feature.workout.canvas

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.feature.workout.entry.MetricEffortPreviewUi
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiEvent
import me.fru1t.gitgood.feature.workout.footer.FooterUiEvent

/** Routes View 6 [FooterUiEvent] actions for [ActiveWorkoutCommandHandler]. */
internal fun handleActiveWorkoutFooterEvent(
  event: FooterUiEvent,
  flagsFlow: MutableStateFlow<CanvasInteractionFlags>,
  timerServiceController: TimerServiceController,
  mutateDraftUseCase: MutateDraftUseCase,
  runMutation: (suspend () -> me.fru1t.gitgood.core.contracts.common.AppResult<*>) -> Unit,
  onToggleSetCountMode: () -> Unit,
  onStartManualRest: () -> Unit,
  onPauseAndExit: () -> Unit,
  onFinishWorkout: () -> Unit,
  onDiscardWorkout: () -> Unit,
) {
  when (event) {
    FooterUiEvent.OpenDrawer -> flagsFlow.update { it.copy(isDrawerOpen = true) }
    FooterUiEvent.CloseDrawer -> flagsFlow.update { it.copy(isDrawerOpen = false) }
    FooterUiEvent.DoneClicked, FooterUiEvent.FinishEarlyClicked -> onFinishWorkout()
    is FooterUiEvent.EffortSliderCommitted -> runMutation { mutateDraftUseCase.setEffortSlider(event.value0to10) }
    is FooterUiEvent.LockAndApplyEffortGoal -> {
      flagsFlow.update { it.copy(effortCascadeToken = it.effortCascadeToken + 1) }
      runMutation { mutateDraftUseCase.lockAndApplyEffortGoal(event.value0to10) }
    }
    FooterUiEvent.DismissEffortCard -> runMutation { mutateDraftUseCase.setEffortLocked(true) }
    FooterUiEvent.UnlockEffortSlider -> runMutation { mutateDraftUseCase.setEffortLocked(false) }
    FooterUiEvent.ToggleSetCountMode -> onToggleSetCountMode()
    FooterUiEvent.ResetManualPins -> {
      flagsFlow.update { it.copy(pendingTargetPropagation = null) }
      runMutation { mutateDraftUseCase.resetManualPins() }
    }
    is FooterUiEvent.SelectTimerMode -> when (event.mode) {
      TimerMode.REST_COUNTDOWN -> timerServiceController.pauseStopwatch()
      TimerMode.STOPWATCH -> timerServiceController.startStopwatch()
    }
    is FooterUiEvent.AdjustRestSeconds -> timerServiceController.adjustRest(event.deltaSec)
    FooterUiEvent.StartManualRest -> onStartManualRest()
    FooterUiEvent.SkipRest -> timerServiceController.skipRest()
    FooterUiEvent.ToggleStopwatch ->
      if (timerServiceController.timerState.value.stopwatchRunning) timerServiceController.pauseStopwatch()
      else timerServiceController.startStopwatch()
    FooterUiEvent.ResetStopwatch -> timerServiceController.resetStopwatch()
    FooterUiEvent.PauseAndReturnToHub -> onPauseAndExit()
    FooterUiEvent.DismissPauseDialog -> flagsFlow.update { it.copy(isPauseDialogVisible = false) }
    FooterUiEvent.RequestDiscardWorkout -> flagsFlow.update { it.copy(isDiscardConfirmVisible = true) }
    FooterUiEvent.DismissDiscardConfirm -> flagsFlow.update { it.copy(isDiscardConfirmVisible = false) }
    FooterUiEvent.ConfirmDiscardWorkout -> onDiscardWorkout()
  }
}

/** Routes View 7 [SetEntryUiEvent] actions for [ActiveWorkoutCommandHandler]. */
internal fun handleActiveWorkoutEntryEvent(
  event: SetEntryUiEvent,
  scope: CoroutineScope,
  dispatchers: DispatcherProvider,
  flagsFlow: MutableStateFlow<CanvasInteractionFlags>,
  mutateDraftUseCase: MutateDraftUseCase,
  latestDraft: () -> ActiveDraftState?,
  runMutation: (suspend () -> AppResult<*>) -> Unit,
  onSaveMetrics: (SetEntryUiEvent.SaveMetrics) -> Unit,
  onSavePlannedTarget: (SetEntryUiEvent.SavePlannedTarget) -> Unit,
) {
  when (event) {
    SetEntryUiEvent.Dismiss -> flagsFlow.update { it.copy(overlayTarget = null) }
    is SetEntryUiEvent.SaveMetrics -> onSaveMetrics(event)
    is SetEntryUiEvent.SavePlannedTarget -> onSavePlannedTarget(event)
    is SetEntryUiEvent.RequestEffortPreview -> {
      scope.launch(dispatchers.main) {
        val res = mutateDraftUseCase.previewSetMetricForEffort(
          setId = event.setId,
          anchorOverride = event.anchorValue,
          reactiveOverride = event.reactiveValue,
          leftOverride = event.leftReactive,
          rightOverride = event.rightReactive,
          isAnchorManual = event.isAnchorManual,
          isReactiveManual = event.isReactiveManual,
        )
        if (res is AppResult.Ok) {
          val p = res.value
          flagsFlow.update { flags ->
            val target = flags.overlayTarget as? OverlayTarget.MetricEditor
            if (target != null && target.setId == event.setId) {
              flags.copy(
                overlayTarget = target.copy(
                  effortPreview = MetricEffortPreviewUi(
                    requestId = event.requestId,
                    anchor = p.anchor,
                    reactive = p.reactive,
                    leftReactive = p.leftReactive,
                    rightReactive = p.rightReactive,
                  ),
                ),
              )
            } else {
              flags
            }
          }
        }
      }
    }
    is SetEntryUiEvent.ToggleLrSplit -> {
      val split = ActiveWorkoutMutationHelpers.buildUnilateralTogglePatch(latestDraft(), event.setId) ?: return
      runMutation { mutateDraftUseCase.splitUnilateral(event.setId, split) }
    }
    is SetEntryUiEvent.UpdateTargetZone -> runMutation {
      mutateDraftUseCase.editSetMetrics(
        event.setId,
        MetricPatch(targetZone = event.targetZone, clearTargetZone = event.targetZone == null),
      )
    }
    is SetEntryUiEvent.ToggleAttribute -> runMutation { mutateDraftUseCase.toggleSetAttribute(event.setId, event.attribute) }
    is SetEntryUiEvent.ToggleCutShort -> runMutation { mutateDraftUseCase.setExerciseCutShort(event.draftExerciseId, event.cutShort) }
  }
}
