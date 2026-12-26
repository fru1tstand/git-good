package me.fru1t.gitgood.feature.workout.canvas

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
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
