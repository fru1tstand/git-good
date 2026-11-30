package me.fru1t.gitgood.engine.prediction

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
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
    val unitClass = activeVersion.measurementProfile.anchorUnitClass
    val station = input.stationSnapshot ?: PredictionMath.defaultStationFor(unitClass)
    val fatigueFactor = intraSessionFatigue.coerceIn(config.intraSessionFatigueFloor, 1.0)
    val deloadFactor = if (deloadActive) (1.0 - config.deloadAnchorReductionFraction) else 1.0

    val baseline = targetPredictor.resolveBaseline(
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
        ghostReactive = rawR?.coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE),
        isReactiveInfinity = (rawR ?: 0) > PredictionMath.MAX_REACTIVE,
        overloadDeltaPct = null,
        intraSessionFatigue = fatigueFactor,
        predictionTier = 0,
      )
    }

    val fatigueAdjustedA1 = baseline.baseA1Si * fatigueFactor * deloadFactor
    val candAnchor = input.candidateAnchor
    val candReactive = input.candidateReactive

    if (candAnchor != null && candReactive != null) {
      val isInfinity = candReactive > PredictionMath.MAX_REACTIVE
      val boundedR = if (candReactive <= 0) null else candReactive.coerceAtMost(PredictionMath.MAX_REACTIVE)
      val deltaPct = if (boundedR != null) {
        val candEffectiveSi = PredictionMath.rawAnchorToEffectiveSi(
          rawAnchor = candAnchor,
          unitClass = unitClass,
          station = station,
          isBodyweightRelative = exercise.isBodyweightRelative,
          bwEffKg = bwEffKg,
        )
        val expectedAtR = PredictionMath.anchorAtReactive(fatigueAdjustedA1, baseline.ke, boundedR)
        if (expectedAtR > 0.0) ((candEffectiveSi - expectedAtR) / expectedAtR) * 100.0 else null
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
      val candEffectiveSi = PredictionMath.rawAnchorToEffectiveSi(
        rawAnchor = candAnchor,
        unitClass = unitClass,
        station = station,
        isBodyweightRelative = exercise.isBodyweightRelative,
        bwEffKg = bwEffKg,
      )
      val impliedR = PredictionMath.impliedReactive(fatigueAdjustedA1, baseline.ke, candEffectiveSi)
      val isInfinity = impliedR > PredictionMath.MAX_REACTIVE
      val boundedR = if (isInfinity) {
        PredictionMath.MAX_REACTIVE
      } else {
        impliedR.roundToInt().coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE)
      }
      val expectedAtR = PredictionMath.anchorAtReactive(fatigueAdjustedA1, baseline.ke, boundedR)
      val deltaPct = if (expectedAtR > 0.0) ((candEffectiveSi - expectedAtR) / expectedAtR) * 100.0 else null
      return GhostOverloadPreview(
        ghostAnchor = candAnchor,
        ghostReactive = boundedR,
        isReactiveInfinity = isInfinity,
        overloadDeltaPct = deltaPct,
        intraSessionFatigue = fatigueFactor,
        predictionTier = baseline.tier,
      )
    }

    val defaultR = candReactive
      ?: todayCompletedSets.lastOrNull { !it.attributes.warmup && (it.actualReactive ?: 0) > 0 }?.actualReactive
      ?: DEFAULT_GHOST_REPS
    val isInfinity = defaultR > PredictionMath.MAX_REACTIVE
    val boundedR = defaultR.coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE)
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
      val predEffectiveSi = PredictionMath.rawAnchorToEffectiveSi(
        rawAnchor = predAnchor,
        unitClass = unitClass,
        station = station,
        isBodyweightRelative = exercise.isBodyweightRelative,
        bwEffKg = bwEffKg,
      )
      val expectedAtR = PredictionMath.anchorAtReactive(fatigueAdjustedA1, baseline.ke, boundedR)
      if (expectedAtR > 0.0) ((predEffectiveSi - expectedAtR) / expectedAtR) * 100.0 else null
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

  private companion object {
    const val DEFAULT_GHOST_REPS: Int = 10
  }
}
