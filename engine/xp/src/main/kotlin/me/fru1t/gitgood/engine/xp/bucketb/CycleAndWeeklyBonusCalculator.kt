package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure calculators for Branch Cycle, Weekly Close, and Bodyweight Check-In Bucket B bonuses
 * (`XP_ECONOMY.md` §4 & §7 #6).
 */
object CycleAndWeeklyBonusCalculator {

  /** Sequential Template Bonus: `+20 XP` when completed in sequence within active Branch. */
  fun computeSequentialTemplateXp(
    completedInSequence: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = if (completedInSequence) config.sequentialTemplateBonusXp else 0

  /**
   * Branch Cycle balance score (`XP_ECONOMY.md` §7 #6):
   * `B_cycle = max(0.0, 1.0 - 0.5 * sum_m |P_m - T_m|)`, excluding [injuredMuscles]
   * and renormalizing target shares `T_m` and actual stimulus shares `P_m`.
   */
  fun computeBranchCycleBalanceScore(
    actualCycleStimulus: Map<MajorMuscleGroup, Double>,
    targetShares: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
  ): Double {
    val activeMuscles = MajorMuscleGroup.entries.filter { it !in injuredMuscles }
    if (activeMuscles.isEmpty()) return 0.0

    val rawActualSum = activeMuscles.sumOf { (actualCycleStimulus[it] ?: 0.0).coerceAtLeast(0.0) }
    if (rawActualSum <= 0.0) return 0.0

    val rawTargetSum = activeMuscles.sumOf {
      (targetShares[it] ?: it.defaultNonagonShare).coerceAtLeast(0.0)
    }
    val l1 = activeMuscles.sumOf { muscle ->
      val p = (actualCycleStimulus[muscle] ?: 0.0).coerceAtLeast(0.0) / rawActualSum
      val t = if (rawTargetSum > 0.0) {
        (targetShares[muscle] ?: muscle.defaultNonagonShare).coerceAtLeast(0.0) / rawTargetSum
      } else {
        1.0 / activeMuscles.size
      }
      abs(p - t)
    }
    return max(0.0, 1.0 - 0.5 * l1)
  }

  /** Branch Completion Bonus (`+40..+150 XP`): `round(40 + 110 * B_cycle)`. */
  fun computeBranchCompletionXp(
    balanceScore: Double?,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    if (balanceScore == null) return 0
    val clamped = balanceScore.coerceIn(0.0, 1.0)
    return round(
      config.branchCompletionBaseXp + config.branchCompletionBalanceBonusMaxXp * clamped,
    ).toInt()
  }

  /** Sequential Branch Bonus: `+50 XP` extra when entire Cycle completed with `sequenceIntact`. */
  fun computeSequentialBranchXp(
    sequentialBranchEarned: Boolean,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int = if (sequentialBranchEarned) config.sequentialBranchBonusXp else 0

  /**
   * Weekly Close Non-Zero All-Muscles Bonus (`+35 XP`) when all non-injured Major Muscle Groups
   * maintain `capacity42d >= 0.15`.
   */
  fun computeWeeklyCloseBonus(
    weekEndDate: LocalDate,
    seasonId: SeasonId,
    capacities: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
    nowUtcMillis: Long,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): LedgerEntry? {
    val activeMuscles = MajorMuscleGroup.entries.filter { it !in injuredMuscles }
    if (activeMuscles.isEmpty()) return null
    val allActive = activeMuscles.all {
      (capacities[it] ?: 0.0) + EPSILON >= config.activeMuscleCapacityThreshold
    }
    if (!allActive) return null

    return LedgerEntry(
      id = "weekly_close_${weekEndDate}_${seasonId.value}",
      localDate = weekEndDate,
      createdAtUtc = nowUtcMillis,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      sourceType = LedgerSourceType.WEEKLY_CLOSE,
      bucket = XpBucket.B,
      xpDelta = config.nonZeroAllMusclesWeeklyXp,
      muscleId = null,
      commitId = null,
      segmentId = null,
      description = "Weekly Close: All non-injured muscles active",
    )
  }

  /** Bodyweight Check-In (`+20 XP` flat, max `1x` per `localDate`). Returns `null` if already awarded. */
  fun computeBodyweightCheckinLedgerEntry(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    hasExistingCheckinXpOnDate: Boolean,
    nowUtcMillis: Long,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): LedgerEntry? {
    if (hasExistingCheckinXpOnDate) return null
    return LedgerEntry(
      id = "bw_checkin_$localDate",
      localDate = localDate,
      createdAtUtc = nowUtcMillis,
      seasonId = seasonId,
      countsTowardSeasonal = countsTowardSeasonal,
      sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
      bucket = XpBucket.B,
      xpDelta = config.bodyweightCheckinXp,
      muscleId = null,
      commitId = null,
      segmentId = null,
      description = "Bodyweight Check-In",
    )
  }

  private const val EPSILON = 1e-9
}
