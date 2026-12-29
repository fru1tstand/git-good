package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.ReactiveScaling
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
    val profile = activeVersion.measurementProfile
    val fallbackAnchor by lazy(LazyThreadSafetyMode.NONE) {
      QuickAddFallbackHelper.resolveFallbackWorkingAnchor(pinnedTupleKey, todaySets)
    }

    fun predictForBlocks(blocks: Int): PredictedSetTarget {
      val rawReactive = if (ReactiveScaling.usesTenUnitBlocks(profile)) {
        ReactiveScaling.blocksToRaw(blocks.toDouble(), profile)
      } else {
        blocks
      }
      return targetPredictor.predictSetTargets(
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
        targetReactiveMin = rawReactive,
        targetReactiveMax = rawReactive,
        stationSnapshot = stationSnapshot,
        bwEffKg = bwEffKg,
      )
    }

    return when (pillType) {
      QuickAddPillType.WARMUP_SINGLE,
      QuickAddPillType.WARMUP_RAMP -> computeWarmupPill(
        pillType = pillType,
        set1Working = predictForBlocks(DEFAULT_WORKING_REPS),
        fallbackAnchor = fallbackAnchor,
        exercise = exercise,
        unitClass = profile.anchorUnitClass,
        isFirstExerciseOfFreshMajorMuscle = isFirstExerciseOfFreshMajorMuscle,
        stationSnapshot = stationSnapshot,
        bwEffKg = bwEffKg,
      )

      QuickAddPillType.STRENGTH -> computeRepTargetPill(
        pillType = QuickAddPillType.STRENGTH,
        label = "Strength (1×${config.strengthQuickAddReps})",
        target = predictForBlocks(config.strengthQuickAddReps),
        fallbackAnchor = fallbackAnchor,
        isBodyweightRelative = exercise.isBodyweightRelative,
      )

      QuickAddPillType.ENDURANCE -> computeRepTargetPill(
        pillType = QuickAddPillType.ENDURANCE,
        label = "Endurance (1×${config.enduranceQuickAddReps})",
        target = predictForBlocks(config.enduranceQuickAddReps),
        fallbackAnchor = fallbackAnchor,
        isBodyweightRelative = exercise.isBodyweightRelative,
      )

      QuickAddPillType.LAST_SET -> QuickAddFallbackHelper.computeLastSetPill(
        pinnedTupleKey = pinnedTupleKey,
        profile = profile,
        history = history,
        todaySets = todaySets,
        stationSnapshot = stationSnapshot,
        allowNegative = exercise.bodyweightFraction > 0.0,
      )
    }
  }

  private fun computeWarmupPill(
    pillType: QuickAddPillType,
    set1Working: PredictedSetTarget,
    fallbackAnchor: Double?,
    exercise: Exercise,
    unitClass: AnchorUnitClass,
    isFirstExerciseOfFreshMajorMuscle: Boolean,
    stationSnapshot: StationSnapshot,
    bwEffKg: Double?,
  ): QuickAddPill {
    val predictedWorking = set1Working.predictedAnchor?.takeIf { set1Working.predictionTier > 0 }
    val positiveWorkingAnchor = predictedWorking?.takeIf { it > 0.0 }
      ?: fallbackAnchor?.takeIf { it > 0.0 }

    if (pillType == QuickAddPillType.WARMUP_SINGLE) {
      val warmupAnchor = when {
        positiveWorkingAnchor != null -> PredictionMath.roundToIncrement(
          value = positiveWorkingAnchor * config.warmupQuickAddPercent,
          incrementStep = stationSnapshot.incrementStep,
        )
        exercise.isBodyweightRelative || fallbackAnchor == 0.0 || predictedWorking == 0.0 -> 0.0
        else -> null
      }
      val tier = if (predictedWorking != null && predictedWorking > 0.0) set1Working.predictionTier else 0
      val rationale = when {
        positiveWorkingAnchor != null -> "50% of Set 1 working anchor [W]"
        warmupAnchor == 0.0 -> "Bodyweight warmup set [W]"
        else -> "Unweighted warmup target [W]"
      }
      return QuickAddPill(
        type = QuickAddPillType.WARMUP_SINGLE,
        label = "Warmup (1×${config.warmupQuickAddReps})",
        previewSets = listOf(
          PredictedSetTarget(
            predictedAnchor = warmupAnchor,
            predictedReactive = config.warmupQuickAddReps,
            predictionTier = tier,
            rationale = rationale,
          ),
        ),
        enabled = true,
      )
    }

    if (positiveWorkingAnchor == null) {
      return QuickAddPill(
        type = QuickAddPillType.WARMUP_RAMP,
        label = "Warmup Ramp",
        previewSets = emptyList(),
        enabled = false,
      )
    }

    val workingTotalKg = if (unitClass == AnchorUnitClass.MASS_KG) {
      EffectiveLoad.computeTotal(
        rawInputSi = SiConversions.inputToSi(positiveWorkingAnchor, stationSnapshot.inputUnit),
        pulleyRatio = stationSnapshot.pulleyRatio,
        implementCount = stationSnapshot.implementCount,
        baseWeightSi = stationSnapshot.baseWeightSi,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      )
    } else {
      positiveWorkingAnchor
    }
    val scheme = if (workingTotalKg < config.warmupRampLightThresholdKg) {
      LIGHT_RAMP_SCHEME
    } else {
      STANDARD_RAMP_SCHEME
    }
    val tier = if (predictedWorking != null && predictedWorking > 0.0) set1Working.predictionTier else 0
    val preview = scheme.map { (pct, reps) ->
      val anchor = PredictionMath.roundToIncrement(positiveWorkingAnchor * pct, stationSnapshot.incrementStep)
      PredictedSetTarget(
        predictedAnchor = anchor,
        predictedReactive = reps,
        predictionTier = tier,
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
    fallbackAnchor: Double?,
    isBodyweightRelative: Boolean,
  ): QuickAddPill {
    val resolvedTarget = if (target.predictionTier > 0 && target.predictedAnchor != null) {
      target
    } else {
      val resolvedAnchor = fallbackAnchor ?: if (isBodyweightRelative) 0.0 else null
      target.copy(
        predictedAnchor = resolvedAnchor,
        rationale = if (resolvedAnchor != null) "Session/bodyweight fallback target" else target.rationale,
      )
    }
    return QuickAddPill(
      type = pillType,
      label = label,
      previewSets = listOf(resolvedTarget),
      enabled = true,
    )
  }

  private companion object {
    const val DEFAULT_WORKING_REPS: Int = 8
    val LIGHT_RAMP_SCHEME = listOf(0.55 to 8, 0.75 to 4)
    val STANDARD_RAMP_SCHEME = listOf(0.50 to 8, 0.65 to 5, 0.80 to 3)
  }
}
