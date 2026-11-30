package me.fru1t.gitgood.core.testing.usecase

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.character.AthleteHeroSummary
import me.fru1t.gitgood.core.contracts.character.CharacterSheetState
import me.fru1t.gitgood.core.contracts.character.MuscleSkillCard
import me.fru1t.gitgood.core.contracts.character.ObserveCharacterUseCase
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.character.StreakStatus
import me.fru1t.gitgood.core.contracts.character.SubRegionComparison
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures

@Singleton
class FakeObserveCharacterUseCase(
  initialSheet: CharacterSheetState = defaultSheetState(),
) : ObserveCharacterUseCase {
  @Inject
  constructor() : this(defaultSheetState())

  val sheetFlow = MutableStateFlow(initialSheet)
  val subRegionFlow = MutableStateFlow(
    SubRegionComparison(
      muscleId = MajorMuscleGroup.CHEST,
      window = SubRegionWindow.DAYS_42,
      rows = emptyList(),
      l1Error = 0.0,
    ),
  )
  val rewindArchiveFlow = MutableStateFlow<List<QuarterlyRewindSummary>>(emptyList())
  val rewindsFlow = MutableStateFlow<Map<SeasonId, QuarterlyRewindSnapshot>>(emptyMap())

  val viewedRewindSeasonIds = mutableListOf<SeasonId>()

  override fun observeSheet(): Flow<CharacterSheetState> = sheetFlow.asStateFlow()

  override fun observeSubRegionOverlay(
    muscleId: MajorMuscleGroup,
    window: SubRegionWindow,
  ): Flow<SubRegionComparison> =
    subRegionFlow.map { it.copy(muscleId = muscleId, window = window) }

  override fun observeRewindArchive(): Flow<List<QuarterlyRewindSummary>> =
    rewindArchiveFlow.asStateFlow()

  override fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshot?> =
    rewindsFlow.map { it[seasonId] }

  override suspend fun markRewindViewed(seasonId: SeasonId) {
    viewedRewindSeasonIds.add(seasonId)
    val existing = rewindsFlow.value[seasonId]
    if (existing != null) {
      rewindsFlow.value = rewindsFlow.value + (seasonId to existing.copy(viewed = true))
    }
    rewindArchiveFlow.value = rewindArchiveFlow.value.map { summary ->
      if (summary.seasonId == seasonId) summary.copy(viewed = true) else summary
    }
  }

  companion object {
    fun defaultSheetState(): CharacterSheetState = CharacterSheetState(
      athleteHero = AthleteHeroSummary(
        seasonalLevel = 1,
        seasonalXp = 0,
        seasonalXpToNext = 900,
        lifetimeLevel = 1,
        lifetimeXp = 0,
        lifetimeXpToNext = 1200,
        currentSeasonId = SyntheticFixtures.DEFAULT_SEASON_ID,
        effectiveStreakDisplay = 0.0,
        freeRestAllowed = 1,
        freeRestRemaining = 1,
        streakStatus = StreakStatus.ACTIVE,
        wellRoundedBonus = 0.0,
        overloadMomentumBonus = 0.0,
        combinedMultiplier = 1.0,
        cardioStaminaFill = 0.0,
      ),
      muscleSkillGrid = MajorMuscleGroup.entries.map { muscle ->
        MuscleSkillCard(
          muscleId = muscle,
          seasonalLevel = 1,
          seasonalXp = 0,
          seasonalXpToNext = 120,
          lifetimeLevel = 1,
          lifetimeXp = 0,
          lifetimeXpToNext = 150,
          capacity42d = 0.0,
          freshness = 1.0,
          neglectState = NeglectState.NONE,
          isColdStart = true,
          isInjuryFlagged = false,
          activeThresholdMet = false,
        )
      },
      bodyweightSummary = BodyweightSummary(),
    )
  }
}
