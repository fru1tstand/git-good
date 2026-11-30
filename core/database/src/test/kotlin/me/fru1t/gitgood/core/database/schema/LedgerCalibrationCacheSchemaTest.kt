package me.fru1t.gitgood.core.database.schema

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import me.fru1t.gitgood.core.database.db.GitGoodDatabase
import me.fru1t.gitgood.core.database.entity.BodyweightRecordEntity
import me.fru1t.gitgood.core.database.entity.BranchCycleEntity
import me.fru1t.gitgood.core.database.entity.BranchEntity
import me.fru1t.gitgood.core.database.entity.BranchTemplateLinkEntity
import me.fru1t.gitgood.core.database.entity.CycleTemplateStateEntity
import me.fru1t.gitgood.core.database.entity.DerivedDailySnapshotEntity
import me.fru1t.gitgood.core.database.entity.TemplateMuscleBaselineEntity
import me.fru1t.gitgood.core.database.entity.WorkoutTemplateEntity
import me.fru1t.gitgood.core.database.schema.GitGoodDatabaseTestHelper.ledgerEntry
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LedgerCalibrationCacheSchemaTest {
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
  fun ledgerSumsHonorCountsTowardSeasonalAndBucketAAllocation() = runBlocking {
    val dao = db.progressionRecoveryDao()
    val q1Date = LocalDate.of(2026, 2, 10)
    val q1Season = SeasonId.of(2026, 1)

    dao.insertLedgerEntries(
      listOf(
        ledgerEntry(
          id = "l_a1",
          localDate = q1Date,
          createdAtUtc = 1_000L,
          xpDelta = 60,
          bucket = XpBucket.A,
          muscleId = MajorMuscleGroup.CHEST,
          countsTowardSeasonal = true,
        ),
        ledgerEntry(
          id = "l_a2",
          localDate = q1Date,
          createdAtUtc = 1_001L,
          xpDelta = 40,
          bucket = XpBucket.A,
          muscleId = MajorMuscleGroup.TRICEPS,
          countsTowardSeasonal = false, // Closed-season retro/amend: Lifetime ONLY.
        ),
        ledgerEntry(
          id = "l_b1",
          localDate = q1Date,
          createdAtUtc = 1_002L,
          xpDelta = 20,
          bucket = XpBucket.B,
          muscleId = null,
          countsTowardSeasonal = true,
          sourceType = LedgerSourceType.BODYWEIGHT_CHECKIN,
        ),
      ),
    )

    assertEquals(120, dao.getAthleteLifetimeXp())
    assertEquals(80, dao.getAthleteSeasonalXp(q1Season))

    val muscleLifetime = dao.getMuscleLifetimeXp().associate { it.muscleId to it.totalXp }
    assertEquals(60, muscleLifetime[MajorMuscleGroup.CHEST])
    assertEquals(40, muscleLifetime[MajorMuscleGroup.TRICEPS])

    val muscleSeasonal = dao.getMuscleSeasonalXp(q1Season).associate { it.muscleId to it.totalXp }
    assertEquals(60, muscleSeasonal[MajorMuscleGroup.CHEST])
    assertFalse(muscleSeasonal.containsKey(MajorMuscleGroup.TRICEPS))
    assertTrue(dao.hasTodayCheckinLedger(q1Date))
  }

  @Test
  fun bodyweightAndLedgerKeysetPaginationRespectsSameDateTieBreaks() = runBlocking {
    val dao = db.progressionRecoveryDao()
    val d1 = LocalDate.of(2026, 3, 1)
    val d2 = LocalDate.of(2026, 3, 2)

    listOf(
      BodyweightRecordEntity("bw_a", 1_000L, 1_000L, 0, "UTC", d1, 80.0, WeightUnit.KG),
      BodyweightRecordEntity("bw_b", 1_000L, 1_000L, 0, "UTC", d1, 80.5, WeightUnit.KG),
      BodyweightRecordEntity("bw_c", 2_000L, 2_000L, 0, "UTC", d2, 79.8, WeightUnit.KG),
    ).forEach { dao.upsertBodyweightRecord(it) }

    val bwPage1 = dao.getBodyweightKeysetPage(null, null, null, limit = 2)
    assertEquals(listOf("bw_c", "bw_b"), bwPage1.map { it.id })

    val lastBw = bwPage1.last()
    val bwPage2 = dao.getBodyweightKeysetPage(lastBw.localDate, lastBw.createdAtUtc, lastBw.id, limit = 2)
    assertEquals(listOf("bw_a"), bwPage2.map { it.id })

    dao.insertLedgerEntries(
      listOf(
        ledgerEntry("la", d1, 500L, 10),
        ledgerEntry("lb", d1, 500L, 10),
        ledgerEntry("lc", d2, 100L, 10),
      ),
    )

    val lPage1 = dao.getLedgerKeysetPage(null, null, null, null, null, null, null, limit = 2)
    assertEquals(listOf("lc", "lb"), lPage1.map { it.id })
    val lPage2 = dao.getLedgerKeysetPage(
      bucket = null,
      sourceType = null,
      muscleId = null,
      seasonId = null,
      cursorDate = lPage1.last().localDate,
      cursorCreatedAt = lPage1.last().createdAtUtc,
      cursorId = lPage1.last().id,
      limit = 2,
    )
    assertEquals(listOf("la"), lPage2.map { it.id })
  }

  @Test
  fun replaceSnapshotsFromPreservesEarlierDatesAndReplacesForward() = runBlocking {
    val dao = db.calibrationCacheDao()
    val d1 = LocalDate.of(2026, 1, 1)
    val d2 = LocalDate.of(2026, 1, 2)
    val d3 = LocalDate.of(2026, 1, 3)

    fun snap(d: LocalDate, load: Double) = DerivedDailySnapshotEntity(
      localDate = d,
      muscleId = MajorMuscleGroup.LEGS,
      dailyLoad = load,
      capacity42d = load * 0.1,
      acute7d = load * 0.2,
      freshness = 1.0,
      neglectRatio = 1.0,
      dailySystemicLoad = load,
      dailyXp = 50,
      commitCount = 1,
      activeRecoveryMask = 0,
      subRegionL1Error = 0.0,
      subRegionWatermark = 0.0,
    )

    dao.replaceSnapshotsFrom(d1, listOf(snap(d1, 100.0), snap(d2, 200.0), snap(d3, 300.0)))
    dao.replaceSnapshotsFrom(d2, listOf(snap(d2, 250.0)))

    val latest = dao.getLatestSnapshots()
    assertEquals(d2, latest.single().localDate)
    assertEquals(250.0, latest.single().dailyLoad, 1e-9)
  }

  @Test
  fun planningCascadeDeletesLinksCyclesStatesAndBaselines() = runBlocking {
    val dao = db.planningDao()
    val date = LocalDate.of(2026, 1, 10)

    dao.replaceTemplateAndItems(WorkoutTemplateEntity("t_1", "Leg Day", 1L, 1L), emptyList())
    dao.replaceTemplateMuscleBaselines(
      "t_1",
      listOf(TemplateMuscleBaselineEntity("t_1", MajorMuscleGroup.LEGS, 500.0, 3, 1L)),
    )
    dao.replaceBranchAndLinks(
      BranchEntity("b_1", "PPL", emptyMap(), 1L, 1L),
      listOf(BranchTemplateLinkEntity("b_1", "t_1", 0)),
    )
    dao.replaceCycleAndStates(
      BranchCycleEntity("cyc_1", "b_1", CycleStatus.OPEN, date, null, true),
      listOf(CycleTemplateStateEntity("cyc_1", "t_1", CycleTemplateStatus.PENDING, null)),
    )

    dao.deleteBranchById("b_1")
    assertTrue(dao.getLinksForBranch("b_1").isEmpty())
    assertTrue(dao.getCycleTemplateStates("cyc_1").isEmpty())
    assertEquals(1, dao.getTemplateMuscleBaselines("t_1").size)

    dao.deleteTemplateById("t_1")
    assertTrue(dao.getTemplateMuscleBaselines("t_1").isEmpty())
  }
}
