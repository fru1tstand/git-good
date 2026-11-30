package me.fru1t.gitgood.engine.xp.bucketa

import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Result of Bucket A multiplier stacking (`v1 XP_ECONOMY.md` §5).
 * Bonuses sum additively (`1.0 + wellRoundedBonus + overloadMomentumBonus`) and cap at `1.20×`.
 */
data class MultiplierBreakdown(
  val wellRoundedBonus: Double,
  val overloadMomentumBonus: Double,
  val combinedMultiplier: Double,
)

/**
 * Pure calculator for Bucket A multiplier stacking (`Well-Rounded` + `Overload Momentum`).
 * Multipliers apply exclusively to Bucket A (Effort XP), never to Bucket B nominal bonuses.
 */
object MultiplierCalculator {

  /**
   * Computes the Well-Rounded bonus (`+0.05` to `+0.15`) from 9-muscle capacities and injured flags.
   * Active only when all non-injured [MajorMuscleGroup]s meet `C_m >= 0.15` and
   * `lowest / median > 0.40`, scaling linearly up to `+0.15` at `0.75+`.
   */
  fun computeWellRoundedBonus(
    capacities: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    val activeGroups = MajorMuscleGroup.entries.filter { it !in injuredMuscles }
    if (activeGroups.isEmpty()) return 0.0

    val values = activeGroups.map { (capacities[it] ?: 0.0).coerceAtLeast(0.0) }.sorted()
    val lowest = values.first()
    if (lowest < config.activeMuscleCapacityThreshold) return 0.0

    val median = computeMedian(values)
    if (median <= 0.0) return 0.0

    val ratio = lowest / median
    return computeWellRoundedBonusFromRatio(
      activeMuscleRatio = ratio,
      allNonInjuredMusclesActive = true,
      config = config,
    )
  }

  /**
   * Computes the Well-Rounded bonus (`+0.05` to `+0.15`) from a pre-evaluated `lowest / median`
   * [activeMuscleRatio] when [allNonInjuredMusclesActive] holds.
   */
  fun computeWellRoundedBonusFromRatio(
    activeMuscleRatio: Double,
    allNonInjuredMusclesActive: Boolean = true,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double {
    if (!allNonInjuredMusclesActive) return 0.0
    if (!activeMuscleRatio.isFinite() || activeMuscleRatio <= config.wellRoundedMinRatioThreshold) {
      return 0.0
    }
    val span = config.wellRoundedMaxRatioThreshold - config.wellRoundedMinRatioThreshold
    val t = if (span > 0.0) {
      ((activeMuscleRatio - config.wellRoundedMinRatioThreshold) / span).coerceIn(0.0, 1.0)
    } else {
      1.0
    }
    val minBonus = (config.wellRoundedMinMultiplier - 1.0).coerceAtLeast(0.0)
    val maxBonus = (config.wellRoundedMaxMultiplier - 1.0).coerceAtLeast(minBonus)
    return minBonus + (maxBonus - minBonus) * t
  }

  /**
   * Computes Overload Momentum (`+0.05` when `consecutiveOverloadCommits >= 2`).
   */
  fun computeOverloadMomentumBonus(
    consecutiveOverloadCommits: Int,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Double =
    if (consecutiveOverloadCommits >= config.overloadMomentumConsecutiveCommits) {
      config.overloadMomentumBonus
    } else {
      0.0
    }

  /** Evaluates full stacked [MultiplierBreakdown] directly from muscle capacities. */
  fun computeFromCapacities(
    capacities: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup> = emptySet(),
    consecutiveOverloadCommits: Int = 0,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): MultiplierBreakdown {
    val wellRounded = computeWellRoundedBonus(capacities, injuredMuscles, config)
    val overload = computeOverloadMomentumBonus(consecutiveOverloadCommits, config)
    return stack(wellRounded, overload, config)
  }

  /** Evaluates full stacked [MultiplierBreakdown] from contract [MultiplierInputs]. */
  fun computeFromInputs(
    inputs: MultiplierInputs,
    allNonInjuredMusclesActive: Boolean = true,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): MultiplierBreakdown {
    val wellRounded = computeWellRoundedBonusFromRatio(
      activeMuscleRatio = inputs.activeMuscleRatio,
      allNonInjuredMusclesActive = allNonInjuredMusclesActive,
      config = config,
    )
    val overload = computeOverloadMomentumBonus(inputs.consecutiveOverloadCommits, config)
    return stack(wellRounded, overload, config)
  }

  private fun stack(
    wellRoundedBonus: Double,
    overloadMomentumBonus: Double,
    config: XpEconomyConfig,
  ): MultiplierBreakdown {
    val combined = minOf(config.maxCombinedMultiplier, 1.0 + wellRoundedBonus + overloadMomentumBonus)
    return MultiplierBreakdown(
      wellRoundedBonus = wellRoundedBonus,
      overloadMomentumBonus = overloadMomentumBonus,
      combinedMultiplier = combined,
    )
  }

  private fun computeMedian(sortedValues: List<Double>): Double {
    val size = sortedValues.size
    val mid = size / 2
    return if (size % 2 == 1) {
      sortedValues[mid]
    } else {
      (sortedValues[mid - 1] + sortedValues[mid]) / 2.0
    }
  }
}
