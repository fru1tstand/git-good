package me.fru1t.gitgood.core.domain.workout

import javax.inject.Inject
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.contracts.workout.SetMetricEffortPreview
import me.fru1t.gitgood.core.contracts.workout.TargetPropagationResult
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.contracts.workout.UnilateralSplitPatch
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MuscleId
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot

/**
 * Facade implementing all 20 active draft mutations, delegating set-row actions to
 * [MutateDraftSetActions], section/superset actions to [MutateDraftStructureActions], and
 * effort/station prediction updates to [MutateDraftTargetHelpers].
 */
class MutateDraftUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val preferencesStore: PreferencesStore,
  private val setActions: MutateDraftSetActions,
  private val structureActions: MutateDraftStructureActions,
  private val planningActions: MutateDraftPlanningActions,
  private val targetHelpers: MutateDraftTargetHelpers,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val deletedSetUndoBuffer: DeletedSetUndoBuffer,
  private val timerServiceController: TimerServiceController,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
  private val dispatcherProvider: DispatcherProvider,
) : MutateDraftUseCase {

  override suspend fun addExerciseSection(exerciseId: String): AppResult<String> =
    withContext(dispatcherProvider.io) { structureActions.addExerciseSection(exerciseId) }

  override suspend fun addPlannedSets(draftExerciseId: String, request: AddSetsRequest): AppResult<List<String>> =
    withContext(dispatcherProvider.io) { structureActions.addPlannedSets(draftExerciseId, request) }

  override suspend fun editSetMetrics(setId: String, patch: MetricPatch): AppResult<Unit> =
    withContext(dispatcherProvider.io) { setActions.editSetMetrics(setId, patch) }

  override suspend fun toggleSetAttribute(setId: String, attribute: SetAttribute): AppResult<Unit> =
    withContext(dispatcherProvider.io) { setActions.toggleSetAttribute(setId, attribute) }

  override suspend fun splitUnilateral(setId: String, split: UnilateralSplitPatch): AppResult<Unit> =
    withContext(dispatcherProvider.io) { setActions.splitUnilateral(setId, split) }

  override suspend fun deleteSetWithUndo(setId: String): AppResult<UndoToken> =
    withContext(dispatcherProvider.io) { setActions.deleteSetWithUndo(setId) }

  override suspend fun restoreDeletedSet(token: UndoToken): AppResult<Unit> =
    withContext(dispatcherProvider.io) { setActions.restoreDeletedSet(token) }

  override suspend fun reorderSections(orderedSectionIds: List<String>): AppResult<Unit> =
    withContext(dispatcherProvider.io) { structureActions.reorderSections(orderedSectionIds) }

  override suspend fun reorderCanvasItems(orderedItems: List<CanvasOrderEntry>): AppResult<Unit> =
    withContext(dispatcherProvider.io) { structureActions.reorderCanvasItems(orderedItems) }

  override suspend fun reorderRowsInSection(sectionId: String, orderedSetIds: List<String>): AppResult<Unit> =
    withContext(dispatcherProvider.io) { structureActions.reorderRowsInSection(sectionId, orderedSetIds) }

  override suspend fun mergeSuperset(sourceSectionId: String, targetSectionId: String): AppResult<Unit> =
    withContext(dispatcherProvider.io) { structureActions.mergeSuperset(sourceSectionId, targetSectionId) }

  override suspend fun extractFromSuperset(sectionId: String, draftExerciseId: String): AppResult<Unit> =
    withContext(dispatcherProvider.io) { structureActions.extractFromSuperset(sectionId, draftExerciseId) }

  override suspend fun applyLiveAdjustmentChip(setId: String): AppResult<Unit> =
    withContext(dispatcherProvider.io) {
      val draftAgg = draftStore.getActiveDraft()
        ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
      val chip = liveAdjustmentCache.chipsFlow.value[setId]
      liveAdjustmentCache.removeChip(setId)
      if (chip == null) return@withContext AppResult.Ok(Unit)
      val updated = DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { set ->
        if (set.isCompleted) set else set.copy(plannedAnchor = chip.suggestedAnchor, plannedReactive = chip.suggestedReactive)
      }
      persistDraft(updated)
      AppResult.Ok(Unit)
    }

  override suspend fun dismissLiveAdjustmentChip(setId: String): AppResult<Unit> =
    withContext(dispatcherProvider.default) {
      liveAdjustmentCache.dismissChip(setId)
      AppResult.Ok(Unit)
    }

  override suspend fun setEffortSlider(value0to10: Int): AppResult<Unit> =
    withContext(dispatcherProvider.io) {
      val draftAgg = draftStore.getActiveDraft()
        ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
      val prefs = preferencesStore.getPreferences()
      val updated = targetHelpers.recomputeUncompletedPlannedSets(
        draftAgg = draftAgg,
        newEffort = EffortLevelSpec.clamp(value0to10),
        adjustSetCounts = draftAgg.draft.setCountMode == DraftSetCountMode.AUTO,
        defaultWorkingSets = prefs.defaultWorkingSets,
      )
      persistDraft(updated)
      AppResult.Ok(Unit)
    }

  override suspend fun setEffortLocked(locked: Boolean): AppResult<Unit> =
    withContext(dispatcherProvider.io) {
      val draftAgg = draftStore.getActiveDraft() ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
      if (draftAgg.draft.isEffortLocked != locked) {
        persistDraft(draftAgg.copy(draft = draftAgg.draft.copy(isEffortLocked = locked)))
      }
      AppResult.Ok(Unit)
    }

  override suspend fun lockAndApplyEffortGoal(value0to10: Int): AppResult<Unit> =
    withContext(dispatcherProvider.io) {
      val draftAgg = draftStore.getActiveDraft() ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
      val prefs = preferencesStore.getPreferences()
      val updated = targetHelpers.recomputeUncompletedPlannedSets(
        draftAgg = draftAgg,
        newEffort = EffortLevelSpec.clamp(value0to10),
        adjustSetCounts = draftAgg.draft.setCountMode == DraftSetCountMode.AUTO,
        defaultWorkingSets = prefs.defaultWorkingSets,
      )
      persistDraft(updated.copy(draft = updated.draft.copy(isEffortLocked = true)))
      AppResult.Ok(Unit)
    }

  override suspend fun setExerciseSetupNotesOverride(draftExerciseId: String, notes: String?): AppResult<Unit> {
    val normalized = notes?.trim()?.takeIf { it.isNotEmpty() }
    return updateDraftExercise(draftExerciseId) { it.copy(exercise = it.exercise.copy(setupNotesOverride = normalized)) }
  }

  override suspend fun setExerciseRir(draftExerciseId: String, rir: RirFeedback?): AppResult<Unit> =
    // RIR feedback feeds calibration/stimulus only and NEVER mutates any set's [F] flag.
    updateDraftExercise(draftExerciseId) { it.copy(exercise = it.exercise.copy(rirFeedback = rir)) }

  override suspend fun setExerciseCutShort(draftExerciseId: String, cutShort: Boolean): AppResult<Unit> =
    updateDraftExercise(draftExerciseId) { it.copy(exercise = it.exercise.copy(isCutShort = cutShort)) }

  override suspend fun setDraftRestOverride(draftExerciseId: String, restSeconds: Int?): AppResult<Unit> {
    if (restSeconds != null && restSeconds < 0) {
      return AppResult.Err(AppError.ValidationError("restSeconds", "Rest seconds must be >= 0."))
    }
    // Mutates Draft ONLY — never canonical Exercise or WorkoutTemplate.
    return updateDraftExercise(draftExerciseId) { it.copy(exercise = it.exercise.copy(restSecondsOverride = restSeconds)) }
  }

  private suspend fun updateDraftExercise(
    draftExerciseId: String,
    transform: (me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate) -> me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate,
  ): AppResult<Unit> = withContext(dispatcherProvider.io) {
    val draftAgg = draftStore.getActiveDraft()
      ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
    if (DraftTransformHelpers.findExerciseLocation(draftAgg, draftExerciseId) == null) {
      return@withContext AppResult.Err(AppError.NotFound("DraftExercise", draftExerciseId))
    }
    persistDraft(DraftTransformHelpers.updateExerciseInDraft(draftAgg, draftExerciseId, transform))
    AppResult.Ok(Unit)
  }

  override suspend fun applyStationToDraft(
    draftExerciseId: String,
    stationSnapshot: StationSnapshot,
  ): AppResult<Unit> = withContext(dispatcherProvider.io) {
    if (stationSnapshot.pulleyRatio <= 0.0 || stationSnapshot.incrementStep < 0.0) {
      return@withContext AppResult.Err(AppError.ValidationError("stationSnapshot", "Invalid station ratio/step."))
    }
    val draftAgg = draftStore.getActiveDraft()
      ?: return@withContext AppResult.Err(AppError.NotFound("Draft", "active"))
    val exLoc = DraftTransformHelpers.findExerciseLocation(draftAgg, draftExerciseId)
      ?: return@withContext AppResult.Err(AppError.NotFound("DraftExercise", draftExerciseId))
    val exConfig = targetHelpers.getExerciseLoadConfig(exLoc.exerciseAgg.exercise.exerciseId)
    val resolvedLoadMode = exConfig?.first ?: exLoc.exerciseAgg.exercise.stationSnapshot.loadMode
    val resolvedBwFrac = exConfig?.second ?: exLoc.exerciseAgg.exercise.stationSnapshot.bodyweightFraction
    val preservedStation = stationSnapshot.copy(
      loadMode = resolvedLoadMode,
      bodyweightFraction = resolvedBwFrac,
    )
    val isUnilateral = preservedStation.loadMode == LoadMode.INDEPENDENT_PER_SIDE
    val updated = DraftTransformHelpers.updateExerciseInDraft(draftAgg, draftExerciseId) { exAgg ->
      exAgg.copy(
        exercise = exAgg.exercise.copy(stationSnapshot = preservedStation),
        sets = exAgg.sets.map { set ->
          if (set.isCompleted) {
            set
          } else {
            val adaptedAnchor = set.plannedAnchor?.let {
              targetHelpers.adaptAnchorUnit(it, set.stationSnapshot.inputUnit, preservedStation)
            }
            set.copy(
              stationSnapshot = preservedStation,
              plannedAnchor = adaptedAnchor,
              isUnilateralSplit = isUnilateral,
              actualReactiveLeft = if (isUnilateral) set.actualReactiveLeft else null,
              actualReactiveRight = if (isUnilateral) set.actualReactiveRight else null,
              plannedReactiveLeft = if (isUnilateral) (set.plannedReactiveLeft ?: set.plannedReactive) else null,
              plannedReactiveRight = if (isUnilateral) (set.plannedReactiveRight ?: set.plannedReactive) else null,
            )
          }
        },
      )
    }
    persistDraft(updated)
    AppResult.Ok(Unit)
  }

  override suspend fun savePlannedSetTarget(
    setId: String, anchor: Double?, reactive: Int?, left: Int?, right: Int?,
    pinAnchor: Boolean, pinReactive: Boolean, unpinAnchor: Boolean, unpinReactive: Boolean,
    targetReactiveMin: Int?, targetReactiveMax: Int?,
  ): AppResult<Unit> = withContext(dispatcherProvider.io) {
    planningActions.savePlannedSetTarget(
      setId, anchor, reactive, left, right, pinAnchor, pinReactive, unpinAnchor, unpinReactive,
      targetReactiveMin, targetReactiveMax,
    )
  }

  override suspend fun previewSetMetricForEffort(
    setId: String, anchorOverride: Double?, reactiveOverride: Int?, leftOverride: Int?,
    rightOverride: Int?, isAnchorManual: Boolean, isReactiveManual: Boolean,
    targetReactiveMin: Int?, targetReactiveMax: Int?,
  ): AppResult<SetMetricEffortPreview> = withContext(dispatcherProvider.default) {
    planningActions.previewSetMetricForEffort(
      setId, anchorOverride, reactiveOverride, leftOverride, rightOverride, isAnchorManual, isReactiveManual,
      targetReactiveMin, targetReactiveMax,
    )
  }

  override suspend fun propagatePlannedTargetToRemainingSets(
    sourceSetId: String, anchor: Double?, reactive: Int?, left: Int?, right: Int?,
    pinAnchor: Boolean, pinReactive: Boolean, targetReactiveMin: Int?, targetReactiveMax: Int?,
  ): AppResult<TargetPropagationResult> = withContext(dispatcherProvider.io) {
    planningActions.propagatePlannedTargetToRemainingSets(
      sourceSetId, anchor, reactive, left, right, pinAnchor, pinReactive, targetReactiveMin, targetReactiveMax,
    )
  }

  override suspend fun resetManualPins(): AppResult<Unit> =
    withContext(dispatcherProvider.io) { planningActions.resetManualPins() }

  override suspend fun setSetCountMode(mode: DraftSetCountMode): AppResult<Unit> =
    withContext(dispatcherProvider.io) { planningActions.setSetCountMode(mode) }

  override suspend fun addMuscleSlot(muscleId: MuscleId, targetWorkingSets: Int): AppResult<String> =
    withContext(dispatcherProvider.io) { planningActions.addMuscleSlot(muscleId, targetWorkingSets) }

  override suspend fun removeMuscleSlot(slotId: String): AppResult<Unit> =
    withContext(dispatcherProvider.io) { planningActions.removeMuscleSlot(slotId) }

  override suspend fun fillMuscleSlot(slotId: String, exerciseId: String?): AppResult<String> =
    withContext(dispatcherProvider.io) { planningActions.fillMuscleSlot(slotId, exerciseId) }

  override suspend fun setExercisePreferredSpeedUnit(
    exerciseId: String,
    unit: SpeedDisplayUnit?,
  ): AppResult<Unit> =
    withContext(dispatcherProvider.io) { structureActions.setExercisePreferredSpeedUnit(exerciseId, unit) }

  override suspend fun discardDraft(): AppResult<Unit> =
    withContext(dispatcherProvider.io) {
      val draftAgg = draftStore.getActiveDraft()
      timerServiceController.stopAll()
      liveAdjustmentCache.clearAll()
      deletedSetUndoBuffer.clearAll()
      if (draftAgg != null) {
        transactionRunner.inTransaction { draftStore.deleteDraft(draftAgg.draft.id) }
      }
      AppResult.Ok(Unit)
    }

  private suspend fun persistDraft(draftAgg: DraftAggregate) {
    val stamped = draftAgg.copy(draft = draftAgg.draft.copy(lastActivityAtUtc = clockProvider.nowUtcMillis()))
    transactionRunner.inTransaction { draftStore.upsertDraft(stamped) }
  }
}
