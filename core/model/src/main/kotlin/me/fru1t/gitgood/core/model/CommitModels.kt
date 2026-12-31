package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Five-tier post-workout subjective session sentiment rating. */
@Serializable
enum class WorkoutSentiment(val tier: Int) {
  DRAINED(1),
  ROUGH(2),
  NEUTRAL(3),
  GOOD(4),
  GREAT(5),
}

/** Template completion evaluation frozen onto a finalized [CommitSegment]. */
@Serializable
enum class TemplateCompletionStatus {
  NOT_APPLICABLE,
  COMPLETE,
  INCOMPLETE,
}

/** Single-pass finalization state of a [CommitSegment]. */
@Serializable
enum class FinalizationStatus {
  PENDING_DEBRIEF,
  FINALIZED,
}

/** Categories of Personal Records recognized under the generalized PR rule. */
@Serializable
enum class PrType {
  ANCHOR_AT_REACTIVE,
  REACTIVE_AT_ANCHOR,
  ESTIMATED_MAX,
}

/** PR classification flags frozen onto a [CommitSet]. */
@Serializable
data class PrFlags(
  val types: Set<PrType> = emptySet(),
) {
  val hasAnyPr: Boolean get() = types.isNotEmpty()
  val isAnchorPr: Boolean get() = PrType.ANCHOR_AT_REACTIVE in types
  val isReactivePr: Boolean get() = PrType.REACTIVE_AT_ANCHOR in types
  val isEstMaxPr: Boolean get() = PrType.ESTIMATED_MAX in types
}

/** Frozen session load summary for one [MajorMuscleGroup] at segment finalization. */
@Serializable
data class FrozenMuscleLoad(
  val muscleId: MajorMuscleGroup,
  val sessionLoad: Double,
  val expectedLoad: Double? = null,
  val isCapacityHigh: Boolean = false,
)

/** Complete muscle and systemic load snapshot frozen onto a finalized [CommitSegment]. */
@Serializable
data class FrozenLoads(
  val muscleLoads: List<FrozenMuscleLoad> = emptyList(),
  val systemicLoad: Double = 0.0,
  val expectedSystemicLoad: Double? = null,
)

/** Per-muscle calibration scale delta recorded during segment finalization. */
@Serializable
data class MuscleScaleDelta(
  val muscleId: MajorMuscleGroup,
  val previousSem: Double? = null,
  val newSem: Double,
  val previousMsi: Double? = null,
  val newMsi: Double? = null,
)

/** Calibration change for a single `(exerciseId, pinnedTupleKey)` pair. */
@Serializable
data class ExerciseCalibrationDelta(
  val exerciseId: String,
  val pinnedTupleKey: String = "",
  val previousKe: Double? = null,
  val newKe: Double,
  val muscleScaleDeltas: List<MuscleScaleDelta> = emptyList(),
  val previousA1eSi: Double? = null,
  val newA1eSi: Double? = null,
)

/** Frozen calibration diff displayed in the Post-Workout Debrief drawer. */
@Serializable
data class FrozenCalibrationDiff(
  val exerciseDeltas: List<ExerciseCalibrationDelta> = emptyList(),
)

/** Immutable daily workout container keyed by `(localDate, utcOffsetMinutes, ianaZoneId)`. */
@Serializable
data class Commit(
  val id: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val timestampUtc: Long,
  val createdAtUtc: Long,
  val utcOffsetMinutes: Int,
  val ianaZoneId: String,
  val seasonId: SeasonId,
  val note: String? = null,
)

/** Single workout session appended inside a [Commit]. */
@Serializable
data class CommitSegment(
  val id: String,
  val commitId: String,
  val segmentIndex: Int,
  val originType: OriginType,
  val workoutTemplateId: String? = null,
  val branchId: String? = null,
  val cycleId: String? = null,
  val effortSlider: Int,
  val overallSentiment: WorkoutSentiment? = null,
  val debriefNote: String? = null,
  val updateTemplateRequested: Boolean = false,
  val startedAtUtc: Long,
  val finishedAtUtc: Long,
  val elapsedDurationMs: Long,
  val templateCompletionStatus: TemplateCompletionStatus,
  val finalizationStatus: FinalizationStatus,
  val lootboxOpened: Boolean = false,
  val frozenLoads: FrozenLoads? = null,
  val frozenCalibrationDiff: FrozenCalibrationDiff? = null,
)

/** Frozen ordered section (single exercise or superset) inside a [CommitSegment]. */
@Serializable
data class CommitSection(
  val id: String,
  val segmentId: String,
  val sortOrder: Int,
  val isSupersetGroup: Boolean = false,
)

/** Frozen exercise execution summary inside a [CommitSection]. */
@Serializable
data class CommitExercise(
  val id: String,
  val sectionId: String,
  val exerciseId: String,
  val exerciseVersionId: String,
  val canonicalNameSnapshot: String,
  val customSectionTitle: String? = null,
  val sortOrder: Int,
  val restSecondsUsed: Int,
  val rirFeedback: RirFeedback? = null,
  val isCutShort: Boolean = false,
  val wasSwapped: Boolean = false,
)

/** Frozen set execution record inside a [CommitExercise]. */
@Serializable
data class CommitSet(
  val id: String,
  val commitExerciseId: String,
  val sequenceIndex: Int,
  val exerciseVersionId: String,
  val pinnedTupleKey: String = "",
  val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
  val rawAnchor: Double,
  val rawReactive: Int,
  val isUnilateralSplit: Boolean = false,
  val actualReactiveLeft: Int? = null,
  val actualReactiveRight: Int? = null,
  val stationSnapshot: StationSnapshot,
  val effectiveLoadSi: Double,
  val perSideEffectiveLoadSi: Double =
    effectiveLoadSi / stationSnapshot.loadMode.activeLimbDivisor,
  val targetZone: CardioZone? = null,
  val attributes: SetAttributes = SetAttributes(),
  val completedAtUtc: Long,
  val setStimulus: Double = 0.0,
  val prFlags: PrFlags = PrFlags(),
)

/** Prediction accuracy telemetry retained even if the parent [Commit] is hard-deleted. */
@Serializable
data class PredictionTelemetry(
  val id: String,
  val commitSetId: String? = null,
  val exerciseId: String,
  val exerciseVersionId: String,
  val pinnedTupleKey: String = "",
  val predictedAnchor: Double,
  val predictedReactive: Int,
  val predictionTier: Int,
  val actualAnchor: Double,
  val actualReactive: Int,
  val effortSlider: Int,
  val intraSessionFatigue: Double,
  val rirFeedback: RirFeedback? = null,
  val recordedAtUtc: Long,
)
