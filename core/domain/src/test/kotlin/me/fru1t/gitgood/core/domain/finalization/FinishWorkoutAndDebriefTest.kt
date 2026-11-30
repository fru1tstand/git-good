package me.fru1t.gitgood.core.domain.finalization

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinishWorkoutAndDebriefTest {

  @Test
  fun finishRejectsMissingOrZeroCompletedSetDraft() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    val missing = h.finishUseCase.finish()
    assertTrue(missing is AppResult.Err)
    assertTrue((missing as AppResult.Err).error is AppError.NotFound)

    h.draftStore.upsertDraft(
      h.customDraft(repsList = listOf(8, 8), completedFlags = listOf(false, false)),
    )
    val zeroCompleted = h.finishUseCase.finish()
    assertTrue(zeroCompleted is AppResult.Err)
    assertTrue((zeroCompleted as AppResult.Err).error is AppError.ValidationError)
  }

  @Test
  fun finishPersistsPendingDebriefWithZeroXpStimulusAndCalibrationAndStopsTimer() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()
    h.draftStore.upsertDraft(h.customDraft(originType = OriginType.BLANK, workoutTemplateId = null, branchId = null))
    h.timerController.startWorkoutTimer(1000L)

    val result = h.finishUseCase.finish()
    assertTrue(result is AppResult.Ok)
    val ref = (result as AppResult.Ok).value

    assertNull(h.draftStore.getActiveDraft())
    assertTrue("stopAll()" in h.timerController.recordedCommands)
    assertTrue(h.ledgerStore.allEntries.isEmpty())
    assertTrue(h.calibrationStore.getAllCalibrationState().exerciseCalibrations.isEmpty())

    val commits = h.commitStore.getCommitsByDate(h.clock.currentLocalDate())
    assertEquals(1, commits.size)
    val seg = commits.single().segments.single()
    assertEquals(FinalizationStatus.PENDING_DEBRIEF, seg.segment.finalizationStatus)
    assertFalse(seg.segment.lootboxOpened)
    assertEquals(ref.segmentId, seg.segment.id)
    assertTrue(seg.sections.flatMap { it.exercises }.flatMap { it.sets }.all { it.setStimulus == 0.0 })
  }

  @Test
  fun finishSameDaySameTzAppendsSegmentAndDifferentTzCreatesNewCommit() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    // Segment 0 in UTC
    h.draftStore.upsertDraft(h.customDraft(draftId = "d1", originType = OriginType.BLANK, workoutTemplateId = null, branchId = null))
    val ref1 = (h.finishUseCase.finish() as AppResult.Ok).value

    // Pre-commit guard finalizes ref1 when d2 finishes; same date & UTC appends segmentIndex = 1
    h.clock.advanceMillis(60 * 60_000L)
    h.draftStore.upsertDraft(h.customDraft(draftId = "d2", originType = OriginType.BLANK, workoutTemplateId = null, branchId = null))
    val ref2 = (h.finishUseCase.finish() as AppResult.Ok).value

    assertEquals(ref1.commitId, ref2.commitId)
    val sameTzCommit = h.commitStore.observeCommitDetail(ref1.commitId).first()!!
    assertEquals(2, sameTzCommit.segments.size)
    assertEquals(FinalizationStatus.FINALIZED, sameTzCommit.segments[0].segment.finalizationStatus)
    assertEquals(FinalizationStatus.PENDING_DEBRIEF, sameTzCommit.segments[1].segment.finalizationStatus)
    assertEquals(0, sameTzCommit.segments[0].segment.segmentIndex)
    assertEquals(1, sameTzCommit.segments[1].segment.segmentIndex)

    // Different timezone on same localDate creates a new Commit
    h.clock.advanceMillis(60_000L)
    h.clock.setTimezone(newZoneId = "America/Los_Angeles", offsetMinutes = -480)
    h.draftStore.upsertDraft(h.customDraft(draftId = "d3", originType = OriginType.BLANK, workoutTemplateId = null, branchId = null))
    val ref3 = (h.finishUseCase.finish() as AppResult.Ok).value

    assertNotEquals(ref1.commitId, ref3.commitId)
    val dayCommits = h.commitStore.getCommitsByDate(h.clock.currentLocalDate())
    assertEquals(2, dayCommits.size)
  }

  @Test
  fun saveDebriefInputPersistsImmediatelyWithoutMutatingFailureFlagsAndMarksLootbox() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()
    h.draftStore.upsertDraft(
      h.customDraft(
        originType = OriginType.TEMPLATE,
        failureFlags = listOf(true, false),
      ),
    )
    val ref = (h.finishUseCase.finish() as AppResult.Ok).value
    val commitExId = h.commitStore.observeCommitDetail(ref.commitId).first()!!
      .segments.single().sections.single().exercises.single().exercise.id

    val saveRes = h.saveDebriefUseCase.save(
      segmentId = ref.segmentId,
      patch = DebriefInputPatch(
        exerciseRirUpdates = mapOf(commitExId to RirFeedback.EASY),
        overallSentiment = WorkoutSentiment.GREAT,
        debriefNote = "Felt strong on synthetic press",
        updateDebriefNote = true,
        updateTemplateRequested = true,
      ),
    )
    assertTrue(saveRes is AppResult.Ok)

    val liveSnapshot = h.observeDebriefUseCase.observe(ref.commitId, ref.segmentId).first()!!
    assertEquals(WorkoutSentiment.GREAT, liveSnapshot.overallSentiment)
    assertEquals("Felt strong on synthetic press", liveSnapshot.debriefNote)
    assertTrue(liveSnapshot.updateTemplateRequested)
    assertEquals(RirFeedback.EASY, liveSnapshot.unansweredRirExercises.single().selectedRir)

    // [F] failure flag on set 0 must remain untouched
    val commitAfterPatch = h.commitStore.observeCommitDetail(ref.commitId).first()!!
    assertEquals("Felt strong on synthetic press", commitAfterPatch.commit.note)
    val sets = commitAfterPatch.segments.single().sections.single().exercises.single().sets
    assertTrue(sets[0].attributes.failure)
    assertFalse(sets[1].attributes.failure)

    // Finalize then mark lootbox opened
    assertTrue(h.finalizeUseCase.finalize(ref.segmentId) is AppResult.Ok)
    assertTrue(h.saveDebriefUseCase.save(ref.segmentId, DebriefInputPatch(overallSentiment = WorkoutSentiment.ROUGH)) is AppResult.Err)

    assertTrue(h.markLootboxOpenedUseCase.markOpened(ref.segmentId) is AppResult.Ok)
    val finalizedSnap = h.observeDebriefUseCase.observe(ref.commitId, ref.segmentId).first()!!
    assertTrue(finalizedSnap.lootboxOpened)
    assertTrue((finalizedSnap.lootChestItems?.totalXpDelta ?: 0) > 0)
  }
}
