package me.fru1t.gitgood.feature.history.detail

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState

/** Read-only display item for a single frozen [me.fru1t.gitgood.core.model.CommitSet]. */
@Immutable
data class CommitSetDisplayUi(
  val setId: String,
  val setNumber: Int,
  val rawLabel: String,
  val effectiveLoadLabel: String,
  val reactiveLabel: String,
  val attributeTags: List<String>,
  val prTypes: Set<PrType>,
  val stimulusLabel: String,
  val note: String? = null,
)

/** Read-only display item for a frozen [me.fru1t.gitgood.core.model.CommitExercise]. */
@Immutable
data class CommitExerciseDisplayUi(
  val commitExerciseId: String,
  val exerciseId: String,
  val displayName: String,
  val rirFeedback: RirFeedback? = null,
  val isCutShort: Boolean = false,
  val wasSwapped: Boolean = false,
  val restSecondsUsed: Int = 120,
  val sets: List<CommitSetDisplayUi>,
)

/** Read-only display item for a frozen [me.fru1t.gitgood.core.model.CommitSection]. */
@Immutable
data class CommitSectionDisplayUi(
  val sectionId: String,
  val isSupersetGroup: Boolean,
  val exercises: List<CommitExerciseDisplayUi>,
)

/** Read-only display item for one [me.fru1t.gitgood.core.model.CommitSegment]. */
@Immutable
data class CommitSegmentDisplayUi(
  val segmentId: String,
  val segmentNumber: Int,
  val totalSegments: Int,
  val originType: OriginType,
  val templateName: String? = null,
  val branchName: String? = null,
  val effortSlider: Int,
  val sentiment: WorkoutSentiment? = null,
  val debriefNote: String? = null,
  val durationLabel: String,
  val templateCompletionStatus: TemplateCompletionStatus,
  val finalizationStatus: FinalizationStatus,
  val lootboxOpened: Boolean,
  val muscleLoadLabels: List<String>,
  val systemicLoadLabel: String? = null,
  val sections: List<CommitSectionDisplayUi>,
)

/** Display row for an associated [me.fru1t.gitgood.core.model.LedgerEntry]. */
@Immutable
data class LedgerEntryUi(
  val id: String,
  val description: String,
  val signedXpLabel: String,
  val countsTowardSeasonal: Boolean,
)

/** Editable set row inside inline `git commit --amend` mode. */
@Immutable
data class AmendSetEditUi(
  val localKey: String,
  val existingSetId: String? = null,
  val exerciseVersionId: String,
  val pinnedTupleKey: String = "",
  val pinnedValues: Map<me.fru1t.gitgood.core.model.MetricDimension, Double> = emptyMap(),
  val rawAnchorText: String,
  val rawReactiveText: String,
  val isUnilateralSplit: Boolean = false,
  val leftText: String = "",
  val rightText: String = "",
  val stationSnapshot: StationSnapshot,
  val attributes: SetAttributes = SetAttributes(),
  val note: String = "",
  val completedAtUtc: Long? = null,
)

/** Editable exercise inside inline `git commit --amend` mode. */
@Immutable
data class AmendExerciseEditUi(
  val localKey: String,
  val existingCommitExerciseId: String? = null,
  val exerciseId: String,
  val exerciseVersionId: String,
  val canonicalName: String,
  val customSectionTitle: String? = null,
  val restSecondsUsed: Int = 120,
  val rirFeedback: RirFeedback? = null,
  val isCutShort: Boolean = false,
  val wasSwapped: Boolean = false,
  val isBodyweightRelative: Boolean = false,
  val sets: List<AmendSetEditUi>,
)

/** Editable section inside an [AmendSegmentEditUi]. */
@Immutable
data class AmendSectionEditUi(
  val localKey: String,
  val existingSectionId: String? = null,
  val isSupersetGroup: Boolean = false,
  val exercises: List<AmendExerciseEditUi>,
)

/** Editable segment inside [AmendDraftState]. */
@Immutable
data class AmendSegmentEditUi(
  val segmentId: String,
  val segmentNumber: Int,
  val overallSentiment: WorkoutSentiment? = null,
  val debriefNote: String = "",
  val sections: List<AmendSectionEditUi>,
)

/** Complete mutable draft state for inline `git commit --amend`. */
@Immutable
data class AmendDraftState(
  val commitNote: String = "",
  val segments: List<AmendSegmentEditUi> = emptyList(),
) {
  val totalSetCount: Int
    get() = segments.sumOf { seg -> seg.sections.sumOf { sec -> sec.exercises.sumOf { it.sets.size } } }
}

/** Success payload rendered by [CommitDetailScreen] (`View 22`). */
@Immutable
data class CommitDetailContent(
  val commitId: String,
  val localDate: LocalDate,
  val localDateLabel: String,
  val zoneLabel: String,
  val seasonIdLabel: String,
  val isClosedSeason: Boolean,
  val totalDurationLabel: String,
  val totalXpLabel: String,
  val commitNote: String? = null,
  val hasPendingLootbox: Boolean = false,
  val segments: List<CommitSegmentDisplayUi> = emptyList(),
  val ledgerEntries: List<LedgerEntryUi> = emptyList(),
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  val isAmendMode: Boolean = false,
  val amendDraft: AmendDraftState? = null,
  val isSavingAmend: Boolean = false,
  val isDeleting: Boolean = false,
  val isCopying: Boolean = false,
  val amendValidationError: String? = null,
  val actionError: String? = null,
  val statusNotice: String? = null,
  val showDeleteConfirmDialog: Boolean = false,
  val showCopyConflictDialog: Boolean = false,
)

/** Top-level UI state for [CommitDetailScreen] (`View 22`). */
@Immutable
data class CommitDetailUiState(
  val loadState: UiLoadState<CommitDetailContent> = UiLoadState.Loading,
)

/** User intents handled by [CommitDetailViewModel]. */
sealed interface CommitDetailUiEvent {
  data object RetryLoad : CommitDetailUiEvent
  data object NavigateBackClicked : CommitDetailUiEvent
  data class ReplayDebriefClicked(val segmentId: String? = null) : CommitDetailUiEvent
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
