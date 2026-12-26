package me.fru1t.gitgood.core.contracts.character

import java.time.LocalDate
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Current daily commit streak status displayed on the Character Sheet (`View 26`). */
@Serializable
enum class StreakStatus {
  ACTIVE,
  DECAYING,
  FROZEN_RECOVERY,
  RESET,
}

/** Mutable streak progression snapshot carried across calendar days. */
@Serializable
data class StreakState(
  val effectiveStreak: Double = 0.0,
  val consecutiveMissedDays: Int = 0,
  val freeRestAllowed: Int = 1,
  val freeRestRemaining: Int = 1,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val lastActiveLocalDate: LocalDate? = null,
)

/** Result of advancing [StreakState] across a non-workout calendar day. */
@Serializable
data class StreakRollResult(
  val updatedState: StreakState,
  val status: StreakStatus,
  val layoffTriggered: Boolean = false,
)

/** Bucket A multiplier inputs evaluated before finalizing a workout day. */
@Serializable
data class MultiplierInputs(
  val activeMuscleRatio: Double,
  val consecutiveOverloadCommits: Int,
)

/** Finalized segment bundle participating in same-day delta-XP aggregation. */
@Serializable
data class DaySegmentXpInput(
  val segment: CommitSegment,
  val exercises: List<CommitExercise>,
  val setsByExerciseId: Map<String, List<CommitSet>>,
  val versionsById: Map<String, ExerciseVersion>,
  val muscleLoads: Map<MajorMuscleGroup, Double>,
  val expectedMuscleLoads: Map<MajorMuscleGroup, Double> = emptyMap(),
  val systemicLoad: Double,
  val expectedSystemicLoad: Double? = null,
  val capacityHighMuscles: Set<MajorMuscleGroup> = emptySet(),
  val wasSwappedWithHighLoad: Boolean = false,
  val supersetDensityLiftMet: Boolean = false,
  val subRegionL1ImprovementMet: Set<MajorMuscleGroup> = emptySet(),
  val shookOffRustMuscles: Set<MajorMuscleGroup> = emptySet(),
  val sequentialTemplateEarned: Boolean = false,
  val branchCompletionBalanceScore: Double? = null,
  val sequentialBranchEarned: Boolean = false,
  val isFirstCommitOfWeek: Boolean = false,
)

/** Result of aggregating all finalized segments on one `localDate` and emitting delta [LedgerEntry] rows. */
@Serializable
data class DayAggregationDeltaResult(
  val newLedgerEntries: List<LedgerEntry>,
  val totalDeltaXp: Int,
  val bucketADeltaXp: Int,
  val bucketBDeltaXp: Int,
  val updatedStreakState: StreakState,
  val combinedMultiplier: Double,
)

/** Synchronized level and XP-to-next progress for one [LevelTrack]. */
@Serializable
data class ComputedLevel(
  val track: LevelTrack,
  val totalXp: Int,
  val level: Int,
  val xpIntoCurrentLevel: Int,
  val xpToNextLevel: Int,
)

/** SI totals and milestone flags used to evaluate [AchievementProgress] updates. */
@Serializable
data class AchievementEvalContext(
  val totalCommits: Int,
  val totalPrCount: Int,
  val completedBranchCycles: Int,
  val wellRoundedWeeksCount: Int = 0,
  val supersetEfficiencyCount: Int = 0,
  val totalBodyweightLogs: Int = 0,
  val totalCardioDistanceMeters: Double = 0.0,
  val quarterlyEffectiveTonnageKg: Double = 0.0,
  val nowUtcMillis: Long,
)

/** Updated achievement rows paired with any newly unlocked achievements and bonus [LedgerEntry] rows. */
@Serializable
data class AchievementEvalResult(
  val updatedProgress: List<AchievementProgress>,
  val newlyUnlockedIds: List<AchievementId>,
  val ledgerEntries: List<LedgerEntry>,
)

/** Immutable inputs required to materialize a [QuarterlyRewindSnapshot] at season boundary rollover. */
@Serializable
data class QuarterlyRewindInputs(
  val seasonId: SeasonId,
  val commits: List<Commit>,
  val segments: List<CommitSegment>,
  val ledgerEntries: List<LedgerEntry>,
  val totalEffectiveTonnageSi: Double,
  val totalCardioDistanceSi: Double,
  val totalWorkingSets: Int,
  val longestEffectiveStreak: Double,
  val completedBranchCyclesCount: Int,
  val topPrLabels: List<String> = emptyList(),
  val capacityHighMuscles: List<MajorMuscleGroup> = emptyList(),
  val nonagonShares: Map<MajorMuscleGroup, Double> = emptyMap(),
  val subRegionShares: Map<MuscleSubRegion, Double> = emptyMap(),
  val unlockedAchievements: List<AchievementId> = emptyList(),
  val generatedAtUtc: Long,
)

/**
 * Pure stateless XP aggregation, level curve, streak, achievement, and quarterly rewind engine
 * (`:engine:xp`).
 */
interface XpLedgerEngine {
  fun computeDayAggregationDelta(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    dayFinalizedSegments: List<DaySegmentXpInput>,
    priorDayLedger: List<LedgerEntry>,
    streakState: StreakState,
    multipliers: MultiplierInputs,
    nowUtcMillis: Long,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): DayAggregationDeltaResult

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
  ): DayAggregationDeltaResult

  fun computeWeeklyCloseBonus(
    weekEndDate: LocalDate,
    seasonId: SeasonId,
    capacities: Map<MajorMuscleGroup, Double>,
    injuredMuscles: Set<MajorMuscleGroup>,
    nowUtcMillis: Long,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): LedgerEntry?

  fun computeLevelFromXp(
    totalXp: Int,
    track: LevelTrack,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): ComputedLevel

  fun rollDailyStreak(
    date: LocalDate,
    hadWorkoutCommit: Boolean,
    recoveryWindows: List<RecoveryWindow>,
    priorState: StreakState,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): StreakRollResult

  fun evaluateAchievements(
    localDate: LocalDate,
    seasonId: SeasonId,
    countsTowardSeasonal: Boolean,
    priorProgress: List<AchievementProgress>,
    context: AchievementEvalContext,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): AchievementEvalResult

  fun buildQuarterlyRewindSnapshot(
    inputs: QuarterlyRewindInputs,
    config: XpEconomyConfig = XpEconomyConfig.Default,
  ): QuarterlyRewindSnapshot
}
