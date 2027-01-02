package me.fru1t.gitgood.core.domain.finalization

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.BranchDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateDraft
import me.fru1t.gitgood.core.contracts.branches.TemplateItemDraft
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.TemplateItemType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BranchCycleStateMachineAndManagementTest {

  private fun sampleTemplateDraft(name: String, exId: String = "ex_press_1"): TemplateDraft =
    TemplateDraft(
      name = name,
      items = listOf(
        TemplateItemDraft(
          itemType = TemplateItemType.EXACT_EXERCISE,
          exerciseId = exId,
          targetSetCount = 3,
          reactiveGoalMin = 8,
          reactiveGoalMax = 12,
        ),
      ),
    )

  @Test
  fun enforces2To7TemplatesPerBranchAndReactiveGoalValidation() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    // Invalid template: reactiveGoalMin > reactiveGoalMax
    val badTpl = h.manageBranchUseCase.saveTemplate(
      TemplateDraft(
        name = "Bad",
        items = listOf(
          TemplateItemDraft(
            itemType = TemplateItemType.EXACT_EXERCISE,
            exerciseId = "ex_press_1",
            targetSetCount = 3,
            reactiveGoalMin = 12,
            reactiveGoalMax = 8,
          ),
        ),
      ),
    )
    assertTrue(badTpl is AppResult.Err)
    assertTrue((badTpl as AppResult.Err).error is AppError.ValidationError)

    val tplIds = (1..8).map { i ->
      (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("Tpl $i")) as AppResult.Ok).value
    }

    // < 2 templates blocked
    val tooFew = h.manageBranchUseCase.saveBranch(
      BranchDraft(name = "Too Few", orderedTemplateIds = tplIds.take(1)),
    )
    assertTrue((tooFew as AppResult.Err).error is AppError.ValidationError)

    // > 7 templates blocked
    val tooMany = h.manageBranchUseCase.saveBranch(
      BranchDraft(name = "Too Many", orderedTemplateIds = tplIds),
    )
    assertTrue((tooMany as AppResult.Err).error is AppError.ValidationError)

    // Valid 2-template branch succeeds
    val branchId = (
      h.manageBranchUseCase.saveBranch(
        BranchDraft(name = "Valid 2", orderedTemplateIds = tplIds.take(2)),
        setActive = true,
      ) as AppResult.Ok
      ).value

    // Deleting a template in a 2-template branch is blocked
    val deleteBlocked = h.manageBranchUseCase.deleteTemplate(tplIds[0])
    assertTrue((deleteBlocked as AppResult.Err).error is AppError.InvariantBlocked)
    assertNotNull(h.branchTemplateStore.getOpenCycle(branchId))
  }

  @Test
  fun uiSwitchPreservesSequenceIntactWhileCrossBranchCommitBreaksOldAndSwitchesActive() = runTest {
    val h = FinalizationTestHarness()
    h.seedDefaultCatalog()

    val t1 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("A1", "ex_press_1")) as AppResult.Ok).value
    val t2 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("A2", "ex_squat_1")) as AppResult.Ok).value
    val t3 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("B1", "ex_row_1")) as AppResult.Ok).value
    val t4 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("B2", "ex_squat_1")) as AppResult.Ok).value

    val branchA = (
      h.manageBranchUseCase.saveBranch(
        BranchDraft(name = "Branch A", orderedTemplateIds = listOf(t1, t2)),
        setActive = true,
      ) as AppResult.Ok
      ).value
    val branchB = (
      h.manageBranchUseCase.saveBranch(
        BranchDraft(name = "Branch B", orderedTemplateIds = listOf(t3, t4)),
        setActive = false,
      ) as AppResult.Ok
      ).value

    // UI setActiveBranch deletes abandoned open cycle on A and starts a clean 0/N cycle on B
    assertTrue(h.manageBranchUseCase.setActiveBranch(branchB) is AppResult.Ok)
    assertNull(h.branchTemplateStore.getOpenCycle(branchA))
    val bCycleOnSwitch = h.branchTemplateStore.getOpenCycle(branchB)!!
    assertTrue(bCycleOnSwitch.cycle.sequenceIntact)
    assertTrue(bCycleOnSwitch.templateStates.all { it.status == CycleTemplateStatus.PENDING })

    // Deactivating clears active branch and deletes B's open cycle
    assertTrue(h.manageBranchUseCase.setActiveBranch(null) is AppResult.Ok)
    assertNull(h.branchTemplateStore.getOpenCycle(branchB))
    assertEquals(null, h.preferencesStore.getPreferences().activeBranchId)

    // Re-activating A via UI starts a fresh 0/N cycle with startedLocalDate = today
    h.clock.advanceMillis(24 * 60 * 60_000L)
    assertTrue(h.manageBranchUseCase.setActiveBranch(branchA) is AppResult.Ok)
    val aFreshCycle = h.branchTemplateStore.getOpenCycle(branchA)!!
    assertTrue(aFreshCycle.cycle.sequenceIntact)
    assertEquals(h.clock.currentLocalDate(), aFreshCycle.cycle.startedLocalDate)
    assertTrue(aFreshCycle.templateStates.all { it.status == CycleTemplateStatus.PENDING })
    assertEquals(0, h.branchTemplateStore.getBranch(branchA)!!.completedCyclesCount)

    // Re-selecting already-active branch A is a no-op preserving its open cycle ID
    assertTrue(h.manageBranchUseCase.setActiveBranch(branchA) is AppResult.Ok)
    assertEquals(aFreshCycle.cycle.id, h.branchTemplateStore.getOpenCycle(branchA)!!.cycle.id)

    // Off-branch BLANK commit does NOT break sequenceIntact or change activeBranchId
    h.draftStore.upsertDraft(
      h.customDraft(draftId = "d_blank", originType = OriginType.BLANK, workoutTemplateId = null, branchId = null),
    )
    val blankRef = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(blankRef.segmentId) is AppResult.Ok)
    assertEquals(branchA, h.preferencesStore.getPreferences().activeBranchId)
    assertTrue(h.branchTemplateStore.getOpenCycle(branchA)!!.cycle.sequenceIntact)

    // Committing from Branch B breaks Branch A's open cycle sequenceIntact and switches activeBranchId to B
    h.clock.advanceMillis(10 * 60_000L)
    h.draftStore.upsertDraft(
      h.customDraft(
        draftId = "d_branch_b",
        originType = OriginType.TEMPLATE,
        workoutTemplateId = t3,
        branchId = branchB,
        exerciseId = "ex_row_1",
        exerciseVersionId = "ex_row_1_v1",
      ),
    )
    val bRef = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(bRef.segmentId) is AppResult.Ok)

    assertFalse(h.branchTemplateStore.getOpenCycle(branchA)!!.cycle.sequenceIntact)
    assertEquals(branchB, h.preferencesStore.getPreferences().activeBranchId)
    val bCycle = h.branchTemplateStore.getOpenCycle(branchB)!!
    assertTrue(bCycle.cycle.sequenceIntact)
    assertEquals(CycleTemplateStatus.COMPLETE, bCycle.templateStates.first { it.templateId == t3 }.status)
  }

  @Test
  fun completingAllTemplatesAutoClosesAndOpensFreshCycleAndSkipOrResetWorks() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()

    val t1 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("T1", "ex_press_1")) as AppResult.Ok).value
    val t2 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("T2", "ex_squat_1")) as AppResult.Ok).value
    val branchId = (
      h.manageBranchUseCase.saveBranch(
        BranchDraft(name = "Split", orderedTemplateIds = listOf(t1, t2)),
        setActive = true,
      ) as AppResult.Ok
      ).value
    val firstCycleId = h.branchTemplateStore.getOpenCycle(branchId)!!.cycle.id

    // Complete T1 then T2 -> auto-closes cycle 1 and opens cycle 2
    h.draftStore.upsertDraft(
      h.customDraft(draftId = "d1", originType = OriginType.TEMPLATE, workoutTemplateId = t1, branchId = branchId),
    )
    val r1 = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(r1.segmentId) is AppResult.Ok)

    h.clock.advanceMillis(10 * 60_000L)
    h.draftStore.upsertDraft(
      h.customDraft(
        draftId = "d2",
        originType = OriginType.TEMPLATE,
        workoutTemplateId = t2,
        branchId = branchId,
        exerciseId = "ex_squat_1",
        exerciseVersionId = "ex_squat_1_v1",
      ),
    )
    val r2 = (h.finishUseCase.finish() as AppResult.Ok).value
    assertTrue(h.finalizeUseCase.finalize(r2.segmentId) is AppResult.Ok)

    val newOpenCycle = h.branchTemplateStore.getOpenCycle(branchId)!!
    assertTrue(newOpenCycle.cycle.id != firstCycleId)
    assertEquals(CycleStatus.OPEN, newOpenCycle.cycle.status)
    assertTrue(newOpenCycle.cycle.sequenceIntact)
    assertTrue(newOpenCycle.templateStates.all { it.status == CycleTemplateStatus.PENDING })
    assertEquals(1, h.branchTemplateStore.getBranch(branchId)!!.completedCyclesCount)

    // Skip t1 in new cycle -> breaks sequenceIntact; resetCycle opens a 3rd cycle
    assertTrue(h.manageBranchUseCase.markTemplateSkipped(newOpenCycle.cycle.id, t1) is AppResult.Ok)
    val afterSkip = h.branchTemplateStore.getOpenCycle(branchId)!!
    assertFalse(afterSkip.cycle.sequenceIntact)
    assertEquals(CycleTemplateStatus.SKIPPED, afterSkip.templateStates.first { it.templateId == t1 }.status)

    val hubState = h.observeBranchesHubUseCase.observe().first()
    assertEquals(t2, hubState.activeBranch?.nextExpectedTemplateId)

    val resetRes = h.manageBranchUseCase.resetCycle(afterSkip.cycle.id)
    assertTrue(resetRes is AppResult.Ok)
    val thirdCycle = h.branchTemplateStore.getOpenCycle(branchId)!!
    assertTrue(thirdCycle.cycle.sequenceIntact)
    assertTrue(thirdCycle.templateStates.all { it.status == CycleTemplateStatus.PENDING })
    assertEquals(1, h.branchTemplateStore.getBranch(branchId)!!.completedCyclesCount)
  }

  @Test
  fun observeBranchesHubPopulatesAllWorkoutsMuscleSetCountsAndActiveDraftFlag() = runTest {
    val h = FinalizationTestHarness(testScheduler)
    h.seedDefaultCatalog()

    val activeTpl1 = (
      h.manageBranchUseCase.saveTemplate(
        TemplateDraft(
          name = "Upper Push",
          items = listOf(
            TemplateItemDraft(
              itemType = TemplateItemType.EXACT_EXERCISE,
              exerciseId = "ex_press_1",
              targetSetCount = 4,
              reactiveGoalMin = 6,
              reactiveGoalMax = 10,
            ),
            TemplateItemDraft(
              itemType = TemplateItemType.MUSCLE_SLOT,
              slotMajorMuscleId = MajorMuscleGroup.BACK,
              targetSetCount = 3,
              reactiveGoalMin = 8,
              reactiveGoalMax = 12,
            ),
          ),
        ),
      ) as AppResult.Ok
      ).value
    val activeTpl2 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("Leg Day", "ex_squat_1")) as AppResult.Ok).value
    val inactiveTpl1 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("Pull Day", "ex_row_1")) as AppResult.Ok).value
    val inactiveTpl2 = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("Squat Day", "ex_squat_1")) as AppResult.Ok).value
    val soloTpl = (h.manageBranchUseCase.saveTemplate(sampleTemplateDraft("Solo Conditioning", "ex_row_1")) as AppResult.Ok).value

    val activeBranchId = (
      h.manageBranchUseCase.saveBranch(
        BranchDraft(name = "Active Split", orderedTemplateIds = listOf(activeTpl1, activeTpl2)),
        setActive = true,
      ) as AppResult.Ok
      ).value
    val inactiveBranchId = (
      h.manageBranchUseCase.saveBranch(
        BranchDraft(name = "Inactive Split", orderedTemplateIds = listOf(inactiveTpl1, inactiveTpl2)),
        setActive = false,
      ) as AppResult.Ok
      ).value

    val initialState = h.observeBranchesHubUseCase.observe().first()
    assertFalse(initialState.hasActiveDraft)

    val activeStatusTpl = initialState.activeBranch!!.templatesWithStatus.first { it.templateId == activeTpl1 }
    assertTrue(activeStatusTpl.hasMuscleSlots)
    assertEquals(4, activeStatusTpl.muscleSetCounts[MajorMuscleGroup.CHEST])
    assertEquals(3, activeStatusTpl.muscleSetCounts[MajorMuscleGroup.BACK])

    val inactiveSummary = initialState.inactiveBranches.single { it.branch.id == inactiveBranchId }
    assertEquals(2, inactiveSummary.templates.size)
    assertTrue(inactiveSummary.templates.all { it.branchId == inactiveBranchId && !it.isActiveBranch })

    assertEquals(
      listOf(activeTpl1, activeTpl2, inactiveTpl1, inactiveTpl2, soloTpl),
      initialState.allWorkouts.map { it.templateId },
    )
    val activeWorkout = initialState.allWorkouts.first { it.templateId == activeTpl1 }
    assertEquals(activeBranchId, activeWorkout.branchId)
    assertEquals("Active Split", activeWorkout.branchName)
    assertTrue(activeWorkout.isActiveBranch)
    assertTrue(activeWorkout.hasMuscleSlots)

    val soloWorkout = initialState.allWorkouts.first { it.templateId == soloTpl }
    assertEquals(null, soloWorkout.branchId)
    assertEquals(null, soloWorkout.branchName)
    assertFalse(soloWorkout.isActiveBranch)

    // Active draft toggles hasActiveDraft
    h.draftStore.upsertDraft(h.customDraft(draftId = "draft_active_hub"))
    assertTrue(h.observeBranchesHubUseCase.observe().first().hasActiveDraft)

    h.draftStore.deleteDraft("draft_active_hub")
    assertFalse(h.observeBranchesHubUseCase.observe().first().hasActiveDraft)
  }
}
