package me.fru1t.gitgood.feature.history.detail

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState

/** Top-level UI state for [CommitDetailScreen] (`View 22`). */
@Immutable
data class CommitDetailUiState(
  val loadState: UiLoadState<CommitDetailContent> = UiLoadState.Loading,
)

/** User intents handled by [CommitDetailViewModel]. */
sealed interface CommitDetailUiEvent {
  data object RetryLoad : CommitDetailUiEvent
  data object NavigateBackClicked : CommitDetailUiEvent
  data object CopyToTodayClicked : CommitDetailUiEvent
  data object ConfirmDiscardAndCopy : CommitDetailUiEvent
  data object ResumeExistingDraftClicked : CommitDetailUiEvent
  data object DismissCopyConflictDialog : CommitDetailUiEvent
  data object EnterAmendMode : CommitDetailUiEvent
  data object CancelAmendMode : CommitDetailUiEvent
  data object SaveAmendClicked : CommitDetailUiEvent
  data object RequestDeleteCommit : CommitDetailUiEvent
  data object ConfirmDeleteCommit : CommitDetailUiEvent
  data object DismissDeleteDialog : CommitDetailUiEvent
  data object DismissError : CommitDetailUiEvent
  data object DismissNotice : CommitDetailUiEvent

  // Inline --amend edits
  data class AmendCommitNoteChanged(val note: String) : CommitDetailUiEvent
  data class AmendSegmentNoteChanged(val segmentId: String, val note: String) : CommitDetailUiEvent
  data class AmendSegmentSentimentSelected(
    val segmentId: String,
    val sentiment: WorkoutSentiment?,
  ) : CommitDetailUiEvent
  data class AmendExerciseRirSelected(
    val segmentId: String,
    val exerciseKey: String,
    val rir: RirFeedback?,
  ) : CommitDetailUiEvent
  data class AmendAddSet(val segmentId: String, val exerciseKey: String) : CommitDetailUiEvent
  data class AmendDeleteSet(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
  ) : CommitDetailUiEvent
  data class AmendMoveSet(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
    val delta: Int,
  ) : CommitDetailUiEvent
  data class AmendSetAnchorChanged(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : CommitDetailUiEvent
  data class AmendSetReactiveChanged(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : CommitDetailUiEvent
  data class AmendSetUnilateralSplitToggled(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
  ) : CommitDetailUiEvent
  data class AmendSetLeftChanged(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : CommitDetailUiEvent
  data class AmendSetRightChanged(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
    val value: String,
  ) : CommitDetailUiEvent
  data class AmendSetAttributeToggled(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
    val attribute: AmendSetAttribute,
  ) : CommitDetailUiEvent
  data class AmendSetNoteChanged(
    val segmentId: String,
    val exerciseKey: String,
    val setKey: String,
    val note: String,
  ) : CommitDetailUiEvent
  data class AmendRequestAddExercise(val segmentId: String) : CommitDetailUiEvent
  data class OnExerciseSelected(val exerciseId: String) : CommitDetailUiEvent
  data class AmendRemoveExercise(val segmentId: String, val exerciseKey: String) : CommitDetailUiEvent
}

/** Mutable set attribute flags exposed in Amend mode. */
enum class AmendSetAttribute {
  WARMUP,
  DROP_SET,
  FAILURE,
  FINISHER,
  REST_PAUSE,
}

/** One-shot navigation effects emitted by [CommitDetailViewModel]. */
sealed interface CommitDetailUiEffect {
  data class Navigate(val route: NavRoute) : CommitDetailUiEffect
  data object NavigateBack : CommitDetailUiEffect
}
