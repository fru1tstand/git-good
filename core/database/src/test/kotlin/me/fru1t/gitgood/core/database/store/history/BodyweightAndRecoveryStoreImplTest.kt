package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.db.RoomTransactionRunner
import me.fru1t.gitgood.core.database.store.history.HistoryStoreTestFixtures.ledgerEntry
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BodyweightAndRecoveryStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var bodyweightStore: BodyweightStoreImpl
  private lateinit var recoveryStore: RecoveryStoreImpl
  private lateinit var ledgerStore: LedgerStoreImpl

  @Before
  fun setup() {
    db = HistoryStoreTestFixtures.createInMemoryDb()
    val dispatchers = FakeDispatcherProvider()
    bodyweightStore = BodyweightStoreImpl(
      progressionRecoveryDao = db.progressionRecoveryDao(),
      dispatchers = dispatchers,
    )
    recoveryStore = RecoveryStoreImpl(
      progressionRecoveryDao = db.progressionRecoveryDao(),
      dispatchers = dispatchers,
    )
    ledgerStore = LedgerStoreImpl(
      progressionRecoveryDao = db.progressionRecoveryDao(),
      transactionRunner = RoomTransactionRunner(db),
      dispatchers = dispatchers,
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun bodyweightPaginationLatestWindowAndCheckinLedgerWork() = runBlocking {
    val baseDate = LocalDate.of(2026, 3, 1)
    for (i in 0 until 110) {
      val dayOffset = i / 3
      val createdAt = if ((i % 3) != 2) 10_000L else 20_000L
      val date = baseDate.plusDays(dayOffset.toLong())
      bodyweightStore.upsertRecord(
        BodyweightRecord(
          id = "bw_${i.toString().padStart(3, '0')}",
          timestampUtc = createdAt,
          createdAtUtc = createdAt,
          utcOffsetMinutes = 0,
          ianaZoneId = "UTC",
          localDate = date,
          rawValue = 75.0 + i * 0.1,
          unit = WeightUnit.KG,
        ),
      )
    }

    val p1 = bodyweightStore.getBodyweightPage(limit = 50)
    assertEquals(50, p1.items.size)
    assertTrue(p1.hasMore)

    val p2 = bodyweightStore.getBodyweightPage(cursor = p1.nextCursor, limit = 50)
    assertEquals(50, p2.items.size)
    assertTrue(p2.hasMore)

    val p3 = bodyweightStore.getBodyweightPage(cursor = p2.nextCursor, limit = 50)
    assertEquals(10, p3.items.size)
    assertFalse(p3.hasMore)
    assertNull(p3.nextCursor)

    val allIds = (p1.items + p2.items + p3.items).map { it.id }
    assertEquals(110, allIds.distinct().size)
    assertEquals(listOf("bw_002", "bw_001", "bw_000"), allIds.takeLast(3))
    assertEquals(allIds.first(), bodyweightStore.observeLatest().first()?.id)

    val windowRecords = bodyweightStore.getRecordsInWindow(baseDate, baseDate.plusDays(1))
    assertEquals(6, windowRecords.size)

    bodyweightStore.deleteRecord("bw_000")
    assertEquals(5, bodyweightStore.getRecordsInWindow(baseDate, baseDate.plusDays(1)).size)

    assertFalse(bodyweightStore.hasTodayCheckinLedger(baseDate))
    ledgerStore.appendEntries(
      listOf(
        ledgerEntry(
          id = "bw_xp_plus",
          localDate = baseDate,
          createdAtUtc = 1_000L,
          xpDelta = 20,
          bucket = XpBucket.B,
          muscleId = null,
          sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
        ),
      ),
    )
    assertTrue(bodyweightStore.hasTodayCheckinLedger(baseDate))

    ledgerStore.appendEntries(
      listOf(
        ledgerEntry(
          id = "bw_xp_minus",
          localDate = baseDate,
          createdAtUtc = 2_000L,
          xpDelta = -20,
          bucket = XpBucket.B,
          muscleId = null,
          sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
        ),
      ),
    )
    assertFalse(bodyweightStore.hasTodayCheckinLedger(baseDate))
  }

  @Test
  fun recoveryStoreOverlapQueriesAndAcknowledgeCheckinWork() = runBlocking {
    val jan1 = LocalDate.of(2026, 1, 1)
    val jan10 = LocalDate.of(2026, 1, 10)
    val jan15 = LocalDate.of(2026, 1, 15)
    val jan20 = LocalDate.of(2026, 1, 20)
    val feb1 = LocalDate.of(2026, 2, 1)

    val boundedBefore = RecoveryWindow(
      id = "rw_before",
      type = RecoveryWindowType.DELOAD,
      startLocalDate = jan1,
      endLocalDate = jan10,
      checkin14dEnabled = false,
    )
    val boundedOverlap = RecoveryWindow(
      id = "rw_overlap",
      type = RecoveryWindowType.VACATION,
      startLocalDate = jan10,
      endLocalDate = jan20,
      checkin14dEnabled = false,
    )
    val openInjury = RecoveryWindow(
      id = "rw_injury",
      type = RecoveryWindowType.INJURY,
      startLocalDate = jan15,
      endLocalDate = null,
      targetMuscleIds = setOf(MajorMuscleGroup.SHOULDERS),
      checkin14dEnabled = true,
      note = "Right shoulder tweak",
    )

    recoveryStore.upsertWindow(boundedBefore)
    recoveryStore.upsertWindow(boundedOverlap)
    recoveryStore.upsertWindow(openInjury)

    assertEquals(3, recoveryStore.observeAllWindows().first().size)

    val midJanOverlaps = recoveryStore.getWindowsOverlapping(jan15, jan20)
    assertEquals(setOf("rw_overlap", "rw_injury"), midJanOverlaps.map { it.id }.toSet())

    val febOverlaps = recoveryStore.getWindowsOverlapping(feb1, feb1.plusDays(5))
    assertEquals(listOf("rw_injury"), febOverlaps.map { it.id })

    recoveryStore.acknowledgeInjuryCheckin("rw_injury", feb1)
    val updated = recoveryStore.observeAllWindows().first().first { it.id == "rw_injury" }
    assertEquals(feb1, updated.lastCheckinAcknowledgedLocalDate)

    recoveryStore.deleteWindow("rw_before")
    assertEquals(2, recoveryStore.observeAllWindows().first().size)
  }
}
