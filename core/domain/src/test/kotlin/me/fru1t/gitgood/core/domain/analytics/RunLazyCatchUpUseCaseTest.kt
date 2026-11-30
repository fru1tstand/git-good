package me.fru1t.gitgood.core.domain.analytics

import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.datalab.CatchUpSummary
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RunLazyCatchUpUseCaseTest {

  @Test
  fun concurrentCatchUpCallsExecuteSingleFlightWithZeroDuplicateWeeklyOrRewindRows() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    // 2026-03-29 is Sunday (last day of week before Monday 2026-03-30), and 2026-04-01 crosses Q1 -> Q2!
    val lastCatchup = LocalDate.of(2026, 3, 29)
    val today = LocalDate.of(2026, 4, 1)
    h.clock.setDateTime(today)
    h.preferencesStore.updatePreferences {
      it.copy(
        lastCatchupLocalDate = lastCatchup,
        weekStartDay = DayOfWeek.MONDAY,
      )
    }

    // Seed active capacities across all 9 muscles on 2026-03-29 so Weekly Close +35 XP qualifies
    val sundaySnaps = MajorMuscleGroup.entries.map { m ->
      DerivedDailySnapshot(
        localDate = lastCatchup,
        muscleId = m,
        capacity42d = 1.0,
        acute7d = 0.8,
      )
    }
    h.derivedCacheStore.replaceSnapshotsFrom(lastCatchup, sundaySnaps)
    h.commitStore.upsertCommitAggregate(h.buildCommit("c_mar29", lastCatchup))

    val results = (1..5).map {
      async { h.catchUpUseCase.runIfNeeded() }
    }.awaitAll()

    assertTrue(results.all { it is AppResult.Ok })
    val summaries = results.map { (it as AppResult.Ok<CatchUpSummary>).value }
    // Exactly 1 invocation performs the roll; the remaining 4 hit the fast idempotent no-op path.
    assertEquals(1, summaries.count { it.rolledDaysCount > 0 })
    assertEquals(4, summaries.count { it.rolledDaysCount == 0 })

    val weeklyEntries = h.ledgerStore.allEntries.filter { it.sourceType == LedgerSourceType.WEEKLY_CLOSE }
    assertEquals(1, weeklyEntries.size)
    assertEquals(35, weeklyEntries.single().xpDelta)

    val rewinds = h.ledgerStore.observeArchivedRewinds().first()
    assertEquals(1, rewinds.size)
    assertEquals(SeasonId.parse("2026-Q1"), rewinds.single().seasonId)
    assertEquals(today, h.preferencesStore.getPreferences().lastCatchupLocalDate)
  }

  @Test
  fun crashedPendingDebriefOnMarch31FinalizesBeforeQ1RolloverPreservingLootboxAndRewindXp() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val march30 = LocalDate.of(2026, 3, 30)
    val march31 = LocalDate.of(2026, 3, 31)
    val april1 = LocalDate.of(2026, 4, 1)

    h.preferencesStore.updatePreferences {
      it.copy(lastCatchupLocalDate = march30)
    }
    h.commitStore.upsertCommitAggregate(
      h.buildCommit(
        id = "c_crash_mar31",
        localDate = march31,
        finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
        lootboxOpened = false,
      ),
    )

    h.clock.setDateTime(april1)
    val res = h.catchUpUseCase.runIfNeeded()
    assertTrue(res is AppResult.Ok)
    val summary = (res as AppResult.Ok).value
    assertEquals(1, summary.finalizedPendingSegments)
    assertEquals(SeasonId.parse("2026-Q1"), summary.quarterlyRewindGeneratedSeasonId)

    // Segment must be FINALIZED with lootboxOpened still false so Today Hub surfaces Pending Lootbox
    val commit = h.commitStore.observeCommitDetail("c_crash_mar31").first()!!
    val seg = commit.segments.single().segment
    assertEquals(FinalizationStatus.FINALIZED, seg.finalizationStatus)
    assertFalse(seg.lootboxOpened)
    assertTrue(h.commitStore.observePendingLootboxes().first().any { it.segmentId == seg.id })

    // Q1 Quarterly Rewind must include the finalized segment's commits & seasonal XP
    val rewindQ1 = h.ledgerStore.observeRewind(SeasonId.parse("2026-Q1")).first()
    assertNotNull(rewindQ1)
    assertEquals(1, rewindQ1!!.totalCommits)
    assertTrue(rewindQ1.totalSeasonalXp > 0)
    assertTrue(rewindQ1.finalSeasonalAthleteLevel >= 1)
    assertFalse(rewindQ1.viewed)
    assertEquals(SeasonId.parse("2026-Q1"), h.preferencesStore.getPreferences().unviewedRewindSeasonId)
  }

  @Test
  fun catchUpDetects14dInjuryCheckinAndExpiredDeload() = runTest {
    val h = AnalyticsTestHarness(testScheduler)
    h.seedCatalog()

    val startDate = LocalDate.of(2026, 2, 1)
    val injury = RecoveryWindow(
      id = "inj_14d",
      type = RecoveryWindowType.INJURY,
      startLocalDate = startDate,
      endLocalDate = null,
      targetMuscleIds = setOf(MajorMuscleGroup.SHOULDERS),
      checkin14dEnabled = true,
    )
    val deload = RecoveryWindow(
      id = "deload_7d",
      type = RecoveryWindowType.DELOAD,
      startLocalDate = LocalDate.of(2026, 2, 10),
      endLocalDate = LocalDate.of(2026, 2, 16),
    )
    h.recoveryStore.upsertWindow(injury)
    h.recoveryStore.upsertWindow(deload)

    h.preferencesStore.updatePreferences {
      it.copy(lastCatchupLocalDate = LocalDate.of(2026, 2, 14))
    }
    h.clock.setDateTime(LocalDate.of(2026, 2, 17))

    val res = (h.catchUpUseCase.runIfNeeded() as AppResult.Ok).value
    assertEquals(1, res.expiredDeloadCount)
    assertTrue("inj_14d" in res.triggeredInjuryCheckinIds)
    assertTrue("inj_14d" in h.preferencesStore.getPreferences().pendingInjuryCheckinIds)
  }
}
