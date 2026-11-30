package me.fru1t.gitgood.engine.xp.bucketa

import kotlin.math.exp
import kotlin.math.ln
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Computes the single-pass Session Workout Capacity XP scaling curve `M_cap(r)` (`v1 XP_ECONOMY.md` §1).
 *
 * `r = sessionSystemicLoad / expectedSystemicBaseline`. For `r > 1.50`, work up to `1.50` retains
 * `1.00×` while excess work above `1.50` is integrated under the marginal rate
 * `max(floor, base * exp(-rate * (x - 1.50)))`, guaranteeing `r * M_cap(r)` is continuous and
 * strictly monotonically increasing for all `r > 0`.
 */
object MCapCalculator {

  /**
   * Returns the effective `M_cap(r)` multiplier in `[0.25, 1.00]` to apply in a single pass onto
   * `(Base Working Set XP + Exercise Outcome Bonuses)`.
   */
  fun computeFactor(
    capacityRatioR: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    if (!capacityRatioR.isFinite() || capacityRatioR <= 0.0) {
      return config.mCapLowFloor
    }
    if (capacityRatioR < config.mCapLowRatio) {
      return config.mCapLowFloor
    }
    if (capacityRatioR < config.mCapFullMinRatio) {
      val span = config.mCapFullMinRatio - config.mCapLowRatio
      val t = if (span > 0.0) (capacityRatioR - config.mCapLowRatio) / span else 1.0
      return config.mCapLowFloor + (1.0 - config.mCapLowFloor) * t
    }
    if (capacityRatioR <= config.mCapFullMaxRatio) {
      return 1.0
    }
    return computeOvertrainingFactor(capacityRatioR, config)
  }

  /**
   * Returns `r * M_cap(r)`, representing total effective capacity-scaled work units.
   * Strictly monotonically increasing for all `r > 0`.
   */
  fun computeScaledEffectiveWork(
    capacityRatioR: Double,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    if (!capacityRatioR.isFinite() || capacityRatioR <= 0.0) return 0.0
    return capacityRatioR * computeFactor(capacityRatioR, config)
  }

  /**
   * Computes day-level `r` across all finalized segments on a `localDate` (`ADR-004`, `PRD.md` §4).
   * Distinct Workout Templates sum their expected systemic baselines (or take `max` if the same
   * template is repeated); non-template segments fall back to their `max` daily baseline.
   */
  fun computeDayCapacityRatio(segments: List<DaySegmentXpInput>): Double {
    if (segments.isEmpty()) return 0.0
    val totalSystemicLoad = segments.sumOf { it.systemicLoad.coerceAtLeast(0.0) }
    if (totalSystemicLoad <= 0.0) return 0.0

    val templateBaselines = mutableMapOf<String, Double>()
    var nonTemplateBaseline = 0.0
    for (segmentInput in segments) {
      val expected = segmentInput.expectedSystemicLoad ?: continue
      if (!expected.isFinite() || expected <= 0.0) continue
      val templateId = segmentInput.segment.workoutTemplateId
      if (templateId != null) {
        val prev = templateBaselines[templateId] ?: 0.0
        if (expected > prev) templateBaselines[templateId] = expected
      } else if (expected > nonTemplateBaseline) {
        nonTemplateBaseline = expected
      }
    }

    val totalExpectedBaseline = templateBaselines.values.sum() + nonTemplateBaseline
    return if (totalExpectedBaseline > 0.0) totalSystemicLoad / totalExpectedBaseline else 1.0
  }

  private fun computeOvertrainingFactor(
    r: Double,
    config: XpEconomyConfig,
  ): Double {
    val maxFull = config.mCapFullMaxRatio
    val excess = r - maxFull
    val base = config.mCapOvertrainingTaperBase
    val floor = config.mCapOvertrainingFloor
    val rate = config.mCapOvertrainingDecayRate

    val excessIntegral = if (base <= floor || rate <= 0.0) {
      excess * maxOf(floor, base)
    } else {
      val crossoverExcess = ln(base / floor) / rate
      if (excess <= crossoverExcess) {
        (base / rate) * (1.0 - exp(-rate * excess))
      } else {
        val preCrossoverIntegral = (base - floor) / rate
        preCrossoverIntegral + floor * (excess - crossoverExcess)
      }
    }
    return (maxFull + excessIntegral) / r
  }
}
