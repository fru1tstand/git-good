package me.fru1t.gitgood.engine.xp.ledger

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.AchievementEvalContext
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindInputs
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.contracts.character.StreakStatus
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuarterlyRewindAndEngineImplTest {

  private val engine = XpLedgerEngineImpl()
  private val q1 = SeasonId.of(2026, 1)
  private val q2 = SeasonId.of(2026, 2)

  @Test
  fun closedSeasonIsolation_excludesCountsTowardSeasonalFalse_andSumsBucketAPlusBWithoutDoubleCounting() {
    val jan10 = LocalDate.of(2026, 1, 10)
    val apr05 = LocalDate.of(2026, 4, 5)

    val ledger = listOf(
      // Q1 seasonal Bucket A: CHEST = 400 (Seasonal Muscle Lv 3), LEGS = 120 (Seasonal Muscle Lv 2)
      LedgerTestFixtures.ledgerEntry(
        id = "q1-chest",
        localDate = jan10,
        seasonId = q1,
        countsTowardSeasonal = true,
        bucket = XpBucket.A,
        xpDelta = 400,
        muscleId = MajorMuscleGroup.CHEST,
      ),
      LedgerTestFixtures.ledgerEntry(
        id = "q1-legs",
        localDate = jan10,
        seasonId = q1,
        countsTowardSeasonal = true,
        bucket = XpBucket.A,
        xpDelta = 120,
        muscleId = MajorMuscleGroup.LEGS,
      ),
      // Q1 seasonal Bucket B nominal: +480
      LedgerTestFixtures.ledgerEntry(
        id = "q1-b",
        localDate = jan10,
        seasonId = q1,
        countsTowardSeasonal = true,
        sourceType = LedgerSourceType.WEEKLY_CLOSE,
        bucket = XpBucket.B,
        xpDelta = 480,
      ),
      // Closed-season retro/amend entries in Q1 with countsTowardSeasonal = false (Lifetime ONLY!)
      LedgerTestFixtures.ledgerEntry(
        id = "q1-closed-amend",
        localDate = jan10,
        seasonId = q1,
        countsTowardSeasonal = false,
        sourceType = LedgerSourceType.AMEND_DELTA,
        bucket = XpBucket.A,
        xpDelta = 5_000,
        muscleId = MajorMuscleGroup.CHEST,
      ),
      LedgerTestFixtures.ledgerEntry(
        id = "q1-closed-b",
        localDate = jan10,
        seasonId = q1,
        countsTowardSeasonal = false,
        sourceType = LedgerSourceType.AMEND_DELTA,
        bucket = XpBucket.B,
        xpDelta = 2_000,
      ),
      // Q2 entry (different season)
      LedgerTestFixtures.ledgerEntry(
        id = "q2-chest",
        localDate = apr05,
        seasonId = q2,
        countsTowardSeasonal = true,
        bucket = XpBucket.A,
        xpDelta = 900,
        muscleId = MajorMuscleGroup.CHEST,
      ),
    )

    val commits = listOf(
      LedgerTestFixtures.commit("c-fin", jan10, q1),
      LedgerTestFixtures.commit("c-pend", jan10, q1),
      LedgerTestFixtures.commit("c-q2", apr05, q2),
    )
    val segments = listOf(
      LedgerTestFixtures.segment("s-fin", commitId = "c-fin", finalizationStatus = FinalizationStatus.FINALIZED),
      LedgerTestFixtures.segment("s-pend", commitId = "c-pend", finalizationStatus = FinalizationStatus.PENDING_DEBRIEF),
      LedgerTestFixtures.segment("s-q2", commitId = "c-q2", finalizationStatus = FinalizationStatus.FINALIZED),
    )

    val snapshot = engine.buildQuarterlyRewindSnapshot(
      QuarterlyRewindInputs(
        seasonId = q1,
        commits = commits,
        segments = segments,
        ledgerEntries = ledger,
        totalEffectiveTonnageSi = 50_000.0,
        totalCardioDistanceSi = 12_000.0,
        totalWorkingSets = 180,
        longestEffectiveStreak = 14.0,
        completedBranchCyclesCount = 3,
        topPrLabels = listOf("Bench Press 100 kg × 5"),
        capacityHighMuscles = listOf(MajorMuscleGroup.CHEST),
        unlockedAchievements = listOf(AchievementId.FIRST_COMMIT),
        generatedAtUtc = 99_999L,
      ),
    )

    assertEquals(q1, snapshot.seasonId)
    assertEquals(LocalDate.of(2026, 1, 1), snapshot.startLocalDate)
    assertEquals(LocalDate.of(2026, 3, 31), snapshot.endLocalDate)
    assertFalse(snapshot.viewed)

    // 400 + 120 + 480 = 1000 seasonal XP (closed-season false entries & Q2 excluded)
    assertEquals(1_000, snapshot.totalSeasonalXp)
    // Seasonal Athlete: L1->L2 = 900 -> total 1000 => Lv 2
    assertEquals(engine.computeLevelFromXp(1_000, LevelTrack.SEASONAL_ATHLETE).level, snapshot.finalSeasonalAthleteLevel)
    assertEquals(2, snapshot.finalSeasonalAthleteLevel)

    // All 9 MajorMuscleGroups present
    assertEquals(MajorMuscleGroup.entries.size, snapshot.muscleFinalLevels.size)
    assertEquals(3, snapshot.muscleFinalLevels.getValue(MajorMuscleGroup.CHEST))
    assertEquals(2, snapshot.muscleFinalLevels.getValue(MajorMuscleGroup.LEGS))
    assertEquals(1, snapshot.muscleFinalLevels.getValue(MajorMuscleGroup.BACK))

    // Only finalized Q1 commit counted
    assertEquals(1, snapshot.totalCommits)
    assertEquals(180, snapshot.totalWorkingSets)
    assertEquals(50_000.0, snapshot.totalEffectiveTonnageSi, 1e-9)
    assertEquals(12_000.0, snapshot.totalCardioDistanceSi, 1e-9)
    assertEquals(14.0, snapshot.longestEffectiveStreak, 1e-9)
    assertEquals(3, snapshot.completedBranchCyclesCount)
    assertEquals(listOf("Bench Press 100 kg × 5"), snapshot.highlights.topPrs)
    assertEquals(listOf(AchievementId.FIRST_COMMIT), snapshot.highlights.unlockedAchievements)
  }

  @Test
  fun bucketBDelegations_weeklyClose_streak_and_achievementsWorkViaEngineImpl() {
    val date = LocalDate.of(2026, 3, 29)
    val capacities = MajorMuscleGroup.entries.associateWith { 0.30 }
    val weekly = engine.computeWeeklyCloseBonus(
      weekEndDate = date,
      seasonId = q1,
      capacities = capacities,
      injuredMuscles = emptySet(),
      nowUtcMillis = 5_000L,
    )
    assertNotNull(weekly)
    assertEquals(35, weekly!!.xpDelta)

    val streakRoll = engine.rollDailyStreak(
      date = date,
      hadWorkoutCommit = true,
      recoveryWindows = emptyList(),
      priorState = StreakState(effectiveStreak = 2.0, lastActiveLocalDate = date.minusDays(1)),
    )
    assertEquals(StreakStatus.ACTIVE, streakRoll.status)
    assertEquals(3.0, streakRoll.updatedState.effectiveStreak, 1e-9)

    val ach = engine.evaluateAchievements(
      localDate = date,
      seasonId = q1,
      countsTowardSeasonal = true,
      priorProgress = emptyList(),
      context = AchievementEvalContext(
        totalCommits = 1,
        totalPrCount = 1,
        completedBranchCycles = 0,
        nowUtcMillis = 5_000L,
      ),
    )
    assertTrue(AchievementId.FIRST_COMMIT in ach.newlyUnlockedIds)
    assertTrue(AchievementId.FIRST_PR in ach.newlyUnlockedIds)
    assertEquals(50, ach.ledgerEntries.sumOf { it.xpDelta })
  }
}
