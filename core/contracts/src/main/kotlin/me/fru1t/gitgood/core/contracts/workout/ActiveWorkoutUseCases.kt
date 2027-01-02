package me.fru1t.gitgood.core.contracts.workout

import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot

/** View-ready set row displayed on the Active Workout Canvas (`View 5`) and Exercise Scrim (`View 8`). */
@Serializable
data class ActiveDraftSetItem(
  val setId: String,
  val draftExerciseId: String,
  val exerciseId: String,
  val exerciseCanonicalName: String,
  val exerciseVersionId: String,
  val sequenceIndex: Int,
  val isCompleted: Boolean,
  val completedAtUtc: Long? = null,
  val plannedAnchor: Double? = null,
  val plannedReactive: Int? = null,
  val actualAnchor: Double? = null,
  val actualReactive: Int? = null,
  val isUnilateralSplit: Boolean = false,
  val actualReactiveLeft: Int? = null,
  val actualReactiveRight: Int? = null,
  val pinnedTupleKey: String = "",
  val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
  val stationSnapshot: StationSnapshot,
  val effectiveLoadPreviewSi: Double = 0.0,
  val perSideEffectiveLoadPreviewSi: Double? = null,
  val targetZone: CardioZone? = null,
  val largeIncrementStep: Double? = stationSnapshot.largeIncrementStep,
  val attributes: SetAttributes = SetAttributes(),
  val autoFailureTriggered: Boolean = false,
  val wasSwapped: Boolean = false,
  val prTypes: Set<PrType> = emptySet(),
  val isPrFlagged: Boolean = prTypes.isNotEmpty(),
  val predictionTier: Int = 0,
  val liveAdjustmentChip: LiveAdjustmentChip? = null,
  val isAnchorPinned: Boolean = false,
  val isReactivePinned: Boolean = false,
  val plannedReactiveLeft: Int? = null,
  val plannedReactiveRight: Int? = null,
  val targetReactiveMin: Int? = null,
  val targetReactiveMax: Int? = null,
)

/** View-ready exercise metadata inside an [ActiveDraftSectionItem]. */
@Serializable
data class ActiveDraftExerciseItem(
  val draftExerciseId: String,
  val exerciseId: String,
  val exerciseVersionId: String,
  val canonicalName: String,
  val customSectionTitle: String? = null,
  val setupNotes: String? = null,
  val restSecondsEffective: Int,
  val restSecondsOverride: Int? = null,
  val stationSnapshot: StationSnapshot,
  val measurementProfile: MeasurementProfile,
  val defaultLoadMode: LoadMode = stationSnapshot.loadMode,
  val bodyweightFraction: Double = stationSnapshot.bodyweightFraction,
  val targetZone: CardioZone? = null,
  val largeIncrementStep: Double? = stationSnapshot.largeIncrementStep,
  val isCutShort: Boolean = false,
  val rirFeedback: RirFeedback? = null,
  val autoFilledFromMuscleSlotId: String? = null,
  val hasActiveInjury: Boolean = false,
  val preFatigueWarnings: List<SynergistPreFatigueWarning> = emptyList(),
  val sets: List<ActiveDraftSetItem>,
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  val needsStationDefaultPrompt: Boolean = false,
) {
  val isBodyweightRelative: Boolean get() = bodyweightFraction > 0.0
}

/** View-ready section (standalone exercise or merged superset group) on `View 5`. */
@Serializable
data class ActiveDraftSectionItem(
  val sectionId: String,
  val sortOrder: Int,
  val isSupersetGroup: Boolean,
  val exercises: List<ActiveDraftExerciseItem>,
  val completedSets: List<ActiveDraftSetItem>,
  val plannedSets: List<ActiveDraftSetItem>,
)

/** View-ready unresolved muscle slot card displayed on `View 5` (Draft & Active). */
@Serializable
data class ActiveDraftMuscleSlotItem(
  val slotId: String,
  val majorMuscleId: MajorMuscleGroup,
  val targetWorkingSets: Int,
  val suggestedExerciseId: String? = null,
  val suggestedExerciseName: String? = null,
  val sortOrder: Int = 0,
)

/** Session-level synergist pre-fatigue alert surfaced on `View 5`. */
@Serializable
data class SynergistPreFatigueWarning(
  val muscleId: MajorMuscleGroup,
  val freshness: Double,
  val intraSessionFatigue: Double,
  val message: String,
  val readinessPct: Float = 0f,
)

/** Live effort-recomputed preview for a planned set's anchor/reactive metrics (`View 7`). */
@Serializable
data class SetMetricEffortPreview(
  val anchor: Double? = null,
  val reactive: Int? = null,
  val leftReactive: Int? = null,
  val rightReactive: Int? = null,
)

/** Propagation summary identifying impacted set IDs and whether anchor/reactive values changed. */
@Serializable
data class TargetPropagationResult(
  val updatedSetIds: List<String> = emptyList(),
  val anchorChangedSetIds: Set<String> = emptySet(),
  val reactiveChangedSetIds: Set<String> = emptySet(),
) {
  val updatedCount: Int get() = updatedSetIds.size
}

/** Complete reactive state for the Active Workout Canvas (`View 5`). */
@Serializable
data class ActiveDraftState(
  val draftId: String,
  val state: DraftState,
  val originType: OriginType,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val originLocalDate: LocalDate,
  val workoutTemplateId: String? = null,
  val branchId: String? = null,
  val copiedFromTemplateName: String? = null,
  val effortSlider: Int,
  val completedSetRowsCount: Int,
  val totalSetRowsCount: Int,
  val totalCompletedExercises: Int,
  val totalCompletedReps: Int,
  val sections: List<ActiveDraftSectionItem>,
  val synergistPreFatigueWarnings: List<SynergistPreFatigueWarning> = emptyList(),
  val showDoneButton: Boolean = false,
  val missingBodyweightForRelativeExercise: Boolean = false,
  val bwEffKg: Double? = null,
  val setCountMode: DraftSetCountMode = DraftSetCountMode.FIXED_3,
  val hasManualPins: Boolean = false,
  val muscleSlots: List<ActiveDraftMuscleSlotItem> = emptyList(),
  val isEffortLocked: Boolean = false,
)

/** Streams view-ready active workout draft state. */
interface ObserveActiveDraftUseCase {
  fun observe(): Flow<ActiveDraftState?>
}

/** Side-effect receipt emitted when completing a set so ViewModels can trigger timer/PR feedback. */
@Serializable
data class SetCompletionReceipt(
  val setId: String,
  val triggeredPrTypes: Set<PrType> = emptySet(),
  val triggeredAutoFailure: Boolean = false,
  val restSecondsToStart: Int? = null,
  val triggeredDraftActivation: Boolean = false,
)

/** Handles completing (as-planned or custom) and un-completing draft set rows. */
interface CompleteSetUseCase {
  suspend fun completeAsPlanned(setId: String): AppResult<SetCompletionReceipt>

  suspend fun completeWithCustom(
    setId: String,
    actualAnchor: Double?,
    actualReactive: Int?,
    actualReactiveLeft: Int? = null,
    actualReactiveRight: Int? = null,
  ): AppResult<SetCompletionReceipt>

  suspend fun uncomplete(setId: String): AppResult<Unit>
}
