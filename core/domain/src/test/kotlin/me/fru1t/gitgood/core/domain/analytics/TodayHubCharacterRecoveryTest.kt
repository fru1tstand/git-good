package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.RecoveryWindowDraft
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayHubCharacterRecoveryTest {

  @Test
  fun vacationEnforcesSevenDayRetroactiveClampAndInjuryRequiresTargets() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val today = LocalDate.of(2026, 3, 15)
    h.clock.setDateTime(today)

    // 8 days prior rejected
    val tooOld = h.manageRecoveryUseCase.saveWindow(
      RecoveryWindowDraft(
        type = RecoveryWindowType.VACATION,
        startLocalDate = today.minusDays(8),
        endLocalDate = today,
      ),
    ) as AppResult.Err
    assertEquals("startLocalDate", (tooOld.error as AppError.ValidationError).field)

    // Exactly 7 days prior accepted
    val okVac = h.manageRecoveryUseCase.saveWindow(
      RecoveryWindowDraft(
        type = RecoveryWindowType.VACATION,
        startLocalDate = today.minusDays(7),
        endLocalDate = today,
      ),
    )
    assertTrue(okVac is AppResult.Ok)

    // End date before start date rejected
    val badOrder = h.manageRecoveryUseCase.saveWindow(
      RecoveryWindowDraft(
        type = RecoveryWindowType.DELOAD,
        startLocalDate = today,
        endLocalDate = today.minusDays(1),
      ),
    )
    assertTrue(badOrder is AppResult.Err)

    // Injury with 0 muscles and 0 exercises rejected
    val emptyInjury = h.manageRecoveryUseCase.saveWindow(
      RecoveryWindowDraft(
        type = RecoveryWindowType.INJURY,
        startLocalDate = today,
      ),
    )
    assertTrue(emptyInjury is AppResult.Err)

    // Acknowledge check-in clears pendingInjuryCheckinIds
    h.recoveryStore.upsertWindow(
      SyntheticFixtures.recoveryWindow(
        id = "inj_1",
        type = RecoveryWindowType.INJURY,
        startLocalDate = today.minusDays(15),
        endLocalDate = null,
        targetMuscleIds = setOf(MajorMuscleGroup.LEGS),
      ),
    )
    h.preferencesStore.updatePreferences { it.copy(pendingInjuryCheckinIds = setOf("inj_1")) }
    assertTrue(h.manageRecoveryUseCase.acknowledgeInjuryCheckin("inj_1") is AppResult.Ok)
    assertTrue(h.preferencesStore.getPreferences().pendingInjuryCheckinIds.isEmpty())
  }

  @Test
  fun todayHubDerivesStaleDraftPendingLootboxesAndBodyweightEff() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val today = LocalDate.of(2026, 3, 20)
    h.clock.setDateTime(today, hour = 12)
    val staleMs = h.clock.nowUtcMillis() - 19L * 3_600_000L

    h.draftStore.upsertDraft(
      SyntheticFixtures.draftAggregate(
        draftId = "draft_stale",
        lastActivityAtUtc = staleMs,
      ),
    )
    h.bodyweightStore.upsertRecord(
      SyntheticFixtures.bodyweightRecord(id = "bw1", localDate = today.minusDays(2), rawValue = 180.0),
    )
    h.bodyweightStore.upsertRecord(
      SyntheticFixtures.bodyweightRecord(id = "bw2", localDate = today, rawValue = 178.0),
    )
    h.derivedCacheStore.replaceSnapshotsFrom(
      today,
      MajorMuscleGroup.entries.map { DerivedDailySnapshot(today, it, capacity42d = 1.0, acute7d = 0.7) },
    )

    val hub = h.observeTodayHubUseCase.observe().first()
    assertEquals(DerivedDraftState.STALE, hub.draftSummary!!.derivedState)
    assertEquals(2, hub.bodyweightSummary.trailing7dSampleCount)
  }

  @Test
  fun characterSheetLocalizesSiAchievementsAndClearsUnviewedRewindBanner() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val today = LocalDate.of(2026, 4, 2)
    h.clock.setDateTime(today)
    val q1 = SeasonId.parse("2026-Q1")
    h.ledgerStore.upsertRewind(
      h.xpLedgerEngine.buildQuarterlyRewindSnapshot(
        me.fru1t.gitgood.core.contracts.character.QuarterlyRewindInputs(
          seasonId = q1,
          commits = emptyList(),
          segments = emptyList(),
          ledgerEntries = emptyList(),
          totalEffectiveTonnageSi = 0.0,
          totalCardioDistanceSi = 0.0,
          totalWorkingSets = 0,
          longestEffectiveStreak = 0.0,
          completedBranchCyclesCount = 0,
          generatedAtUtc = h.clock.nowUtcMillis(),
        ),
      ),
    )
    h.preferencesStore.updatePreferences {
      it.copy(unitSystem = UnitSystem.METRIC, unviewedRewindSeasonId = q1)
    }
    h.ledgerStore.upsertAchievements(
      listOf(AchievementProgress(AchievementId.HEAVY_HAULER, 0, 20_000.0, 45_359.0)),
    )

    val sheet = h.observeCharacterUseCase.observeSheet().first()
    val heavyHauler = sheet.achievements.first { it.definition.id == AchievementId.HEAVY_HAULER }
    assertTrue(heavyHauler.localizedDescription.contains("kg"))

    h.observeCharacterUseCase.markRewindViewed(q1)
    assertNull(h.preferencesStore.getPreferences().unviewedRewindSeasonId)
    assertTrue(h.observeCharacterUseCase.observeRewind(q1).first()!!.viewed)
  }

  @Test
  fun todayHubPopulatesLifetimeXpProgressFromLedgerEntries() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val today = LocalDate.of(2026, 3, 20)
    h.clock.setDateTime(today, hour = 12)
    h.ledgerStore.appendEntries(
      listOf(
        SyntheticFixtures.ledgerEntry(
          id = "l_prior_season",
          localDate = LocalDate.of(2025, 11, 10),
          xpDelta = 1000,
        ),
        SyntheticFixtures.ledgerEntry(
          id = "l_current_season",
          localDate = today,
          xpDelta = 500,
        ),
      ),
    )

    val summary = h.observeTodayHubUseCase.observe().first().characterSummary
    val expectedLifetime = h.xpLedgerEngine.computeLevelFromXp(1500, LevelTrack.LIFETIME_ATHLETE)
    val expectedSeasonal = h.xpLedgerEngine.computeLevelFromXp(500, LevelTrack.SEASONAL_ATHLETE)

    assertEquals(expectedLifetime.level, summary.lifetimeLevel)
    assertEquals(expectedLifetime.xpIntoCurrentLevel, summary.lifetimeXp)
    assertEquals(expectedLifetime.xpToNextLevel, summary.lifetimeXpToNext)
    assertEquals(expectedSeasonal.level, summary.seasonalLevel)
    assertEquals(expectedSeasonal.xpIntoCurrentLevel, summary.seasonalXp)
    assertEquals(expectedSeasonal.xpToNextLevel, summary.seasonalXpToNext)
  }

  @Test
  fun todayHubComputesConsecutiveWorkoutDaysStrictlyFromCommitDates() = runTest {
    val today = LocalDate.of(2026, 3, 20)

    // 0 when no recent commits (commit 2 days ago does not qualify, nor does future commit)
    val hEmpty = AnalyticsTestHarness(testScheduler)
    hEmpty.clock.setDateTime(today, hour = 12)
    assertEquals(0, hEmpty.observeTodayHubUseCase.observe().first().characterSummary.consecutiveWorkoutDays)
    hEmpty.commitStore.upsertCommitAggregate(hEmpty.buildCommit("c_old", today.minusDays(2)))
    hEmpty.commitStore.upsertCommitAggregate(hEmpty.buildCommit("c_future", today.plusDays(1)))
    assertEquals(0, hEmpty.observeTodayHubUseCase.observe().first().characterSummary.consecutiveWorkoutDays)

    // 1 when only today has a commit even if 3 days ago had a commit and soft effectiveStreak is higher
    val hGap = AnalyticsTestHarness(testScheduler)
    hGap.clock.setDateTime(today, hour = 12)
    hGap.preferencesStore.updatePreferences { it.copy(effectiveStreakRaw = 2.0) }
    hGap.commitStore.upsertCommitAggregate(hGap.buildCommit("c_3d_ago", today.minusDays(3)))
    hGap.commitStore.upsertCommitAggregate(hGap.buildCommit("c_today", today))
    assertEquals(1, hGap.observeTodayHubUseCase.observe().first().characterSummary.consecutiveWorkoutDays)

    // 3 for 3 consecutive days ending today (duplicate commits on same day count once)
    val hThree = AnalyticsTestHarness(testScheduler)
    hThree.clock.setDateTime(today, hour = 12)
    hThree.commitStore.upsertCommitAggregate(hThree.buildCommit("c_d2", today.minusDays(2)))
    hThree.commitStore.upsertCommitAggregate(hThree.buildCommit("c_d1", today.minusDays(1)))
    hThree.commitStore.upsertCommitAggregate(hThree.buildCommit("c_d0_a", today))
    hThree.commitStore.upsertCommitAggregate(hThree.buildCommit("c_d0_b", today))
    assertEquals(3, hThree.observeTodayHubUseCase.observe().first().characterSummary.consecutiveWorkoutDays)

    // 2 for 2 consecutive days ending yesterday when today has no commit yet
    val hYesterday = AnalyticsTestHarness(testScheduler)
    hYesterday.clock.setDateTime(today, hour = 12)
    hYesterday.commitStore.upsertCommitAggregate(hYesterday.buildCommit("c_y2", today.minusDays(2)))
    hYesterday.commitStore.upsertCommitAggregate(hYesterday.buildCommit("c_y1", today.minusDays(1)))
    assertEquals(2, hYesterday.observeTodayHubUseCase.observe().first().characterSummary.consecutiveWorkoutDays)
  }

  @Test
  fun todayHubPopulatesPerMuscleLevelsAndReadinessPercent() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val today = LocalDate.of(2026, 3, 20)
    h.clock.setDateTime(today, hour = 12)
    h.ledgerStore.appendEntries(
      listOf(
        SyntheticFixtures.ledgerEntry(
          id = "m_chest_prior",
          localDate = LocalDate.of(2025, 11, 10),
          xpDelta = 400,
          muscleId = MajorMuscleGroup.CHEST,
        ),
        SyntheticFixtures.ledgerEntry(
          id = "m_chest_curr",
          localDate = today,
          xpDelta = 250,
          muscleId = MajorMuscleGroup.CHEST,
        ),
      ),
    )
    h.derivedCacheStore.replaceSnapshotsFrom(
      today,
      listOf(
        DerivedDailySnapshot(today, MajorMuscleGroup.CHEST, capacity42d = 10.0, acute7d = 0.0, freshness = 0.0),
        DerivedDailySnapshot(today, MajorMuscleGroup.BACK, capacity42d = 10.0, acute7d = 10.0, freshness = 0.0),
        DerivedDailySnapshot(today, MajorMuscleGroup.LEGS, capacity42d = 10.0, acute7d = 14.0, freshness = -4.0),
      ),
    )

    val byMuscle = h.observeTodayHubUseCase.observe().first().characterSummary.muscleSummaries.associateBy { it.muscleId }
    val chest = byMuscle.getValue(MajorMuscleGroup.CHEST)
    val expectedSeasonal = h.xpLedgerEngine.computeLevelFromXp(250, LevelTrack.SEASONAL_MUSCLE)
    val expectedLifetime = h.xpLedgerEngine.computeLevelFromXp(650, LevelTrack.LIFETIME_MUSCLE)
    assertEquals(expectedSeasonal.level, chest.seasonalLevel)
    assertEquals(expectedSeasonal.xpIntoCurrentLevel, chest.seasonalXp)
    assertEquals(expectedSeasonal.xpToNextLevel, chest.seasonalXpToNext)
    assertEquals(expectedLifetime.level, chest.lifetimeLevel)
    assertEquals(expectedLifetime.xpIntoCurrentLevel, chest.lifetimeXp)
    assertEquals(expectedLifetime.xpToNextLevel, chest.lifetimeXpToNext)
    assertEquals(100f, chest.readinessPct!!, 0.01f)
    assertEquals(50f, byMuscle.getValue(MajorMuscleGroup.BACK).readinessPct!!, 0.01f)
    assertEquals(30f, byMuscle.getValue(MajorMuscleGroup.LEGS).readinessPct!!, 0.01f)
    assertEquals(100f, byMuscle.getValue(MajorMuscleGroup.CORE).readinessPct!!, 0.01f)
  }

  @Test
  fun todayHubPopulatesBranchCycleTemplateMetadata() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val tpl = SyntheticFixtures.workoutTemplate(
      id = "tpl_upper",
      name = "Upper A",
      items = listOf(
        TemplateItem("ti_1", "tpl_upper", 0, TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_press_1", targetSetCount = 3, reactiveGoalMin = 8, reactiveGoalMax = 12),
        TemplateItem("ti_2", "tpl_upper", 1, TemplateItemType.MUSCLE_SLOT, slotMajorMuscleId = MajorMuscleGroup.BACK, targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12),
      ),
    )
    h.branchTemplateStore.upsertTemplate(tpl)
    val bwt = SyntheticFixtures.branchWithTemplates(branchId = "br_1", name = "PPL", templates = listOf(tpl))
    h.branchTemplateStore.upsertBranch(bwt.branch, listOf(tpl.template.id))
    h.preferencesStore.updatePreferences { it.copy(activeBranchId = "br_1") }

    val branchSummary = h.observeTodayHubUseCase.observe().first().activeBranchSummary!!
    val item = branchSummary.templates.single()
    assertEquals(2, item.exerciseCount)
    assertTrue(item.estimatedDurationMinutes > 0)
    assertTrue(item.hasMuscleSlots)
    assertEquals(mapOf(MajorMuscleGroup.CHEST to 3, MajorMuscleGroup.BACK to 2), item.muscleSetCounts)
  }
}
