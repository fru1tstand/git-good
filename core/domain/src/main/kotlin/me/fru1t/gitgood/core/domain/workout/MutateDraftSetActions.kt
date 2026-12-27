package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.common.UndoToken
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.contracts.workout.UnilateralSplitPatch
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.PinnedTupleKey

/** Set-level inline metric, attribute, note, L/R split, and undo-delete mutations. */
class MutateDraftSetActions @Inject constructor(
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val calibrationStore: CalibrationStore,
  private val preferencesStore: PreferencesStore,
  private val predictionEngine: PredictionEngine,
  private val liveAdjustmentCache: LiveAdjustmentCache,
  private val deletedSetUndoBuffer: DeletedSetUndoBuffer,
  private val timerServiceController: TimerServiceController,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) {

  suspend fun editSetMetrics(setId: String, patch: MetricPatch): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, setId)
      ?: return AppResult.Err(AppError.NotFound("DraftSet", setId))
    val exDetail = exerciseStore.getExerciseWithVersions(loc.exerciseAgg.exercise.exerciseId)
    val isBwRel = exDetail?.exercise?.isBodyweightRelative ?: false

    validateMetricPatch(patch, isBwRel)?.let { return AppResult.Err(it) }

    val nowUtc = clockProvider.nowUtcMillis()
    val oldSet = loc.set
    val nextPinnedValues = patch.pinnedValues ?: oldSet.pinnedValues
    val nextTupleKey = if (patch.pinnedValues != null) PinnedTupleKey.format(nextPinnedValues) else oldSet.pinnedTupleKey
    val nextTargetZone = when {
      patch.clearTargetZone -> null
      patch.targetZone != null -> patch.targetZone
      else -> oldSet.targetZone
    }
    var nextSet = oldSet.copy(
      plannedAnchor = patch.plannedAnchor ?: oldSet.plannedAnchor,
      plannedReactive = patch.plannedReactive ?: oldSet.plannedReactive,
      actualAnchor = patch.actualAnchor ?: oldSet.actualAnchor,
      actualReactive = patch.actualReactive ?: oldSet.actualReactive,
      actualReactiveLeft = patch.actualReactiveLeft ?: oldSet.actualReactiveLeft,
      actualReactiveRight = patch.actualReactiveRight ?: oldSet.actualReactiveRight,
      pinnedValues = nextPinnedValues,
      pinnedTupleKey = nextTupleKey,
      targetZone = nextTargetZone,
    )

    val completingNow = patch.markCompletedIfUncompleted && !oldSet.isCompleted
    if (completingNow) {
      val r = nextSet.actualReactive ?: nextSet.plannedReactive ?: 0
      val a = nextSet.actualAnchor ?: nextSet.plannedAnchor ?: 0.0
      nextSet = nextSet.copy(isCompleted = true, completedAtUtc = nowUtc, actualAnchor = a, actualReactive = r)
    }
    if (nextSet.isCompleted && (completingNow || patch.actualReactive != null || patch.actualReactiveLeft != null || patch.actualReactiveRight != null)) {
      val eval = DraftTransformHelpers.evaluateAutoFailure(
        set = nextSet,
        isCutShort = loc.exerciseAgg.exercise.isCutShort,
        actualReactive = nextSet.actualReactive ?: 0,
        actualReactiveLeft = nextSet.actualReactiveLeft,
        actualReactiveRight = nextSet.actualReactiveRight,
      )
      nextSet = nextSet.copy(attributes = eval.attributes, autoFailureTriggered = eval.autoFailureTriggered)
    }

    val activated = completingNow && draftAgg.draft.state == DraftState.DRAFT
    val updated = DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { nextSet }.let { d ->
      d.copy(
        draft = d.draft.copy(
          state = if (activated) DraftState.ACTIVE else d.draft.state,
          firstSetTimestampUtc = if (completingNow) (d.draft.firstSetTimestampUtc ?: nowUtc) else d.draft.firstSetTimestampUtc,
        ),
        sections = d.sections.mapIndexed { idx, sec ->
          if (idx == loc.sectionIndex) {
            DraftTransformHelpers.resequenceSectionSets(sec, newlyCompletedSetId = if (completingNow) setId else null)
          } else {
            sec
          }
        },
      )
    }
    persistDraft(updated)

    if (activated) timerServiceController.startWorkoutTimer(draftAgg.draft.elapsedMs)
    if (completingNow && nextSet.attributes.isWorkingSet) {
      val prefs = preferencesStore.getPreferences()
      val restSec = loc.exerciseAgg.exercise.restSecondsOverride
        ?: exDetail?.exercise?.defaultRestSeconds
        ?: prefs.defaultRestSeconds
      timerServiceController.startRestTimer(restSec)
    }
    if (nextSet.isCompleted && nextSet.attributes.isWorkingSet && !nextSet.attributes.finisher && exDetail != null) {
      val updatedEx = DraftTransformHelpers.findExerciseLocation(updated, loc.exerciseAgg.exercise.id)?.exerciseAgg
      val remaining = updatedEx?.sets?.filter { !it.isCompleted }.orEmpty()
      val calib = calibrationStore.getExerciseCalibration(exDetail.exercise.uuid, nextSet.pinnedTupleKey)
      liveAdjustmentCache.putChips(
        predictionEngine.evaluateLiveAdjustment(
          completedWorkingSet = nextSet,
          remainingPlannedSets = remaining,
          exercise = exDetail.exercise,
          activeVersion = exDetail.activeVersion,
          exerciseCalibration = calib,
          effortSlider = updated.draft.effortSlider,
        ),
      )
    }
    return AppResult.Ok(Unit)
  }

  suspend fun toggleSetAttribute(setId: String, attribute: SetAttribute): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    if (DraftTransformHelpers.findSetLocation(draftAgg, setId) == null) {
      return AppResult.Err(AppError.NotFound("DraftSet", setId))
    }
    val updated = DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { set ->
      val nextAttrs = when (attribute) {
        SetAttribute.WARMUP -> set.attributes.copy(warmup = !set.attributes.warmup)
        SetAttribute.DROP_SET -> set.attributes.copy(dropSet = !set.attributes.dropSet)
        SetAttribute.FAILURE -> set.attributes.copy(failure = !set.attributes.failure)
        SetAttribute.FINISHER -> set.attributes.copy(finisher = !set.attributes.finisher)
        SetAttribute.REST_PAUSE -> set.attributes.copy(restPause = !set.attributes.restPause)
      }
      val nextAutoTriggered = if (attribute == SetAttribute.FAILURE && set.attributes.failure && !nextAttrs.failure) {
        // Clearing [F] manually latches autoFailureTriggered = true so later edits NEVER re-set [F].
        true
      } else {
        set.autoFailureTriggered
      }
      set.copy(attributes = nextAttrs, autoFailureTriggered = nextAutoTriggered)
    }
    persistDraft(updated)
    return AppResult.Ok(Unit)
  }

  suspend fun setSetNote(setId: String, note: String?): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    if (DraftTransformHelpers.findSetLocation(draftAgg, setId) == null) {
      return AppResult.Err(AppError.NotFound("DraftSet", setId))
    }
    persistDraft(DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { it.copy(note = note?.takeIf { s -> s.isNotEmpty() }) })
    return AppResult.Ok(Unit)
  }

  suspend fun splitUnilateral(setId: String, split: UnilateralSplitPatch): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    if (DraftTransformHelpers.findSetLocation(draftAgg, setId) == null) {
      return AppResult.Err(AppError.NotFound("DraftSet", setId))
    }
    if ((split.leftReactive ?: 0) < 0 || (split.rightReactive ?: 0) < 0) {
      return AppResult.Err(AppError.ValidationError("split", "Unilateral reps must be >= 0."))
    }
    val updated = DraftTransformHelpers.updateSetInDraft(draftAgg, setId) { set ->
      if (!split.enabled) {
        set.copy(isUnilateralSplit = false, actualReactiveLeft = null, actualReactiveRight = null)
      } else {
        val l = split.leftReactive
        val r = split.rightReactive
        val mean = if (set.isCompleted && l != null && r != null) (l + r) / 2 else set.actualReactive
        set.copy(isUnilateralSplit = true, actualReactiveLeft = l, actualReactiveRight = r, actualReactive = mean)
      }
    }
    persistDraft(updated)
    return AppResult.Ok(Unit)
  }

  suspend fun deleteSetWithUndo(setId: String): AppResult<UndoToken> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val loc = DraftTransformHelpers.findSetLocation(draftAgg, setId)
      ?: return AppResult.Err(AppError.NotFound("DraftSet", setId))

    val nowUtc = clockProvider.nowUtcMillis()
    val tokenId = "undo_${UUID.randomUUID()}"
    val expiresAt = nowUtc + DeletedSetUndoBuffer.UNDO_WINDOW_MS
    deletedSetUndoBuffer.record(
      DeletedSetEntry(
        tokenId = tokenId,
        draftId = draftAgg.draft.id,
        sectionId = loc.sectionAgg.section.id,
        draftExerciseId = loc.exerciseAgg.exercise.id,
        originalIndexInExercise = loc.setIndex,
        set = loc.set,
        expiresAtUtcMillis = expiresAt,
        previousIsSetCountManuallyEdited = loc.exerciseAgg.exercise.isSetCountManuallyEdited,
      ),
      nowUtcMillis = nowUtc,
    )
    val deletedWorkingSet = loc.set.attributes.isWorkingSet
    val updated = DraftTransformHelpers.updateExerciseInDraft(draftAgg, loc.exerciseAgg.exercise.id) { exAgg ->
      exAgg.copy(
        exercise = if (deletedWorkingSet) exAgg.exercise.copy(isSetCountManuallyEdited = true) else exAgg.exercise,
        sets = exAgg.sets.filterNot { it.id == setId },
      )
    }.let { d ->
      d.copy(
        sections = d.sections.mapIndexed { idx, sec ->
          if (idx == loc.sectionIndex) DraftTransformHelpers.resequenceSectionSets(sec) else sec
        },
      )
    }
    liveAdjustmentCache.removeChip(setId)
    persistDraft(updated)
    return AppResult.Ok(UndoToken(id = tokenId, draftSetId = setId, expiresAtUtcMillis = expiresAt))
  }

  suspend fun restoreDeletedSet(token: UndoToken): AppResult<Unit> {
    val draftAgg = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))
    val entry = deletedSetUndoBuffer.consumeIfValid(token.id, clockProvider.nowUtcMillis())
      ?: return AppResult.Err(AppError.ValidationError("undoToken", "Undo window expired."))
    if (entry.draftId != draftAgg.draft.id) {
      return AppResult.Err(AppError.NotFound("Draft", entry.draftId))
    }
    val exLoc = DraftTransformHelpers.findExerciseLocation(draftAgg, entry.draftExerciseId)
      ?: return AppResult.Err(AppError.NotFound("DraftExercise", entry.draftExerciseId))

    val updated = DraftTransformHelpers.updateExerciseInDraft(draftAgg, entry.draftExerciseId) { exAgg ->
      val mutable = exAgg.sets.toMutableList()
      mutable.add(entry.originalIndexInExercise.coerceIn(0, mutable.size), entry.set)
      exAgg.copy(
        exercise = exAgg.exercise.copy(isSetCountManuallyEdited = entry.previousIsSetCountManuallyEdited),
        sets = mutable,
      )
    }.let { d ->
      d.copy(
        sections = d.sections.mapIndexed { idx, sec ->
          if (idx == exLoc.sectionIndex) DraftTransformHelpers.resequenceSectionSets(sec) else sec
        },
      )
    }
    persistDraft(updated)
    return AppResult.Ok(Unit)
  }

  private suspend fun persistDraft(draftAgg: DraftAggregate) {
    val stamped = draftAgg.copy(draft = draftAgg.draft.copy(lastActivityAtUtc = clockProvider.nowUtcMillis()))
    transactionRunner.inTransaction { draftStore.upsertDraft(stamped) }
  }

  private fun validateMetricPatch(patch: MetricPatch, isBwRel: Boolean): AppError? {
    val reactiveValues = listOfNotNull(
      patch.plannedReactive,
      patch.actualReactive,
      patch.actualReactiveLeft,
      patch.actualReactiveRight,
    )
    if (reactiveValues.any { it < 0 }) {
      return AppError.ValidationError("reactive", "Reactive value must be >= 0.")
    }
    if (!isBwRel && ((patch.plannedAnchor ?: 0.0) < 0.0 || (patch.actualAnchor ?: 0.0) < 0.0)) {
      return AppError.ValidationError("anchor", "Anchor value cannot be negative.")
    }
    return null
  }
}
