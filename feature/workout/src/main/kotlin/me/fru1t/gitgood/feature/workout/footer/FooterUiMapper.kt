package me.fru1t.gitgood.feature.workout.footer

import me.fru1t.gitgood.core.contracts.workout.ActiveDraftState
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure mapper from [ActiveDraftState] and [TimerSnapshot] into [FooterUiState]. */
object FooterUiMapper {
  fun map(
    draft: ActiveDraftState?,
    timer: TimerSnapshot,
    isDrawerOpen: Boolean = false,
    isPauseDialogVisible: Boolean = false,
    isDiscardConfirmVisible: Boolean = false,
    isCommitting: Boolean = false,
  ): FooterUiState {
    val completedSets = draft?.completedSetRowsCount ?: 0
    val totalSets = draft?.totalSetRowsCount ?: 0
    val showDone = draft?.showDoneButton == true && totalSets >= 1 && completedSets == totalSets

    return FooterUiState(
      elapsedFormatted = UnitFormatters.formatDurationMs(timer.elapsedWorkoutMs),
      timerMode = timer.timerMode,
      restRemainingMs = timer.restRemainingMs,
      restRemainingFormatted = timer.restRemainingMs
        ?.let(UnitFormatters::formatDurationMs)
        ?: "00:00",
      restDurationFormatted = UnitFormatters.formatDurationMs(timer.restDurationMs),
      stopwatchMs = timer.stopwatchMs,
      stopwatchFormatted = UnitFormatters.formatDurationMs(timer.stopwatchMs),
      stopwatchRunning = timer.stopwatchRunning,
      isPaused = timer.isPaused,
      pendingPauseOnRestZero = timer.pendingPauseOnRestZero,
      completedExercises = draft?.totalCompletedExercises ?: 0,
      completedSets = completedSets,
      totalSets = totalSets,
      completedReps = draft?.totalCompletedReps ?: 0,
      effortSlider = draft?.effortSlider ?: EffortLevelSpec.DEFAULT,
      isEffortLocked = draft?.isEffortLocked ?: false,
      setCountMode = draft?.setCountMode ?: DraftSetCountMode.FIXED_3,
      hasManualPins = draft?.hasManualPins ?: false,
      showDoneButton = showDone,
      canFinishEarly = completedSets >= 1,
      isCommitting = isCommitting,
      isDrawerOpen = isDrawerOpen,
      isPauseDialogVisible = isPauseDialogVisible,
      isDiscardConfirmVisible = isDiscardConfirmVisible,
    )
  }
}
