package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Computes live ghost target suggestions and fatigue-adjusted `% Overload` previews
 * for the Exercise Bottom Scrim (`View 8`).
 */
internal class GhostOverloadCalculator(
  private val targetPredictor: TargetPredictor,
  private val config: XpEconomyConfig = XpEconomyConfig.Default,
) {
  fun computeGhostOverload(
    input: GhostOverloadInput,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    history: List<CommitSet>,
    todayCompletedSets: List<DraftSet>,
    exerciseCalibration: ExerciseCalibration?,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    intraSessionFatigue: Double,
    deloadActive: Boolean,
    bwEffKg: Double?,
  ): GhostOverloadPreview {
    val profile = activeVersion.measurementProfile
    val unitClass = profile.anchorUnitClass
    val station = input.stationSnapshot ?: PredictionMath.defaultStationFor(
      unitClass = unitClass,
      loadMode = exercise.defaultLoadMode,
      bodyweightFraction = exercise.bodyweightFraction,
    )
    val fatigueFactor = intraSessionFatigue.coerceIn(config.intraSessionFatigueFloor, 1.0)
    val deloadFactor = if (deloadActive) (1.0 - config.deloadAnchorReductionFraction) else 1.0

    val baseline = TargetPredictorBaselineHelper.resolveBaseline(
      exercise = exercise,
      activeVersion = activeVersion,
      pinnedTupleKey = input.pinnedTupleKey,
      history = history,
      exerciseCalibration = exerciseCalibration,
      muscleScales = muscleScales,
      muscleStrengthIndices = muscleStrengthIndices,
      bwEffKg = bwEffKg,
    )

    if (baseline.tier == 0 || baseline.baseA1Si == null) {
      val rawR = input.candidateReactive
      return GhostOverloadPreview(
        ghostAnchor = input.candidateAnchor,
        ghostReactive = rawR?.let { PredictionMath.clampRawReactiveForProfile(it, profile) },
        isReactiveInfinity = rawR != null && ReactiveScaling.isReactiveInfinity(rawR, profile),
        overloadDeltaPct = null,
        intraSessionFatigue = fatigueFactor,
        predictionTier = 0,
      )
    }

    val fatigueAdjustedA1 = baseline.baseA1Si * fatigueFactor * deloadFactor
    val candAnchor = input.candidateAnchor
    val candReactive = input.candidateReactive

    if (candAnchor != null && candReactive != null) {
      val isInfinity = ReactiveScaling.isReactiveInfinity(candReactive, profile)
      val boundedR = if (candReactive <= 0) {
        null
      } else {
        PredictionMath.clampRawReactiveForProfile(candReactive, profile)
      }
      val deltaPct = if (boundedR != null) {
        val candEffectivePerSideSi = PredictionMath.rawAnchorToEffectiveSi(
          rawAnchor = candAnchor,
          unitClass = unitClass,
          station = station,
          bodyweightFraction = exercise.bodyweightFraction,
          bwEffKg = bwEffKg,
        ).perSideEffectiveLoadSi
        val expectedAtR = PredictionMath.anchorAtReactive(fatigueAdjustedA1, baseline.ke, boundedR, profile)
        if (expectedAtR > 0.0) ((candEffectivePerSideSi - expectedAtR) / expectedAtR) * 100.0 else null
      } else {
        null
      }
      return GhostOverloadPreview(
        ghostAnchor = candAnchor,
        ghostReactive = boundedR,
        isReactiveInfinity = isInfinity,
        overloadDeltaPct = deltaPct,
        intraSessionFatigue = fatigueFactor,
        predictionTier = baseline.tier,
      )
    }

    if (candAnchor != null) {
      val candEffectivePerSideSi = PredictionMath.rawAnchorToEffectiveSi(
        rawAnchor = candAnchor,
        unitClass = unitClass,
        station = station,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      ).perSideEffectiveLoadSi

      if (ReactiveScaling.bypassesRepPowerLaw(profile)) {
        val defaultR = todayCompletedSets
          .lastOrNull { !it.attributes.warmup && (it.actualReactive ?: 0) > 0 }
          ?.actualReactive
          ?: defaultReactiveFor(profile)
        val deltaPct = if (fatigueAdjustedA1 > 0.0) {
          ((candEffectivePerSideSi - fatigueAdjustedA1) / fatigueAdjustedA1) * 100.0
        } else {
          null
        }
        return GhostOverloadPreview(
          ghostAnchor = candAnchor,
          ghostReactive = defaultR,
          isReactiveInfinity = false,
          overloadDeltaPct = deltaPct,
          intraSessionFatigue = fatigueFactor,
          predictionTier = baseline.tier,
        )
      }

      val impliedBlocks = PredictionMath.impliedReactive(fatigueAdjustedA1, baseline.ke, candEffectivePerSideSi)
      val isInfinity = impliedBlocks > PredictionMath.MAX_REACTIVE
      val boundedBlocks = if (isInfinity) {
        PredictionMath.MAX_REACTIVE.toDouble()
      } else {
        impliedBlocks.coerceIn(PredictionMath.MIN_REACTIVE.toDouble(), PredictionMath.MAX_REACTIVE.toDouble())
      }
      val ghostReactive = ReactiveScaling.blocksToRaw(boundedBlocks, profile)
      val expectedAtR = PredictionMath.anchorAtReactive(fatigueAdjustedA1, baseline.ke, ghostReactive, profile)
      val deltaPct = if (expectedAtR > 0.0) ((candEffectivePerSideSi - expectedAtR) / expectedAtR) * 100.0 else null
      return GhostOverloadPreview(
        ghostAnchor = candAnchor,
        ghostReactive = ghostReactive,
        isReactiveInfinity = isInfinity,
        overloadDeltaPct = deltaPct,
        intraSessionFatigue = fatigueFactor,
        predictionTier = baseline.tier,
      )
    }

    val defaultR = candReactive
      ?: todayCompletedSets.lastOrNull { !it.attributes.warmup && (it.actualReactive ?: 0) > 0 }?.actualReactive
      ?: defaultReactiveFor(profile)
    val isInfinity = ReactiveScaling.isReactiveInfinity(defaultR, profile)
    val boundedR = PredictionMath.clampRawReactiveForProfile(defaultR, profile)
    val target = targetPredictor.predictSetTargets(
      exercise = exercise,
      activeVersion = activeVersion,
      pinnedTupleKey = input.pinnedTupleKey,
      history = history,
      exerciseCalibration = exerciseCalibration,
      muscleScales = muscleScales,
      muscleStrengthIndices = muscleStrengthIndices,
      muscleFreshness = emptyMap(),
      intraSessionFatigue = fatigueFactor,
      effortSlider = input.effortSlider,
      deloadActive = deloadActive,
      targetReactiveMin = boundedR,
      targetReactiveMax = boundedR,
      stationSnapshot = station,
      bwEffKg = bwEffKg,
    )
    val predAnchor = target.predictedAnchor
    val deltaPct = if (predAnchor != null) {
      val predEffectivePerSideSi = PredictionMath.rawAnchorToEffectiveSi(
        rawAnchor = predAnchor,
        unitClass = unitClass,
        station = station,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      ).perSideEffectiveLoadSi
      val expectedAtR = PredictionMath.anchorAtReactive(fatigueAdjustedA1, baseline.ke, boundedR, profile)
      if (expectedAtR > 0.0) ((predEffectivePerSideSi - expectedAtR) / expectedAtR) * 100.0 else null
    } else {
      null
    }
    return GhostOverloadPreview(
      ghostAnchor = predAnchor,
      ghostReactive = target.predictedReactive,
      isReactiveInfinity = isInfinity || target.isReactiveInfinity,
      overloadDeltaPct = deltaPct,
      intraSessionFatigue = fatigueFactor,
      predictionTier = baseline.tier,
    )
  }

  private fun defaultReactiveFor(profile: MeasurementProfile): Int {
    val (minR, _) = PredictionMath.defaultReactiveRange(profile)
    return if (profile.reactiveDimension == me.fru1t.gitgood.core.model.ReactiveDimension.REPS) {
      DEFAULT_GHOST_REPS
    } else {
      minR
    }
  }

  private companion object {
    const val DEFAULT_GHOST_REPS: Int = 10
  }
}
