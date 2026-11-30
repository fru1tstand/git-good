package me.fru1t.gitgood.feature.debrief.contract

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.SubRegionShiftSummary
import me.fru1t.gitgood.core.contracts.debrief.TemplateCompletionResult
import me.fru1t.gitgood.core.contracts.debrief.UnansweredRirItem
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleScaleDelta
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState

/** Top-level UI state for Post-Workout Debrief & Loot Chest (`View 12`). */
@Immutable
data class DebriefUiState(
  val loadState: UiLoadState<DebriefContent> = UiLoadState.Loading,
)

/** Renderable state for either `PENDING_DEBRIEF` inputs or `FINALIZED` summary/loot chest. */
@Immutable
data class DebriefContent(
  val commitId: String,
  val segmentId: String,
  val segmentDisplayNumber: Int,
  val totalSegmentsInCommit: Int,
  val availableSegmentIds: List<String>,
  val localDateLabel: String,
  val originType: OriginType,
  val launchMode: DebriefLaunchMode,
  val isReadOnlyHistory: Boolean,
  val finalizationStatus: FinalizationStatus,
  val lootboxOpened: Boolean,
  val elapsedDurationLabel: String,
  val workingSetsCount: Int,
  val totalCompletedReps: Int,
  val isSoleZeroRepCommit: Boolean,
  val unansweredRirExercises: List<UnansweredRirItem> = emptyList(),
  val overallSentiment: WorkoutSentiment? = null,
  val debriefNote: String = "",
  val updateTemplateRequested: Boolean = false,
  val canUpdateTemplate: Boolean = false,
  val workoutTemplateName: String? = null,
  val isFinalizing: Boolean = false,
  val finalizeError: String? = null,
  val inputSaveError: String? = null,
  val workoutDiff: WorkoutDiffUi? = null,
  val muscleLoadPercents: List<MuscleLoadPercentUi> = emptyList(),
  val systemicRatioLabel: String? = null,
  val capacityHighMuscles: List<MajorMuscleGroup> = emptyList(),
  val templateCompletion: TemplateCompletionResult? = null,
  val subRegionShift: SubRegionShiftSummary? = null,
  val lootChest: LootChestSummary? = null,
  val lootRevealExpanded: Boolean = false,
  val isMarkingLootbox: Boolean = false,
  val calibrationDiffDrawerOpen: Boolean = false,
  val calibrationDiffItems: List<CalibrationExerciseDiffUi> = emptyList(),
  val reanchorEvents: List<ReferenceReanchorEventUi> = emptyList(),
)

/** Unit-localized workout diff summary displayed after segment finalization. */
@Immutable
data class WorkoutDiffUi(
  val exerciseDiffs: List<ExerciseDiffUi>,
  val muscleDiffs: List<MuscleDiffUi>,
  val totalEffectiveTonnageLabel: String,
  val totalWorkingSets: Int,
  val totalCardioDistanceLabel: String? = null,
)

/** Localized per-exercise diff row with resolved primary muscle for deep-dive navigation. */
@Immutable
data class ExerciseDiffUi(
  val exerciseId: String,
  val canonicalName: String,
  val primaryMuscle: MajorMuscleGroup? = null,
  val currentVolumeLabel: String,
  val baselineVolumeLabel: String? = null,
  val volumeDeltaLabel: String? = null,
  val bestSetSummary: String? = null,
  val prTypes: Set<PrType> = emptySet(),
)

/** Per-muscle load comparison row. */
@Immutable
data class MuscleDiffUi(
  val muscleId: MajorMuscleGroup,
  val currentLoadLabel: String,
  val baselineLoadLabel: String? = null,
  val deltaLabel: String? = null,
)

/** Session load vs. expected template/capacity target for one muscle group. */
@Immutable
data class MuscleLoadPercentUi(
  val muscleId: MajorMuscleGroup,
  val sessionLoadLabel: String,
  val expectedLoadLabel: String? = null,
  val percentLabel: String? = null,
  val isCapacityHigh: Boolean = false,
)

/** Formatted per-exercise calibration diff item rendered inside the Calibration Diff Drawer. */
@Immutable
data class CalibrationExerciseDiffUi(
  val exerciseId: String,
  val exerciseName: String,
  val pinnedTupleKey: String,
  val previousKeLabel: String,
  val newKeLabel: String,
  val clampBandLabel: String,
  val muscleScaleDeltas: List<MuscleScaleDelta>,
)

/** Reference exercise re-anchor event (`old -> new`) surfaced in the Calibration Diff Drawer. */
@Immutable
data class ReferenceReanchorEventUi(
  val muscleId: MajorMuscleGroup,
  val oldReferenceName: String,
  val newReferenceName: String,
)

/** User intents and lifecycle events handled by [me.fru1t.gitgood.feature.debrief.viewmodel.DebriefViewModel]. */
sealed interface DebriefUiEvent {
  data object RetryLoad : DebriefUiEvent
  data class SelectSegment(val segmentId: String) : DebriefUiEvent
  data class SelectExerciseRir(val commitExerciseId: String, val rir: RirFeedback) : DebriefUiEvent
  data class SelectSentiment(val sentiment: WorkoutSentiment) : DebriefUiEvent
  data class DebriefNoteChanged(val note: String) : DebriefUiEvent
  data object SaveDebriefNote : DebriefUiEvent
  data class ToggleUpdateTemplate(val requested: Boolean) : DebriefUiEvent
  data object DismissInlineError : DebriefUiEvent
  data object CloseDebriefAndFinalize : DebriefUiEvent
  data object RevealLootChest : DebriefUiEvent
  data object SkipLootChest : DebriefUiEvent
  data object OpenCalibrationDiffDrawer : DebriefUiEvent
  data object CloseCalibrationDiffDrawer : DebriefUiEvent
  data class TapMuscleRow(val muscleId: MajorMuscleGroup) : DebriefUiEvent
  data class TapExerciseRow(val muscleId: MajorMuscleGroup?, val exerciseId: String) : DebriefUiEvent
  data object AmendCommitClicked : DebriefUiEvent
  data object DoneClicked : DebriefUiEvent
}

/** One-shot navigation effects emitted by [me.fru1t.gitgood.feature.debrief.viewmodel.DebriefViewModel]. */
sealed interface DebriefUiEffect {
  data object NavigateToTodayHub : DebriefUiEffect
  data class NavigateToCommitDetail(
    val commitId: String,
    val startInAmendMode: Boolean,
  ) : DebriefUiEffect
  data class NavigateToMuscleDeepDive(
    val muscleId: MajorMuscleGroup,
    val initialExerciseId: String? = null,
  ) : DebriefUiEffect
}
