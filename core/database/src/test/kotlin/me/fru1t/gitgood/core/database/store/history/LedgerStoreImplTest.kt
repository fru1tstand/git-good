package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.contracts.character.LedgerFilter
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.db.RoomTransactionRunner
import me.fru1t.gitgood.core.database.store.history.HistoryStoreTestFixtures.ledgerEntry
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.QuarterlyRewindSnapshot
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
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
class LedgerStoreImplTest {
  private lateinit var db: GitGoodDatabase
  private lateinit var ledgerStore: LedgerStoreImpl

  @Before
  fun setup() {
    db = HistoryStoreTestFixtures.createInMemoryDb()
    ledgerStore = LedgerStoreImpl(
      progressionRecoveryDao = db.progressionRecoveryDao(),
      transactionRunner = RoomTransactionRunner(db),
      dispatchers = FakeDispatcherProvider(),
    )
  }

  @After
  fun tearDown() {
    db.close()
  }

  @Test
  fun keysetPaginationHandlesMultiplePagesOf50AndSameDateTieBreaking() = runBlocking {
    val baseDate = LocalDate.of(2026, 1, 1)
    val entries = (0 until 110).map { i ->
      val dayOffset = i / 3
      val createdAt = if ((i % 3) != 2) 10_000L else 20_000L
      ledgerEntry(
        id = "led_${i.toString().padStart(3, '0')}",
        localDate = baseDate.plusDays(dayOffset.toLong()),
        createdAtUtc = createdAt,
        xpDelta = 10,
      )
    }
    ledgerStore.appendEntries(entries)

    val p1 = ledgerStore.getLedgerPage(limit = 50)
    assertEquals(50, p1.items.size)
    assertTrue(p1.hasMore)

    val p2 = ledgerStore.getLedgerPage(cursor = p1.nextCursor, limit = 50)
    assertEquals(50, p2.items.size)
    assertTrue(p2.hasMore)

    val p3 = ledgerStore.getLedgerPage(cursor = p2.nextCursor, limit = 50)
    assertEquals(10, p3.items.size)
    assertFalse(p3.hasMore)
    assertNull(p3.nextCursor)

    val allIds = (p1.items + p2.items + p3.items).map { it.id }
    assertEquals(110, allIds.distinct().size)
    assertEquals(listOf("led_002", "led_001", "led_000"), allIds.takeLast(3))
  }

  @Test
  fun ledgerFiltersAndTotalsHonorCountsTowardSeasonalAndLifetime() = runBlocking {
    val q1Date = LocalDate.of(2026, 2, 10)
    val q2Date = LocalDate.of(2026, 4, 10)
    val q1 = SeasonId.of(2026, 1)

    ledgerStore.appendEntries(
      listOf(
        ledgerEntry(
          id = "l_q1_chest",
          localDate = q1Date,
          createdAtUtc = 1_000L,
          xpDelta = 100,
          bucket = XpBucket.A,
          muscleId = MajorMuscleGroup.CHEST,
          countsTowardSeasonal = true,
          commitId = "c_1",
        ),
        ledgerEntry(
          id = "l_q1_retro_chest",
          localDate = q1Date,
          createdAtUtc = 2_000L,
          xpDelta = 45,
          bucket = XpBucket.A,
          muscleId = MajorMuscleGroup.CHEST,
          countsTowardSeasonal = false, // Closed-season retro: lifetime only.
          sourceType = LedgerSourceType.AMEND_DELTA,
          commitId = "c_1",
        ),
        ledgerEntry(
          id = "l_q1_bucket_b",
          localDate = q1Date,
          createdAtUtc = 3_000L,
          xpDelta = 20,
          bucket = XpBucket.B,
          muscleId = null,
          countsTowardSeasonal = true,
          sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
        ),
        ledgerEntry(
          id = "l_q2_back",
          localDate = q2Date,
          createdAtUtc = 4_000L,
          xpDelta = 80,
          bucket = XpBucket.A,
          muscleId = MajorMuscleGroup.BACK,
          countsTowardSeasonal = true,
        ),
      ),
    )

    val totalsQ1 = ledgerStore.getTotalsByMuscleAndSeason(q1)
    assertEquals(245, totalsQ1.athleteLifetimeXp)
    assertEquals(120, totalsQ1.athleteSeasonalXp)
    assertEquals(145, totalsQ1.muscleLifetimeXp[MajorMuscleGroup.CHEST])
    assertEquals(80, totalsQ1.muscleLifetimeXp[MajorMuscleGroup.BACK])
    assertEquals(100, totalsQ1.muscleSeasonalXp[MajorMuscleGroup.CHEST])
    assertFalse(totalsQ1.muscleSeasonalXp.containsKey(MajorMuscleGroup.BACK))

    assertEquals(2, ledgerStore.getEntriesForCommit("c_1").size)
    val filteredPage = ledgerStore.getLedgerPage(
      filter = LedgerFilter(bucket = XpBucket.B, sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN),
    )
    assertEquals(listOf("l_q1_bucket_b"), filteredPage.items.map { it.id })
  }

  @Test
  fun achievementsAndRewindsUpsertObserveAndMarkViewed() = runBlocking {
    val q1 = SeasonId.of(2026, 1)
    ledgerStore.upsertAchievements(
      listOf(
        AchievementProgress(
          achievementId = AchievementId.FIRST_COMMIT,
          completionCount = 1,
          currentSiProgress = 1.0,
          nextSiTarget = 1.0,
          lastUnlockedAtUtc = 1_000L,
        ),
      ),
    )
    val achievements = ledgerStore.observeAchievements().first()
    assertEquals(1, achievements.size)
    assertEquals(AchievementId.FIRST_COMMIT, achievements.single().achievementId)

    ledgerStore.upsertRewind(
      QuarterlyRewindSnapshot(
        seasonId = q1,
        startLocalDate = LocalDate.of(2026, 1, 1),
        endLocalDate = LocalDate.of(2026, 3, 31),
        viewed = false,
        finalSeasonalAthleteLevel = 12,
        totalSeasonalXp = 3400,
        totalCommits = 40,
        totalWorkingSets = 500,
        totalEffectiveTonnageSi = 120_000.0,
        totalCardioDistanceSi = 0.0,
        longestEffectiveStreak = 14.0,
        completedBranchCyclesCount = 3,
        generatedAtUtc = 2_000L,
      ),
    )

    val archivedBefore = ledgerStore.observeArchivedRewinds().first()
    assertEquals(1, archivedBefore.size)
    assertFalse(archivedBefore.single().viewed)

    ledgerStore.markRewindViewed(q1)
    val rewindAfter = ledgerStore.observeRewind(q1).first()
    assertNotNull(rewindAfter)
    assertTrue(rewindAfter!!.viewed)
  }
}
