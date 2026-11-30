package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Event source that created an append-only [LedgerEntry]. */
@Serializable
enum class LedgerSourceType {
  COMMIT,
  AMEND_DELTA,
  BODYWEIGHT_CHECKIN,
  WEEKLY_CLOSE,
  ACHIEVEMENT,
}

/** XP accounting bucket (`A` = per-muscle + athlete effort, `B` = athlete-only nominal/consistency). */
@Serializable
enum class XpBucket {
  A,
  B,
}

/** Append-only XP ledger entry. */
@Serializable
data class LedgerEntry(
  val id: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val createdAtUtc: Long,
  val seasonId: SeasonId,
  val countsTowardSeasonal: Boolean,
  val sourceType: LedgerSourceType,
  val bucket: XpBucket,
  val xpDelta: Int,
  val muscleId: MajorMuscleGroup? = null,
  val commitId: String? = null,
  val segmentId: String? = null,
  val description: String,
)

/** Infinite-progression level tracks defined in `v1 XP_ECONOMY.md` §3. */
@Serializable
enum class LevelTrack {
  SEASONAL_MUSCLE,
  LIFETIME_MUSCLE,
  LIFETIME_ATHLETE,
  SEASONAL_ATHLETE,
}

/** Canonical v1 achievement identifiers (`v1 XP_ECONOMY.md` §7 #10). */
@Serializable
enum class AchievementId {
  // One-Off
  FIRST_COMMIT,
  FIRST_PR,
  FIRST_BRANCH_CYCLE,
  WELL_ROUNDED_DEBUT,
  SUPERSET_STRATEGIST,
  FIRST_BODYWEIGHT_LOG,

  // Recurring
  IM_GONNA_BE,
  HEAVY_HAULER,
  CENTURY_CLUB,
  PR_HUNTER,
  CYCLE_MASTER,
}

/** Whether an achievement unlocks at most once or repeats per target increment. */
@Serializable
enum class AchievementCadence {
  ONE_OFF,
  RECURRING,
}

/** Canonical SI unit for evaluating achievement progress without unit-toggle double awards. */
@Serializable
enum class AchievementMetricUnit {
  COUNT,
  DISTANCE_M,
  MASS_KG,
}

/** Static metadata describing one achievement in [AchievementCatalog]. */
@Serializable
data class AchievementDefinition(
  val id: AchievementId,
  val title: String,
  val description: String,
  val cadence: AchievementCadence,
  val metricUnit: AchievementMetricUnit,
  val targetSi: Double,
  val xpReward: Int = 25,
)

/** Static v1 catalog of all 6 One-Off and 5 Recurring SI achievements (`v1 XP_ECONOMY.md` §7 #10). */
object AchievementCatalog {
  const val DEFAULT_XP_REWARD = 25
  const val IM_GONNA_BE_TARGET_M = 804_672.0
  const val HEAVY_HAULER_TARGET_KG = 45_359.0

