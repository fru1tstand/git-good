package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.db.RoomTransactionRunner
import me.fru1t.gitgood.core.database.entity.BranchEntity
import me.fru1t.gitgood.core.database.entity.RecoveryWindowEntity
import me.fru1t.gitgood.core.database.store.history.HistoryStoreTestFixtures.commitAggregate
import me.fru1t.gitgood.core.database.store.history.HistoryStoreTestFixtures.ledgerEntry
import me.fru1t.gitgood.core.database.store.history.HistoryStoreTestFixtures.telemetry
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommitStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var commitStore: CommitStoreImpl
  private lateinit var ledgerStore: LedgerStoreImpl

  @Before
  fun setup() {
    db = HistoryStoreTestFixtures.createInMemoryDb()
    val dispatchers = FakeDispatcherProvider()
    val txRunner = RoomTransactionRunner(db)
    commitStore = CommitStoreImpl(
      commitDao = db.commitDao(),
      progressionRecoveryDao = db.progressionRecoveryDao(),
      planningDao = db.planningDao(),
      calibrationCacheDao = db.calibrationCacheDao(),
      transactionRunner = txRunner,
      dispatchers = dispatchers,
    )
    ledgerStore = LedgerStoreImpl(
      progressionRecoveryDao = db.progressionRecoveryDao(),
      transactionRunner = txRunner,
      dispatchers = dispatchers,
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun keysetPaginationHandlesMultiplePagesOf30AndSameDateTieBreaking() = runBlocking {
    val baseDate = LocalDate.of(2026, 4, 1)
    // Create 65 commits across 30 days, with deliberate same-date & same-createdAtUtc ties.
    val allIdsDesc = ArrayList<String>(65)
    for (i in 0 until 65) {
      val dayOffset = i / 3
      val sameTsTie = (i % 3) != 2
      val createdAt = if (sameTsTie) 10_000L else 20_000L
      val id = "c_${i.toString().padStart(3, '0')}"
      commitStore.upsertCommitAggregate(
        commitAggregate(
          commitId = id,
          localDate = baseDate.plusDays(dayOffset.toLong()),
          createdAtUtc = createdAt,
        ),
      )
    }

    val p1 = commitStore.getCommitsPage(limit = 30)
    assertEquals(30, p1.items.size)
    assertTrue(p1.hasMore)
    assertNotNull(p1.nextCursor)

    val p2 = commitStore.getCommitsPage(cursor = p1.nextCursor, limit = 30)
    assertEquals(30, p2.items.size)
    assertTrue(p2.hasMore)
    assertNotNull(p2.nextCursor)

    val p3 = commitStore.getCommitsPage(cursor = p2.nextCursor, limit = 30)
    assertEquals(5, p3.items.size)
    assertFalse(p3.hasMore)
    assertNull(p3.nextCursor)

    allIdsDesc.addAll((p1.items + p2.items + p3.items).map { it.commitId })
    assertEquals(65, allIdsDesc.distinct().size)
    // Verify tie-breaking inside the earliest day (dayOffset = 0 -> c_000, c_001 at 10_000L, c_002 at 20_000L).
    assertEquals(listOf("c_002", "c_001", "c_000"), allIdsDesc.takeLast(3))
  }

  @Test
  fun commitFiltersAndSummaryRowPopulateMetadataCorrectly() = runBlocking {
    val d1 = LocalDate.of(2026, 5, 1)
    val d2 = LocalDate.of(2026, 5, 2)
    db.planningDao().upsertBranch(BranchEntity("br_ppl", "PPL", emptyMap(), 1L, 1L))
    db.progressionRecoveryDao().upsertRecoveryWindow(
      RecoveryWindowEntity(
        id = "rw_deload",
        type = RecoveryWindowType.DELOAD,
        startLocalDate = d2,
        endLocalDate = d2,
        targetMuscleIds = emptySet(),
        targetExerciseIds = emptySet(),
        checkin14dEnabled = false,
        lastCheckinAcknowledgedLocalDate = null,
        note = null,
      ),
    )

    commitStore.upsertCommitAggregate(
      commitAggregate(
        commitId = "c_chest",
        localDate = d1,
        createdAtUtc = 1_000L,
        branchId = "br_ppl",
        originType = OriginType.TEMPLATE,
        muscle = MajorMuscleGroup.CHEST,
        capacityHigh = true,
        hasPr = true,
      ),
    )
    commitStore.upsertCommitAggregate(
      commitAggregate(
        commitId = "c_back",
        localDate = d2,
        createdAtUtc = 2_000L,
        muscle = MajorMuscleGroup.BACK,
        lootboxOpened = false,
      ),
    )
    ledgerStore.appendEntries(
      listOf(ledgerEntry("l_1", d1, 1_001L, xpDelta = 95, commitId = "c_chest")),
    )

    val chestPage = commitStore.getCommitsPage(
      filter = CommitFilter(muscleId = MajorMuscleGroup.CHEST),
      limit = 10,
    )
    assertEquals(1, chestPage.items.size)
    val row = chestPage.items.single()
    assertEquals("c_chest", row.commitId)
    assertEquals("PPL", row.branchName)
    assertEquals(95, row.totalXpAwarded)
    assertEquals(1, row.prCount)
    assertEquals(1, row.capacityHighCount)
    assertEquals(listOf(MajorMuscleGroup.CHEST), row.targetedMuscleIds)

    val deloadPage = commitStore.getCommitsPage(
      filter = CommitFilter(recoveryMode = EffectiveRecoveryMode.DELOAD),
      limit = 10,
    )
    assertEquals(listOf("c_back"), deloadPage.items.map { it.commitId })
    assertEquals(listOf(EffectiveRecoveryMode.DELOAD), deloadPage.items.single().recoveryModeTags)
    assertTrue(deloadPage.items.single().hasPendingLootbox)
  }

  @Test
  fun observeCalendarMonthAndCommitQueriesAndDebriefUpdatesWork() = runBlocking {
    val date = LocalDate.of(2026, 6, 10)
    commitStore.upsertCommitAggregate(
      commitAggregate(
        commitId = "c_cal",
        localDate = date,
        createdAtUtc = 5_000L,
        utcOffsetMinutes = -420,
        ianaZoneId = "America/Los_Angeles",
        finalizationStatus = FinalizationStatus.FINALIZED,
      ),
    )
    ledgerStore.appendEntries(
      listOf(ledgerEntry("l_cal", date, 5_001L, xpDelta = 110, commitId = "c_cal")),
    )

    val projections = commitStore.observeCalendarMonth(YearMonth.of(2026, 6)).first()
    assertEquals(1, projections.size)
    assertEquals(date, projections.single().localDate)
    assertEquals(1, projections.single().commitCount)
    assertEquals(110, projections.single().totalXpAwarded)
    assertEquals(150.0, projections.single().totalSystemicLoad, 1e-9)

    assertNotNull(commitStore.getCommitByDateAndZone(date, -420, "America/Los_Angeles"))
    assertNull(commitStore.getCommitByDateAndZone(date, 0, "UTC"))
    assertEquals(1, commitStore.getCommitsByDate(date).size)
    assertEquals(1, commitStore.getCommitsFromDate(date).size)

    commitStore.updateSegmentDebriefInput(
      segmentId = "seg_c_cal",
      patch = DebriefInputPatch(
        exerciseRirUpdates = mapOf("cex_c_cal" to RirFeedback.HARD),
        overallSentiment = WorkoutSentiment.GREAT,
        debriefNote = "Felt strong",
        updateDebriefNote = true,
        updateTemplateRequested = true,
      ),
    )
    val detail = commitStore.observeCommitDetail("c_cal").first()!!
    assertEquals("Felt strong", detail.commit.note)
    assertEquals("Felt strong", detail.segments.single().segment.debriefNote)
    assertEquals(WorkoutSentiment.GREAT, detail.segments.single().segment.overallSentiment)
    assertTrue(detail.segments.single().segment.updateTemplateRequested)
    assertEquals(
      RirFeedback.HARD,
      detail.segments.single().sections.single().exercises.single().exercise.rirFeedback,
    )
  }

  @Test
  fun pendingDebriefLootboxAndHardDeletePreservesLedgerAndTelemetry() = runBlocking {
    val date = LocalDate.of(2026, 7, 4)
    commitStore.upsertCommitAggregate(
      commitAggregate(
        commitId = "c_debrief",
        localDate = date,
        createdAtUtc = 1_000L,
        finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
        lootboxOpened = false,
      ),
    )
    commitStore.upsertCommitAggregate(
      commitAggregate(
        commitId = "c_loot",
        localDate = date,
        createdAtUtc = 2_000L,
        finalizationStatus = FinalizationStatus.FINALIZED,
        lootboxOpened = false,
      ),
    )
    ledgerStore.appendEntries(
      listOf(
        ledgerEntry(
          id = "led_loot",
          localDate = date,
          createdAtUtc = 2_001L,
          xpDelta = 75,
          commitId = "c_loot",
          segmentId = "seg_c_loot",
        ),
      ),
    )
    commitStore.appendPredictionTelemetry(telemetry("tel_1", commitSetId = "set_c_loot"))

    val pendingDebrief = commitStore.getPendingDebriefSegments()
    assertEquals(listOf("seg_c_debrief"), pendingDebrief.map { it.segmentId })

    val pendingLoot = commitStore.observePendingLootboxes().first()
    assertEquals(listOf("seg_c_loot"), pendingLoot.map { it.segmentId })
    assertEquals(75, pendingLoot.single().xpDeltaTotal)

    commitStore.markLootboxOpened("seg_c_loot")
    assertTrue(commitStore.observePendingLootboxes().first().isEmpty())

    commitStore.hardDeleteCommit("c_loot")
    assertNull(commitStore.observeCommitDetail("c_loot").first())
    assertTrue(db.commitDao().getSegmentsForCommit("c_loot").isEmpty())

    // LedgerEntry rows survive hardDeleteCommit intact.
    val survivedLedger = ledgerStore.getEntriesForCommit("c_loot")
    assertEquals(1, survivedLedger.size)
    assertEquals("c_loot", survivedLedger.single().commitId)

    // PredictionTelemetry survives with commitSetId set to null.
    val survivedTelemetry = db.commitDao().getTelemetryById("tel_1")
    assertNotNull(survivedTelemetry)
    assertNull(survivedTelemetry!!.commitSetId)
  }
}
