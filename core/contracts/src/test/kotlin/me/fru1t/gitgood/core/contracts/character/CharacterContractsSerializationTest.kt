package me.fru1t.gitgood.core.contracts.character

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.datalab.SubRegionRow
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.XpBucket
import org.junit.Assert.assertEquals
import org.junit.Test

class CharacterContractsSerializationTest {

  private val json = Json

  @Test
  fun characterSheetAndSubRegionComparisonRoundTrip() {
    val season = SeasonId.parse("2026-Q4")
    val sheet = CharacterSheetState(
      athleteHero = AthleteHeroSummary(
        seasonalLevel = 6,
        seasonalXp = 3400,
        seasonalXpToNext = 900,
        lifetimeLevel = 14,
        lifetimeXp = 18500,
        lifetimeXpToNext = 2400,
        currentSeasonId = season,
        effectiveStreakDisplay = 11.0,
        freeRestAllowed = 2,
        freeRestRemaining = 2,
        streakStatus = StreakStatus.ACTIVE,
        wellRoundedBonus = 0.10,
        overloadMomentumBonus = 0.05,
        combinedMultiplier = 1.15,
        cardioStaminaFill = 0.80,
      ),
      muscleSkillGrid = listOf(
        MuscleSkillCard(
          muscleId = MajorMuscleGroup.BACK,
          seasonalLevel = 5,
          seasonalXp = 820,
          seasonalXpToNext = 200,
          lifetimeLevel = 12,
          lifetimeXp = 4100,
          lifetimeXpToNext = 500,
          capacity42d = 15.2,
          freshness = 1.8,
          neglectState = NeglectState.NONE,
          isColdStart = false,
          isInjuryFlagged = false,
          activeThresholdMet = true,
        ),
      ),
      bodyweightSummary = BodyweightSummary(bwEffKg = 75.0, todayCheckinLogged = true),
      achievements = listOf(
        LocalizedAchievementItem(
          definition = AchievementCatalog.byId(AchievementId.HEAVY_HAULER),
          progress = AchievementProgress(
            achievementId = AchievementId.HEAVY_HAULER,
            completionCount = 1,
            currentSiProgress = 12_000.0,
            nextSiTarget = AchievementCatalog.HEAVY_HAULER_TARGET_KG,
            lastUnlockedAtUtc = 1_700_000_000_000L,
          ),
          localizedDescription = "Move 100,000 lb of quarterly effective tonnage.",
          progressFraction = 0.26,
        ),
      ),
      archivedRewinds = listOf(
        QuarterlyRewindSummary(
          seasonId = SeasonId.parse("2026-Q3"),
          startLocalDate = LocalDate.of(2026, 7, 1),
          endLocalDate = LocalDate.of(2026, 9, 30),
          finalSeasonalAthleteLevel = 11,
          totalCommits = 42,
          viewed = true,
        ),
      ),
    )

    assertEquals(sheet, json.decodeFromString<CharacterSheetState>(json.encodeToString(sheet)))

    val overlay = SubRegionComparison(
      muscleId = MajorMuscleGroup.BACK,
      window = SubRegionWindow.SEASON,
      rows = listOf(
        SubRegionRow(MuscleSubRegion.LATS, targetShare = 0.40, actualShare = 0.42, deltaShare = 0.02),
      ),
      l1Error = 0.04,
      recentBalanceBonusEarned = false,
    )
    assertEquals(overlay, json.decodeFromString<SubRegionComparison>(json.encodeToString(overlay)))
  }

  @Test
  fun xpEngineAndStoreDtosRoundTrip() {
    val date = LocalDate.of(2026, 11, 29)
    val season = SeasonId.parse("2026-Q4")
    val deltaResult = DayAggregationDeltaResult(
      newLedgerEntries = listOf(
        LedgerEntry(
          id = "led-1",
          localDate = date,
          createdAtUtc = 1_700_000_000_000L,
          seasonId = season,
          countsTowardSeasonal = true,
          sourceType = LedgerSourceType.COMMIT,
          bucket = XpBucket.A,
          xpDelta = 120,
          muscleId = MajorMuscleGroup.BACK,
          commitId = "c-1",
          segmentId = "seg-1",
          description = "Working set stimulus XP",
        ),
      ),
      totalDeltaXp = 120,
      bucketADeltaXp = 120,
      bucketBDeltaXp = 0,
      updatedStreakState = StreakState(effectiveStreak = 4.0, lastActiveLocalDate = date),
      combinedMultiplier = 1.10,
    )
    assertEquals(deltaResult, json.decodeFromString<DayAggregationDeltaResult>(json.encodeToString(deltaResult)))

    val roll = StreakRollResult(
      updatedState = StreakState(effectiveStreak = 4.0, consecutiveMissedDays = 1, freeRestAllowed = 2, freeRestRemaining = 1),
      status = StreakStatus.ACTIVE,
      layoffTriggered = false,
    )
    assertEquals(roll, json.decodeFromString<StreakRollResult>(json.encodeToString(roll)))

    val filter = LedgerFilter(bucket = XpBucket.A, sourceType = LedgerSourceType.COMMIT, muscleId = MajorMuscleGroup.BACK, seasonId = season)
    assertEquals(filter, json.decodeFromString<LedgerFilter>(json.encodeToString(filter)))

    val totals = XpTotalsSnapshot(
      seasonId = season,
      athleteLifetimeXp = 5000,
      athleteSeasonalXp = 1200,
      muscleLifetimeXp = mapOf(MajorMuscleGroup.BACK to 1400),
      muscleSeasonalXp = mapOf(MajorMuscleGroup.BACK to 450),
    )
    assertEquals(totals, json.decodeFromString<XpTotalsSnapshot>(json.encodeToString(totals)))
  }
}
