package me.fru1t.gitgood.engine.prediction

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.prediction.TargetPredictorBaselineHelper.BaselineEstimate

/**
 * Predicts Tier 0/1/2 set targets on `A(R) = A_{1,e} * R^(-k_e)` using per-side effective load
 * for `estimated1RmSi` and `ReactiveScaling` for `REPS`, `P02`/`P03` blocks, and `P05`–`P10` cardio.
 */
internal class TargetPredictor(
  private val config: XpEconomyConfig = XpEconomyConfig.Default,
) {
  fun predictSetTargets(
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    pinnedTupleKey: String,
    history: List<CommitSet>,
    exerciseCalibration: ExerciseCalibration?,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    muscleFreshness: Map<MajorMuscleGroup, Double>,
    intraSessionFatigue: Double,
    effortSlider: Int,
    deloadActive: Boolean,
    targetReactiveMin: Int,
    targetReactiveMax: Int,
    stationSnapshot: StationSnapshot?,
    bwEffKg: Double?,
  ): PredictedSetTarget {
    val profile = activeVersion.measurementProfile
    val unitClass = profile.anchorUnitClass
    val station = stationSnapshot ?: PredictionMath.defaultStationFor(
      unitClass = unitClass,
      loadMode = exercise.defaultLoadMode,
      bodyweightFraction = exercise.bodyweightFraction,
    )
    val isTargetInfinity = ReactiveScaling.isReactiveInfinity(targetReactiveMin, profile)
    val rawMidpoint = ((targetReactiveMin + targetReactiveMax) / 2.0).roundToInt()
    val midpointR = PredictionMath.clampRawReactiveForProfile(rawMidpoint, profile)

    val baseline = TargetPredictorBaselineHelper.resolveBaseline(
      exercise = exercise,
      activeVersion = activeVersion,
      pinnedTupleKey = pinnedTupleKey,
      history = history,
      exerciseCalibration = exerciseCalibration,
      muscleScales = muscleScales,
      muscleStrengthIndices = muscleStrengthIndices,
      bwEffKg = bwEffKg,
    )

    if (baseline.tier == 0) {
      return PredictedSetTarget(
        predictedAnchor = null,
        predictedReactive = midpointR,
        isReactiveInfinity = isTargetInfinity,
        predictionTier = 0,
        estimated1RmSi = null,
        rationale = TIER_0_MESSAGE,
      )
    }

    if (baseline.isPureRepsOnly) {
      val targetReps = baseline.fallbackPureReps ?: midpointR
      return PredictedSetTarget(
        predictedAnchor = 0.0,
        predictedReactive = PredictionMath.clampRawReactiveForProfile(targetReps, profile),
        isReactiveInfinity = ReactiveScaling.isReactiveInfinity(targetReps, profile) || isTargetInfinity,
        predictionTier = baseline.tier,
        estimated1RmSi = null,
        rationale = "Tier ${baseline.tier}: reps-only baseline",
      )
    }

    val baseA1PerSide = baseline.baseA1Si!!
    val primaryMuscles = activeVersion.majorSubregionRatios.primaryMuscles()
    val fatigueFactor = intraSessionFatigue.coerceIn(config.intraSessionFatigueFloor, 1.0)
    val effortFactor = 1.0 + PredictionMath.effortOverloadFraction(effortSlider, config)
    val freshnessFactor = PredictionMath.freshnessMultiplier(primaryMuscles, muscleFreshness)
    val deloadFactor = if (deloadActive) (1.0 - config.deloadAnchorReductionFraction) else 1.0

    val adjustedA1 = baseA1PerSide * effortFactor * freshnessFactor * fatigueFactor * deloadFactor
    val targetEffectivePerSideSi = PredictionMath.anchorAtReactive(adjustedA1, baseline.ke, midpointR, profile)
    val minFloorSi = PredictionMath.minEffectiveSi(exercise, unitClass, station, bwEffKg)

    val shouldApplyFloorClamp = exercise.bodyweightFraction <= 0.0 &&
      !ReactiveScaling.bypassesRepPowerLaw(profile) &&
      minFloorSi > targetEffectivePerSideSi &&
      minFloorSi > 0.0

    return if (shouldApplyFloorClamp) {
      val impliedBlocks = PredictionMath.impliedReactive(adjustedA1, baseline.ke, minFloorSi)
      val boundedBlocks = impliedBlocks.coerceIn(
        PredictionMath.MIN_REACTIVE.toDouble(),
        PredictionMath.MAX_REACTIVE.toDouble(),
      )
      val boundedRawR = ReactiveScaling.blocksToRaw(boundedBlocks, profile)
      PredictedSetTarget(
        predictedAnchor = 0.0,
        predictedReactive = boundedRawR,
        isReactiveInfinity = impliedBlocks > PredictionMath.MAX_REACTIVE || isTargetInfinity,
        predictionTier = baseline.tier,
        estimated1RmSi = baseA1PerSide,
        rationale = buildRationale(baseline, deloadActive, isFloorClamped = true),
      )
    } else {
      val roundedAnchor = PredictionMath.effectiveSiToStationAnchor(
        targetPerSideEffectiveSi = targetEffectivePerSideSi,
        unitClass = unitClass,
        station = station,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      )
      if (!ReactiveScaling.bypassesRepPowerLaw(profile) && station.incrementStep > 0.0) {
        val roundedPerSideSi = PredictionMath.rawAnchorToEffectiveSi(
          rawAnchor = roundedAnchor,
          unitClass = unitClass,
          station = station,
          bodyweightFraction = exercise.bodyweightFraction,
          bwEffKg = bwEffKg,
        ).perSideEffectiveLoadSi
        if (roundedPerSideSi > 0.0) {
          val impliedBlocks = PredictionMath.impliedReactive(adjustedA1, baseline.ke, roundedPerSideSi)
          if (impliedBlocks.isFinite()) {
            val effectiveMin = PredictionMath.clampRawReactiveForProfile(targetReactiveMin, profile)
            val effectiveMax = PredictionMath.clampRawReactiveForProfile(targetReactiveMax, profile)
              .coerceAtLeast(effectiveMin)
            val impliedRawR = ReactiveScaling.blocksToRaw(impliedBlocks, profile)
            if (impliedRawR !in effectiveMin..effectiveMax) {
              val allowNeg = exercise.bodyweightFraction > 0.0
              val dir = if (impliedRawR > effectiveMax) 1 else -1
              var prevAnchor = roundedAnchor
              for (step in 1..MAX_INCREMENT_SEARCH_STEPS) {
                val candAnchor = PredictionMath.roundToIncrement(
                  value = roundedAnchor + dir * step * station.incrementStep,
                  incrementStep = station.incrementStep,
                  allowNegative = allowNeg,
                )
                if ((!allowNeg && candAnchor < 0.0) || candAnchor == prevAnchor) break
                prevAnchor = candAnchor
                val candSi = PredictionMath.rawAnchorToEffectiveSi(
                  rawAnchor = candAnchor,
                  unitClass = unitClass,
                  station = station,
                  bodyweightFraction = exercise.bodyweightFraction,
                  bwEffKg = bwEffKg,
                ).perSideEffectiveLoadSi
                if (candSi <= 0.0) break
                val candBlocks = PredictionMath.impliedReactive(adjustedA1, baseline.ke, candSi)
                if (!candBlocks.isFinite()) break
                val candRawR = ReactiveScaling.blocksToRaw(candBlocks, profile)
                if (candRawR in effectiveMin..effectiveMax) {
                  return PredictedSetTarget(
                    predictedAnchor = candAnchor,
                    predictedReactive = PredictionMath.clampRawReactiveForProfile(candRawR, profile),
                    isReactiveInfinity = ReactiveScaling.isReactiveInfinity(candRawR, profile) || isTargetInfinity,
                    predictionTier = baseline.tier,
                    estimated1RmSi = baseA1PerSide,
                    rationale = buildRationale(baseline, deloadActive, isFloorClamped = false),
                  )
                }
                if ((dir > 0 && candRawR < effectiveMin) || (dir < 0 && candRawR > effectiveMax)) break
              }
            }
            val solvedRawR = PredictionMath.clampRawReactiveForProfile(impliedRawR, profile)
            val solvedInfinity = ReactiveScaling.isReactiveInfinity(impliedRawR, profile) || isTargetInfinity
            return PredictedSetTarget(
              predictedAnchor = roundedAnchor,
              predictedReactive = solvedRawR,
              isReactiveInfinity = solvedInfinity,
              predictionTier = baseline.tier,
              estimated1RmSi = baseA1PerSide,
              rationale = buildRationale(baseline, deloadActive, isFloorClamped = false),
            )
          }
        }
      }
      PredictedSetTarget(
        predictedAnchor = roundedAnchor,
        predictedReactive = midpointR,
        isReactiveInfinity = isTargetInfinity,
        predictionTier = baseline.tier,
        estimated1RmSi = baseA1PerSide,
        rationale = buildRationale(baseline, deloadActive, isFloorClamped = false),
      )
    }
  }

  private fun buildRationale(
    baseline: BaselineEstimate,
    deloadActive: Boolean,
    isFloorClamped: Boolean,
  ): String {
    val base = when (baseline.tier) {
      1 -> "Tier 1: direct recent history"
      2 -> "Tier 2: MSI × s_em (${baseline.limitingMuscle?.name ?: "primary"})"
      else -> TIER_0_MESSAGE
    }
    val suffix = buildString {
      if (deloadActive) append(" · Deload −10%")
      if (isFloorClamped) append(" · Bodyweight/min floor")
    }
    return base + suffix
  }

  companion object {
    const val TIER_0_MESSAGE: String = "No baseline yet — log Set 1 to calibrate"
    private const val MAX_INCREMENT_SEARCH_STEPS: Int = 20
  }
}
