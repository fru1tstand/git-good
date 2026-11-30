package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.history.RetroExerciseDraft
import me.fru1t.gitgood.core.contracts.history.RetroSetDraft
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeleteCommitUseCaseTest {

  @Test
  fun deleteHard_reversesXpSyncsLevelDownwardAndPreservesTelemetry() = runTest {
    val today = LocalDate.of(2026, 2, 10)
    val h = ManagementTestHarness(initialDate = today)
    h.seedDefaultCatalog()

    // Seed enough prior seasonal/lifetime XP so adding and deleting a heavy workout crosses a level boundary.
    h.ledgerStore.appendEntries(
      listOf(
        SyntheticFixtures.ledgerEntry(
          id = "seed_xp_1",
          localDate = today.minusDays(5),
          xpDelta = 850,
          bucket = XpBucket.B,
          muscleId = null,
          commitId = null,
          segmentId = null,
        ),
      ),
    )
    val retro = h.logRetroWorkoutUseCase.save(
      RetroDraft(
        localDate = today,
        exercises = listOf(
          RetroExerciseDraft(
            exerciseId = "ex_press_1",
            sets = List(5) {
              RetroSetDraft(rawAnchor = 225.0, rawReactive = 10, stationSnapshot = SyntheticFixtures.stationSnapshot())
            },
          ),
        ),
      ),
    ) as AppResult.Ok

    val commit = h.commitStore.observeCommitDetail(retro.value.commitId).first()!!
    val firstSetId = commit.segments.first().sections.first().exercises.first().sets.first().id
    h.commitStore.appendPredictionTelemetry(
      PredictionTelemetry(
        id = "tel_1",
        commitSetId = firstSetId,
        exerciseId = "ex_press_1",
        exerciseVersionId = "ex_press_1_v1",
        predictedAnchor = 225.0,
        predictedReactive = 10,
        predictionTier = 1,
        actualAnchor = 225.0,
        actualReactive = 10,
        effortSlider = 5,
        intraSessionFatigue = 1.0,
        recordedAtUtc = 1000L,
      ),
    )

    val totalsPeak = h.ledgerStore.getTotalsByMuscleAndSeason(SeasonId.fromLocalDate(today))
    val peakSeasonalLvl = h.xpLedgerEngine.computeLevelFromXp(
      totalsPeak.athleteSeasonalXp,
      LevelTrack.SEASONAL_ATHLETE,
    ).level
    assertTrue(peakSeasonalLvl >= 2)

    val delRes = h.deleteCommitUseCase.deleteHard(commit.commit.id) as AppResult.Ok
    assertTrue(delRes.value.xpDeltaTotal < 0)
    assertEquals(1, delRes.value.updatedSeasonalAthleteLevel)
    assertNull(h.commitStore.observeCommitDetail(commit.commit.id).first())

    // PredictionTelemetry survived with commitSetId = null; ledger rows retained with reversing AMEND_DELTA.
    assertEquals(null, h.commitStore.telemetryRecords.single().commitSetId)
    val commitLedger = h.ledgerStore.getEntriesForCommit(commit.commit.id)
    assertTrue(commitLedger.any { it.sourceType == LedgerSourceType.AMEND_DELTA && it.xpDelta < 0 })

    // Derived cache recomputed cleanly.
    val snapToday = h.derivedCacheStore.observeDailySnapshots(today, today).first()
    assertTrue(snapToday.all { it.commitCount == 0 })
    assertFalse(delRes.value.isClosedSeason)
  }
}