  val all: List<AchievementDefinition> = listOf(
    AchievementDefinition(
      id = AchievementId.FIRST_COMMIT,
      title = "First Commit",
      description = "Finalize your first workout commit.",
      cadence = AchievementCadence.ONE_OFF,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 1.0,
    ),
    AchievementDefinition(
      id = AchievementId.FIRST_PR,
      title = "First PR",
      description = "Set your first personal record.",
      cadence = AchievementCadence.ONE_OFF,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 1.0,
    ),
    AchievementDefinition(
      id = AchievementId.FIRST_BRANCH_CYCLE,
      title = "First Branch Cycle",
      description = "Complete your first Branch Cycle.",
      cadence = AchievementCadence.ONE_OFF,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 1.0,
    ),
    AchievementDefinition(
      id = AchievementId.WELL_ROUNDED_DEBUT,
      title = "Well-Rounded Debut",
      description = "Close a week with all 9 muscle groups above the active capacity threshold.",
      cadence = AchievementCadence.ONE_OFF,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 1.0,
    ),
    AchievementDefinition(
      id = AchievementId.SUPERSET_STRATEGIST,
      title = "Superset Strategist",
      description = "Earn your first High-Density Superset Efficiency bonus.",
      cadence = AchievementCadence.ONE_OFF,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 1.0,
    ),
    AchievementDefinition(
      id = AchievementId.FIRST_BODYWEIGHT_LOG,
      title = "First Bodyweight Log",
      description = "Log your first bodyweight check-in.",
      cadence = AchievementCadence.ONE_OFF,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 1.0,
    ),
    AchievementDefinition(
      id = AchievementId.IM_GONNA_BE,
      title = "I'm Gonna Be",
      description = "Log 804,672 m (500 mi / ~800 km) of cardio distance.",
      cadence = AchievementCadence.RECURRING,
      metricUnit = AchievementMetricUnit.DISTANCE_M,
      targetSi = IM_GONNA_BE_TARGET_M,
    ),
    AchievementDefinition(
      id = AchievementId.HEAVY_HAULER,
      title = "Heavy Hauler",
      description = "Move 45,359 kg (100,000 lb) of quarterly effective tonnage.",
      cadence = AchievementCadence.RECURRING,
      metricUnit = AchievementMetricUnit.MASS_KG,
      targetSi = HEAVY_HAULER_TARGET_KG,
    ),
    AchievementDefinition(
      id = AchievementId.CENTURY_CLUB,
      title = "Century Club",
      description = "Finalize 100 workout commits.",
      cadence = AchievementCadence.RECURRING,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 100.0,
    ),
    AchievementDefinition(
      id = AchievementId.PR_HUNTER,
      title = "PR Hunter",
      description = "Hit 25 personal records.",
      cadence = AchievementCadence.RECURRING,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 25.0,
    ),
    AchievementDefinition(
      id = AchievementId.CYCLE_MASTER,
      title = "Cycle Master",
      description = "Complete 5 Branch Cycles.",
      cadence = AchievementCadence.RECURRING,
      metricUnit = AchievementMetricUnit.COUNT,
      targetSi = 5.0,
    ),
  )

  private val byIdMap: Map<AchievementId, AchievementDefinition> = all.associateBy { it.id }

  fun byId(id: AchievementId): AchievementDefinition =
    byIdMap.getValue(id)
}

/** Persisted progression state for a single achievement in [AchievementCatalog]. */
@Serializable
data class AchievementProgress(
  val achievementId: AchievementId,
  val completionCount: Int = 0,
  val currentSiProgress: Double = 0.0,
  val nextSiTarget: Double,
  val lastUnlockedAtUtc: Long? = null,
)

/** Highlights payload frozen inside a [QuarterlyRewindSnapshot]. */
@Serializable
data class RewindHighlights(
  val topPrs: List<String> = emptyList(),
  val capacityHighMuscles: List<MajorMuscleGroup> = emptyList(),
  val nonagonShares: Map<MajorMuscleGroup, Double> = emptyMap(),
  val subRegionShares: Map<MuscleSubRegion, Double> = emptyMap(),
  val unlockedAchievements: List<AchievementId> = emptyList(),
)

/** Immutable end-of-quarter summary snapshot archived per [SeasonId]. */
@Serializable
data class QuarterlyRewindSnapshot(
  val seasonId: SeasonId,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val startLocalDate: LocalDate,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val endLocalDate: LocalDate,
  val viewed: Boolean = false,
  val finalSeasonalAthleteLevel: Int,
  val totalSeasonalXp: Int,
  val muscleFinalLevels: Map<MajorMuscleGroup, Int> = emptyMap(),
  val totalCommits: Int,
  val totalWorkingSets: Int,
  val totalEffectiveTonnageSi: Double,
  val totalCardioDistanceSi: Double,
  val longestEffectiveStreak: Double,
  val completedBranchCyclesCount: Int,
  val highlights: RewindHighlights = RewindHighlights(),
  val generatedAtUtc: Long,
)
