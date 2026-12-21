package me.fru1t.gitgood.feature.today.stale

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class StaleDraftUiState(
  val loadState: UiLoadState<StaleDraftContent> = UiLoadState.Loading,
)

@Immutable
data class StaleDraftContent(
  val draftId: String,
  val originLocalDateLabel: String,
  val originShortLabel: String = "",
  val templateName: String? = null,
  val loggedSetsCount: Int,
  val unloggedSetsCount: Int,
  val loggedExerciseCount: Int = 0,
  val unloggedExerciseCount: Int = 0,
  val showCommitAndCopyRemaining: Boolean,
  val showCommitLoggedOnly: Boolean,
  val showCarryForwardPlan: Boolean,
  val showDiscardConfirmation: Boolean = false,
  val isResolving: Boolean = false,
  val inlineError: String? = null,
)

sealed interface StaleDraftUiEvent {
  data object RetryLoad : StaleDraftUiEvent
  data object DismissModal : StaleDraftUiEvent
  data object CommitLoggedAndCopyRemainingClicked : StaleDraftUiEvent
  data object CommitLoggedOnlyClicked : StaleDraftUiEvent
  data object CarryForwardPlanClicked : StaleDraftUiEvent
  data object DiscardClicked : StaleDraftUiEvent
  data object ConfirmDiscardClicked : StaleDraftUiEvent
  data object DismissDiscardConfirmation : StaleDraftUiEvent
}

sealed interface StaleDraftUiEffect {
  data class NavigateToDebrief(
    val commitId: String,
    val segmentId: String,
    val mode: DebriefLaunchMode,
  ) : StaleDraftUiEffect

  data object NavigateToActiveWorkout : StaleDraftUiEffect

  data object DismissToTodayHub : StaleDraftUiEffect
}
