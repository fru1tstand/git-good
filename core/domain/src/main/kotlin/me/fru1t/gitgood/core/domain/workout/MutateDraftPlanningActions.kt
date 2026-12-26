package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.CatalogExerciseInput
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.MuscleId
import me.fru1t.gitgood.engine.prediction.LocalWorkoutPlanner

/**
 * Handles field-level target pinning (`savePlannedSetTarget`, `resetManualPins`),
 * set-count mode toggles (`FIXED_3` vs `AUTO`), and draft-level muscle slot mutations
 * (`addMuscleSlot`, `removeMuscleSlot`, `fillMuscleSlot`).
 */
class MutateDraftPlanningActions @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val recoveryStore: RecoveryStore,
  private val preferencesStore: PreferencesStore,
  private val targetHelpers: MutateDraftTargetHelpers,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) {

  suspend fun savePlannedSetTarget(
    setId: String,
    anchor: Double? = null,
    reactive: Int? = null,
    left: Int? = null,
    right: Int? = null,
    pinAnchor: Boolean = false,
    pinReactive: Boolean = false,
  ): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, setId)
      ?: return AppResult.Err(AppError.NotFound("DraftSet", setId))
    if (loc.set.isCompleted) {
      return AppResult.Err(AppError.ValidationError("setId", "Cannot save planned target on a completed set."))
    }

    val exDetail = exerciseStore.getExerciseWithVersions(loc.exerciseAgg.exercise.exerciseId)
    val isBwRel = exDetail?.exercise?.isBodyweightRelative ?: false
    if ((reactive != null && reactive < 0) || (left != null && left < 0) || (right != null && right < 0)) {
      return AppResult.Err(AppError.ValidationError("reactive", "Planned reactive value must be >= 0."))
    }
    if (anchor != null && anchor < 0.0 && !isBwRel) {
      return AppResult.Err(AppError.ValidationError("anchor", "Planned anchor cannot be negative."))
    }

    val updated = DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { oldSet ->
      val baseAnchor = oldSet.basePlannedAnchor ?: oldSet.plannedAnchor
      val baseReactive = oldSet.basePlannedReactive ?: oldSet.plannedReactive
      val nextLeft = left ?: oldSet.plannedReactiveLeft
      val nextRight = right ?: oldSet.plannedReactiveRight
      val nextUnilateral = oldSet.isUnilateralSplit || (left != null && right != null)
      val nextReactive = when {
        reactive != null -> reactive
        (left != null || right != null) && nextLeft != null && nextRight != null -> (nextLeft + nextRight) / 2
        else -> oldSet.plannedReactive
      }
      oldSet.copy(
        plannedAnchor = anchor ?: oldSet.plannedAnchor,
        plannedReactive = nextReactive,
        plannedReactiveLeft = nextLeft,
        plannedReactiveRight = nextRight,
        isUnilateralSplit = nextUnilateral,
        isAnchorPinned = oldSet.isAnchorPinned || pinAnchor,
        isReactivePinned = oldSet.isReactivePinned || pinReactive,
        basePlannedAnchor = baseAnchor,
        basePlannedReactive = baseReactive,
      )
    }
    liveAdjustmentCache.removeChip(setId)
    persistDraft(updated)
    return AppResult.Ok(Unit)
  }

  suspend fun propagatePlannedTargetToRemainingSets(
    sourceSetId: String, anchor: Double? = null, reactive: Int? = null,
    left: Int? = null, right: Int? = null, pinAnchor: Boolean = false, pinReactive: Boolean = false,
  ): AppResult<Int> {
    val draftAgg = draftStore.getActiveDraft() ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, sourceSetId)
      ?: return AppResult.Err(AppError.NotFound("DraftSet", sourceSetId))
    val isBwRel = exerciseStore.getExerciseWithVersions(loc.exerciseAgg.exercise.exerciseId)?.exercise?.isBodyweightRelative ?: false
    return when (val res = MutateDraftTargetPropagation.propagate(
      draftAgg, loc, isBwRel, anchor, reactive, left, right, pinAnchor, pinReactive,
    )) {
      is AppResult.Err -> res
      is AppResult.Ok -> {
        res.value.updatedSetIds.forEach(liveAdjustmentCache::removeChip)
        if (res.value.updatedSetIds.isNotEmpty()) persistDraft(res.value.updatedDraft)
        AppResult.Ok(res.value.updatedSetIds.size)
      }
    }
  }

  suspend fun resetManualPins(): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val prefs = preferencesStore.getPreferences()

    val cleared = draftAgg.copy(
      sections = draftAgg.sections.map { secAgg ->
        secAgg.copy(
          exercises = secAgg.exercises.map { exAgg ->
            exAgg.copy(
              sets = exAgg.sets.map { set ->
                if (set.isCompleted) {
                  set
                } else {
                  set.copy(
                    plannedAnchor = set.basePlannedAnchor ?: set.plannedAnchor,
                    plannedReactive = set.basePlannedReactive ?: set.plannedReactive,
                    isAnchorPinned = false,
                    isReactivePinned = false,
                    basePlannedAnchor = null,
                    basePlannedReactive = null,
                  )
                }
              },
            )
          },
        )
      },
    )
    val recomputed = targetHelpers.recomputeUncompletedPlannedSets(
      draftAgg = cleared,
      newEffort = cleared.draft.effortSlider,
      adjustSetCounts = cleared.draft.setCountMode == DraftSetCountMode.AUTO,
      defaultWorkingSets = prefs.defaultWorkingSets,
    )
    persistDraft(recomputed)
    return AppResult.Ok(Unit)
  }

  suspend fun setSetCountMode(mode: DraftSetCountMode): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val prefs = preferencesStore.getPreferences()
    val switched = draftAgg.copy(draft = draftAgg.draft.copy(setCountMode = mode))
    val recomputed = targetHelpers.recomputeUncompletedPlannedSets(
      draftAgg = switched,
      newEffort = switched.draft.effortSlider,
      adjustSetCounts = true,
      defaultWorkingSets = prefs.defaultWorkingSets,
    )
    persistDraft(recomputed)
    return AppResult.Ok(Unit)
  }

  suspend fun addMuscleSlot(
    muscleId: MuscleId,
    targetWorkingSets: Int = 3,
  ): AppResult<String> {
    if (targetWorkingSets < 1) {
      return AppResult.Err(AppError.ValidationError("targetWorkingSets", "Target working sets must be >= 1."))
    }
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val slotId = "mslot_${UUID.randomUUID()}"
    val nextOrder = (draftAgg.muscleSlots.maxOfOrNull { it.sortOrder } ?: -1) + 1
    val newSlot = DraftMuscleSlot(
      id = slotId,
      majorMuscleId = muscleId,
      targetWorkingSets = targetWorkingSets,
      sortOrder = nextOrder,
    )
    persistDraft(draftAgg.copy(muscleSlots = draftAgg.muscleSlots + newSlot))
    return AppResult.Ok(slotId)
  }

  suspend fun removeMuscleSlot(slotId: String): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    if (draftAgg.muscleSlots.none { it.id == slotId }) {
      return AppResult.Err(AppError.NotFound("DraftMuscleSlot", slotId))
    }
    val remaining = draftAgg.muscleSlots
      .filterNot { it.id == slotId }
      .mapIndexed { idx, slot -> slot.copy(sortOrder = idx) }
    persistDraft(draftAgg.copy(muscleSlots = remaining))
    return AppResult.Ok(Unit)
  }

  suspend fun fillMuscleSlot(
    slotId: String,
    exerciseId: String? = null,
  ): AppResult<String> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val slot = draftAgg.muscleSlots.firstOrNull { it.id == slotId }
      ?: return AppResult.Err(AppError.NotFound("DraftMuscleSlot", slotId))

    val allExercises = exerciseStore.getAllExercises()
    val byId = allExercises.associateBy { it.exercise.uuid }
    val resolvedInfo = if (exerciseId != null) {
      byId[exerciseId] ?: return AppResult.Err(AppError.NotFound("Exercise", exerciseId))
    } else {
      val today = draftAgg.draft.originLocalDate
      val windows = recoveryStore.getWindowsOverlapping(today, today)
      val injuries = WorkoutAnalyticsHelpers.resolveInjuries(windows, today)
      val stagedIds = draftAgg.sections
        .flatMap { sec -> sec.exercises.map { it.exercise.exerciseId } }
        .toSet()
      val picked = LocalWorkoutPlanner.resolveMuscleSlot(
        slotMajorMuscleId = slot.majorMuscleId,
        catalog = allExercises.map { CatalogExerciseInput(it.exercise, it.activeVersion) },
        injuredMuscles = injuries.injuredMuscles,
        injuredExercises = injuries.injuredExercises,
        alreadySelectedExerciseIds = stagedIds,
      ) ?: return AppResult.Err(
        AppError.NotFound("Exercise", "No eligible exercise available for ${slot.majorMuscleId.name}."),
      )
      byId[picked.exercise.uuid]
        ?: return AppResult.Err(AppError.NotFound("Exercise", picked.exercise.uuid))
    }

    val presetsById = WorkoutAnalyticsHelpers.loadPresetsById(exerciseStore)
    val prefs = preferencesStore.getPreferences()
    val station = WorkoutAnalyticsHelpers.resolveStationSnapshot(
      exercise = resolvedInfo.exercise,
      activeVersion = resolvedInfo.activeVersion,
      presetsById = presetsById,
      unitSystem = prefs.unitSystem,
    )
    val sectionId = "sec_${UUID.randomUUID()}"
    val draftExerciseId = "dex_${UUID.randomUUID()}"
    val seededSets = targetHelpers.buildSeededWorkingSetsForExercise(
      draftAgg = draftAgg,
      draftExerciseId = draftExerciseId,
      exerciseInfo = resolvedInfo,
      station = station,
      baseWorkingSets = slot.targetWorkingSets,
      respectMode = true,
    )

    val newSection = DraftSectionAggregate(
      section = DraftSection(
        id = sectionId,
        draftId = draftAgg.draft.id,
        sortOrder = draftAgg.sections.size,
      ),
      exercises = listOf(
        DraftExerciseAggregate(
          exercise = DraftExercise(
            id = draftExerciseId,
            sectionId = sectionId,
            exerciseId = resolvedInfo.exercise.uuid,
            exerciseVersionId = resolvedInfo.activeVersion.id,
            sortOrder = 0,
            stationSnapshot = station,
            autoFilledFromMuscleSlotId = slot.id,
            isSetCountManuallyEdited = false,
          ),
          sets = seededSets,
        ),
      ),
    )

    val remainingSlots = draftAgg.muscleSlots
      .filterNot { it.id == slot.id }
      .mapIndexed { idx, s -> s.copy(sortOrder = idx) }
    persistDraft(
      draftAgg.copy(
        sections = draftAgg.sections + newSection,
        muscleSlots = remainingSlots,
      ),
    )
    return AppResult.Ok(sectionId)
  }

  private suspend fun persistDraft(draftAgg: DraftAggregate) {
    val stamped = draftAgg.copy(draft = draftAgg.draft.copy(lastActivityAtUtc = clockProvider.nowUtcMillis()))
    transactionRunner.inTransaction { draftStore.upsertDraft(stamped) }
  }
}
