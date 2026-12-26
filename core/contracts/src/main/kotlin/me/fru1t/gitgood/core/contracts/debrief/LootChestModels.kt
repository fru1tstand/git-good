package me.fru1t.gitgood.core.contracts.debrief

import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpBucket

/** Categorization of itemized XP rewards inside the Post-Workout Loot Chest (`View 12`). */
@Serializable
enum class LootItemCategory {
  BASE_STIMULUS,
  EXERCISE_BONUS,
  CAPACITY_SCALING,
  MULTIPLIER,
  CRIT_PR,
  CRIT_CAPACITY_HIGH,
  CONSISTENCY,
  STREAK,
  TEMPLATE_COMPLETION,
  CYCLE_COMPLETION,
  ACHIEVEMENT,
  OTHER,
}

/** Single itemized XP reward line inside a [LootChestSummary]. */
@Serializable
data class LootLineItem(
  val label: String,
  val xpAmount: Int,
  val bucket: XpBucket,
  val muscleId: MajorMuscleGroup? = null,
  val category: LootItemCategory = LootItemCategory.OTHER,
  val subtitle: String? = null,
)

/** Before-and-after level progress snapshot for a single XP progression track. */
@Serializable
data class TrackXpProgress(
  val levelBefore: Int,
  val levelAfter: Int,
  val xpIntoLevelBefore: Int,
  val xpToNextLevelBefore: Int,
  val xpIntoLevelAfter: Int,
  val xpToNextLevelAfter: Int,
) {
  val leveledUp: Boolean get() = levelAfter > levelBefore
  val beforeFraction: Float
    get() = (xpIntoLevelBefore.toFloat() / xpToNextLevelBefore.coerceAtLeast(1)).coerceIn(0f, 1f)
  val afterFraction: Float
    get() = (xpIntoLevelAfter.toFloat() / xpToNextLevelAfter.coerceAtLeast(1)).coerceIn(0f, 1f)
}

/** Level-up notification emitted across Seasonal or Lifetime tracks upon finalization. */
@Serializable
data class LevelUpEvent(
  val track: LevelTrack,
  val muscleId: MajorMuscleGroup? = null,
  val previousLevel: Int,
  val newLevel: Int,
) {
  init {
    require(newLevel > previousLevel) {
      "LevelUpEvent requires newLevel ($newLevel) > previousLevel ($previousLevel)."
    }
  }
}

/** Itemized XP Loot Chest breakdown displayed after segment finalization (`View 12`). */
@Serializable
data class LootChestSummary(
  val totalXpDelta: Int,
  val bucketA: List<LootLineItem> = emptyList(),
  val bucketB: List<LootLineItem> = emptyList(),
  val deltaNote: String? = null,
  val levelUps: List<LevelUpEvent> = emptyList(),
  val unlockedAchievements: List<AchievementId> = emptyList(),
  val seasonAthleteProgress: TrackXpProgress? = null,
  val lifetimeAthleteProgress: TrackXpProgress? = null,
  val muscleSeasonalProgress: Map<MajorMuscleGroup, TrackXpProgress> = emptyMap(),
  val muscleLifetimeProgress: Map<MajorMuscleGroup, TrackXpProgress> = emptyMap(),
)
