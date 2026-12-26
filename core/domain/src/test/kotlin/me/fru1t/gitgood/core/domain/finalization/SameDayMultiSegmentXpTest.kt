package me.fru1t.gitgood.core.domain.finalization

import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameDayMultiSegmentXpTest {

  @Test
  fun sameDayTwoSegmentsOnFirstDayOfConfiguredWeek_keepAllCommitEntriesPositiveAndPreserveWeekStart() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()

    // 2026-02-15 is a Sunday; set user's configured weekStartDay to SUNDAY.
    val sunday = LocalDate.of(2026, 2, 15)
    h.clock.setDateTime(sunday, hour = 9, minute = 0)
    h.preferencesStore.updatePreferences { it.copy(weekStartDay = DayOfWeek.SUNDAY) }

    val tplUpper = SyntheticFixtures.workoutTemplate(
      id = "tpl_upper_1",
      items = listOf(
        TemplateItem("i_1", "tpl_upper_1", 0, TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_press_1", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12),
      ),
    )
    val tplLower = SyntheticFixtures.workoutTemplate(
      id = "tpl_lower_1",
      items = listOf(
        TemplateItem("i_2", "tpl_lower_1", 0, TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_squat_1", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12),
      ),
    )
    h.branchTemplateStore.upsertTemplate(tplUpper)
    h.branchTemplateStore.upsertTemplate(tplLower)
    h.branchTemplateStore.upsertBranch(
      SyntheticFixtures.branchWithTemplates(
        branchId = "branch_1",
        templates = listOf(tplUpper, tplLower),
      ).branch,
      listOf("tpl_upper_1", "tpl_lower_1"),
    )
    h.branchTemplateStore.upsertCycle(SyntheticFixtures.branchCycle(branchId = "branch_1"))

    // Segment 0: template workout with full debrief feedback on Sunday
    h.draftStore.upsertDraft(
      h.customDraft(
        draftId = "draft_seg0",
        originType = OriginType.TEMPLATE,
        workoutTemplateId = "tpl_upper_1",
        branchId = "branch_1",
        exerciseId = "ex_press_1",
        exerciseVersionId = "ex_press_1_v1",
        repsList = listOf(8, 8),
        anchorKgOrLb = 135.0,
      ),
    )
    val ref1 = (h.finishUseCase.finish() as AppResult.Ok).value
    val seg0ExId = h.commitStore.observeCommitDetail(ref1.commitId).first()!!
      .segments.first().sections.first().exercises.first().exercise.id
    h.saveDebriefUseCase.save(
      ref1.segmentId,
      DebriefInputPatch(
        exerciseRirUpdates = mapOf(seg0ExId to RirFeedback.MODERATE),
        overallSentiment = WorkoutSentiment.GOOD,
      ),
    )
    val receipt1 = (h.finalizeUseCase.finalize(ref1.segmentId) as AppResult.Ok).value
    assertTrue(receipt1.xpDeltaTotal > 0)

    // Segment 1: same-day standalone workout with zero ratings & heavy squat volume
    h.clock.advanceMillis(60 * 60_000L)
    h.draftStore.upsertDraft(
      h.customDraft(
        draftId = "draft_seg1",
        originType = OriginType.BLANK,
        workoutTemplateId = null,
        branchId = null,
        exerciseId = "ex_squat_1",
        exerciseVersionId = "ex_squat_1_v1",
        repsList = listOf(10, 10, 10, 10),
        anchorKgOrLb = 275.0,
      ),
    )
    val ref2 = (h.finishUseCase.finish() as AppResult.Ok).value
    val receipt2 = (h.finalizeUseCase.finalize(ref2.segmentId) as AppResult.Ok).value

    assertEquals(ref1.commitId, ref2.commitId)
    assertTrue("Second segment receipt must be non-negative (was ${receipt2.xpDeltaTotal})", receipt2.xpDeltaTotal >= 0)

    val commitEntries = h.ledgerStore.allEntries.filter { it.sourceType == LedgerSourceType.COMMIT }
    assertTrue(commitEntries.isNotEmpty())
    assertTrue("No COMMIT ledger row may be negative: $commitEntries", commitEntries.all { it.xpDelta > 0 })

    // Verify isFirstCommitOfWeek uses user's SUNDAY weekStartDay:
    // Monday 2026-02-16 is still inside the Sunday-start week, so NOT first commit of week.
    val allCommits = h.commitStore.getCommitsByDate(sunday)
    assertFalse(
      FinalizeSegmentHelpers.isFirstCommitOfWeek(
        commitDate = sunday.plusDays(1),
        weekStartDay = DayOfWeek.SUNDAY,
        allCommits = allCommits,
        targetSegmentId = "new_mon_seg",
        hasQualifyingWorkingSet = true,
      ),
    )
    // Whereas if weekStartDay were MONDAY, Monday 2026-02-16 starts a new week.
    assertTrue(
      FinalizeSegmentHelpers.isFirstCommitOfWeek(
        commitDate = sunday.plusDays(1),
        weekStartDay = DayOfWeek.MONDAY,
        allCommits = allCommits,
        targetSegmentId = "new_mon_seg",
        hasQualifyingWorkingSet = true,
      ),
    )
  }
}
