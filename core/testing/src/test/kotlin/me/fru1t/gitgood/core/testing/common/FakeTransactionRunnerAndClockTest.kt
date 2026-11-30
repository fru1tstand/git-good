package me.fru1t.gitgood.core.testing.common

import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.store.FakeBodyweightStore
import me.fru1t.gitgood.core.testing.store.FakeCommitStore
import me.fru1t.gitgood.core.testing.store.FakeDraftStore
import me.fru1t.gitgood.core.testing.store.FakeLedgerStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeTransactionRunnerAndClockTest {
  @Test
  fun transactionRunner_commitsAcrossMultipleStores() = runTest {
    val draftStore = FakeDraftStore(initialDraft = SyntheticFixtures.draftAggregate())
    val commitStore = FakeCommitStore()
    val ledgerStore = FakeLedgerStore()
    val runner = FakeTransactionRunner(listOf(draftStore, commitStore, ledgerStore))

    runner.inTransaction {
      draftStore.deleteDraft("draft_1")
      commitStore.upsertCommitAggregate(SyntheticFixtures.commitAggregate(commitId = "c_1"))
      ledgerStore.appendEntries(listOf(SyntheticFixtures.ledgerEntry(id = "l_1", commitId = "c_1")))
    }

    assertEquals(1, runner.transactionCount)
    assertEquals(1, runner.committedCount)
    assertEquals(0, runner.rolledBackCount)
    assertNull(draftStore.getActiveDraft())
    assertEquals(1, commitStore.getCommitsByDate(SyntheticFixtures.DEFAULT_DATE).size)
    assertEquals(1, ledgerStore.allEntries.size)
  }

  @Test
  fun transactionRunner_rollsBackAllStoresOnRuntimeExceptionAndCancellation() = runTest {
    val initialDraft = SyntheticFixtures.draftAggregate()
    val draftStore = FakeDraftStore(initialDraft = initialDraft)
    val commitStore = FakeCommitStore()
    val ledgerStore = FakeLedgerStore()
    val bodyweightStore = FakeBodyweightStore()
    val runner = FakeTransactionRunner(listOf(draftStore, commitStore, ledgerStore, bodyweightStore))

    var threwIllegalState = false
    try {
      runner.inTransaction {
        draftStore.deleteDraft("draft_1")
        commitStore.upsertCommitAggregate(SyntheticFixtures.commitAggregate(commitId = "c_fail"))
        ledgerStore.appendEntries(listOf(SyntheticFixtures.ledgerEntry(id = "l_fail")))
        bodyweightStore.upsertRecord(SyntheticFixtures.bodyweightRecord(id = "bw_fail"))
        throw IllegalStateException("Simulated failure")
      }
    } catch (_: IllegalStateException) {
      threwIllegalState = true
    }

    assertTrue(threwIllegalState)
    assertEquals(1, runner.transactionCount)
    assertEquals(0, runner.committedCount)
    assertEquals(1, runner.rolledBackCount)
    assertNotNull(draftStore.getActiveDraft())
    assertTrue(commitStore.getCommitsByDate(SyntheticFixtures.DEFAULT_DATE).isEmpty())
    assertTrue(ledgerStore.allEntries.isEmpty())
    assertTrue(bodyweightStore.getBodyweightPage().items.isEmpty())

    var threwCancellation = false
    try {
      runner.inTransaction {
        draftStore.deleteDraft("draft_1")
        ledgerStore.appendEntries(listOf(SyntheticFixtures.ledgerEntry(id = "l_cancel")))
        throw CancellationException("Simulated cancellation")
      }
    } catch (_: CancellationException) {
      threwCancellation = true
    }

    assertTrue(threwCancellation)
    assertEquals(2, runner.transactionCount)
    assertEquals(2, runner.rolledBackCount)
    assertNotNull(draftStore.getActiveDraft())
    assertTrue(ledgerStore.allEntries.isEmpty())
  }

  @Test
  fun fakeClockProvider_advanceMillisAndDays() {
    val clock = FakeClockProvider()
    val startDate = clock.currentLocalDate()
    val startUtc = clock.nowUtcMillis()

    clock.advanceDays(3)
    assertEquals(startDate.plusDays(3), clock.currentLocalDate())
    assertEquals(startUtc + 3 * FakeClockProvider.MILLIS_PER_DAY, clock.nowUtcMillis())

    clock.advanceMillis(12 * 3_600_000L) // +12h from 12:00Z -> next day 00:00Z
    assertEquals(LocalDate.of(2026, 1, 19), clock.currentLocalDate())
    assertEquals(3 * FakeClockProvider.MILLIS_PER_DAY + 12 * 3_600_000L, clock.elapsedRealtimeMillis())
  }
}
