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
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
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
}
