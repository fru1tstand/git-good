package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import me.fru1t.gitgood.core.contracts.character.StreakRollResult
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.contracts.character.StreakStatus
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Pure calculator for Daily Commit Streak progression, personal rest grace, Vacation/Deload
 * recovery freeze, exponential decay, hard reset, layoff detection, and Streak XP.
 */
object StreakCalculator {

  /**
   * Derives personal free-rest grace days in `[config.freeRestMinDays, config.freeRestMaxDays]` (`1..3`)
   * from the user's trailing 42-day qualifying workout day cadence.
   */
  fun deriveFreeRestAllowed(
    qualifyingWorkoutDaysIn42d: Int,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    val raw = when {
      qualifyingWorkoutDaysIn42d >= HIGH_CADENCE_42D_DAYS -> config.freeRestMinDays
      qualifyingWorkoutDaysIn42d >= MODERATE_CADENCE_42D_DAYS -> 2
      else -> config.freeRestMaxDays
    }
    return raw.coerceIn(config.freeRestMinDays, config.freeRestMaxDays)
  }

  /**
   * Returns `true` iff at least one working set has non-zero reactive output.
   * Sole `0`-rep working sets and warmup-only sessions do NOT earn Streak credit (Edge Case 12).
   */
  fun isQualifyingStreakDay(sets: Iterable<CommitSet>): Boolean = sets.any { set ->
    set.attributes.isEligibleForStreakCredit && hasNonZeroReactiveWork(set)
  }

  /**
   * Advances [priorState] for calendar [date] given whether a qualifying commit occurred and active
   * [recoveryWindows]. Vacation and Deload windows freeze streak decay (`INJURY` does not).
   */
  fun rollDailyStreak(
    date: LocalDate,
    hadWorkoutCommit: Boolean,
    recoveryWindows: List<RecoveryWindow>,
    priorState: StreakState,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): StreakRollResult {
    val clampedGrace = priorState.freeRestAllowed
      .coerceIn(config.freeRestMinDays, config.freeRestMaxDays)

    if (hadWorkoutCommit) {
      return rollQualifyingCommitDay(date, priorState, clampedGrace)
    }

    val activeFreezeWindows = recoveryWindows.filter { window ->
      (window.type == RecoveryWindowType.VACATION || window.type == RecoveryWindowType.DELOAD) &&
        window.isActiveOn(date)
    }
    if (activeFreezeWindows.isNotEmpty()) {
      return rollFrozenDay(date, activeFreezeWindows, priorState, clampedGrace, config)
    }

    return rollMissedNonFrozenDay(priorState, clampedGrace, config)
  }

  /**
   * Daily Commit Streak XP awarded on a qualifying commit day:
   * `min(70, round(20.0 + 5.0 * effectiveStreakAfterCommit))`.
   */
  fun computeDailyStreakXp(
    effectiveStreakAfterCommit: Double,
    isQualifyingCommitDay: Boolean = true,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): Int {
    if (!isQualifyingCommitDay || effectiveStreakAfterCommit <= 0.0) return 0
    val raw = round(
      config.streakBaseXp + config.streakPerEffectiveDayXp * effectiveStreakAfterCommit,
    ).toInt()
    return min(config.streakMaxXp, raw)
  }

  /** UI display helper: `0` when `<= 0.0`, else `max(1, floor(effectiveStreakRaw))`. */
  fun displayStreakDays(effectiveStreakRaw: Double): Int =
    if (effectiveStreakRaw <= 0.0) 0 else max(1, floor(effectiveStreakRaw).toInt())

  private fun rollQualifyingCommitDay(
    date: LocalDate,
    priorState: StreakState,
    clampedGrace: Int,
  ): StreakRollResult {
    if (priorState.lastActiveLocalDate == date) {
      return StreakRollResult(
        updatedState = priorState.copy(
          consecutiveMissedDays = 0,
          freeRestAllowed = clampedGrace,
          freeRestRemaining = clampedGrace,
        ),
        status = StreakStatus.ACTIVE,
        layoffTriggered = false,
      )
    }
    return StreakRollResult(
      updatedState = priorState.copy(
        effectiveStreak = priorState.effectiveStreak + 1.0,
        consecutiveMissedDays = 0,
        freeRestAllowed = clampedGrace,
        freeRestRemaining = clampedGrace,
        lastActiveLocalDate = date,
      ),
      status = StreakStatus.ACTIVE,
      layoffTriggered = false,
    )
  }

  private fun rollFrozenDay(
    date: LocalDate,
    activeFreezeWindows: List<RecoveryWindow>,
    priorState: StreakState,
    clampedGrace: Int,
    config: XpEconomyConfig,
  ): StreakRollResult {
    val vacationLayoff = activeFreezeWindows.any { window ->
      window.type == RecoveryWindowType.VACATION &&
        ChronoUnit.DAYS.between(window.startLocalDate, date).toInt() + 1 >= config.layoffThresholdDays
    }
    val missedLayoff = priorState.consecutiveMissedDays >= config.layoffThresholdDays
    return StreakRollResult(
      updatedState = priorState.copy(
        freeRestAllowed = clampedGrace,
        freeRestRemaining = priorState.freeRestRemaining.coerceIn(0, clampedGrace),
      ),
      status = StreakStatus.FROZEN_RECOVERY,
      layoffTriggered = vacationLayoff || missedLayoff,
    )
  }

  private fun rollMissedNonFrozenDay(
    priorState: StreakState,
    clampedGrace: Int,
    config: XpEconomyConfig,
  ): StreakRollResult {
    val nextMissedDays = priorState.consecutiveMissedDays + 1
    val layoffTriggered = nextMissedDays >= config.layoffThresholdDays
    val currentGrace = priorState.freeRestRemaining.coerceIn(0, clampedGrace)

    if (priorState.effectiveStreak <= 0.0 || nextMissedDays >= config.streakHardResetMissedDays) {
      return StreakRollResult(
        updatedState = priorState.copy(
          effectiveStreak = 0.0,
          consecutiveMissedDays = nextMissedDays,
          freeRestAllowed = clampedGrace,
          freeRestRemaining = if (nextMissedDays >= config.streakHardResetMissedDays) {
            0
          } else {
            (currentGrace - 1).coerceAtLeast(0)
          },
        ),
        status = StreakStatus.RESET,
        layoffTriggered = layoffTriggered,
      )
    }

    if (currentGrace > 0) {
      return StreakRollResult(
        updatedState = priorState.copy(
          consecutiveMissedDays = nextMissedDays,
          freeRestAllowed = clampedGrace,
          freeRestRemaining = currentGrace - 1,
        ),
        status = StreakStatus.ACTIVE,
        layoffTriggered = layoffTriggered,
      )
    }

    val decayedStreak = priorState.effectiveStreak * config.streakMissedDayDecayFactor
    return StreakRollResult(
      updatedState = priorState.copy(
        effectiveStreak = decayedStreak,
        consecutiveMissedDays = nextMissedDays,
        freeRestAllowed = clampedGrace,
        freeRestRemaining = 0,
      ),
      status = StreakStatus.DECAYING,
      layoffTriggered = layoffTriggered,
    )
  }

  private fun hasNonZeroReactiveWork(set: CommitSet): Boolean {
    if (set.rawReactive > 0) return true
    if (!set.isUnilateralSplit) return false
    return (set.actualReactiveLeft ?: 0) > 0 || (set.actualReactiveRight ?: 0) > 0
  }

  private const val HIGH_CADENCE_42D_DAYS = 26
  private const val MODERATE_CADENCE_42D_DAYS = 16
}
