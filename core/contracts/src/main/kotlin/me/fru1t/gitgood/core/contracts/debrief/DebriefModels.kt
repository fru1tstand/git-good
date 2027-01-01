package me.fru1t.gitgood.core.contracts.debrief

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment

/**
 * Immediate partial debrief input patch persisted as answers are entered while a segment
 * remains in `PENDING_DEBRIEF`.
 */
@Serializable
data class DebriefInputPatch(
  val exerciseRirUpdates: Map<String, RirFeedback?>? = null,
  val overallSentiment: WorkoutSentiment? = null,
  val clearOverallSentiment: Boolean = false,
  val debriefNote: String? = null,
  val updateDebriefNote: Boolean = false,
  val updateTemplateRequested: Boolean? = null,
)

/** Exercise row surfaced in Debrief (`View 12`) for optional per-exercise RIR feedback. */
@Serializable
data class UnansweredRirItem(
  val commitExerciseId: String,
  val exerciseId: String,
  val canonicalName: String,
  val customSectionTitle: String? = null,
  val workingSetsCount: Int,
  val selectedRir: RirFeedback? = null,
)

/** Per-exercise volume and PR comparison against recent baseline. */
@Serializable
data class ExerciseDiffItem(
  val exerciseId: String,
  val canonicalName: String,
  val currentVolumeSi: Double,
  val baselineVolumeSi: Double? = null,
  val volumeDeltaPct: Double? = null,
  val bestSetSummary: String? = null,
  val prTypes: Set<PrType> = emptySet(),
  val bestSetRawAnchor: Double? = null,
  val bestSetEffectiveLoadSi: Double? = null,
  val bestSetReactive: Int? = null,
  val bestSetStationSnapshot: StationSnapshot? = null,
  val measurementProfile: MeasurementProfile = MeasurementProfile.P01,
  val bodyweightFraction: Double = 0.0,
  val predictionCurve: ExercisePredictionCurveData? = null,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
)

/** Per-muscle load comparison against recent baseline. */
@Serializable
data class MuscleDiffItem(
  val muscleId: MajorMuscleGroup,
  val currentLoad: Double,
  val baselineLoad: Double? = null,
  val deltaPct: Double? = null,
)

/** Workout diff summary displayed on a finalized Debrief (`View 12`). */
@Serializable
data class WorkoutDiffSummary(
  val exerciseDiffs: List<ExerciseDiffItem> = emptyList(),
  val muscleDiffs: List<MuscleDiffItem> = emptyList(),
  val totalEffectiveTonnageSi: Double = 0.0,
  val totalWorkingSets: Int = 0,
  val totalCardioDistanceSi: Double = 0.0,
)

/** Session load vs. expected template/capacity baseline for one major muscle group. */
@Serializable
data class MuscleLoadPercentItem(
  val muscleId: MajorMuscleGroup,
  val sessionLoad: Double,
  val expectedLoad: Double? = null,
  val percentOfExpected: Double? = null,
  val isCapacityHigh: Boolean = false,
)

/** Pre- and post-workout readiness percentage for one trained anatomical sub-region. */
@Serializable
data class SubRegionStaminaItem(
  val subRegion: MuscleSubRegion,
  val beforeReadinessPct: Float,
  val afterReadinessPct: Float,
  val sessionLoad: Double,
)

/** Pre- and post-workout readiness percentage for one trained major muscle and its sub-regions. */
@Serializable
data class MuscleStaminaUsageItem(
  val muscleId: MajorMuscleGroup,
  val beforeReadinessPct: Float,
  val afterReadinessPct: Float,
  val sessionLoad: Double,
  val expectedLoad: Double? = null,
  val isCapacityHigh: Boolean = false,
  val subRegions: List<SubRegionStaminaItem> = emptyList(),
)

/** Before-vs-after share for one anatomical sub-region across a lookback window. */
@Serializable
data class SubRegionShiftItem(
  val subRegion: MuscleSubRegion,
  val beforeShare: Double,
  val afterShare: Double,
  val targetShare: Double,
)

/** Sub-region balance shift produced by finalizing a segment. */
@Serializable
data class SubRegionShiftSummary(
  val window: SubRegionWindow = SubRegionWindow.DAYS_42,
  val beforeL1Error: Double,
  val afterL1Error: Double,
  val items: List<SubRegionShiftItem> = emptyList(),
)

/** Template completion and branch cycle outcome frozen at segment finalization. */
@Serializable
data class TemplateCompletionResult(
  val templateId: String,
  val templateName: String,
  val status: TemplateCompletionStatus,
  val branchId: String? = null,
  val cycleId: String? = null,
  val cycleSequenceIntact: Boolean? = null,
  val cycleClosed: Boolean = false,
  val cycleCompletionBonusAwarded: Boolean = false,
  val cycleCompletedCount: Int? = null,
  val cycleTotalCount: Int? = null,
)

/** Complete reactive snapshot backing Post-Workout Debrief & Loot Chest (`View 12`). */
@Serializable
data class DebriefSnapshot(
  val commitId: String,
  val segmentId: String,
  val segmentIndex: Int,
  val totalSegmentsInCommit: Int,
  val availableSegmentIds: List<String> = emptyList(),
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val originType: OriginType,
  val finalizationStatus: FinalizationStatus,
  val lootboxOpened: Boolean,
  val unansweredRirExercises: List<UnansweredRirItem> = emptyList(),
  val overallSentiment: WorkoutSentiment? = null,
  val debriefNote: String? = null,
  val updateTemplateRequested: Boolean = false,
  val canUpdateTemplate: Boolean = false,
  val workoutTemplateId: String? = null,
  val workoutTemplateName: String? = null,
  val elapsedDurationMs: Long = 0L,
  val workingSetsCount: Int = 0,
  val totalCompletedReps: Int = 0,
  val isSoleZeroRepCommit: Boolean = false,
  val workoutDiff: WorkoutDiffSummary? = null,
  val muscleLoadPercents: List<MuscleLoadPercentItem> = emptyList(),
  val systemicRatio: Double? = null,
  val capacityHighMuscles: List<MajorMuscleGroup> = emptyList(),
  val templateCompletionResult: TemplateCompletionResult? = null,
  val subRegionShift: SubRegionShiftSummary? = null,
  val lootChestItems: LootChestSummary? = null,
  val calibrationDiff: FrozenCalibrationDiff? = null,
  val seasonId: SeasonId? = null,
  val muscleStaminaUsage: List<MuscleStaminaUsageItem> = emptyList(),
  val nonagonBeforeShares: Map<MajorMuscleGroup, Double> = emptyMap(),
  val nonagonAfterShares: Map<MajorMuscleGroup, Double> = emptyMap(),
  val nonagonTargetShares: Map<MajorMuscleGroup, Double> = emptyMap(),
)

/** Atomic receipt returned upon finalizing a live segment or retroactive commit. */
@Serializable
data class FinalizedReceipt(
  val commitId: String,
  val segmentId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val seasonId: SeasonId,
  val isClosedSeason: Boolean = false,
  val xpDeltaTotal: Int = 0,
  val lootboxOpened: Boolean = false,
  val templateCompletionStatus: TemplateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
  val levelUps: List<LevelUpEvent> = emptyList(),
  val prCount: Int = 0,
  val capacityHighMuscles: List<MajorMuscleGroup> = emptyList(),
)
