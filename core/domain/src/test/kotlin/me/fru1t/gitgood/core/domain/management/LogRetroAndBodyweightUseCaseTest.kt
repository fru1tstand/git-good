package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.history.RetroSetDraft
import me.fru1t.gitgood.core.model.BodyweightEffSource
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRetroAndBodyweightUseCaseTest {

  @Test
  fun retro_rejectsFutureDate() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    val res = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = today.plusDays(1),
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 135.0, rawReactive = 8, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )
    assertTrue(res is AppResult.Err)
    assertTrue((res as AppResult.Err).error is AppError.ValidationError)

    val outOfRangeEffort = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = today,
        effortSlider = 7,
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 135.0, rawReactive = 8, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    )
    assertTrue(outOfRangeEffort is AppResult.Err)
    assertTrue((outOfRangeEffort as AppResult.Err).error is AppError.ValidationError)
  }

  @Test
  fun retro_enforcesPriorCycleProtectionAndClosedSeasonRules() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    val branch = SyntheticFixtures.branchWithTemplates()
    h.branchTemplateStore.upsertTemplate(branch.templates[0])
    h.branchTemplateStore.upsertTemplate(branch.templates[1])
    h.branchTemplateStore.upsertBranch(branch.branch, branch.templates.map { it.template.id })
    h.branchTemplateStore.upsertCycle(
      SyntheticFixtures.branchCycle(
        cycleId = "cycle_active",
        branchId = branch.branch.id,
        templateIds = branch.templates.map { it.template.id },
        startedLocalDate = LocalDate.of(2026, 2, 1),
      ),
    )

    // Log a retro workout dated BEFORE cycle startedLocalDate (same active season).
    val priorDate = LocalDate.of(2026, 1, 20)
    val priorRes = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = priorDate,
        workoutTemplateId = "tpl_upper_1",
        branchId = branch.branch.id,
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 185.0, rawReactive = 8, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    ) as AppResult.Ok

    val commit = h.commitStore.observeCommitDetail(priorRes.value.commitId).first()!!
    assertEquals(FinalizationStatus.FINALIZED, commit.segments.first().segment.finalizationStatus)
    assertFalse(priorRes.value.lootboxOpened)

    // Active cycle must remain completely untouched (PENDING & sequenceIntact = true).
    val openCycle = h.branchTemplateStore.getOpenCycle(branch.branch.id)!!
    assertTrue(openCycle.cycle.sequenceIntact)
    assertTrue(openCycle.templateStates.all { it.status == CycleTemplateStatus.PENDING })

    // Closed season retro -> lootboxOpened = true, countsTowardSeasonal = false.
    val closedDate = LocalDate.of(2025, 11, 5)
    val closedRes = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = closedDate,
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = listOf(RetroSetDraft(rawAnchor = 185.0, rawReactive = 8, stationSnapshot = SyntheticFixtures.stationSnapshot())),
          ),
        ),
      ),
    ) as AppResult.Ok

    assertTrue(closedRes.value.isClosedSeason)
    assertTrue(closedRes.value.lootboxOpened)
    val closedLedger = h.ledgerStore.getEntriesForCommit(closedRes.value.commitId)
    assertTrue(closedLedger.isNotEmpty())
    assertTrue(closedLedger.all { !it.countsTowardSeasonal })
  }

  @Test
  fun bodyweight_awards20XpOncePerDayReversesOnLastDeleteAndSyncsLevelDownward() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    val currentSeason = SeasonId.fromLocalDate(today)

    // Seed 890 seasonal/lifetime XP so +20 XP reaches 910 (>= 900 Lv 2 seasonal athlete),
    // and -20 XP reversal drops back to 890 (Lv 1).
    h.ledgerStore.appendEntries(
      listOf(
        SyntheticFixtures.ledgerEntry(
          id = "seed_bw_lvl",
          localDate = today.minusDays(2),
          xpDelta = 890,
          bucket = XpBucket.B,
          muscleId = null,
          commitId = null,
          segmentId = null,
        ),
      ),
    )

    val firstSave = h.logBodyweightUseCase.save(
      recordId = null,
      rawValue = 180.0,
      unit = WeightUnit.LB,
      localDate = today,
    ) as AppResult.Ok
    assertEquals(20, firstSave.value.awardedCheckinXp)
    assertEquals(SiConversions.lbToKg(180.0), firstSave.value.updatedBwEffKg, 1e-4)

    val totalsPeak = h.ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
    assertEquals(
      2,
      h.xpLedgerEngine.computeLevelFromXp(totalsPeak.athleteSeasonalXp, LevelTrack.SEASONAL_ATHLETE).level,
    )

    // Second reading today awards 0 XP and shifts Bodyweight_eff to 7-day moving average.
    val secondSave = h.logBodyweightUseCase.save(
      recordId = null,
      rawValue = 182.0,
      unit = WeightUnit.LB,
      localDate = today,
    ) as AppResult.Ok
    assertEquals(0, secondSave.value.awardedCheckinXp)
    assertEquals(SiConversions.lbToKg(181.0), secondSave.value.updatedBwEffKg, 1e-4)

    val summaryMid = h.logBodyweightUseCase.observeSummary().first()
    assertEquals(BodyweightEffSource.TRAILING_7D_AVERAGE, summaryMid.bwEffSource)
    assertTrue(summaryMid.todayCheckinLogged)

    // Delete first record: 1 record still remains today -> NO -20 XP reversal yet.
    h.logBodyweightUseCase.delete(firstSave.value.record.id)
    assertTrue(h.bodyweightStore.hasTodayCheckinLedger(today))

    // Delete last record on today -> appends -20 XP reversal & drops Seasonal Level back to 1.
    h.logBodyweightUseCase.delete(secondSave.value.record.id)
    assertFalse(h.bodyweightStore.hasTodayCheckinLedger(today))
    val totalsAfterDelete = h.ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
    assertEquals(890, totalsAfterDelete.athleteSeasonalXp)
    assertEquals(
      1,
      h.xpLedgerEngine.computeLevelFromXp(totalsAfterDelete.athleteSeasonalXp, LevelTrack.SEASONAL_ATHLETE).level,
    )
    val bwEntries = h.ledgerStore.getLedgerPage().items.filter { it.sourceType == LedgerSourceType.BODYWEIGHT_CHECKIN }
    assertEquals(listOf(-20, 20), bwEntries.map { it.xpDelta })
  }

  @Test
  fun bodyweight_editInPlaceUpdatesValueAndFallbackWhenOlderThan7Days() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)

    val oldSave = h.logBodyweightUseCase.save(
      recordId = null,
      rawValue = 80.0,
      unit = WeightUnit.KG,
      localDate = today.minusDays(14),
    ) as AppResult.Ok
    assertEquals(0, oldSave.value.awardedCheckinXp)
    assertEquals(80.0, oldSave.value.updatedBwEffKg, 1e-4)

    val summary = h.logBodyweightUseCase.observeSummary().first()
    assertEquals(BodyweightEffSource.MOST_RECENT_FALLBACK, summary.bwEffSource)

    // Edit existing record in place.
    val edited = h.logBodyweightUseCase.save(
      recordId = oldSave.value.record.id,
      rawValue = 82.5,
      unit = WeightUnit.KG,
      localDate = today.minusDays(14),
    ) as AppResult.Ok
    assertEquals(82.5, edited.value.updatedBwEffKg, 1e-4)
  }
}
