package me.fru1t.gitgood.engine.prediction

import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.PredictedSetTarget
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Resolves Tier 0/1/2 baseline capacities and target predictions on
 * `A(R) = A_{1,e} * R^(-k_e)` strictly bounded to `R in [1, 30]`.
 */
internal class TargetPredictor(
  private val config: XpEconomyConfig = XpEconomyConfig.Default,
) {
  internal data class BaselineEstimate(
    val tier: Int,
    val baseA1Si: Double?,
    val ke: Double,
    val limitingMuscle: MajorMuscleGroup?,
    val isPureRepsOnly: Boolean = false,
    val fallbackPureReps: Int? = null,
  )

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
    val unitClass = activeVersion.measurementProfile.anchorUnitClass
    val station = stationSnapshot ?: PredictionMath.defaultStationFor(unitClass)
    val isTargetInfinity = targetReactiveMin > PredictionMath.MAX_REACTIVE
    val midpointR = ((targetReactiveMin + targetReactiveMax) / 2.0)
      .roundToInt()
      .coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE)

    val baseline = resolveBaseline(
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
        predictedReactive = targetReps.coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE),
        isReactiveInfinity = targetReps > PredictionMath.MAX_REACTIVE || isTargetInfinity,
        predictionTier = baseline.tier,
        estimated1RmSi = null,
        rationale = "Tier ${baseline.tier}: reps-only baseline",
      )
    }

    val baseA1 = baseline.baseA1Si!!
    val primaryMuscles = activeVersion.majorSubregionRatios.primaryMuscles()
    val fatigueFactor = intraSessionFatigue.coerceIn(config.intraSessionFatigueFloor, 1.0)
    val effortFactor = 1.0 + PredictionMath.effortOverloadFraction(effortSlider, config)
    val freshnessFactor = PredictionMath.freshnessMultiplier(primaryMuscles, muscleFreshness)
    val deloadFactor = if (deloadActive) (1.0 - config.deloadAnchorReductionFraction) else 1.0

    val adjustedA1 = baseA1 * effortFactor * freshnessFactor * fatigueFactor * deloadFactor
    val targetEffectiveSi = PredictionMath.anchorAtReactive(adjustedA1, baseline.ke, midpointR)
    val minFloorSi = PredictionMath.minEffectiveSi(exercise, unitClass, station, bwEffKg)

    return if (minFloorSi > targetEffectiveSi && minFloorSi > 0.0) {
      val impliedR = PredictionMath.impliedReactive(adjustedA1, baseline.ke, minFloorSi)
      val boundedR = impliedR.roundToInt().coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE)
      PredictedSetTarget(
        predictedAnchor = 0.0,
        predictedReactive = boundedR,
        isReactiveInfinity = impliedR > PredictionMath.MAX_REACTIVE || isTargetInfinity,
        predictionTier = baseline.tier,
        estimated1RmSi = baseA1,
        rationale = buildRationale(baseline, deloadActive, isFloorClamped = true),
      )
    } else {
      val anchor = PredictionMath.effectiveSiToStationAnchor(
        targetEffectiveSi = targetEffectiveSi,
        unitClass = unitClass,
        station = station,
        isBodyweightRelative = exercise.isBodyweightRelative,
        bwEffKg = bwEffKg,
      )
      PredictedSetTarget(
        predictedAnchor = anchor,
        predictedReactive = midpointR,
        isReactiveInfinity = isTargetInfinity,
        predictionTier = baseline.tier,
        estimated1RmSi = baseA1,
        rationale = buildRationale(baseline, deloadActive, isFloorClamped = false),
      )
    }
  }

  internal fun resolveBaseline(
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    pinnedTupleKey: String,
    history: List<CommitSet>,
    exerciseCalibration: ExerciseCalibration?,
    muscleScales: List<ExerciseMuscleScale>,
    muscleStrengthIndices: List<MuscleStrengthIndex>,
    bwEffKg: Double?,
  ): BaselineEstimate {
    val matchingCalib = exerciseCalibration?.takeIf {
      it.exerciseId == exercise.uuid && it.pinnedTupleKey == pinnedTupleKey
    }
    val ke = PredictionMath.safeDecayExponent(matchingCalib?.ke ?: PredictionMath.DEFAULT_DECAY_KE)
    val unitClass = activeVersion.measurementProfile.anchorUnitClass

    val matchingWorking = history.filter {
      it.pinnedTupleKey == pinnedTupleKey && it.attributes.isWorkingSet && it.rawReactive > 0
    }
    val preferredWorking = matchingWorking.filter {
      it.attributes.isEligibleForTopSetCalibration && it.rawReactive <= PredictionMath.MAX_REACTIVE
    }.ifEmpty {
      matchingWorking.filter { it.rawReactive <= PredictionMath.MAX_REACTIVE }
    }.ifEmpty {
      matchingWorking
    }

    if (preferredWorking.isNotEmpty()) {
      val sessionBests = computeRecentSessionBestA1s(
        sets = preferredWorking,
        exercise = exercise,
        unitClass = unitClass,
        ke = ke,
        bwEffKg = bwEffKg,
      )
      if (sessionBests.isNotEmpty()) {
        val weightedA1 = recencyWeightedAverage(sessionBests)
        return BaselineEstimate(tier = 1, baseA1Si = weightedA1, ke = ke, limitingMuscle = null)
      }
      if (unitClass == AnchorUnitClass.REPS_COUNT) {
        val latestReps = preferredWorking.maxByOrNull { it.completedAtUtc }?.rawReactive
        return BaselineEstimate(
          tier = 1,
          baseA1Si = null,
          ke = ke,
          limitingMuscle = null,
          isPureRepsOnly = true,
          fallbackPureReps = latestReps,
        )
      }
    }

    // Tier 2: Cross-variant MSI_m * s_{e,m} strictly within compatible anchorUnitClass
    val primaries = activeVersion.majorSubregionRatios.primaryMuscles().ifEmpty {
      activeVersion.majorSubregionRatios.majorWeights.maxByOrNull { it.value }?.key?.let(::setOf).orEmpty()
    }
    val tier2Candidates = primaries.mapNotNull { muscle ->
      val msi = muscleStrengthIndices.firstOrNull {
        it.muscleId == muscle && it.anchorUnitClass == unitClass && it.msi > 0.0
      }?.msi ?: return@mapNotNull null
      val sem = muscleScales.firstOrNull {
        it.exerciseId == exercise.uuid && it.pinnedTupleKey == pinnedTupleKey && it.muscleId == muscle && it.sem > 0.0
      }?.sem ?: return@mapNotNull null
      muscle to (msi * sem)
    }

    val limiting = tier2Candidates.minByOrNull { it.second }
    if (limiting != null) {
      return BaselineEstimate(
        tier = 2,
        baseA1Si = limiting.second,
        ke = ke,
        limitingMuscle = limiting.first,
      )
    }

    return BaselineEstimate(tier = 0, baseA1Si = null, ke = ke, limitingMuscle = null)
  }

  private fun computeRecentSessionBestA1s(
    sets: List<CommitSet>,
    exercise: Exercise,
    unitClass: AnchorUnitClass,
    ke: Double,
    bwEffKg: Double?,
  ): List<Double> {
    val sortedDesc = sets.sortedByDescending { it.completedAtUtc }
    val sessionMaxes = mutableListOf<Double>()
    var lastSessionAnchorUtc: Long? = null
    var currentSessionMax = 0.0

    for (set in sortedDesc) {
      val effectiveSi = if (set.effectiveLoadSi > 0.0) {
        set.effectiveLoadSi
      } else {
        PredictionMath.rawAnchorToEffectiveSi(
          rawAnchor = set.rawAnchor,
          unitClass = unitClass,
          station = set.stationSnapshot,
          isBodyweightRelative = exercise.isBodyweightRelative,
          bwEffKg = bwEffKg,
        )
      }
      if (effectiveSi <= 0.0) continue
      val boundedR = set.rawReactive.coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE).toDouble()
      val impliedA1 = effectiveSi * boundedR.pow(ke)

      if (lastSessionAnchorUtc == null) {
        lastSessionAnchorUtc = set.completedAtUtc
        currentSessionMax = impliedA1
      } else if (abs(lastSessionAnchorUtc - set.completedAtUtc) <= SESSION_GROUP_WINDOW_MS) {
        if (impliedA1 > currentSessionMax) currentSessionMax = impliedA1
      } else {
        sessionMaxes.add(currentSessionMax)
        if (sessionMaxes.size >= MAX_RECENT_SESSIONS) break
        lastSessionAnchorUtc = set.completedAtUtc
        currentSessionMax = impliedA1
      }
    }
    if (currentSessionMax > 0.0 && sessionMaxes.size < MAX_RECENT_SESSIONS) {
      sessionMaxes.add(currentSessionMax)
    }
    return sessionMaxes
  }

  private fun recencyWeightedAverage(sessionMaxesNewestFirst: List<Double>): Double {
    val weights = listOf(0.60, 0.25, 0.15)
    var num = 0.0
    var den = 0.0
    sessionMaxesNewestFirst.take(weights.size).forEachIndexed { index, value ->
      val w = weights[index]
      num += value * w
      den += w
    }
    return if (den > 0.0) num / den else sessionMaxesNewestFirst.first()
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
    private const val SESSION_GROUP_WINDOW_MS: Long = 4L * 3_600_000L
    private const val MAX_RECENT_SESSIONS: Int = 3
  }
}
