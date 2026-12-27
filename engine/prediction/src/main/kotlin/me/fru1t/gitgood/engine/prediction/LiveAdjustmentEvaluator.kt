package me.fru1t.gitgood.engine.prediction

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveScaling
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Live Adjustment Layer (`PRD.md` §2.4): evaluates completed **Working** sets
 * (ignoring Warmups and Finishers) and returns non-destructive 1-tap adjustment chips
 * for remaining planned sets when reactive output diverges by `>= 2` units.
 */
internal class LiveAdjustmentEvaluator(
  private val config: XpEconomyConfig = XpEconomyConfig.Default,
) {
  fun evaluateLiveAdjustment(
    completedWorkingSet: DraftSet,
    remainingPlannedSets: List<DraftSet>,
    exercise: Exercise,
    activeVersion: ExerciseVersion,
    exerciseCalibration: ExerciseCalibration?,
    effortSlider: Int,
    bwEffKg: Double?,
  ): Map<String, LiveAdjustmentChip> {
    if (!completedWorkingSet.isCompleted) return emptyMap()
    if (completedWorkingSet.attributes.warmup || completedWorkingSet.attributes.finisher) return emptyMap()

    val plannedR = completedWorkingSet.plannedReactive ?: return emptyMap()
    val actualR = completedWorkingSet.actualReactive ?: return emptyMap()
    if (plannedR <= 0 || actualR < 0) return emptyMap()

    val deltaR = actualR - plannedR
    if (abs(deltaR) < MIN_REACTIVE_DIVERGENCE) return emptyMap()

    val eligibleRemaining = remainingPlannedSets.filter {
      !it.isCompleted &&
        !it.attributes.warmup &&
        !it.attributes.finisher &&
        it.id != completedWorkingSet.id
    }
    if (eligibleRemaining.isEmpty()) return emptyMap()

    val profile = activeVersion.measurementProfile
    val unitClass = profile.anchorUnitClass
    val ke = PredictionMath.safeDecayExponent(exerciseCalibration?.ke ?: PredictionMath.DEFAULT_DECAY_KE)
    val completedAnchor = completedWorkingSet.actualAnchor ?: completedWorkingSet.plannedAnchor ?: 0.0
    val completedEffectivePerSideSi = PredictionMath.rawAnchorToEffectiveSi(
      rawAnchor = completedAnchor,
      unitClass = unitClass,
      station = completedWorkingSet.stationSnapshot,
      bodyweightFraction = exercise.bodyweightFraction,
      bwEffKg = bwEffKg,
    ).perSideEffectiveLoadSi

    val effortBump = 1.0 + PredictionMath.effortOverloadFraction(effortSlider, config) * 0.25
    val impliedA1Si = computeImpliedPerSideA1(
      actualR = actualR,
      completedEffectivePerSideSi = completedEffectivePerSideSi,
      ke = ke,
      profile = profile,
    )

    val unitLabel = if (ReactiveScaling.bypassesRepPowerLaw(profile) ||
      profile.reactiveDimension != me.fru1t.gitgood.core.model.ReactiveDimension.REPS
    ) {
      "units"
    } else {
      "reps"
    }
    val reason = if (deltaR > 0) {
      "Surplus +$deltaR $unitLabel on Set ${completedWorkingSet.sequenceIndex + 1} — increase target"
    } else {
      "Shortfall $deltaR $unitLabel on Set ${completedWorkingSet.sequenceIndex + 1} — adjust target"
    }

    val result = LinkedHashMap<String, LiveAdjustmentChip>(eligibleRemaining.size)
    for (rem in eligibleRemaining) {
      val remPlannedR = PredictionMath.clampRawReactiveForProfile(
        rem.plannedReactive ?: plannedR,
        profile,
      )
      val remPlannedAnchor = rem.plannedAnchor ?: completedAnchor

      val (suggestedAnchor, suggestedReactive) = computeAdjustedTarget(
        actualR = actualR,
        deltaR = deltaR,
        rem = rem,
        remPlannedR = remPlannedR,
        remPlannedAnchor = remPlannedAnchor,
        impliedA1Si = impliedA1Si,
        ke = ke,
        effortBump = effortBump,
        exercise = exercise,
        profile = profile,
        bwEffKg = bwEffKg,
      )

      result[rem.id] = LiveAdjustmentChip(
        targetSetId = rem.id,
        suggestedAnchor = suggestedAnchor,
        suggestedReactive = suggestedReactive,
        reason = reason,
      )
    }
    return result
  }

  private fun computeImpliedPerSideA1(
    actualR: Int,
    completedEffectivePerSideSi: Double,
    ke: Double,
    profile: MeasurementProfile,
  ): Double {
    if (actualR <= 0 || completedEffectivePerSideSi <= 0.0) return 0.0
    if (ReactiveScaling.bypassesRepPowerLaw(profile)) return completedEffectivePerSideSi
    val blocks = ReactiveScaling.effectiveReactiveBlocks(actualR, profile)
      ?.coerceIn(PredictionMath.MIN_REACTIVE.toDouble(), PredictionMath.MAX_REACTIVE.toDouble())
      ?: PredictionMath.MIN_REACTIVE.toDouble()
    return completedEffectivePerSideSi * blocks.pow(ke)
  }

  private fun computeAdjustedTarget(
    actualR: Int,
    deltaR: Int,
    rem: DraftSet,
    remPlannedR: Int,
    remPlannedAnchor: Double,
    impliedA1Si: Double,
    ke: Double,
    effortBump: Double,
    exercise: Exercise,
    profile: MeasurementProfile,
    bwEffKg: Double?,
  ): Pair<Double, Int> {
    val unitClass = profile.anchorUnitClass
    if (actualR == 0) {
      val remPerSideSi = PredictionMath.rawAnchorToEffectiveSi(
        rawAnchor = remPlannedAnchor,
        unitClass = unitClass,
        station = rem.stationSnapshot,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      ).perSideEffectiveLoadSi
      val dialedBack = PredictionMath.effectiveSiToStationAnchor(
        targetPerSideEffectiveSi = remPerSideSi * ZERO_REP_REDUCTION_FACTOR,
        unitClass = unitClass,
        station = rem.stationSnapshot,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      )
      return dialedBack to remPlannedR
    }

    if (impliedA1Si > 0.0 && (remPlannedAnchor > 0.0 || exercise.bodyweightFraction > 0.0)) {
      val targetEffectivePerSideSi = PredictionMath.anchorAtReactive(impliedA1Si, ke, remPlannedR, profile) *
        if (deltaR > 0) effortBump else 1.0
      var anchor = PredictionMath.effectiveSiToStationAnchor(
        targetPerSideEffectiveSi = targetEffectivePerSideSi,
        unitClass = unitClass,
        station = rem.stationSnapshot,
        bodyweightFraction = exercise.bodyweightFraction,
        bwEffKg = bwEffKg,
      )
      var reactive = remPlannedR
      if (anchor == remPlannedAnchor) {
        val step = rem.stationSnapshot.incrementStep
        if (step > 0.0) {
          val raw = anchor + sign(deltaR.toDouble()) * step
          anchor = if (exercise.bodyweightFraction > 0.0) raw else max(0.0, raw)
        } else {
          reactive = PredictionMath.clampRawReactiveForProfile(remPlannedR + deltaR / 2, profile)
        }
      }
      return anchor to reactive
    }

    val adjustedReactive = PredictionMath.clampRawReactiveForProfile(remPlannedR + deltaR / 2, profile)
    return remPlannedAnchor to adjustedReactive
  }

  private companion object {
    const val MIN_REACTIVE_DIVERGENCE: Int = 2
    const val ZERO_REP_REDUCTION_FACTOR: Double = 0.90
  }
}
