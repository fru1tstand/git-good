package me.fru1t.gitgood.engine.xp.ledger

import java.time.LocalDate
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.character.AchievementEvalContext
import me.fru1t.gitgood.core.contracts.character.AchievementEvalResult
import me.fru1t.gitgood.core.contracts.character.ComputedLevel
import me.fru1t.gitgood.core.contracts.character.DayAggregationDeltaResult
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindInputs
import me.fru1t.gitgood.core.contracts.character.StreakRollResult
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketb.AchievementEvaluator
import me.fru1t.gitgood.engine.xp.bucketb.CycleAndWeeklyBonusCalculator
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/**
 * Pure JVM implementation of [XpLedgerEngine] composing `bucketa`, `bucketb`, and `ledger`
 * calculators (`v1 XP_ECONOMY.md` §§3–7, `ADR-004`, `ADR-007`, `ADR-012`).
 */
class XpLedgerEngineImpl @Inject constructor() : XpLedgerEngine {

  override fun computeDayAggregationDelta(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    dayFinalizedSegments: List<DaySegmentXpInput>,
    priorDayLedger: List<LedgerEntry>,
    streakState: StreakState,
    multipliers: MultiplierInputs,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
  ): DayAggregationDeltaResult = DayDeltaAggregator.computeDayAggregationDelta(
    localDate = localDate,
    seasonId = seasonId,
    countsTowardSeasonal = countsTowardSeasonal,
    dayFinalizedSegments = dayFinalizedSegments,
    priorDayLedger = priorDayLedger,
    streakState = streakState,
    multipliers = multipliers,
    nowUtcMillis = nowUtcMillis,
    config = config,
  )

  fun computeAmendOrDeleteDelta(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    remainingDayFinalizedSegments: List<DaySegmentXpInput>,
    priorDayLedger: List<LedgerEntry>,
    streakState: StreakState,
    multipliers: MultiplierInputs,
    nowUtcMillis: Long,
    attributedCommitId: String? = remainingDayFinalizedSegments.lastOrNull()?.segment?.commitId,
    attributedSegmentId: String? = remainingDayFinalizedSegments.lastOrNull()?.segment?.id,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): DayAggregationDeltaResult = DayDeltaAggregator.computeAmendOrDeleteDelta(
    localDate = localDate,
    seasonId = seasonId,
    countsTowardSeasonal = countsTowardSeasonal,
    remainingDayFinalizedSegments = remainingDayFinalizedSegments,
    priorDayLedger = priorDayLedger,
    streakState = streakState,
    multipliers = multipliers,
    nowUtcMillis = nowUtcMillis,
    attributedCommitId = attributedCommitId,
    attributedSegmentId = attributedSegmentId,
    config = config,
  )

  override fun computeWeeklyCloseBonus(
    weekEndDate: LocalDate,
    seasonId: SeasonId,
    capacities: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
    nowUtcMillis: Long,
    config: XpEconomyConfig,
  ): LedgerEntry? = CycleAndWeeklyBonusCalculator.computeWeeklyCloseBonus(
    weekEndDate = weekEndDate,
    seasonId = seasonId,
    capacities = capacities,
    injuredMuscles = injuredMuscles,
    nowUtcMillis = nowUtcMillis,
    config = config,
  )

  override fun computeLevelFromXp(
    totalXp: Int,
    track: LevelTrack,
    config: XpEconomyConfig,
  ): ComputedLevel = LevelCurveCalculator.computeLevelFromXp(
    totalXp = totalXp,
    track = track,
    config = config,
  )

  override fun rollDailyStreak(
    date: LocalDate,
    hadWorkoutCommit: Boolean,
    recoveryWindows: List<RecoveryWindow>,
    priorState: StreakState,
    config: XpEconomyConfig,
  ): StreakRollResult = StreakCalculator.rollDailyStreak(
    date = date,
    hadWorkoutCommit = hadWorkoutCommit,
    recoveryWindows = recoveryWindows,
    priorState = priorState,
    config = config,
  )

  override fun evaluateAchievements(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    priorProgress: List<AchievementProgress>,
    context: AchievementEvalContext,
    config: XpEconomyConfig,
  ): AchievementEvalResult = AchievementEvaluator.evaluateAchievements(
    localDate = localDate,
    seasonId = seasonId,
    countsTowardSeasonal = countsTowardSeasonal,
    priorProgress = priorProgress,
    context = context,
    config = config,
  )

  override fun buildQuarterlyRewindSnapshot(
    inputs: QuarterlyRewindInputs,
    config: XpEconomyConfig,
  ): QuarterlyRewindSnapshot = QuarterlyRewindBuilder.build(
    inputs = inputs,
    config = config,
  )
}
