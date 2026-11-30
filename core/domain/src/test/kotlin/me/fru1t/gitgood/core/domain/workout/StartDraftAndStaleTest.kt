package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.PlannedExerciseItem
import me.fru1t.gitgood.core.contracts.workout.StaleAction
import me.fru1t.gitgood.core.contracts.workout.StaleResolution
import me.fru1t.gitgood.core.contracts.workout.WorkoutPlanProposal
import me.fru1t.gitgood.core.model.DEFAULT_STALE_DRAFT_THRESHOLD_MS
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.WorkoutTemplate
import me.fru1t.gitgood.core.model.deriveDraftState
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartDraftAndStaleTest {

  @Test
  fun startDraftRunsPreStartFinalizationGuardBeforeCreatingDraft() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val pendingCommit = SyntheticFixtures.commitAggregate(
      commitId = "commit_pending",
      localDate = harness.clock.currentLocalDate().minusDays(1),
      finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
      lootboxOpened = false,
    )
    harness.commitStore.upsertCommitAggregate(pendingCommit)

    val result = harness.startDraftUseCase.start(LaunchSource.BlankSlate, effortSlider = 6)

    assertTrue(result is AppResult.Ok)
    assertEquals(listOf("commit_pending_seg_0"), harness.finalizeSegmentUseCase.recordedSegmentIds)
    val draft = harness.draftStore.getActiveDraft()!!
    assertEquals(DraftState.DRAFT, draft.draft.state)
    assertEquals(6, draft.draft.effortSlider)
  }

  @Test
  fun startFromTemplateResolvesMuscleSlotAvoidingInjuryAndAppliesDeload() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val today = harness.clock.currentLocalDate()
    harness.recoveryStore.upsertWindow(
      SyntheticFixtures.recoveryWindow(
        id = "rec_deload",
        type = RecoveryWindowType.DELOAD,
        startLocalDate = today,
        endLocalDate = today.plusDays(6),
      ),
    )
    harness.recoveryStore.upsertWindow(
      SyntheticFixtures.recoveryWindow(
        id = "rec_inj",
        type = RecoveryWindowType.INJURY,
        startLocalDate = today,
        endLocalDate = null,
        targetExerciseIds = setOf("ex_press_1"),
      ),
    )
    val template = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_1", "Synthetic Chest Slot", 0L, 0L),
      items = listOf(
        TemplateItem(
          id = "slot_1",
          templateId = "tpl_1",
          sortOrder = 0,
          itemType = TemplateItemType.MUSCLE_SLOT,
          slotMajorMuscleId = MajorMuscleGroup.CHEST,
          targetSetCount = 5,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
      ),
    )
    harness.branchTemplateStore.upsertTemplate(template)

    val res = harness.startDraftUseCase.start(LaunchSource.FromTemplate("tpl_1", "branch_1"))
    assertTrue(res is AppResult.Ok)
    val draft = harness.draftStore.getActiveDraft()!!
    val ex = draft.sections.single().exercises.single()
    assertEquals("ex_press_db", ex.exercise.exerciseId)
    assertEquals("slot_1", ex.exercise.autoFilledFromMuscleSlotId)
    // Deload reduces 5 sets by 40% -> 3 sets
    assertEquals(3, ex.sets.size)
  }

  @Test
  fun startFromPlanAndCopyCommitRespectConflictFlag() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val proposal = WorkoutPlanProposal(
      title = "Local Plan",
      estimatedDurationMinutes = 20,
      exercises = listOf(
        PlannedExerciseItem(
          exerciseId = "ex_press_1",
          exerciseVersionId = "ex_press_1_v1",
          canonicalName = "Synthetic Bench Press",
          targetSetCount = 2,
          reactiveGoalMin = 8,
          reactiveGoalMax = 10,
          restSeconds = 90,
        ),
      ),
      targetedMuscles = setOf(MajorMuscleGroup.CHEST),
      rationale = "Test",
    )
    assertTrue(harness.startDraftUseCase.start(LaunchSource.FromPlan(proposal, OriginType.LOCAL_PLAN)) is AppResult.Ok)

    val commit = SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_row_1", setCount = 2)
    harness.commitStore.upsertCommitAggregate(commit)

    val conflict = harness.copyCommitToDraftUseCase.copy("c_hist", discardExistingDraft = false)
    assertTrue(conflict is AppResult.Err && conflict.error is AppError.Conflict)

    val replaced = harness.copyCommitToDraftUseCase.copy("c_hist", discardExistingDraft = true)
    assertTrue(replaced is AppResult.Ok)
    val copiedDraft = harness.draftStore.getActiveDraft()!!
    assertEquals(OriginType.COPY, copiedDraft.draft.originType)
    assertNull(copiedDraft.draft.workoutTemplateId)
    assertEquals("ex_row_1", copiedDraft.sections.single().exercises.single().exercise.exerciseId)
    assertEquals(2, copiedDraft.sections.single().exercises.single().sets.size)
    assertTrue(copiedDraft.sections.single().exercises.single().sets.all { !it.isCompleted })
  }

  @Test
  fun observeActiveDraftDerivesStaleLazilyAndClampsNegativeAssistanceEffectiveLoad() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.bodyweightStore.upsertRecord(
      SyntheticFixtures.bodyweightRecord(
        id = "bw_1",
        localDate = harness.clock.currentLocalDate(),
        rawValue = 80.0,
        unit = WeightUnit.KG,
      ),
    )
    harness.startBlankAndAddExercises("ex_pullup_bw")
    val exId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    // Assistance -200 lb (-90.72 kg) exceeds 80 kg bodyweight -> effectiveLoadPreviewSi clamps >= 0.0
    harness.mutateDraftUseCase.addPlannedSets(exId, AddSetsRequest.Manual(anchor = -200.0, reactive = 8, count = 1))
    val setId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.single().id

    val beforeStale = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(0.0, beforeStale.sections.single().exercises.single().sets.single().effectiveLoadPreviewSi, 1e-6)
    assertFalse(beforeStale.showDoneButton)

    harness.completeSetUseCase.completeAsPlanned(setId)
    val completed = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(completed.showDoneButton)

    // Advance clock > 18h -> deriveDraftState is STALE, but DraftStore keeps ACTIVE (never persists STALE).
    harness.clock.advanceMillis(DEFAULT_STALE_DRAFT_THRESHOLD_MS + 60_000L)
    val persisted = harness.draftStore.getActiveDraft()!!
    assertEquals(DraftState.ACTIVE, persisted.draft.state)
    assertEquals(DerivedDraftState.STALE, deriveDraftState(persisted.draft, harness.clock.nowUtcMillis()))
    assertNotNull(harness.observeActiveDraftUseCase.observe().first())
  }

  @Test
  fun staleOption1CommitsLoggedOnOriginDateAndCopiesRemainingToStandaloneTodayDraft() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val tpl = SyntheticFixtures.workoutTemplate(id = "tpl_upper_1", name = "Synthetic Upper A")
    harness.branchTemplateStore.upsertTemplate(tpl)

    val originDate = harness.clock.currentLocalDate()
    harness.startDraftUseCase.start(LaunchSource.FromTemplate("tpl_upper_1", "branch_1"))
    val initialDraft = harness.draftStore.getActiveDraft()!!
    val firstSetId = initialDraft.sections.single().exercises.single().sets.first().id
    harness.completeSetUseCase.completeAsPlanned(firstSetId)

    harness.clock.advanceDays(1)
    val today = harness.clock.currentLocalDate()
    val resolution = harness.resolveStaleDraftUseCase.resolve(
      draftId = initialDraft.draft.id,
      action = StaleAction.COMMIT_LOGGED_AND_COPY_REMAINING,
    )

    assertTrue(resolution is AppResult.Ok)
    val committed = (resolution as AppResult.Ok).value as StaleResolution.CommittedWithDebrief
    assertEquals(originDate, committed.pendingDebrief.localDate)
    assertNotNull(committed.copiedDraftId)

    val pendingSegs = harness.commitStore.getPendingDebriefSegments()
    assertEquals(1, pendingSegs.size)
    assertEquals(originDate, pendingSegs.single().localDate)

    val newDraft = harness.draftStore.getActiveDraft()!!
    assertEquals(committed.copiedDraftId, newDraft.draft.id)
    assertEquals(today, newDraft.draft.originLocalDate)
    assertEquals(OriginType.COPY, newDraft.draft.originType)
    assertNull(newDraft.draft.workoutTemplateId)
    assertEquals("Synthetic Upper A", newDraft.draft.copiedFromTemplateName)
    val remainingSets = newDraft.sections.single().exercises.single().sets
    assertEquals(initialDraft.sections.single().exercises.single().sets.size - 1, remainingSets.size)
    assertTrue(remainingSets.all { !it.isCompleted })
  }

  @Test
  fun staleOption3CarryForwardPreservesTemplateAndBranchIdsOnZeroLoggedSets() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val tpl = SyntheticFixtures.workoutTemplate(id = "tpl_upper_1", name = "Synthetic Upper A")
    harness.branchTemplateStore.upsertTemplate(tpl)
    harness.startDraftUseCase.start(LaunchSource.FromTemplate("tpl_upper_1", "branch_1"))
    val initialDraft = harness.draftStore.getActiveDraft()!!

    harness.clock.advanceDays(2)
    val today = harness.clock.currentLocalDate()
    val resolution = harness.resolveStaleDraftUseCase.resolve(
      draftId = initialDraft.draft.id,
      action = StaleAction.CARRY_FORWARD_PLAN,
    )

    assertTrue(resolution is AppResult.Ok)
    val carried = (resolution as AppResult.Ok).value as StaleResolution.CarriedForward
    assertEquals(initialDraft.draft.id, carried.draftId)

    val persisted = harness.draftStore.getActiveDraft()!!
    assertEquals(DraftState.DRAFT, persisted.draft.state)
    assertEquals(today, persisted.draft.originLocalDate)
    assertEquals("tpl_upper_1", persisted.draft.workoutTemplateId)
    assertEquals("branch_1", persisted.draft.branchId)
  }
}
