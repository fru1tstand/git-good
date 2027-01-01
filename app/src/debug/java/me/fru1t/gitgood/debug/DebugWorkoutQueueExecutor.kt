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
  val droppedItems: List<DebugDroppedExerciseItem> = emptyList(),
)

/** Result returned after staging, completing, finishing, and optionally finalizing a workout. */
internal data class DebugFinishOutcome(
  val ref: PendingDebriefRef,
  val exerciseCount: Int,
  val setCount: Int,
  val finalized: Boolean,
  val droppedExercises: List<String> = emptyList(),
  val droppedSetCount: Int = 0,
  val droppedItems: List<DebugDroppedExerciseItem> = emptyList(),
)

/** Tracks unmatched exercises dropped during queue staging/execution without mutating the catalog. */
internal data class DebugDropReport(
  val exercises: List<String> = emptyList(),
  val setCount: Int = 0,
  val items: List<DebugDroppedExerciseItem> = emptyList(),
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
    val droppedCounts = LinkedHashMap<String, Int>()
    val droppedCategories = HashMap<String, String?>()
    var droppedSets = 0
    for (step in queuedSets) {
      val resolvedId = resolveExerciseId(step, allExercises)
      if (resolvedId == null) {
        val name = step.exerciseName?.takeIf { it.isNotBlank() }
          ?: step.exerciseId?.takeIf { it.isNotBlank() }
          ?: "Unknown exercise"
        droppedCounts[name] = (droppedCounts[name] ?: 0) + 1
        if (droppedCategories[name] == null && !step.category.isNullOrBlank()) {
          droppedCategories[name] = step.category.trim()
        }
        droppedSets += 1
      } else {
        grouped.getOrPut(resolvedId) { mutableListOf() }.add(step)
      }
    }
    val droppedList = droppedCounts.keys.toList()
    val droppedItems = droppedCounts.map { (name, count) ->
      DebugDroppedExerciseItem(name = name, category = droppedCategories[name], setCount = count, workoutCount = 1)
    }
    lastDropReport = DebugDropReport(exercises = droppedList, setCount = droppedSets, items = droppedItems)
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

      val (draftExerciseId, seedSetIds) = resolveAddedDraftExercise(sectionId)
        ?: return AppResult.Err(
          AppError.ValidationError("debugQueue", "Added section '$sectionId' did not contain exercise '$exerciseId'."),
        )

      for (seedSetId in seedSetIds) {
        val delRes = mutateDraft.deleteSetWithUndo(seedSetId)
        if (delRes is AppResult.Err) return delRes
      }

      for (step in steps) {
        val metrics = step.resolveMetrics(exInfo?.activeVersion?.measurementProfile)
        val req = AddSetsRequest.Manual(metrics.anchor, metrics.reactive, count = 1, pinnedValues = metrics.pinnedValues, attributes = step.attributes)
        val addRes = mutateDraft.addPlannedSets(draftExerciseId = draftExerciseId, request = req)
        if (addRes is AppResult.Err) return addRes
        stagedSetIds += (addRes as AppResult.Ok).value.single()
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
      DebugStageOutcome(draftId, grouped.size, stagedSetIds.size, stagedSetIds, droppedList, droppedSets, droppedItems),
    )
  }

  private suspend fun resolveAddedDraftExercise(sectionId: String): Pair<String, List<String>>? =
    if (draftStore != null) {
      draftStore.getActiveDraft()?.sections?.firstOrNull { it.section.id == sectionId }
        ?.exercises?.firstOrNull()?.let { ex -> ex.exercise.id to ex.sets.map { it.id } }
    } else {
      observeActiveDraft.observe().first()?.sections?.firstOrNull { it.sectionId == sectionId }
        ?.exercises?.firstOrNull()?.let { ex -> ex.draftExerciseId to ex.sets.map { it.setId } }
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
      DebugFinishOutcome(ref, staged.exerciseCount, staged.setCount, finalize, staged.droppedExercises, staged.droppedSetCount, staged.droppedItems),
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
    val req = AddSetsRequest.Manual(metrics.anchor, metrics.reactive, count = 1, pinnedValues = metrics.pinnedValues, attributes = step.attributes)
    val targetSet = refreshedEx?.sets?.firstOrNull { !it.isCompleted }
    val setId = if (targetSet != null) {
      syncAttributes(targetSet.setId, targetSet.attributes, step.attributes)
      if (metrics.pinnedValues.isNotEmpty()) {
        mutateDraft.editSetMetrics(targetSet.setId, MetricPatch(metrics.anchor, metrics.reactive, pinnedValues = metrics.pinnedValues))
      }
      targetSet.setId
    } else {
      val addRes = mutateDraft.addPlannedSets(draftExerciseId = draftExerciseId, request = req)
      if (addRes is AppResult.Err) return addRes
      (addRes as AppResult.Ok).value.single()
    }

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
