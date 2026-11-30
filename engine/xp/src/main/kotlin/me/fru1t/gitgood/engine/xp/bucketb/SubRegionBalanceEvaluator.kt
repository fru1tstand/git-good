package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Per-muscle hysteresis state for the Sub-Region Balance Bonus (`v1 XP_ECONOMY.md` §7 #11).
 * Prevents week-to-week sub-region oscillation from farming `+30 XP`.
 */
@Serializable
data class SubRegionWatermarkState(
  val watermarkL1: Double? = null,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val lastBonusLocalDate: LocalDate? = null,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val driftAboveThresholdSinceDate: LocalDate? = null,
)

/** Outcome of evaluating one muscle's Sub-Region L1 improvement against hysteresis & cooldown. */
@Serializable
data class SubRegionBalanceEvalResult(
  val bonusAwardedXp: Int,
  val qualified: Boolean,
  val updatedState: SubRegionWatermarkState,
)

/**
 * Pure evaluator for the Sub-Region Balance Bonus (`+30 XP` per muscle, max `1x`/muscle/`7d`).
 */
object SubRegionBalanceEvaluator {

  /**
   * Evaluates whether improving sub-region L1 error from [l1Before] to [l1After] on [evalDate]
   * qualifies for the Sub-Region Balance Bonus under watermark hysteresis and 7-day cooldown.
   *
   * Requires:
   * - `l1After <= l1Before - 0.02`
   * - `l1After < effectiveWatermark` (where watermark resets upward only after `>= 7d` of
   *   `>= +0.05` upward drift)
   * - At least `7` days since [SubRegionWatermarkState.lastBonusLocalDate]
   */
  fun evaluateSubRegionBalance(
    evalDate: LocalDate,
    l1Before: Double,
    l1After: Double,
    priorState: SubRegionWatermarkState,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): SubRegionBalanceEvalResult {
    val baselineWatermark = priorState.watermarkL1 ?: l1Before
    var effectiveWatermark = baselineWatermark
    var nextDriftStart = priorState.driftAboveThresholdSinceDate

    val driftedUpward =
      l1Before >= baselineWatermark + config.subRegionWatermarkUpwardDriftThreshold - EPSILON
    if (driftedUpward) {
      if (nextDriftStart == null) {
        nextDriftStart = evalDate
      } else {
        val driftDays = ChronoUnit.DAYS.between(nextDriftStart, evalDate).toInt()
        if (driftDays >= config.subRegionWatermarkResetDays) {
          effectiveWatermark = l1Before
          nextDriftStart = null
        }
      }
    } else {
      nextDriftStart = null
    }

    val cooldownMet = priorState.lastBonusLocalDate == null ||
      ChronoUnit.DAYS.between(priorState.lastBonusLocalDate, evalDate).toInt() >=
      config.subRegionBalanceCooldownDays
    val improvedEnough = l1After <= l1Before - config.subRegionL1ImprovementMinDelta + EPSILON
    val belowWatermark = l1After < effectiveWatermark - EPSILON

    if (cooldownMet && improvedEnough && belowWatermark) {
      return SubRegionBalanceEvalResult(
        bonusAwardedXp = config.subRegionBalanceXp,
        qualified = true,
        updatedState = SubRegionWatermarkState(
          watermarkL1 = l1After,
          lastBonusLocalDate = evalDate,
          driftAboveThresholdSinceDate = null,
        ),
      )
    }

    val updatedDriftStartAfterCheck = when {
      nextDriftStart != null -> nextDriftStart
      l1After >= effectiveWatermark + config.subRegionWatermarkUpwardDriftThreshold - EPSILON ->
        evalDate
      else -> null
    }

    return SubRegionBalanceEvalResult(
      bonusAwardedXp = 0,
      qualified = false,
      updatedState = SubRegionWatermarkState(
        watermarkL1 = effectiveWatermark,
        lastBonusLocalDate = priorState.lastBonusLocalDate,
        driftAboveThresholdSinceDate = updatedDriftStartAfterCheck,
      ),
    )
  }

  /** Awards `+30 XP` per qualifying muscle on a finalized workout day. */
  fun computeSubRegionBalanceBonusXp(
    qualifyingMuscles: Set<MajorMuscleGroup>,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = qualifyingMuscles.size * config.subRegionBalanceXp

  private const val EPSILON = 1e-9
}
