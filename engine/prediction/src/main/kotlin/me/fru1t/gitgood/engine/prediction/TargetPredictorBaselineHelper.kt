package me.fru1t.gitgood.engine.prediction

import kotlin.math.abs
import kotlin.math.pow
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.ReactiveScaling

/**
 * Resolves Tier 0/1/2 per-side baseline capacities (`A_{1,e}`) from direct exercise history or
 * `MSI_m * s_{e,m}` within compatible `AnchorUnitClass`.
 */
internal object TargetPredictorBaselineHelper {
  private const val SESSION_GROUP_WINDOW_MS: Long = 4L * 3_600_000L
  private const val MAX_RECENT_SESSIONS: Int = 3

  internal data class BaselineEstimate(
    val tier: Int,
    val baseA1Si: Double?,
    val ke: Double,
    val limitingMuscle: MajorMuscleGroup?,
    val isPureRepsOnly: Boolean = false,
    val fallbackPureReps: Int? = null,
  )

  fun resolveBaseline(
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
    val profile = activeVersion.measurementProfile
    val unitClass = profile.anchorUnitClass

    val matchingWorking = history.filter {
      it.pinnedTupleKey == pinnedTupleKey && it.attributes.isWorkingSet && it.rawReactive > 0
    }
    val preferredWorking = matchingWorking.filter {
      it.attributes.isEligibleForTopSetCalibration &&
        !ReactiveScaling.isReactiveInfinity(it.rawReactive, profile)
    }.ifEmpty {
      matchingWorking.filter { !ReactiveScaling.isReactiveInfinity(it.rawReactive, profile) }
    }.ifEmpty {
      matchingWorking
    }

    if (preferredWorking.isNotEmpty()) {
      val sessionBests = computeRecentSessionBestA1s(
        sets = preferredWorking,
        exercise = exercise,
        profile = profile,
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
        it.exerciseId == exercise.uuid &&
          it.pinnedTupleKey == pinnedTupleKey &&
          it.muscleId == muscle &&
          it.sem > 0.0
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
    profile: MeasurementProfile,
    ke: Double,
    bwEffKg: Double?,
  ): List<Double> {
    val unitClass = profile.anchorUnitClass
    val sortedDesc = sets.sortedByDescending { it.completedAtUtc }
    val sessionMaxes = mutableListOf<Double>()
    var lastSessionAnchorUtc: Long? = null
    var currentSessionMax = 0.0

    for (set in sortedDesc) {
      val perSideSi = resolveHistoryAnchorPerSideSi(set, exercise, unitClass, bwEffKg)
      if (perSideSi <= 0.0) continue

      val impliedA1 = if (ReactiveScaling.bypassesRepPowerLaw(profile)) {
        perSideSi
      } else {
        val blocks = ReactiveScaling.effectiveReactiveBlocks(set.rawReactive, profile)
          ?.coerceIn(PredictionMath.MIN_REACTIVE.toDouble(), PredictionMath.MAX_REACTIVE.toDouble())
          ?: PredictionMath.MIN_REACTIVE.toDouble()
        perSideSi * blocks.pow(ke)
      }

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

  private fun resolveHistoryAnchorPerSideSi(
    set: CommitSet,
    exercise: Exercise,
    unitClass: AnchorUnitClass,
    bwEffKg: Double?,
  ): Double = if (unitClass == AnchorUnitClass.MASS_KG) {
    when {
      set.perSideEffectiveLoadSi > 0.0 -> set.perSideEffectiveLoadSi
      set.effectiveLoadSi > 0.0 -> EffectiveLoad.computePerSide(set.effectiveLoadSi, set.stationSnapshot.loadMode)
      else -> PredictionMath.rawAnchorToEffectiveSi(
        rawAnchor = set.rawAnchor,
        unitClass = unitClass,
        station = set.stationSnapshot,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      ).perSideEffectiveLoadSi
    }
  } else {
    if (set.rawAnchor > 0.0) set.rawAnchor else set.effectiveLoadSi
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
}
