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
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.PredictionCurveChartData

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
  val dataLabFact: String = "",
  val dataLabFacts: List<String> = emptyList(),
  val isRoughOrLightSession: Boolean = false,
  val templateDiffPreviewLines: List<TemplateDiffLineUi> = emptyList(),
  val nonagonBeforeScores: Map<MajorMuscleGroup, Float> = emptyMap(),
  val nonagonAfterScores: Map<MajorMuscleGroup, Float> = emptyMap(),
  val nonagonTargetShares: Map<MajorMuscleGroup, Float> = emptyMap(),
  val trainedMuscleBadges: List<TrainedMuscleBadgeUi> = emptyList(),
  val seasonXpProgressBefore: Float = 0.62f,
  val seasonXpProgressAfter: Float = 0.78f,
  val lifetimeXpProgressAfter: Float = 0.72f,
  val seasonLabel: String = "Season",
  val seasonTrackProgress: TrackXpProgressUi? = null,
  val lifetimeTrackProgress: TrackXpProgressUi? = null,
  val cycleBadgeLabel: String? = null,
  val muscleStaminaItems: List<MuscleStaminaUsageUi> = emptyList(),
)

/** Before/after XP track progress formatted for Loot Room and Summary progress bars. */
@Immutable
data class TrackXpProgressUi(
  val levelBefore: Int,
  val levelAfter: Int,
  val beforeFraction: Float,
  val afterFraction: Float,
  val xpIntoAfter: Int,
  val xpToNextAfter: Int,
  val leveledUp: Boolean,
)

/** Signed 42-day sub-region share shift surfaced inside a trained muscle SkillBadge. */
@Immutable
data class SkillSubAreaShiftUi(
  val name: String,
  val beforePct: Int,
  val afterPct: Int,
  val deltaLabel: String,
  val isPositive: Boolean,
  val deltaPct: Int = afterPct - beforePct,
)

/** Pre- and post-workout readiness readout for one trained sub-region. */
@Immutable
data class SubRegionStaminaUi(
  val subRegion: MuscleSubRegion,
  val label: String,
  val beforePct: Int,
  val afterPct: Int,
  val usedDeltaPct: Int,
)

/** Pre- and post-workout readiness readout for one trained major muscle and its sub-regions. */
@Immutable
data class MuscleStaminaUsageUi(
  val muscleId: MajorMuscleGroup,
  val beforePct: Int,
  val afterPct: Int,
  val usedDeltaPct: Int,
  val isCapacityHigh: Boolean = false,
  val subRegions: List<SubRegionStaminaUi> = emptyList(),
)

/** Git-style change classification for the Phase A template diff preview. */
enum class TemplateDiffKind {
  ADDED,
  MODIFIED,
  REMOVED,
}

/** Single git-style diff preview line shown under the Phase A `Update template` toggle. */
@Immutable
data class TemplateDiffLineUi(
  val kind: TemplateDiffKind,
  val text: String,
)

/** Per-muscle SkillBadge summary displayed in the Phase B `Body` section. */
@Immutable
data class TrainedMuscleBadgeUi(
  val muscleId: MajorMuscleGroup,
  val seasonalLevel: Int,
  val lifetimeLevel: Int? = null,
  val xpGainLabel: String? = null,
  val scoreLabel: String? = null,
  val readinessPct: Float = 65f,
  val progressFraction: Float = 0.65f,
  val isCapacityHigh: Boolean = false,
  val leveledUp: Boolean = false,
  val seasonalLevelBefore: Int = seasonalLevel,
  val lifetimeLevelBefore: Int? = lifetimeLevel,
  val beforeProgressFraction: Float = (progressFraction - 0.24f).coerceIn(0.08f, 0.90f),
  val subAreaShifts: List<SkillSubAreaShiftUi> = emptyList(),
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

/** UI-ready prediction curve payload for one exercise in the Prediction Engine card. */
@Immutable
data class ExercisePredictionCurveUi(
  val chartData: PredictionCurveChartData,
  val hasPriorBaseline: Boolean,
  val isPowerLaw: Boolean,
  val baselineNote: String? = null,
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
  val volumeDeltaPct: Double? = null,
  val isRoughDay: Boolean = false,
  val predictionCurve: ExercisePredictionCurveUi? = null,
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
  val percentValue: Float? = null,
  val preWorkoutGhostPct: Float = 88f,
  val postWorkoutRemainingPct: Float = 48f,
  val isBelowBaseline: Boolean = false,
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
  val previousKe: Double? = null,
  val newKe: Double = 0.0,
  val keDeltaLabel: String? = null,
  val previousA1eLabel: String? = null,
  val newA1eLabel: String? = null,
  val a1eDeltaLabel: String? = null,
  val primarySemBeforeLabel: String? = null,
  val primarySemAfterLabel: String? = null,
  val primarySemMuscleLabel: String? = null,
  val showSemRow: Boolean = false,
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
  data object DoneClicked : DebriefUiEvent
}

/** One-shot navigation effects emitted by [me.fru1t.gitgood.feature.debrief.viewmodel.DebriefViewModel]. */
sealed interface DebriefUiEffect {
  data object NavigateToTodayHub : DebriefUiEffect
  data class NavigateToMuscleDeepDive(
    val muscleId: MajorMuscleGroup,
    val initialExerciseId: String? = null,
  ) : DebriefUiEffect
}
