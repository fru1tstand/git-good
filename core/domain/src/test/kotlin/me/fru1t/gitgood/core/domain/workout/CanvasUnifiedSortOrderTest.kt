package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasUnifiedSortOrderTest {

  @Test
  fun reorderCanvasItemsAndInPlaceFillMuscleSlotPreserveUnifiedSortOrder() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startDraftUseCase.start(LaunchSource.BlankSlate)

    val sec1 = (harness.mutateDraftUseCase.addExerciseSection("ex_press_1") as AppResult.Ok).value
    val slotA = (harness.mutateDraftUseCase.addMuscleSlot(MajorMuscleGroup.CHEST, targetWorkingSets = 3) as AppResult.Ok).value
    val sec2 = (harness.mutateDraftUseCase.addExerciseSection("ex_row_1") as AppResult.Ok).value
    val slotB = (harness.mutateDraftUseCase.addMuscleSlot(MajorMuscleGroup.BACK, targetWorkingSets = 4) as AppResult.Ok).value

    val initial = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(listOf(0, 2), initial.sections.map { it.sortOrder })
    assertEquals(listOf(1, 3), initial.muscleSlots.map { it.sortOrder })

    // Interleave: [slotA, sec1, slotB, sec2] -> sortOrder 0, 1, 2, 3
    val reorderRes = harness.mutateDraftUseCase.reorderCanvasItems(
      listOf(
        CanvasOrderEntry.MuscleSlot(slotA),
        CanvasOrderEntry.Section(sec1),
        CanvasOrderEntry.MuscleSlot(slotB),
        CanvasOrderEntry.Section(sec2),
      ),
    )
    assertTrue(reorderRes is AppResult.Ok)

    val reordered = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(listOf(sec1 to 1, sec2 to 3), reordered.sections.map { it.sectionId to it.sortOrder })
    assertEquals(listOf(slotA to 0, slotB to 2), reordered.muscleSlots.map { it.slotId to it.sortOrder })

    // Fill slotB in-place -> new section takes sortOrder = 2, between sec1 (1) and sec2 (3); slotA stays at 0.
    val filledSecId = (harness.mutateDraftUseCase.fillMuscleSlot(slotB, exerciseId = "ex_pullup_bw") as AppResult.Ok).value
    val afterFill = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(
      listOf(sec1 to 1, filledSecId to 2, sec2 to 3),
      afterFill.sections.map { it.sectionId to it.sortOrder },
    )
    assertEquals(listOf(slotA to 0), afterFill.muscleSlots.map { it.slotId to it.sortOrder })

    // Remove slotA -> unified sortOrders of sections remain intact; adding a new slot appends at max + 1 = 4.
    assertTrue(harness.mutateDraftUseCase.removeMuscleSlot(slotA) is AppResult.Ok)
    val slotC = (harness.mutateDraftUseCase.addMuscleSlot(MajorMuscleGroup.CHEST, targetWorkingSets = 2) as AppResult.Ok).value
    val afterAdd = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(listOf(slotC to 4), afterAdd.muscleSlots.map { it.slotId to it.sortOrder })
  }

  @Test
  fun startFromTemplateWithMixedConcreteAndUnresolvedSlotPreservesInterleavedSortOrder() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    // Default catalog has no LEGS exercise, so a LEGS slot remains unresolved on canvas.
    val tpl = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_mixed", "Mixed Template", 0L, 0L),
      items = listOf(
        TemplateItem("it_0", "tpl_mixed", sortOrder = 0, itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_press_1", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12),
        TemplateItem("it_1", "tpl_mixed", sortOrder = 1, itemType = TemplateItemType.MUSCLE_SLOT, slotMajorMuscleId = MajorMuscleGroup.LEGS, targetSetCount = 3, reactiveGoalMin = 8, reactiveGoalMax = 12),
        TemplateItem("it_2", "tpl_mixed", sortOrder = 2, itemType = TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_row_1", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12),
      ),
    )
    harness.branchTemplateStore.upsertTemplate(tpl)

    assertTrue(harness.startDraftUseCase.start(LaunchSource.FromTemplate("tpl_mixed")) is AppResult.Ok)
    val active = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(2, active.sections.size)
    assertEquals(1, active.muscleSlots.size)
    assertEquals(0, active.sections[0].sortOrder)
    assertEquals(1, active.muscleSlots[0].sortOrder)
    assertEquals(2, active.sections[1].sortOrder)
  }
}
