package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeysetPaginationAndStoreTest {
  @Test
  fun commitStore_keysetPagination_tiesBreakByCreatedAtUtcDescThenIdDesc() = runTest {
    val d1 = LocalDate.of(2026, 1, 10)
    val d2 = LocalDate.of(2026, 1, 12)
    // Same date d2, same createdAtUtc = 2000 for c_b and c_a -> c_b > c_a
    val c1 = SyntheticFixtures.commitAggregate(commitId = "c_a", localDate = d2, createdAtUtc = 2000L)
    val c2 = SyntheticFixtures.commitAggregate(commitId = "c_b", localDate = d2, createdAtUtc = 2000L)
    val c3 = SyntheticFixtures.commitAggregate(commitId = "c_c", localDate = d2, createdAtUtc = 3000L)
    val c4 = SyntheticFixtures.commitAggregate(commitId = "c_d", localDate = d1, createdAtUtc = 9000L)
    val c5 = SyntheticFixtures.commitAggregate(commitId = "c_e", localDate = d1, createdAtUtc = 5000L)

    val store = FakeCommitStore(initialCommits = listOf(c1, c2, c3, c4, c5))

    val page1 = store.getCommitsPage(filter = CommitFilter(), cursor = null, limit = 2)
    assertEquals(listOf("c_c", "c_b"), page1.items.map { it.commitId })
    assertTrue(page1.hasMore)
    assertNotNull(page1.nextCursor)

    val page2 = store.getCommitsPage(filter = CommitFilter(), cursor = page1.nextCursor, limit = 2)
    assertEquals(listOf("c_a", "c_d"), page2.items.map { it.commitId })
    assertTrue(page2.hasMore)

    val page3 = store.getCommitsPage(filter = CommitFilter(), cursor = page2.nextCursor, limit = 2)
    assertEquals(listOf("c_e"), page3.items.map { it.commitId })
    assertFalse(page3.hasMore)
    assertNull(page3.nextCursor)
  }

  @Test
  fun commitStore_hardDeleteCommit_preservesTelemetryWithNullCommitSetId_andPendingLootbox() = runTest {
    val d1 = LocalDate.of(2026, 2, 1)
    val pending = SyntheticFixtures.commitAggregate(
      commitId = "c_pending",
      localDate = d1,
      finalizationStatus = FinalizationStatus.FINALIZED,
      lootboxOpened = false,
      setCount = 2,
    )
    val store = FakeCommitStore(initialCommits = listOf(pending))
    assertEquals(1, store.observePendingLootboxes().first().size)

    store.appendPredictionTelemetry(
      PredictionTelemetry(
        id = "tel_1",
        commitSetId = "c_pending_set_0",
        exerciseId = "ex_press_1",
        exerciseVersionId = "ex_press_1_v1",
        predictedAnchor = 60.0,
        predictedReactive = 10,
        predictionTier = 1,
        actualAnchor = 60.0,
        actualReactive = 10,
        effortSlider = 5,
        intraSessionFatigue = 1.0,
        recordedAtUtc = 1000L,
      ),
    )

    val monthProjections = store.observeCalendarMonth(YearMonth.of(2026, 2)).first()
    assertEquals(1, monthProjections.size)
    assertEquals(listOf("c_pending"), monthProjections.first().commitIds)

    store.hardDeleteCommit("c_pending")
    assertNull(store.observeCommitDetail("c_pending").first())
    assertTrue(store.observePendingLootboxes().first().isEmpty())
    assertEquals(1, store.telemetryRecords.size)
    assertNull(store.telemetryRecords.first().commitSetId)
  }

  @Test
  fun ledgerStore_keysetPaginationAndSeasonalSummation() = runTest {
    val d1 = LocalDate.of(2026, 1, 5)
    val d2 = LocalDate.of(2026, 1, 6)
    val entries = listOf(
      SyntheticFixtures.ledgerEntry(
        id = "l_1", localDate = d1, createdAtUtc = 100L,
        countsTowardSeasonal = true, bucket = XpBucket.A, xpDelta = 30, muscleId = MajorMuscleGroup.CHEST,
      ),
      SyntheticFixtures.ledgerEntry(
        id = "l_2", localDate = d2, createdAtUtc = 200L,
        countsTowardSeasonal = true, bucket = XpBucket.A, xpDelta = 50, muscleId = MajorMuscleGroup.CHEST,
      ),
      SyntheticFixtures.ledgerEntry(
        id = "l_3", localDate = d2, createdAtUtc = 200L,
        countsTowardSeasonal = false, bucket = XpBucket.A, xpDelta = 40, muscleId = MajorMuscleGroup.CHEST,
      ),
      SyntheticFixtures.ledgerEntry(
        id = "l_4", localDate = d2, createdAtUtc = 300L,
        countsTowardSeasonal = true, bucket = XpBucket.B, xpDelta = 20, muscleId = null,
        sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
      ),
    )
    val store = FakeLedgerStore(initialEntries = entries)

    val p1 = store.getLedgerPage(cursor = null, limit = 2)
    assertEquals(listOf("l_4", "l_3"), p1.items.map { it.id })
    assertTrue(p1.hasMore)

    val p2 = store.getLedgerPage(cursor = p1.nextCursor, limit = 2)
    assertEquals(listOf("l_2", "l_1"), p2.items.map { it.id })
    assertFalse(p2.hasMore)

    val totals = store.getTotalsByMuscleAndSeason(SeasonId.of(2026, 1))
    assertEquals(140, totals.athleteLifetimeXp)
    assertEquals(100, totals.athleteSeasonalXp)
    assertEquals(120, totals.muscleLifetimeXp[MajorMuscleGroup.CHEST])
    assertEquals(80, totals.muscleSeasonalXp[MajorMuscleGroup.CHEST])
  }

  @Test
  fun bodyweightStore_keysetPagination_multiPageTieBreaking() = runTest {
    val d1 = LocalDate.of(2026, 3, 1)
    val d2 = LocalDate.of(2026, 3, 2)
    val records = listOf(
      SyntheticFixtures.bodyweightRecord(id = "bw_1", localDate = d1, createdAtUtc = 100L),
      SyntheticFixtures.bodyweightRecord(id = "bw_2", localDate = d2, createdAtUtc = 500L),
      SyntheticFixtures.bodyweightRecord(id = "bw_3", localDate = d2, createdAtUtc = 500L),
      SyntheticFixtures.bodyweightRecord(id = "bw_4", localDate = d2, createdAtUtc = 800L),
    )
    val store = FakeBodyweightStore(initialRecords = records)

    val page1 = store.getBodyweightPage(cursor = null, limit = 2)
    assertEquals(listOf("bw_4", "bw_3"), page1.items.map { it.id })
    assertTrue(page1.hasMore)

    val page2 = store.getBodyweightPage(cursor = page1.nextCursor, limit = 2)
    assertEquals(listOf("bw_2", "bw_1"), page2.items.map { it.id })
    assertFalse(page2.hasMore)
  }
}
