package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.EffortLevelSpec

/** Immutable UI state for the View 6 Pinned Floating Footer, Session Drawer, and Back Pause Dialog. */
@Immutable
data class FooterUiState(
  val elapsedFormatted: String = "00:00",
  val timerMode: TimerMode = TimerMode.REST_COUNTDOWN,
  val restRemainingMs: Long? = null,
  val restRemainingFormatted: String = "00:00",
  val restDurationFormatted: String = "00:00",
  val stopwatchMs: Long = 0L,
  val stopwatchFormatted: String = "00:00",
  val stopwatchRunning: Boolean = false,
  val isPaused: Boolean = false,
  val pendingPauseOnRestZero: Boolean = false,
  val completedExercises: Int = 0,
  val completedSets: Int = 0,
  val totalSets: Int = 0,
  val completedReps: Int = 0,
  val effortSlider: Int = EffortLevelSpec.DEFAULT,
  val isEffortLocked: Boolean = false,
  val setCountMode: DraftSetCountMode = DraftSetCountMode.FIXED_3,
  val hasManualPins: Boolean = false,
  val showDoneButton: Boolean = false,
  val canFinishEarly: Boolean = false,
  val isCommitting: Boolean = false,
  val isDrawerOpen: Boolean = false,
  val isPauseDialogVisible: Boolean = false,
  val isDiscardConfirmVisible: Boolean = false,
)

/** User actions originating from View 6 (Pinned Footer, Session Drawer, and Back Pause Dialog). */
sealed interface FooterUiEvent {
  data object OpenDrawer : FooterUiEvent
  data object CloseDrawer : FooterUiEvent
  data object DoneClicked : FooterUiEvent
  data object FinishEarlyClicked : FooterUiEvent
  data class EffortSliderCommitted(val value0to10: Int) : FooterUiEvent
  data class LockAndApplyEffortGoal(val value0to10: Int) : FooterUiEvent
  data object DismissEffortCard : FooterUiEvent
  data object UnlockEffortSlider : FooterUiEvent
  data object ToggleSetCountMode : FooterUiEvent
  data object ResetManualPins : FooterUiEvent
  data class SelectTimerMode(val mode: TimerMode) : FooterUiEvent
  data class AdjustRestSeconds(val deltaSec: Int) : FooterUiEvent
  data object StartManualRest : FooterUiEvent
  data object SkipRest : FooterUiEvent
  data object ToggleStopwatch : FooterUiEvent
  data object ResetStopwatch : FooterUiEvent
  data object PauseAndReturnToHub : FooterUiEvent
  data object DismissPauseDialog : FooterUiEvent
  data object RequestDiscardWorkout : FooterUiEvent
  data object DismissDiscardConfirm : FooterUiEvent
  data object ConfirmDiscardWorkout : FooterUiEvent
}
