package me.fru1t.gitgood.core.contracts.workout

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MuscleId
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot

/** Individual toggleable flags inside [SetAttributes]. */
@Serializable
enum class SetAttribute {
  WARMUP,
  DROP_SET,
  FAILURE,
  FINISHER,
  REST_PAUSE,
}

/** Request payload for appending planned sets to an active [DraftExercise]. */
@Serializable
sealed interface AddSetsRequest {
  @Serializable
  data class QuickAdd(
    val pillType: QuickAddPillType,
    val pinnedTupleKey: String = "",
  ) : AddSetsRequest

  @Serializable
  data class Manual(
    val anchor: Double?,
    val reactive: Int?,
    val count: Int = 1,
    val pinnedValues: Map<MetricDimension, Double> = emptyMap(),
    val attributes: SetAttributes = SetAttributes(),
  ) : AddSetsRequest

  @Serializable
  data class CopyFromHistory(
    val commitSets: List<CommitSet>,
  ) : AddSetsRequest
}

/** Partial metric update applied to an existing [DraftSet]. */
@Serializable
data class MetricPatch(
  val plannedAnchor: Double? = null,
  val plannedReactive: Int? = null,
  val actualAnchor: Double? = null,
  val actualReactive: Int? = null,
  val actualReactiveLeft: Int? = null,
  val actualReactiveRight: Int? = null,
  val pinnedValues: Map<MetricDimension, Double>? = null,
  val targetZone: CardioZone? = null,
  val clearTargetZone: Boolean = false,
  val markCompletedIfUncompleted: Boolean = false,
)

/** Asymmetric unilateral `L / R` split configuration for a [DraftSet]. */
@Serializable
data class UnilateralSplitPatch(
  val enabled: Boolean,
  val leftReactive: Int? = null,
  val rightReactive: Int? = null,
)

/** Unified canvas entry for intermixed section and unresolved muscle-slot reordering. */
@Serializable
sealed interface CanvasOrderEntry {
  @Serializable
  data class Section(val sectionId: String) : CanvasOrderEntry

  @Serializable
  data class MuscleSlot(val slotId: String) : CanvasOrderEntry
}

/**
 * Handles all structural, metric, attribute, ordering, superset, and configuration mutations
 * against the active workout [Draft].
 */
interface MutateDraftUseCase {
  suspend fun addExerciseSection(exerciseId: String): AppResult<String>

  suspend fun addPlannedSets(
    draftExerciseId: String,
    request: AddSetsRequest,
  ): AppResult<List<String>>

  suspend fun editSetMetrics(
    setId: String,
    patch: MetricPatch,
  ): AppResult<Unit>

  suspend fun toggleSetAttribute(
    setId: String,
    attribute: SetAttribute,
  ): AppResult<Unit>

  suspend fun splitUnilateral(
    setId: String,
    split: UnilateralSplitPatch,
  ): AppResult<Unit>

  suspend fun deleteSetWithUndo(setId: String): AppResult<UndoToken>

  suspend fun restoreDeletedSet(token: UndoToken): AppResult<Unit>

  suspend fun reorderSections(orderedSectionIds: List<String>): AppResult<Unit>

  suspend fun reorderCanvasItems(orderedItems: List<CanvasOrderEntry>): AppResult<Unit>

  suspend fun reorderRowsInSection(
    sectionId: String,
    orderedSetIds: List<String>,
  ): AppResult<Unit>

  suspend fun mergeSuperset(
    sourceSectionId: String,
    targetSectionId: String,
  ): AppResult<Unit>

  suspend fun extractFromSuperset(
    sectionId: String,
    draftExerciseId: String,
  ): AppResult<Unit>

  suspend fun applyLiveAdjustmentChip(setId: String): AppResult<Unit>

  suspend fun dismissLiveAdjustmentChip(setId: String): AppResult<Unit>

  suspend fun setEffortSlider(value0to10: Int): AppResult<Unit>

  suspend fun setEffortLocked(locked: Boolean): AppResult<Unit>

  suspend fun lockAndApplyEffortGoal(value0to10: Int): AppResult<Unit>

  suspend fun setExerciseSetupNotesOverride(
    draftExerciseId: String,
    notes: String?,
  ): AppResult<Unit>

  suspend fun setExerciseRir(
    draftExerciseId: String,
    rir: RirFeedback?,
  ): AppResult<Unit>

  suspend fun setExerciseCutShort(
    draftExerciseId: String,
    cutShort: Boolean,
  ): AppResult<Unit>

  suspend fun setDraftRestOverride(
    draftExerciseId: String,
    restSeconds: Int?,
  ): AppResult<Unit>

  suspend fun applyStationToDraft(
    draftExerciseId: String,
    stationSnapshot: StationSnapshot,
  ): AppResult<Unit>

  suspend fun savePlannedSetTarget(
    setId: String,
    anchor: Double? = null,
    reactive: Int? = null,
    left: Int? = null,
    right: Int? = null,
    pinAnchor: Boolean = false,
    pinReactive: Boolean = false,
    unpinAnchor: Boolean = false,
    unpinReactive: Boolean = false,
    targetReactiveMin: Int? = null,
    targetReactiveMax: Int? = null,
  ): AppResult<Unit>

  suspend fun previewSetMetricForEffort(
    setId: String,
    anchorOverride: Double?,
    reactiveOverride: Int?,
    leftOverride: Int?,
    rightOverride: Int?,
    isAnchorManual: Boolean,
    isReactiveManual: Boolean,
    targetReactiveMin: Int? = null,
    targetReactiveMax: Int? = null,
  ): AppResult<SetMetricEffortPreview>

  suspend fun propagatePlannedTargetToRemainingSets(
    sourceSetId: String,
    anchor: Double? = null,
    reactive: Int? = null,
    left: Int? = null,
    right: Int? = null,
    pinAnchor: Boolean = false,
    pinReactive: Boolean = false,
    targetReactiveMin: Int? = null,
    targetReactiveMax: Int? = null,
  ): AppResult<TargetPropagationResult>

  suspend fun resetManualPins(): AppResult<Unit>

  suspend fun setSetCountMode(mode: DraftSetCountMode): AppResult<Unit>

  suspend fun addMuscleSlot(
    muscleId: MuscleId,
    targetWorkingSets: Int = 3,
  ): AppResult<String>

  suspend fun removeMuscleSlot(slotId: String): AppResult<Unit>

  suspend fun fillMuscleSlot(
    slotId: String,
    exerciseId: String? = null,
  ): AppResult<String>

  suspend fun setExercisePreferredSpeedUnit(
    exerciseId: String,
    unit: SpeedDisplayUnit?,
  ): AppResult<Unit>

  suspend fun discardDraft(): AppResult<Unit>
}
