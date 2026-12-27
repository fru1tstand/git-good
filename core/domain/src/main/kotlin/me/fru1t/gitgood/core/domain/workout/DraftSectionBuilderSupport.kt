package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.PredictionMath

internal class SectionAccumulator(val sectionId: String) {
  val exercises = mutableListOf<DraftExerciseAggregate>()
}

/** Shared section/set assembly helpers for [StartDraftTemplateBuilder]. */
internal object DraftSectionBuilderSupport {

  fun predictForExercise(
    predictionEngine: PredictionEngine,
    resolved: ExerciseWithActiveVersion,
    ctx: DraftPlanningContext,
    intraFatigue: Double,
    effort: Int,
    minR: Int,
    maxR: Int,
    station: StationSnapshot,
  ): PredictedSetTarget {
    val history = WorkoutAnalyticsHelpers.extractHistorySets(ctx.commits, resolved.exercise.uuid, "")
    val calib = ctx.calib.exerciseCalibrations.firstOrNull {
      it.exerciseId == resolved.exercise.uuid && it.pinnedTupleKey == ""
    }
    val scales = ctx.calib.muscleScales.filter {
      it.exerciseId == resolved.exercise.uuid && it.pinnedTupleKey == ""
    }
    return predictionEngine.predictSetTargets(
      exercise = resolved.exercise,
      activeVersion = resolved.activeVersion,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = calib,
      muscleScales = scales,
      muscleStrengthIndices = ctx.calib.muscleStrengthIndices,
      muscleFreshness = ctx.freshness,
      intraSessionFatigue = intraFatigue,
      effortSlider = effort,
      deloadActive = ctx.deloadActive,
      targetReactiveMin = minR,
      targetReactiveMax = maxR,
      stationSnapshot = station,
      bwEffKg = ctx.bwEffKg,
    )
  }

  fun buildPlannedSets(
    draftExerciseId: String,
    exerciseVersionId: String,
    station: StationSnapshot,
    workingCount: Int,
    warmupCount: Int,
    target: PredictedSetTarget,
    targetZone: CardioZone? = null,
  ): List<DraftSet> {
    val result = ArrayList<DraftSet>(workingCount + warmupCount)
    val workingAnchor = target.predictedAnchor
    val warmupAnchor = if (workingAnchor != null && workingAnchor > 0.0) {
      PredictionMath.roundToIncrement(
        workingAnchor * XpEconomyConfig.Default.warmupQuickAddPercent,
        station.incrementStep,
      )
    } else {
      workingAnchor
    }

    val isUnilateral = station.loadMode == LoadMode.INDEPENDENT_PER_SIDE
    repeat(warmupCount) { idx ->
      result.add(
        DraftSet(
          id = "dset_${UUID.randomUUID()}",
          draftExerciseId = draftExerciseId,
          sequenceIndex = idx,
          exerciseVersionId = exerciseVersionId,
          plannedAnchor = warmupAnchor,
          plannedReactive = XpEconomyConfig.Default.warmupQuickAddReps,
          isUnilateralSplit = isUnilateral,
          plannedReactiveLeft = if (isUnilateral) XpEconomyConfig.Default.warmupQuickAddReps else null,
          plannedReactiveRight = if (isUnilateral) XpEconomyConfig.Default.warmupQuickAddReps else null,
          stationSnapshot = station,
          targetZone = targetZone,
          attributes = SetAttributes(warmup = true),
          predictionTier = target.predictionTier,
        ),
      )
    }
    repeat(workingCount) { idx ->
      result.add(
        DraftSet(
          id = "dset_${UUID.randomUUID()}",
          draftExerciseId = draftExerciseId,
          sequenceIndex = warmupCount + idx,
          exerciseVersionId = exerciseVersionId,
          plannedAnchor = workingAnchor,
          plannedReactive = target.predictedReactive,
          isUnilateralSplit = isUnilateral,
          plannedReactiveLeft = if (isUnilateral) target.predictedReactive else null,
          plannedReactiveRight = if (isUnilateral) target.predictedReactive else null,
          stationSnapshot = station,
          targetZone = targetZone,
          attributes = SetAttributes(),
          predictionTier = target.predictionTier,
        ),
      )
    }
    return result
  }

  fun finalizeSections(
    draftId: String,
    builders: List<SectionAccumulator>,
  ): List<DraftSectionAggregate> = builders.mapIndexed { idx, acc ->
    val baseSection = DraftSectionAggregate(
      section = DraftSection(
        id = acc.sectionId,
        draftId = draftId,
        sortOrder = idx,
        isSupersetGroup = acc.exercises.size >= 2,
      ),
      exercises = acc.exercises,
    )
    if (acc.exercises.size >= 2) {
      var merged = baseSection.copy(exercises = listOf(acc.exercises.first()))
      for (i in 1 until acc.exercises.size) {
        merged = DraftTransformHelpers.riffleMergeSections(
          merged,
          baseSection.copy(exercises = listOf(acc.exercises[i])),
        )
      }
      merged
    } else {
      DraftTransformHelpers.resequenceSectionSets(baseSection)
    }
  }
}
