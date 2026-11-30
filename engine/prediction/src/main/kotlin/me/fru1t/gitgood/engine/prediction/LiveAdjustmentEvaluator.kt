package me.fru1t.gitgood.engine.prediction

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sign
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseVersion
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
    activeVersion: ExerciseVersion,
    exerciseCalibration: ExerciseCalibration?,
    effortSlider: Int,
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

    val unitClass = activeVersion.measurementProfile.anchorUnitClass
    val ke = PredictionMath.safeDecayExponent(exerciseCalibration?.ke ?: PredictionMath.DEFAULT_DECAY_KE)
    val completedAnchor = completedWorkingSet.actualAnchor ?: completedWorkingSet.plannedAnchor ?: 0.0
    val completedEffectiveSi = PredictionMath.rawAnchorToEffectiveSi(
      rawAnchor = completedAnchor,
      unitClass = unitClass,
      station = completedWorkingSet.stationSnapshot,
      isBodyweightRelative = false,
      bwEffKg = null,
    )

    val effortBump = 1.0 + PredictionMath.effortOverloadFraction(effortSlider, config) * 0.25
    val impliedA1Si = if (actualR > 0 && completedEffectiveSi > 0.0) {
      val boundedActualR = actualR.coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE).toDouble()
      completedEffectiveSi * boundedActualR.pow(ke)
    } else {
      0.0
    }

    val reason = if (deltaR > 0) {
      "Surplus +$deltaR reps on Set ${completedWorkingSet.sequenceIndex + 1} — increase target"
    } else {
      "Shortfall $deltaR reps on Set ${completedWorkingSet.sequenceIndex + 1} — adjust target"
    }

    val result = LinkedHashMap<String, LiveAdjustmentChip>(eligibleRemaining.size)
    for (rem in eligibleRemaining) {
      val remPlannedR = (rem.plannedReactive ?: plannedR)
        .coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE)
      val remPlannedAnchor = rem.plannedAnchor ?: completedAnchor

      val (suggestedAnchor, suggestedReactive) = if (actualR == 0) {
        val dialedBack = PredictionMath.roundToIncrement(
          value = max(0.0, remPlannedAnchor * ZERO_REP_REDUCTION_FACTOR),
          incrementStep = rem.stationSnapshot.incrementStep,
        )
        dialedBack to remPlannedR
      } else if (impliedA1Si > 0.0 && remPlannedAnchor > 0.0) {
        val targetEffectiveSi = PredictionMath.anchorAtReactive(impliedA1Si, ke, remPlannedR) *
          if (deltaR > 0) effortBump else 1.0
        var anchor = PredictionMath.effectiveSiToStationAnchor(
          targetEffectiveSi = targetEffectiveSi,
          unitClass = unitClass,
          station = rem.stationSnapshot,
          isBodyweightRelative = false,
          bwEffKg = null,
        )
        var reps = remPlannedR
        if (anchor == remPlannedAnchor) {
          val step = rem.stationSnapshot.incrementStep
          if (step > 0.0) {
            anchor = max(0.0, anchor + sign(deltaR.toDouble()) * step)
          } else {
            reps = (remPlannedR + deltaR / 2).coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE)
          }
        }
        anchor to reps
      } else {
        val adjustedReps = (remPlannedR + deltaR / 2)
          .coerceIn(PredictionMath.MIN_REACTIVE, PredictionMath.MAX_REACTIVE)
        remPlannedAnchor to adjustedReps
      }

      result[rem.id] = LiveAdjustmentChip(
        targetSetId = rem.id,
        suggestedAnchor = suggestedAnchor,
        suggestedReactive = suggestedReactive,
        reason = reason,
      )
    }
    return result
  }

  private companion object {
    const val MIN_REACTIVE_DIVERGENCE: Int = 2
    const val ZERO_REP_REDUCTION_FACTOR: Double = 0.90
  }
}
