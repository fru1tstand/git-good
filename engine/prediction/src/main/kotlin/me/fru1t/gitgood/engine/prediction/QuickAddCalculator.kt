package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Computes Quick-Add pill schemes (`XP_ECONOMY.md` §7 #9) for the Exercise Bottom Scrim (`View 8`).
 */
internal class QuickAddCalculator(
  private val targetPredictor: TargetPredictor,
  private val config: XpEconomyConfig = XpEconomyConfig.Default,
) {
  fun computeQuickAddSets(
    pillType: QuickAddPillType,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    pinnedTupleKey: String,
    history: List<CommitSet>,
    todaySets: List<DraftSet>,
    exerciseCalibration: ExerciseCalibration?,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    muscleFreshness: Map<MajorMuscleGroup, Double>,
    intraSessionFatigue: Double,
    effortSlider: Int,
    isFirstExerciseOfFreshMajorMuscle: Boolean,
    deloadActive: Boolean,
    stationSnapshot: StationSnapshot,
    bwEffKg: Double?,
  ): QuickAddPill {
    fun predictForReps(reps: Int): PredictedSetTarget = targetPredictor.predictSetTargets(
      exercise = exercise,
      activeVersion = activeVersion,
      pinnedTupleKey = pinnedTupleKey,
      history = history,
      exerciseCalibration = exerciseCalibration,
      muscleScales = muscleScales,
      muscleStrengthIndices = muscleStrengthIndices,
      muscleFreshness = muscleFreshness,
      intraSessionFatigue = intraSessionFatigue,
      effortSlider = effortSlider,
      deloadActive = deloadActive,
      targetReactiveMin = reps,
      targetReactiveMax = reps,
      stationSnapshot = stationSnapshot,
      bwEffKg = bwEffKg,
    )

    return when (pillType) {
      QuickAddPillType.WARMUP_SINGLE,
      QuickAddPillType.WARMUP_RAMP -> computeWarmupPill(
        pillType = pillType,
        set1Working = predictForReps(DEFAULT_WORKING_REPS),
        unitClass = activeVersion.measurementProfile.anchorUnitClass,
        isFirstExerciseOfFreshMajorMuscle = isFirstExerciseOfFreshMajorMuscle,
        stationSnapshot = stationSnapshot,
      )

      QuickAddPillType.STRENGTH -> computeRepTargetPill(
        pillType = QuickAddPillType.STRENGTH,
        label = "Strength (1×${config.strengthQuickAddReps})",
        target = predictForReps(config.strengthQuickAddReps),
      )

      QuickAddPillType.ENDURANCE -> computeRepTargetPill(
        pillType = QuickAddPillType.ENDURANCE,
        label = "Endurance (1×${config.enduranceQuickAddReps})",
        target = predictForReps(config.enduranceQuickAddReps),
      )

      QuickAddPillType.LAST_SET -> computeLastSetPill(
        pinnedTupleKey = pinnedTupleKey,
        history = history,
        todaySets = todaySets,
        stationSnapshot = stationSnapshot,
      )
    }
  }

  private fun computeWarmupPill(
    pillType: QuickAddPillType,
    set1Working: PredictedSetTarget,
    unitClass: AnchorUnitClass,
    isFirstExerciseOfFreshMajorMuscle: Boolean,
    stationSnapshot: StationSnapshot,
  ): QuickAddPill {
    val workingAnchor = set1Working.predictedAnchor
    if (set1Working.predictionTier <= 0 || workingAnchor == null || workingAnchor <= 0.0) {
      val label = if (pillType == QuickAddPillType.WARMUP_SINGLE) "Warmup (1×8)" else "Warmup Ramp"
      return QuickAddPill(type = pillType, label = label, previewSets = emptyList(), enabled = false)
    }

    if (pillType == QuickAddPillType.WARMUP_SINGLE) {
      val warmupAnchor = PredictionMath.roundToIncrement(
        value = workingAnchor * config.warmupQuickAddPercent,
        incrementStep = stationSnapshot.incrementStep,
      )
      return QuickAddPill(
        type = QuickAddPillType.WARMUP_SINGLE,
        label = "Warmup (1×${config.warmupQuickAddReps})",
        previewSets = listOf(
          PredictedSetTarget(
            predictedAnchor = warmupAnchor,
            predictedReactive = config.warmupQuickAddReps,
            predictionTier = set1Working.predictionTier,
            rationale = "50% of Set 1 working anchor [W]",
          ),
        ),
        enabled = true,
      )
    }

    val workingAnchorKg = if (unitClass == AnchorUnitClass.MASS_KG) {
      SiConversions.inputToSi(workingAnchor, stationSnapshot.inputUnit)
    } else {
      workingAnchor
    }
    val scheme = if (workingAnchorKg < config.warmupRampLightThresholdKg) {
      LIGHT_RAMP_SCHEME
    } else {
      STANDARD_RAMP_SCHEME
    }
    val preview = scheme.map { (pct, reps) ->
      val anchor = PredictionMath.roundToIncrement(workingAnchor * pct, stationSnapshot.incrementStep)
      PredictedSetTarget(
        predictedAnchor = anchor,
        predictedReactive = reps,
        predictionTier = set1Working.predictionTier,
        rationale = "${(pct * 100).toInt()}% × $reps [W]",
      )
    }
    val label = if (scheme.size == 2) "Warmup Ramp (2 sets)" else "Warmup Ramp (3 sets)"
    return QuickAddPill(
      type = QuickAddPillType.WARMUP_RAMP,
      label = label,
      previewSets = preview,
      enabled = isFirstExerciseOfFreshMajorMuscle,
    )
  }

  private fun computeRepTargetPill(
    pillType: QuickAddPillType,
    label: String,
    target: PredictedSetTarget,
  ): QuickAddPill {
    val enabled = target.predictionTier > 0 && target.predictedAnchor != null
    return QuickAddPill(
      type = pillType,
      label = label,
      previewSets = if (enabled) listOf(target) else emptyList(),
      enabled = enabled,
    )
  }

  private fun computeLastSetPill(
    pinnedTupleKey: String,
    history: List<CommitSet>,
    todaySets: List<DraftSet>,
    stationSnapshot: StationSnapshot,
  ): QuickAddPill {
    val todayWorking = todaySets
      .filter {
        it.isCompleted &&
          !it.attributes.warmup &&
          it.actualAnchor != null &&
          it.actualReactive != null &&
          it.pinnedTupleKey == pinnedTupleKey
      }
      .sortedWith(compareBy<DraftSet> { it.completedAtUtc ?: 0L }.thenBy { it.sequenceIndex })
      .lastOrNull()

    if (todayWorking != null) {
      return buildLastSetClone(
        rawAnchor = todayWorking.actualAnchor!!,
        rawReps = todayWorking.actualReactive!!,
        sourceStation = todayWorking.stationSnapshot,
        targetStation = stationSnapshot,
      )
    }

    val historyWorking = history
      .filter { !it.attributes.warmup && it.pinnedTupleKey == pinnedTupleKey }
      .sortedWith(compareBy<CommitSet> { it.completedAtUtc }.thenBy { it.sequenceIndex })
      .lastOrNull()

    if (historyWorking != null) {
      return buildLastSetClone(
        rawAnchor = historyWorking.rawAnchor,
        rawReps = historyWorking.rawReactive,
        sourceStation = historyWorking.stationSnapshot,
        targetStation = stationSnapshot,
      )
    }

    return QuickAddPill(
      type = QuickAddPillType.LAST_SET,
      label = "Last Set",
      previewSets = emptyList(),
      enabled = false,
    )
  }

  private fun buildLastSetClone(
    rawAnchor: Double,
    rawReps: Int,
    sourceStation: StationSnapshot,
    targetStation: StationSnapshot,
  ): QuickAddPill {
    val convertedAnchor = if (sourceStation.inputUnit == targetStation.inputUnit) {
      rawAnchor
    } else {
      val si = SiConversions.inputToSi(rawAnchor, sourceStation.inputUnit)
      PredictionMath.roundToIncrement(SiConversions.siToInput(si, targetStation.inputUnit), targetStation.incrementStep)
    }
    return QuickAddPill(
      type = QuickAddPillType.LAST_SET,
      label = "Last Set",
      previewSets = listOf(
        PredictedSetTarget(
          predictedAnchor = convertedAnchor,
          predictedReactive = rawReps.coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE),
          isReactiveInfinity = rawReps > PredictionMath.MAX_REACTIVE,
          predictionTier = 1,
          rationale = "Exact clone of prior working set",
        ),
      ),
      enabled = true,
    )
  }

  private companion object {
    const val DEFAULT_WORKING_REPS: Int = 8
    val LIGHT_RAMP_SCHEME = listOf(0.55 to 8, 0.75 to 4)
    val STANDARD_RAMP_SCHEME = listOf(0.50 to 8, 0.65 to 5, 0.80 to 3)
  }
}
