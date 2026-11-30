package me.fru1t.gitgood.core.contracts.character

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.datalab.SubRegionRow
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.model.AchievementDefinition
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow

/** Athlete-level XP, streak, multiplier, and cardio stamina summary (`View 26`). */
@Serializable
data class AthleteHeroSummary(
  val seasonalLevel: Int,
  val seasonalXp: Int,
  val seasonalXpToNext: Int,
  val lifetimeLevel: Int,
  val lifetimeXp: Int,
  val lifetimeXpToNext: Int,
  val currentSeasonId: SeasonId,
  val effectiveStreakDisplay: Double,
  val freeRestAllowed: Int,
  val freeRestRemaining: Int,
  val streakStatus: StreakStatus,
  val wellRoundedBonus: Double,
  val overloadMomentumBonus: Double,
  val combinedMultiplier: Double,
  val cardioStaminaFill: Double,
)

/** Per-muscle RPG level + capacity status card in the 9-Muscle Skill Grid (`View 26`). */
@Serializable
data class MuscleSkillCard(
  val muscleId: MajorMuscleGroup,
  val seasonalLevel: Int,
  val seasonalXp: Int,
  val seasonalXpToNext: Int,
  val lifetimeLevel: Int,
  val lifetimeXp: Int,
  val lifetimeXpToNext: Int,
  val capacity42d: Double,
  val freshness: Double,
  val neglectState: NeglectState,
  val isColdStart: Boolean,
  val isInjuryFlagged: Boolean,
  val activeThresholdMet: Boolean,
)

/** Achievement entry with unit-localized display text (`100k lb` <-> `45k kg`, `500 mi` <-> `800 km`). */
@Serializable
data class LocalizedAchievementItem(
  val definition: AchievementDefinition,
  val progress: AchievementProgress,
  val localizedDescription: String,
  val progressFraction: Double,
)

/** Canonical Sub-Region target-vs-actual overlay payload shared by Today Hub and Character Sheet. */
@Serializable
data class SubRegionComparison(
  val muscleId: MajorMuscleGroup,
  val window: SubRegionWindow,
  val rows: List<SubRegionRow>,
  val l1Error: Double,
  val recentBalanceBonusEarned: Boolean = false,
)

/** Complete state driving the Character Sheet (`View 26`). */
@Serializable
data class CharacterSheetState(
  val athleteHero: AthleteHeroSummary,
  val muscleSkillGrid: List<MuscleSkillCard>,
  val bodyweightSummary: BodyweightSummary,
  val achievements: List<LocalizedAchievementItem> = emptyList(),
  val archivedRewinds: List<QuarterlyRewindSummary> = emptyList(),
)

/** Observes Character Sheet, shared Canonical Sub-Region Overlay, and Quarterly Rewinds (`Views 26–27`). */
interface ObserveCharacterUseCase {
  fun observeSheet(): Flow<CharacterSheetState>

  fun observeSubRegionOverlay(
    muscleId: MajorMuscleGroup,
    window: SubRegionWindow = SubRegionWindow.DAYS_42,
  ): Flow<SubRegionComparison>

  fun observeRewindArchive(): Flow<List<QuarterlyRewindSummary>>

  fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?>

  suspend fun markRewindViewed(seasonId: SeasonId)
}
