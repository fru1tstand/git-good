package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationSnapshot

/** Applies `REMAINING_SETS` swap mutations while keeping completed sets untouched and preserving superset links. */
internal object SwapScopeHelper {

  fun applyRemainingSetsSwap(
    draftAgg: DraftAggregate,
    loc: SetLocation,
    replacement: ExerciseDetail,
    replacementStation: StationSnapshot,
    predictedAnchor: Double?,
    predictedReactive: Int?,
    predictionTier: Int,
    liveAdjustmentCache: LiveAdjustmentCache,
  ): DraftAggregate {
    val exAgg = loc.exerciseAgg
    val completedSets = exAgg.sets.filter { it.isCompleted }
    val uncompletedSets = exAgg.sets.filter { !it.isCompleted }
    uncompletedSets.forEach { liveAdjustmentCache.removeChip(it.id) }
    val targetIsUnilateral = replacement.exercise.defaultLoadMode == LoadMode.INDEPENDENT_PER_SIDE
    val keepCardioZone = replacement.activeVersion.measurementProfile.isSteadyStateCardio

    if (completedSets.isEmpty()) {
      return DraftTransformHelpers.updateExerciseInDraft(draftAgg, exAgg.exercise.id) { current ->
        current.copy(
          exercise = current.exercise.copy(
            exerciseId = replacement.exercise.uuid,
            exerciseVersionId = replacement.activeVersion.id,
            stationSnapshot = replacementStation,
            targetZone = if (keepCardioZone) current.exercise.targetZone else null,
            autoFilledFromMuscleSlotId = null,
          ),
          sets = current.sets.map { set ->
            set.copy(
              exerciseVersionId = replacement.activeVersion.id,
              pinnedTupleKey = "",
              pinnedValues = emptyMap(),
              plannedAnchor = predictedAnchor,
              plannedReactive = predictedReactive,
              isUnilateralSplit = targetIsUnilateral,
              plannedReactiveLeft = if (targetIsUnilateral) predictedReactive else null,
              plannedReactiveRight = if (targetIsUnilateral) predictedReactive else null,
              actualReactiveLeft = if (targetIsUnilateral) set.actualReactiveLeft else null,
              actualReactiveRight = if (targetIsUnilateral) set.actualReactiveRight else null,
              targetZone = if (keepCardioZone) set.targetZone else null,
              stationSnapshot = replacementStation,
              wasSwapped = true,
              predictionTier = predictionTier,
            )
          },
        )
      }
    }

    val newDraftExId = "dex_${UUID.randomUUID()}"
    val secAgg = loc.sectionAgg
    val targetSectionId = if (secAgg.section.isSupersetGroup) secAgg.section.id else "sec_${UUID.randomUUID()}"
    val swappedSets = uncompletedSets.map { set ->
      set.copy(
        draftExerciseId = newDraftExId,
        exerciseVersionId = replacement.activeVersion.id,
        pinnedTupleKey = "",
        pinnedValues = emptyMap(),
        plannedAnchor = predictedAnchor,
        plannedReactive = predictedReactive,
        isUnilateralSplit = targetIsUnilateral,
        plannedReactiveLeft = if (targetIsUnilateral) predictedReactive else null,
        plannedReactiveRight = if (targetIsUnilateral) predictedReactive else null,
        actualReactiveLeft = if (targetIsUnilateral) set.actualReactiveLeft else null,
        actualReactiveRight = if (targetIsUnilateral) set.actualReactiveRight else null,
        targetZone = if (keepCardioZone) set.targetZone else null,
        stationSnapshot = replacementStation,
        wasSwapped = true,
        predictionTier = predictionTier,
      )
    }
    val newExAgg = DraftExerciseAggregate(
      exercise = DraftExercise(
        id = newDraftExId,
        sectionId = targetSectionId,
        exerciseId = replacement.exercise.uuid,
        exerciseVersionId = replacement.activeVersion.id,
        sortOrder = if (secAgg.section.isSupersetGroup) secAgg.exercises.size else 0,
        restSecondsOverride = exAgg.exercise.restSecondsOverride,
        stationSnapshot = replacementStation,
        targetZone = if (keepCardioZone) exAgg.exercise.targetZone else null,
      ),
      sets = swappedSets,
    )

    return if (secAgg.section.isSupersetGroup) {
      val updatedSection = secAgg.copy(
        exercises = secAgg.exercises.map {
          if (it.exercise.id == exAgg.exercise.id) it.copy(sets = completedSets) else it
        } + newExAgg,
      ).let { DraftTransformHelpers.resequenceSectionSets(it) }
      draftAgg.copy(
        sections = draftAgg.sections.mapIndexed { idx, s -> if (idx == loc.sectionIndex) updatedSection else s },
      )
    } else {
      val updatedOrig = DraftTransformHelpers.resequenceSectionSets(
        secAgg.copy(exercises = listOf(exAgg.copy(sets = completedSets))),
      )
      val newStandalone = DraftTransformHelpers.resequenceSectionSets(
        DraftSectionAggregate(
          section = DraftSection(
            id = targetSectionId,
            draftId = draftAgg.draft.id,
            sortOrder = loc.sectionIndex + 1,
            isSupersetGroup = false,
          ),
          exercises = listOf(newExAgg),
        ),
      )
      val nextSections = ArrayList<DraftSectionAggregate>(draftAgg.sections.size + 1)
      draftAgg.sections.forEachIndexed { idx, s ->
        if (idx == loc.sectionIndex) {
          nextSections.add(updatedOrig)
          nextSections.add(newStandalone)
        } else {
          nextSections.add(s)
        }
      }
      draftAgg.copy(
        sections = nextSections.mapIndexed { idx, s -> s.copy(section = s.section.copy(sortOrder = idx)) },
      )
    }
  }
}
