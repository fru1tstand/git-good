package me.fru1t.gitgood.core.domain.management

import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PrFlags

/** Validation and section-building helpers for [LogRetroWorkoutUseCaseImpl]. */
internal object RetroWorkoutHelpers {

  fun validateDraftExercises(
    exercises: List<RetroExerciseDraft>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
  ): AppError? {
    for (ex in exercises) {
      val cat = exercisesById[ex.exerciseId]
        ?: return AppError.NotFound("Exercise", ex.exerciseId)
      if (ex.sets.isEmpty()) {
        return AppError.ValidationError("sets", "Each exercise must have at least 1 set.")
      }
      for (set in ex.sets) {
        if (set.rawReactive < 0 || (set.actualReactiveLeft ?: 0) < 0 || (set.actualReactiveRight ?: 0) < 0) {
          return AppError.ValidationError("rawReactive", "Reactive value must be >= 0.")
        }
        if (set.rawAnchor < 0.0 && !cat.exercise.isBodyweightRelative) {
          return AppError.ValidationError("rawAnchor", "Anchor cannot be negative.")
        }
      }
    }
    return null
  }

  fun buildSections(
    exercises: List<RetroExerciseDraft>,
    segmentId: String,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    bwEffKg: Double?,
    completedAtUtc: Long,
  ): List<CommitSectionAggregate> {
    val grouped = mutableListOf<List<RetroExerciseDraft>>()
    val seenSupersetIndices = LinkedHashMap<Int, MutableList<RetroExerciseDraft>>()
    for (ex in exercises) {
      val ssIdx = ex.supersetGroupIndex
      if (ssIdx == null) {
        grouped += listOf(ex)
      } else {
        val bucket = seenSupersetIndices[ssIdx]
        if (bucket == null) {
          val newBucket = mutableListOf(ex)
          seenSupersetIndices[ssIdx] = newBucket
          grouped += newBucket
        } else {
          bucket += ex
        }
      }
    }

    return grouped.mapIndexed { secIdx, group ->
      val sectionId = "${segmentId}_sec_$secIdx"
      val builtExercises = group.mapIndexed { exIdx, exDraft ->
        val exId = "${sectionId}_ex_$exIdx"
        val catalog = exercisesById.getValue(exDraft.exerciseId)
        val builtSets = exDraft.sets.mapIndexed { setIdx, setDraft ->
          val dualLoad = HistoryMutationHelpers.computeDualEffectiveLoadSi(
            rawAnchor = setDraft.rawAnchor,
            stationSnapshot = setDraft.stationSnapshot,
            version = catalog.activeVersion,
            bodyweightFraction = catalog.exercise.bodyweightFraction,
            bwEffKg = bwEffKg,
          )
          CommitSet(
            id = "${exId}_set_$setIdx",
            commitExerciseId = exId,
            sequenceIndex = setIdx,
            exerciseVersionId = catalog.activeVersion.id,
            pinnedTupleKey = setDraft.pinnedTupleKey,
            pinnedValues = setDraft.pinnedValues,
            rawAnchor = setDraft.rawAnchor,
            rawReactive = setDraft.rawReactive,
            isUnilateralSplit = setDraft.isUnilateralSplit,
            actualReactiveLeft = setDraft.actualReactiveLeft,
            actualReactiveRight = setDraft.actualReactiveRight,
            stationSnapshot = setDraft.stationSnapshot,
            effectiveLoadSi = dualLoad.totalEffectiveLoadSi,
            perSideEffectiveLoadSi = dualLoad.perSideEffectiveLoadSi,
            attributes = setDraft.attributes,
            note = setDraft.note,
            completedAtUtc = completedAtUtc,
            setStimulus = 0.0,
            prFlags = PrFlags(),
          )
        }
        CommitExerciseAggregate(
          exercise = CommitExercise(
            id = exId,
            sectionId = sectionId,
            exerciseId = catalog.exercise.uuid,
            exerciseVersionId = catalog.activeVersion.id,
            canonicalNameSnapshot = catalog.exercise.canonicalName,
            customSectionTitle = exDraft.customSectionTitle,
            sortOrder = exIdx,
            restSecondsUsed = exDraft.restSecondsUsed,
            rirFeedback = exDraft.rirFeedback,
          ),
          sets = builtSets,
        )
      }
      CommitSectionAggregate(
        section = CommitSection(
          id = sectionId,
          segmentId = segmentId,
          sortOrder = secIdx,
          isSupersetGroup = builtExercises.size > 1,
        ),
        exercises = builtExercises,
      )
    }
  }

  fun collectCycleStimulus(
    openCycleCompletedSegIds: Set<String>,
    currentLoads: Map<MajorMuscleGroup, Double>,
    allCommits: List<CommitAggregate>,
  ): Map<MajorMuscleGroup, Double> {
    val totals = LinkedHashMap<MajorMuscleGroup, Double>()
    for (agg in allCommits) {
      for (seg in agg.segments) {
        if (seg.segment.id in openCycleCompletedSegIds) {
          for (ml in seg.segment.frozenLoads?.muscleLoads.orEmpty()) {
            totals[ml.muscleId] = (totals[ml.muscleId] ?: 0.0) + ml.sessionLoad
          }
        }
      }
    }
    for ((m, load) in currentLoads) {
      totals[m] = (totals[m] ?: 0.0) + load
    }
    return totals
  }
}
