package me.fru1t.gitgood.core.database.schema

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.db.RoomTransactionRunner
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commit
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commitExercise
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.commitSet
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.ledgerEntry
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.section
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.segment
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.telemetry
import me.fru1t.gitgood.core.model.FinalizationStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CommitAndPaginationSchemaTest {
  private lateinit var db: GitGoodDatabase

  @Before
  fun setup() {
    db = GitGoodDatabaseTestHelper.createInMemoryDb()
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun keysetPaginationOrdersCommitsByLocalDateDescCreatedAtDescIdDesc() = runBlocking {
    val commitDao = db.commitDao()
    val d1 = LocalDate.of(2026, 1, 15)
    val d2 = LocalDate.of(2026, 1, 16)

    val rows = listOf(
      commit("c_a", d1, 1_000L),
      commit("c_b", d1, 1_000L),
      commit("c_c", d1, 2_000L),
      commit("c_d", d2, 500L),
    )
    rows.forEach { entity ->
      commitDao.upsertCommitAggregateTree(
        commit = entity,
        segments = listOf(segment("seg_${entity.id}", entity.id)),
        sections = emptyList(),
        exercises = emptyList(),
        sets = emptyList(),
      )
    }

    val page1 = commitDao.getCommitsKeysetPage(
      fromDate = null,
      toDate = null,
      includePendingDebrief = false,
      branchId = null,
      templateId = null,
      originType = null,
      exerciseId = null,
      cursorDate = null,
      cursorCreatedAt = null,
      cursorId = null,
      limit = 2,
    )
    assertEquals(listOf("c_d", "c_c"), page1.map { it.id })

    val last1 = page1.last()
    val page2 = commitDao.getCommitsKeysetPage(
      fromDate = null,
      toDate = null,
      includePendingDebrief = false,
      branchId = null,
      templateId = null,
      originType = null,
      exerciseId = null,
      cursorDate = last1.localDate,
      cursorCreatedAt = last1.createdAtUtc,
      cursorId = last1.id,
      limit = 2,
    )
    // Same date & same createdAtUtc: id DESC puts "c_b" before "c_a".
    assertEquals(listOf("c_b", "c_a"), page2.map { it.id })
  }

  @Test
  fun hardDeleteCommitCascadesTreePreservesLedgerAndSetsTelemetryCommitSetIdNull() = runBlocking {
    val commitDao = db.commitDao()
    val ledgerDao = db.progressionRecoveryDao()
    val date = LocalDate.of(2026, 1, 20)

    commitDao.upsertCommitAggregateTree(
      commit = commit("c_del", date, 10_000L),
      segments = listOf(segment("seg_del", "c_del")),
      sections = listOf(section("sec_del", "seg_del")),
      exercises = listOf(commitExercise("ce_del", "sec_del")),
      sets = listOf(commitSet("cs_del", "ce_del")),
    )
    ledgerDao.insertLedgerEntries(
      listOf(
        ledgerEntry(
          id = "led_1",
          localDate = date,
          createdAtUtc = 10_001L,
          xpDelta = 120,
          commitId = "c_del",
          segmentId = "seg_del",
        ),
      ),
    )
    commitDao.insertPredictionTelemetry(telemetry("tel_1", commitSetId = "cs_del"))

    commitDao.hardDeleteCommit("c_del")

    assertNull(commitDao.getCommitById("c_del"))
    assertTrue(commitDao.getSegmentsForCommit("c_del").isEmpty())
    assertTrue(commitDao.getSectionsForSegmentIds(listOf("seg_del")).isEmpty())
    assertTrue(commitDao.getExercisesForSectionIds(listOf("sec_del")).isEmpty())
    assertTrue(commitDao.getSetsForExerciseIds(listOf("ce_del")).isEmpty())

    val survivedLedger = ledgerDao.getEntriesForCommit("c_del")
    assertEquals(1, survivedLedger.size)
    assertEquals("c_del", survivedLedger.first().commitId)
    assertEquals("seg_del", survivedLedger.first().segmentId)

    val survivedTelemetry = commitDao.getTelemetryById("tel_1")
    assertNotNull(survivedTelemetry)
    assertNull(survivedTelemetry!!.commitSetId)
  }

  @Test
  fun pendingDebriefAndPendingLootboxQueriesFilterCorrectly() = runBlocking {
    val commitDao = db.commitDao()
    val ledgerDao = db.progressionRecoveryDao()
    val date = LocalDate.of(2026, 2, 1)

    commitDao.upsertCommitAggregateTree(
      commit = commit("c_1", date, 1_000L),
      segments = listOf(
        segment(
          id = "seg_pending_debrief",
          commitId = "c_1",
          index = 0,
          finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
          lootboxOpened = false,
        ),
        segment(
          id = "seg_pending_loot",
          commitId = "c_1",
          index = 1,
          finalizationStatus = FinalizationStatus.FINALIZED,
          lootboxOpened = false,
        ),
        segment(
          id = "seg_opened",
          commitId = "c_1",
          index = 2,
          finalizationStatus = FinalizationStatus.FINALIZED,
          lootboxOpened = true,
        ),
      ),
      sections = emptyList(),
      exercises = emptyList(),
      sets = emptyList(),
    )
    ledgerDao.insertLedgerEntries(
      listOf(
        ledgerEntry(
          id = "led_loot",
          localDate = date,
          createdAtUtc = 2_000L,
          xpDelta = 85,
          commitId = "c_1",
          segmentId = "seg_pending_loot",
        ),
      ),
    )

    val pendingDebrief = commitDao.getPendingDebriefSegments()
    assertEquals(listOf("seg_pending_debrief"), pendingDebrief.map { it.segmentId })

    val pendingLootboxes = commitDao.observePendingLootboxes().first()
    assertEquals(1, pendingLootboxes.size)
    assertEquals("seg_pending_loot", pendingLootboxes.first().segmentId)
    assertEquals(85, pendingLootboxes.first().xpDeltaTotal)

    commitDao.markLootboxOpened("seg_pending_loot")
    assertTrue(commitDao.observePendingLootboxes().first().isEmpty())
  }

  @Test
  fun roomTransactionRunnerRollsBackOnFailure() = runBlocking {
    val runner = RoomTransactionRunner(db)
    val commitDao = db.commitDao()
    val date = LocalDate.of(2026, 2, 2)

    val threw = runCatching {
      runner.inTransaction {
        commitDao.upsertCommit(commit("c_tx_fail", date, 1_000L))
        error("Simulated crash mid-transaction")
      }
    }.isFailure

    assertTrue(threw)
    assertNull(commitDao.getCommitById("c_tx_fail"))
  }

  @Test
  fun exportedRoomSchemaJsonExistsInTestAssets() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val schemaPath = "me.fru1t.gitgood.core.database.db.GitGoodDatabase/1.json"
    val schemaJson = context.assets.open(schemaPath).bufferedReader().use { it.readText() }
    assertTrue(schemaJson.contains("\"formatVersion\""))
    assertTrue(schemaJson.contains("\"commits\""))
    assertTrue(schemaJson.contains("\"prediction_telemetry\""))
  }
}
