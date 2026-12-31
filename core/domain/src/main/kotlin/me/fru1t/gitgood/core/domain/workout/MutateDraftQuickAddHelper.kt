package me.fru1t.gitgood.core.domain.workout

import java.util.UUID
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.PredictionEngine
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PinnedTupleKey
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.engine.prediction.PredictionMath

/**
 * Builds [DraftSet] rows for [AddSetsRequest.QuickAdd], preserving the active `pinnedTupleKey`,
 * prepending warmups to the top of incomplete sets, and populating unilateral L/R targets.
 */
internal object MutateDraftQuickAddHelper {

  fun buildQuickAddSets(
    draftAgg: DraftAggregate,
    exAgg: DraftExerciseAggregate,
    request: AddSetsRequest.QuickAdd,
    exInfo: ExerciseWithActiveVersion,
    calib: CalibrationSnapshot,
    commits: List<CommitAggregate>,
    freshness: Map<MajorMuscleGroup, Double>,
    deloadActive: Boolean,
    bwEffKg: Double?,
    intraFatigue: Double,
    isFirstFreshPrimaryMuscle: Boolean,
    predictionEngine: PredictionEngine,
  ): List<DraftSet> {
    val draftEx = exAgg.exercise
    val isUnilateral = draftEx.stationSnapshot.loadMode == LoadMode.INDEPENDENT_PER_SIDE
    val effectiveTupleKey = request.pinnedTupleKey.ifEmpty {
      exAgg.sets.firstOrNull()?.pinnedTupleKey ?: ""
    }
    val effectivePinnedValues = exAgg.sets
      .firstOrNull { it.pinnedTupleKey == effectiveTupleKey }
      ?.pinnedValues
      ?: PinnedTupleKey.parseOrNull(effectiveTupleKey)
      ?: emptyMap()

    val exCalib = calib.exerciseCalibrations.firstOrNull {
      it.exerciseId == draftEx.exerciseId && it.pinnedTupleKey == effectiveTupleKey
    }
    val scales = calib.muscleScales.filter {
      it.exerciseId == draftEx.exerciseId && it.pinnedTupleKey == effectiveTupleKey
    }
    val history = WorkoutAnalyticsHelpers.extractHistorySets(
      commits = commits,
      exerciseId = draftEx.exerciseId,
      pinnedTupleKey = effectiveTupleKey,
    )

    val pill = predictionEngine.computeQuickAddSets(
      pillType = request.pillType,
      exercise = exInfo.exercise,
      activeVersion = exInfo.activeVersion,
      pinnedTupleKey = effectiveTupleKey,
      history = history,
      todaySets = exAgg.sets,
      exerciseCalibration = exCalib,
      muscleScales = scales,
      muscleStrengthIndices = calib.muscleStrengthIndices,
      muscleFreshness = freshness,
      intraSessionFatigue = intraFatigue,
      effortSlider = draftAgg.draft.effortSlider,
      isFirstExerciseOfFreshMajorMuscle = isFirstFreshPrimaryMuscle,
      deloadActive = deloadActive,
      stationSnapshot = draftEx.stationSnapshot,
      bwEffKg = bwEffKg,
    )
    if (!pill.enabled || pill.previewSets.isEmpty()) return emptyList()

    val isWarmup = request.pillType == QuickAddPillType.WARMUP_SINGLE ||
      request.pillType == QuickAddPillType.WARMUP_RAMP
    val appendBaseSeq = (exAgg.sets.maxOfOrNull { it.sequenceIndex } ?: -1) + 1
    val existingWorking = exAgg.sets.firstOrNull {
      it.attributes.isWorkingSet && it.targetReactiveMin != null && it.targetReactiveMax != null
    }
    val (defaultMin, defaultMax) = PredictionMath.defaultReactiveRange(exInfo.activeVersion.measurementProfile)
    val workingMin = if (isWarmup) null else (existingWorking?.targetReactiveMin ?: defaultMin)
    val workingMax = if (isWarmup) null else (existingWorking?.targetReactiveMax ?: defaultMax)

    return pill.previewSets.mapIndexed { offset, target ->
      val sequenceIndex = if (isWarmup) {
        -pill.previewSets.size + offset
      } else {
        appendBaseSeq + offset
      }
      DraftSet(
        id = "dset_${UUID.randomUUID()}",
        draftExerciseId = draftEx.id,
        sequenceIndex = sequenceIndex,
        exerciseVersionId = draftEx.exerciseVersionId,
        pinnedTupleKey = effectiveTupleKey,
        pinnedValues = effectivePinnedValues,
        plannedAnchor = target.predictedAnchor,
        plannedReactive = target.predictedReactive,
        isUnilateralSplit = isUnilateral,
        plannedReactiveLeft = if (isUnilateral) target.predictedReactive else null,
        plannedReactiveRight = if (isUnilateral) target.predictedReactive else null,
        stationSnapshot = draftEx.stationSnapshot,
        targetZone = draftEx.targetZone,
        attributes = SetAttributes(warmup = isWarmup),
        predictionTier = target.predictionTier,
        targetReactiveMin = workingMin,
        targetReactiveMax = workingMax,
      )
    }
  }
}
