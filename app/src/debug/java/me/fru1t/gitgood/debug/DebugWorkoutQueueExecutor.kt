package me.fru1t.gitgood.debug

import java.util.Locale
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveActiveDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.model.SetAttributes

/** Result returned after staging an entire queued workout as a live `DRAFT`. */
internal data class DebugStageOutcome(
  val draftId: String,
  val exerciseCount: Int,
  val setCount: Int,
  val stagedSetIds: List<String>,
  val droppedExercises: List<String> = emptyList(),
  val droppedSetCount: Int = 0,
)

/** Result returned after staging, completing, finishing, and optionally finalizing a workout. */
internal data class DebugFinishOutcome(
  val ref: PendingDebriefRef,
  val exerciseCount: Int,
  val setCount: Int,
  val finalized: Boolean,
  val droppedExercises: List<String> = emptyList(),
  val droppedSetCount: Int = 0,
)

/** Tracks unmatched exercises dropped during queue staging/execution without mutating the catalog. */
internal data class DebugDropReport(
  val exercises: List<String> = emptyList(),
  val setCount: Int = 0,
)

/**
 * Executes single-step, batch `stageAll`, and batch `finishAll` queue operations through real
 * `:core:domain` UseCases for [DebugWorkoutQueuePlayer].
 */
internal class DebugWorkoutQueueExecutor(
  private val exerciseStore: ExerciseStore,
  private val draftStore: DraftStore?,
  private val startDraft: StartDraftUseCase,
  private val observeActiveDraft: ObserveActiveDraftUseCase,
  private val mutateDraft: MutateDraftUseCase,
  private val completeSet: CompleteSetUseCase,
  private val finishWorkout: FinishWorkoutUseCase,
  private val finalizeSegment: FinalizeSegmentUseCase?,
  private val markLootboxOpened: MarkLootboxOpenedUseCase?,
) {

  @Volatile
  var lastDropReport: DebugDropReport = DebugDropReport()
    private set

  suspend fun stageAll(queuedSets: List<DebugQueuedSet>): AppResult<DebugStageOutcome> {
    lastDropReport = DebugDropReport()
    if (queuedSets.isEmpty()) {
      return AppResult.Err(AppError.ValidationError("queue", "No workout queue is loaded."))
    }
    val allExercises = exerciseStore.getAllExercises()
    val catalogById = allExercises.associateBy { it.exercise.uuid }

    val grouped = LinkedHashMap<String, MutableList<DebugQueuedSet>>()
    val droppedNames = LinkedHashSet<String>()
    var droppedSets = 0
    for (step in queuedSets) {
      val resolvedId = resolveExerciseId(step, allExercises)
      if (resolvedId == null) {
        droppedNames += step.exerciseName?.takeIf { it.isNotBlank() }
          ?: step.exerciseId?.takeIf { it.isNotBlank() }
          ?: "Unknown exercise"
        droppedSets += 1
      } else {
        grouped.getOrPut(resolvedId) { mutableListOf() }.add(step)
      }
    }
    val droppedList = droppedNames.toList()
    lastDropReport = DebugDropReport(exercises = droppedList, setCount = droppedSets)
    if (grouped.isEmpty()) {
      return AppResult.Err(
        AppError.ValidationError("debugQueue", "No catalog exercises matched. Dropped: ${droppedList.joinToString(", ")}"),
      )
    }

    val hasActiveDraft = (draftStore?.getActiveDraft() != null) || (observeActiveDraft.observe().first() != null)
    if (hasActiveDraft) {
      val discardRes = mutateDraft.discardDraft()
      if (discardRes is AppResult.Err) return discardRes
    }

    val startRes = startDraft.start(LaunchSource.BlankSlate, effortSlider = 5)
    if (startRes is AppResult.Err) return startRes
    val draftId = (startRes as AppResult.Ok).value

    val stagedSetIds = mutableListOf<String>()
    val sectionIdBySuperset = LinkedHashMap<String, String>()

    for ((exerciseId, steps) in grouped) {
      val exInfo = catalogById[exerciseId]
      val addSecRes = mutateDraft.addExerciseSection(exerciseId)
      if (addSecRes is AppResult.Err) return addSecRes
      val sectionId = (addSecRes as AppResult.Ok).value

      val draftEx = observeActiveDraft.observe().first()?.sections
        ?.firstOrNull { it.sectionId == sectionId }
        ?.exercises?.firstOrNull()
        ?: return AppResult.Err(
          AppError.ValidationError("debugQueue", "Added section '$sectionId' did not contain exercise '$exerciseId'."),
        )

      for (seedSet in draftEx.sets) {
        val delRes = mutateDraft.deleteSetWithUndo(seedSet.setId)
        if (delRes is AppResult.Err) return delRes
      }

      for (step in steps) {
        val metrics = step.resolveMetrics(exInfo?.activeVersion?.measurementProfile)
        val addRes = mutateDraft.addPlannedSets(
          draftExerciseId = draftEx.draftExerciseId,
          request = AddSetsRequest.Manual(
            anchor = metrics.anchor,
            reactive = metrics.reactive,
            count = 1,
            pinnedValues = metrics.pinnedValues,
            attributes = step.attributes,
          ),
        )
        if (addRes is AppResult.Err) return addRes
        val setId = (addRes as AppResult.Ok).value.single()
        if (step.note != null) {
          val noteRes = mutateDraft.setSetNote(setId, step.note)
          if (noteRes is AppResult.Err) return noteRes
        }
        stagedSetIds += setId
      }

      val supersetGroupId = steps.firstNotNullOfOrNull { it.supersetGroupId }
      if (supersetGroupId != null) {
        val targetSecId = sectionIdBySuperset[supersetGroupId]
        if (targetSecId == null) {
          sectionIdBySuperset[supersetGroupId] = sectionId
        } else if (targetSecId != sectionId) {
          val mergeRes = mutateDraft.mergeSuperset(sourceSectionId = sectionId, targetSectionId = targetSecId)
          if (mergeRes is AppResult.Err) return mergeRes
        }
      }
    }

    return AppResult.Ok(
      DebugStageOutcome(draftId, grouped.size, stagedSetIds.size, stagedSetIds, droppedList, droppedSets),
    )
  }

  suspend fun finishAll(
    queuedSets: List<DebugQueuedSet>,
    finalize: Boolean = true,
  ): AppResult<DebugFinishOutcome> {
    val stageRes = stageAll(queuedSets)
    if (stageRes is AppResult.Err) return stageRes
    val staged = (stageRes as AppResult.Ok).value

    for (setId in staged.stagedSetIds) {
      val completeRes = completeSet.completeAsPlanned(setId)
      if (completeRes is AppResult.Err) return completeRes
    }

    val finishRes = finishWorkout.finish()
    if (finishRes is AppResult.Err) return finishRes
    val ref = (finishRes as AppResult.Ok).value

    if (finalize) {
      val finalizer = finalizeSegment ?: return AppResult.Err(
        AppError.ValidationError("finalizeSegment", "FinalizeSegmentUseCase is required when finalize=true."),
      )
      val finalizeRes = finalizer.finalize(ref.segmentId)
      if (finalizeRes is AppResult.Err) return finalizeRes
      val markRes = markLootboxOpened?.markOpened(ref.segmentId)
      if (markRes is AppResult.Err) return markRes
    }

    return AppResult.Ok(
      DebugFinishOutcome(ref, staged.exerciseCount, staged.setCount, finalize, staged.droppedExercises, staged.droppedSetCount),
    )
  }

  suspend fun executeStep(step: DebugQueuedSet, queueFinishedAfter: Boolean): AppResult<DebugStepOutcome> {
    val all = exerciseStore.getAllExercises()
    val resolvedId = resolveExerciseId(step, all)
    if (resolvedId == null) {
      val missing = step.exerciseName?.takeIf { it.isNotBlank() }
        ?: step.exerciseId?.takeIf { it.isNotBlank() }
        ?: "Unknown exercise"
      return AppResult.Ok(DebugStepOutcome("", step.displayLabel, emptySet(), queueFinishedAfter, skippedExerciseName = missing))
    }
    val metrics = step.resolveMetrics(all.firstOrNull { it.exercise.uuid == resolvedId }?.activeVersion?.measurementProfile)

    var activeDraft = observeActiveDraft.observe().first()
    if (activeDraft == null) {
      val startRes = startDraft.start(LaunchSource.BlankSlate, effortSlider = 5)
      if (startRes is AppResult.Err) return startRes
      activeDraft = observeActiveDraft.observe().first() ?: return AppResult.Err(
        AppError.ValidationError("debugQueue", "Draft failed to start for queued workout."),
      )
    }

    val existingEx = activeDraft.sections.flatMap { it.exercises }.firstOrNull { it.exerciseId == resolvedId }
    val draftExerciseId = if (existingEx != null) {
      existingEx.draftExerciseId
    } else {
      val addSecRes = mutateDraft.addExerciseSection(resolvedId)
      if (addSecRes is AppResult.Err) return addSecRes
      val secId = (addSecRes as AppResult.Ok).value
      observeActiveDraft.observe().first()?.sections?.firstOrNull { it.sectionId == secId }
        ?.exercises?.firstOrNull { it.exerciseId == resolvedId }?.draftExerciseId
        ?: return AppResult.Err(AppError.ValidationError("debugQueue", "Added section '$secId' missing '$resolvedId'."))
    }

    val refreshedEx = observeActiveDraft.observe().first()?.sections
      ?.flatMap { it.exercises }?.firstOrNull { it.draftExerciseId == draftExerciseId }
    val targetSet = refreshedEx?.sets?.firstOrNull { !it.isCompleted }
    val setId = if (targetSet != null) {
      syncAttributes(targetSet.setId, targetSet.attributes, step.attributes)
      if (metrics.pinnedValues.isNotEmpty()) {
        mutateDraft.editSetMetrics(
          targetSet.setId,
          MetricPatch(plannedAnchor = metrics.anchor, plannedReactive = metrics.reactive, pinnedValues = metrics.pinnedValues),
        )
      }
      targetSet.setId
    } else {
      val addRes = mutateDraft.addPlannedSets(
        draftExerciseId = draftExerciseId,
        request = AddSetsRequest.Manual(
          anchor = metrics.anchor,
          reactive = metrics.reactive,
          count = 1,
          pinnedValues = metrics.pinnedValues,
          attributes = step.attributes,
        ),
      )
      if (addRes is AppResult.Err) return addRes
      (addRes as AppResult.Ok).value.single()
    }

    step.note?.let { mutateDraft.setSetNote(setId, it) }
    val completionRes = completeSet.completeWithCustom(setId, actualAnchor = metrics.anchor, actualReactive = metrics.reactive)
    if (completionRes is AppResult.Err) return completionRes
    val receipt = (completionRes as AppResult.Ok).value

    return AppResult.Ok(
      DebugStepOutcome(setId, step.displayLabel, receipt.triggeredPrTypes, queueFinishedAfter),
    )
  }

  private fun resolveExerciseId(step: DebugQueuedSet, all: List<ExerciseWithActiveVersion>): String? {
    if (all.isEmpty()) return null
    val id = step.exerciseId?.trim()
    if (!id.isNullOrEmpty()) all.firstOrNull { it.exercise.uuid == id }?.let { return it.exercise.uuid }
    val name = step.exerciseName?.trim()?.lowercase(Locale.ROOT)
    if (!name.isNullOrEmpty()) {
      all.firstOrNull { it.exercise.canonicalName.lowercase(Locale.ROOT) == name }?.let { return it.exercise.uuid }
      all.firstOrNull { ex -> ex.exercise.synonyms.any { it.lowercase(Locale.ROOT) == name } }?.let { return it.exercise.uuid }
      all.firstOrNull { it.exercise.canonicalName.lowercase(Locale.ROOT).contains(name) }?.let { return it.exercise.uuid }
    }
    return null
  }

  private suspend fun syncAttributes(setId: String, current: SetAttributes, desired: SetAttributes) {
    if (current.warmup != desired.warmup) mutateDraft.toggleSetAttribute(setId, SetAttribute.WARMUP)
    if (current.dropSet != desired.dropSet) mutateDraft.toggleSetAttribute(setId, SetAttribute.DROP_SET)
    if (current.failure != desired.failure) mutateDraft.toggleSetAttribute(setId, SetAttribute.FAILURE)
    if (current.finisher != desired.finisher) mutateDraft.toggleSetAttribute(setId, SetAttribute.FINISHER)
    if (current.restPause != desired.restPause) mutateDraft.toggleSetAttribute(setId, SetAttribute.REST_PAUSE)
  }
}
