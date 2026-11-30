package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.max
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Result of evaluating Capacity High eligibility and Cold-Start / Layoff dampeners. */
data class CapacityHighEvaluation(
  val isCapacityHigh: Boolean,
  val coldStartDampener: Double,
  val layoffDampener: Double,
  val combinedDampener: Double,
)

internal object CapacityEvaluators {

  private const val THRESHOLD_EPSILON = 1e-9

  fun computeIntraSessionFatiguePhi(
    priorMuscleStimulus: Double,
    config: XpEconomyConfig,
  ): Double = max(
    config.intraSessionFatigueFloor,
    1.0 - config.intraSessionFatigueStep * priorMuscleStimulus.coerceAtLeast(0.0),
  )

  fun effectiveFatigueContribution(
    set: CommitSet,
    setStimulus: Double,
    config: XpEconomyConfig,
  ): Double = when {
    set.attributes.warmup -> 0.0
    set.attributes.dropSet -> setStimulus * config.dropSetFatigueMultiplier
    else -> setStimulus
  }

  fun evaluateCapacityHigh(
    sessionLoad: Double,
    prior90dMaxLoad: Double?,
    qualifyingSessionCountBeforeCommit: Int,
    layoffReentryStartDate: LocalDate?,
    commitLocalDate: LocalDate,
    config: XpEconomyConfig,
  ): CapacityHighEvaluation {
    val isHigh = sessionLoad > 0.0 &&
      prior90dMaxLoad != null &&
      prior90dMaxLoad > 0.0 &&
      sessionLoad >= prior90dMaxLoad * (1.0 + config.capacityHighMinMargin) - THRESHOLD_EPSILON

    val coldStartDampener = if (qualifyingSessionCountBeforeCommit >= config.coldStartSessionThreshold) {
      1.0
    } else {
      qualifyingSessionCountBeforeCommit.coerceAtLeast(0).toDouble() / config.coldStartSessionThreshold
    }

    val layoffDampener = if (layoffReentryStartDate == null) {
      1.0
    } else {
      val daysInRamp = ChronoUnit.DAYS.between(layoffReentryStartDate, commitLocalDate).toInt() + 1
      if (daysInRamp < 1 || daysInRamp > config.layoffRampDays) {
        1.0
      } else {
        daysInRamp.toDouble() / config.layoffRampDays
      }
    }

    return CapacityHighEvaluation(
      isCapacityHigh = isHigh,
      coldStartDampener = coldStartDampener,
      layoffDampener = layoffDampener,
      combinedDampener = coldStartDampener * layoffDampener,
    )
  }

  fun evaluateTemplateCompletion(
    hasTemplate: Boolean,
    targetedMuscles: Set<MajorMuscleGroup>,
    sessionMuscleLoads: Map<MajorMuscleGroup, Double>,
    expectedMuscleLoads: Map<MajorMuscleGroup, Double>,
    isDeloadActive: Boolean,
    injuredMuscles: Set<MajorMuscleGroup>,
    config: XpEconomyConfig,
  ): TemplateCompletionStatus {
    if (!hasTemplate) return TemplateCompletionStatus.NOT_APPLICABLE
    if (sessionMuscleLoads.values.sum() <= 0.0) return TemplateCompletionStatus.INCOMPLETE

    val eligibleTargets = targetedMuscles - injuredMuscles
    if (eligibleTargets.isEmpty()) return TemplateCompletionStatus.COMPLETE

    val threshold = if (isDeloadActive) {
      config.templateCompletionThresholdDeload
    } else {
      config.templateCompletionThresholdNormal
    }

    val allMet = eligibleTargets.all { muscle ->
      val actual = sessionMuscleLoads[muscle] ?: 0.0
      val expected = expectedMuscleLoads[muscle]
      if (expected == null || expected <= 0.0) {
        actual > 0.0
      } else {
        actual >= expected * threshold - THRESHOLD_EPSILON
      }
    }
    return if (allMet) TemplateCompletionStatus.COMPLETE else TemplateCompletionStatus.INCOMPLETE
  }
}
