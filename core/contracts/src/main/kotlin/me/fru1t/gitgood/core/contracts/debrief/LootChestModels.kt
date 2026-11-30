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
)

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
)
