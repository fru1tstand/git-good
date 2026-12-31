package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Default inactivity duration after which a persisted [Draft] becomes lazily [DerivedDraftState.STALE]. */
const val DEFAULT_STALE_DRAFT_THRESHOLD_MS: Long = 18L * 3_600_000L

/** Persisted lifecycle state of an active workout [Draft]. */
@Serializable
enum class DraftState {
  DRAFT,
  ACTIVE,
  PAUSED,
}

/** Controls whether newly added/auto-scaled exercises default to 3 working sets or scale with effort. */
@Serializable
enum class DraftSetCountMode {
  FIXED_3,
  AUTO,
}

/** Unresolved muscle placeholder staged inside an active [Draft] until picked or auto-filled. */
@Serializable
data class DraftMuscleSlot(
  val id: String,
  val majorMuscleId: MajorMuscleGroup,
  val targetWorkingSets: Int = 3,
  val sortOrder: Int = 0,
)

/** Lazily derived workout draft state surfaced to the Today Hub and Active Workout UI. */
@Serializable
enum class DerivedDraftState {
  IDLE,
  DRAFT,
  ACTIVE,
  PAUSED,
  STALE,
}

/**
 * Purely derives the current [DerivedDraftState] from an optional persisted [Draft] and [nowUtcMillis].
 * Staleness is never persisted; a draft whose inactivity exceeds [staleThresholdMs] resolves to [DerivedDraftState.STALE].
 */
fun deriveDraftState(
  draft: Draft?,
  nowUtcMillis: Long,
  staleThresholdMs: Long = DEFAULT_STALE_DRAFT_THRESHOLD_MS,
): DerivedDraftState {
  if (draft == null) return DerivedDraftState.IDLE
  if (nowUtcMillis - draft.lastActivityAtUtc > staleThresholdMs) {
    return DerivedDraftState.STALE
  }
  return when (draft.state) {
    DraftState.DRAFT -> DerivedDraftState.DRAFT
    DraftState.ACTIVE -> DerivedDraftState.ACTIVE
    DraftState.PAUSED -> DerivedDraftState.PAUSED
  }
}

/** Per-exercise perceived exertion feedback mapping to canonical RIR values. */
@Serializable
enum class RirFeedback(val rirValue: Double) {
  EASY(4.5),
  MODERATE(2.0),
  HARD(0.5),
}

/**
 * Set-level tag flags encoding the Set Tag & Attribute Effect Matrix rules (`v1 PRD.md` §2.3).
 */
@Serializable
data class SetAttributes(
  val warmup: Boolean = false,
  val dropSet: Boolean = false,
  val failure: Boolean = false,
  val finisher: Boolean = false,
  val restPause: Boolean = false,
) {
  val isWorkingSet: Boolean get() = !warmup
  val isEligibleForStimulus: Boolean get() = !warmup
  val isEligibleForXp: Boolean get() = !warmup
  val isEligibleForStreakCredit: Boolean get() = !warmup
  val fatigueMultiplier: Double get() = if (warmup) 0.0 else if (dropSet) 0.75 else 1.0
  val isEligibleForTopSetCalibration: Boolean
    get() = !warmup && !dropSet && !restPause && !finisher
  val isEligibleForPr: Boolean
    get() = !warmup && !dropSet && !restPause && !finisher
  val isEligibleForFailureInference: Boolean
    get() = !warmup && !dropSet && !restPause && !finisher
}

/** Uncommitted active workout container (at most 1 persisted row). */
@Serializable
data class Draft(
  val id: String,
  val state: DraftState,
  val originType: OriginType,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val originLocalDate: LocalDate,
  val workoutTemplateId: String? = null,
  val branchId: String? = null,
  val copiedFromTemplateName: String? = null,
  val effortSlider: Int = EffortLevelSpec.DEFAULT,
  val startedAtUtc: Long,
  val lastActivityAtUtc: Long,
  val firstSetTimestampUtc: Long? = null,
  val elapsedMs: Long = 0L,
  val setCountMode: DraftSetCountMode = DraftSetCountMode.FIXED_3,
  val isEffortLocked: Boolean = false,
)

/** Ordered exercise group (single exercise or merged superset) inside a [Draft]. */
@Serializable
data class DraftSection(
  val id: String,
  val draftId: String,
  val sortOrder: Int,
  val isSupersetGroup: Boolean = false,
)

/** Exercise staged inside a [DraftSection]. */
@Serializable
data class DraftExercise(
  val id: String,
  val sectionId: String,
  val exerciseId: String,
  val exerciseVersionId: String,
  val sortOrder: Int,
  val customSectionTitle: String? = null,
  val restSecondsOverride: Int? = null,
  val stationSnapshot: StationSnapshot,
  val targetZone: CardioZone? = null,
  val isCutShort: Boolean = false,
  val rirFeedback: RirFeedback? = null,
  val autoFilledFromMuscleSlotId: String? = null,
  val isSetCountManuallyEdited: Boolean = false,
  val setupNotesOverride: String? = null,
)

/** Planned or completed set row inside a [DraftExercise]. */
@Serializable
data class DraftSet(
  val id: String,
  val draftExerciseId: String,
  val sequenceIndex: Int,
  val exerciseVersionId: String,
  val pinnedTupleKey: String = "",
  val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
  val plannedAnchor: Double? = null,
  val plannedReactive: Int? = null,
  val actualAnchor: Double? = null,
  val actualReactive: Int? = null,
  val isCompleted: Boolean = false,
  val completedAtUtc: Long? = null,
  val isUnilateralSplit: Boolean = false,
  val actualReactiveLeft: Int? = null,
  val actualReactiveRight: Int? = null,
  val stationSnapshot: StationSnapshot,
  val targetZone: CardioZone? = null,
  val attributes: SetAttributes = SetAttributes(),
  val autoFailureTriggered: Boolean = false,
  val wasSwapped: Boolean = false,
  val predictionTier: Int = 0,
  val isAnchorPinned: Boolean = false,
  val isReactivePinned: Boolean = false,
  val basePlannedAnchor: Double? = null,
  val basePlannedReactive: Int? = null,
  val plannedReactiveLeft: Int? = null,
  val plannedReactiveRight: Int? = null,
  val targetReactiveMin: Int? = null,
  val targetReactiveMax: Int? = null,
)
