package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.LiveAdjustmentChip
import me.fru1t.gitgood.core.contracts.workout.TargetPropagationResult
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftTargetPropagationTest {

  @Test
  fun anchorOnlyPropagation_updatesAndPinsWeightOnSubsequentWorkingSetsAndRestoresOnReset() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 3),
    )
    harness.startBlankAndAddExercises("ex_press_1", clearSeededSets = false)

    val sets0 = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertEquals(3, sets0.size)
    val origAnchor1 = sets0[1].plannedAnchor!!
    val origReactive0 = sets0[0].plannedReactive
    val origAnchor2 = sets0[2].plannedAnchor!!

    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = sets0[0].id,
        anchor = 165.0,
        pinAnchor = true,
      ) is AppResult.Ok,
    )
    val res = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = sets0[0].id,
      anchor = 165.0,
      pinAnchor = true,
      pinReactive = false,
    )
    val prop = (res as AppResult.Ok).value
    assertEquals(2, prop.updatedCount)
    assertEquals(setOf(sets0[1].id, sets0[2].id), prop.anchorChangedSetIds)

    val afterProp = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertEquals(165.0, afterProp[1].plannedAnchor!!, 1e-6)
    assertTrue(afterProp[1].plannedReactive!! < origReactive0!!)
    assertTrue(afterProp[1].isAnchorPinned)
    assertFalse(afterProp[1].isReactivePinned)
    assertEquals(origAnchor1, afterProp[1].basePlannedAnchor!!, 1e-6)

    assertEquals(165.0, afterProp[2].plannedAnchor!!, 1e-6)
    assertTrue(afterProp[2].plannedReactive!! < origReactive0)
    assertTrue(afterProp[2].isAnchorPinned)
    assertFalse(afterProp[2].isReactivePinned)
    assertEquals(origAnchor2, afterProp[2].basePlannedAnchor!!, 1e-6)

    assertTrue(harness.mutateDraftUseCase.resetManualPins() is AppResult.Ok)
    val afterReset = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertTrue(afterReset.none { it.isAnchorPinned || it.isReactivePinned })
    assertTrue(afterReset.all { it.basePlannedAnchor == null && it.basePlannedReactive == null })
    assertEquals(origAnchor1, afterReset[1].plannedAnchor!!, 1e-6)
    assertEquals(origAnchor2, afterReset[2].plannedAnchor!!, 1e-6)
    assertEquals(origReactive0, afterReset[1].plannedReactive)
  }

  @Test
  fun anchorOnlyPropagation_underLockedEffortRecomputesUnpinnedReactiveWithoutPinningReactive() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 3),
    )
    harness.startBlankAndAddExercises("ex_press_1", clearSeededSets = false)
    assertTrue(harness.mutateDraftUseCase.lockAndApplyEffortGoal(EffortLevelSpec.DEFAULT) is AppResult.Ok)

    val sets0 = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    val res = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = sets0[0].id,
      anchor = 180.0,
      pinAnchor = true,
      pinReactive = false,
    )
    val prop = (res as AppResult.Ok).value
    assertEquals(2, prop.updatedCount)
    assertEquals(setOf(sets0[1].id, sets0[2].id), prop.reactiveChangedSetIds)

    val afterProp = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    for (idx in 1..2) {
      assertEquals(180.0, afterProp[idx].plannedAnchor!!, 1e-6)
      assertTrue(afterProp[idx].isAnchorPinned)
      assertFalse(afterProp[idx].isReactivePinned)
      assertTrue(afterProp[idx].plannedReactive!! < sets0[idx].plannedReactive!!)
    }
  }

  @Test
  fun reactiveOnlyPropagation_preservesTargetAnchorsAndPinsOnlyReactive() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 120.0, reactive = 8, count = 1))
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 130.0, reactive = 8, count = 1))
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 140.0, reactive = 8, count = 1))

    val sets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    val res = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = sets[0].id,
      reactive = 12,
      pinAnchor = false,
      pinReactive = true,
    )
    assertEquals(2, (res as AppResult.Ok).value.updatedCount)

    val updated = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertEquals(8, updated[0].plannedReactive)
    assertEquals(130.0, updated[1].plannedAnchor!!, 1e-6)
    assertEquals(12, updated[1].plannedReactive)
    assertFalse(updated[1].isAnchorPinned)
    assertTrue(updated[1].isReactivePinned)
    assertEquals(8, updated[1].basePlannedReactive)

    assertEquals(140.0, updated[2].plannedAnchor!!, 1e-6)
    assertEquals(12, updated[2].plannedReactive)
    assertFalse(updated[2].isAnchorPinned)
    assertTrue(updated[2].isReactivePinned)
  }

  @Test
  fun bothFieldsAndUnilateralPropagation_updatesAnchorReactiveAndLeftRight() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (uniEx, uniVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_uni_press",
      canonicalName = "Synthetic One-Arm DB Press",
      familyId = "fam_press_1",
      defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
    )
    harness.exerciseStore.upsertExerciseAndVersion(uniEx, uniVer)
    harness.startBlankAndAddExercises("ex_uni_press")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 35.0, reactive = 8, count = 3))

    val sets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    val res = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = sets[0].id,
      anchor = 45.0,
      left = 11,
      right = 9,
      pinAnchor = true,
      pinReactive = true,
    )
    assertEquals(2, (res as AppResult.Ok).value.updatedCount)

    val updated = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    for (idx in 1..2) {
      assertEquals(45.0, updated[idx].plannedAnchor!!, 1e-6)
      assertEquals(11, updated[idx].plannedReactiveLeft)
      assertEquals(9, updated[idx].plannedReactiveRight)
      assertEquals(10, updated[idx].plannedReactive)
      assertTrue(updated[idx].isUnilateralSplit)
      assertTrue(updated[idx].isAnchorPinned)
      assertTrue(updated[idx].isReactivePinned)
    }
  }

  @Test
  fun propagation_skipsEarlierCompletedWarmupDropSetOtherExercisesAndClearsLiveChips() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1", "ex_row_1")
    val draft0 = harness.draftStore.getActiveDraft()!!
    val pressExId = draft0.sections[0].exercises.single().exercise.id
    val rowExId = draft0.sections[1].exercises.single().exercise.id

    harness.mutateDraftUseCase.addPlannedSets(pressExId, AddSetsRequest.Manual(60.0, 10, 1, attributes = SetAttributes(warmup = true)))
    harness.mutateDraftUseCase.addPlannedSets(pressExId, AddSetsRequest.Manual(135.0, 8, 1))
    harness.mutateDraftUseCase.addPlannedSets(pressExId, AddSetsRequest.Manual(135.0, 8, 1))
    harness.mutateDraftUseCase.addPlannedSets(pressExId, AddSetsRequest.Manual(70.0, 10, 1, attributes = SetAttributes(warmup = true)))
    harness.mutateDraftUseCase.addPlannedSets(pressExId, AddSetsRequest.Manual(95.0, 12, 1, attributes = SetAttributes(dropSet = true)))
    harness.mutateDraftUseCase.addPlannedSets(pressExId, AddSetsRequest.Manual(135.0, 8, 2))
    harness.mutateDraftUseCase.addPlannedSets(rowExId, AddSetsRequest.Manual(115.0, 10, 2))

    val pressSets0 = harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().sets
    val completedSetId = pressSets0[1].id
    assertTrue(harness.completeSetUseCase.completeAsPlanned(completedSetId) is AppResult.Ok)

    val pressSets = harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().sets
    val sourceSet = pressSets.first { !it.isCompleted && !it.attributes.warmup && !it.attributes.dropSet }
    val targetIds = pressSets.filter {
      it.sequenceIndex > sourceSet.sequenceIndex && !it.attributes.warmup && !it.attributes.dropSet
    }.map { it.id }
    assertEquals(2, targetIds.size)

    harness.liveAdjustmentCache.putChips(
      targetIds.associateWith { id ->
        LiveAdjustmentChip(targetSetId = id, suggestedAnchor = 140.0, suggestedReactive = 8, reason = "test")
      },
    )

    val res = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = sourceSet.id,
      anchor = 185.0,
      reactive = 5,
      pinAnchor = true,
      pinReactive = true,
    )
    assertEquals(2, (res as AppResult.Ok).value.updatedCount)

    val draftAfter = harness.draftStore.getActiveDraft()!!
    val afterPress = draftAfter.sections[0].exercises.single().sets.associateBy { it.id }
    val afterRow = draftAfter.sections[1].exercises.single().sets

    // Warmups, completed set, drop set, and other exercise are untouched.
    assertEquals(60.0, afterPress[pressSets0[0].id]!!.plannedAnchor!!, 1e-6)
    assertEquals(135.0, afterPress[completedSetId]!!.plannedAnchor!!, 1e-6)
    assertEquals(70.0, afterPress[pressSets0[3].id]!!.plannedAnchor!!, 1e-6)
    assertEquals(95.0, afterPress[pressSets0[4].id]!!.plannedAnchor!!, 1e-6)
    assertTrue(afterRow.all { it.plannedAnchor == 115.0 && it.plannedReactive == 10 && !it.isAnchorPinned })

    targetIds.forEach { id ->
      assertEquals(185.0, afterPress[id]!!.plannedAnchor!!, 1e-6)
      assertEquals(5, afterPress[id]!!.plannedReactive)
      assertTrue(afterPress[id]!!.isAnchorPinned && afterPress[id]!!.isReactivePinned)
      assertNull(harness.liveAdjustmentCache.chipsFlow.value[id])
    }
  }

  @Test
  fun propagation_validatesNegativeInputsAndAllowsNegativeOnBodyweightRelative() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1", "ex_pullup_bw")
    val draft0 = harness.draftStore.getActiveDraft()!!
    val pressExId = draft0.sections[0].exercises.single().exercise.id
    val bwExId = draft0.sections[1].exercises.single().exercise.id

    val pressIds = (harness.mutateDraftUseCase.addPlannedSets(pressExId, AddSetsRequest.Manual(100.0, 8, 2)) as AppResult.Ok).value
    val bwIds = (harness.mutateDraftUseCase.addPlannedSets(bwExId, AddSetsRequest.Manual(-20.0, 8, 2)) as AppResult.Ok).value

    val negAnchorRes = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = pressIds[0],
      anchor = -10.0,
      pinAnchor = true,
    )
    assertTrue(negAnchorRes is AppResult.Err && negAnchorRes.error is AppError.ValidationError)

    val negReactiveRes = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = pressIds[0],
      reactive = -1,
      pinReactive = true,
    )
    assertTrue(negReactiveRes is AppResult.Err && negReactiveRes.error is AppError.ValidationError)

    assertEquals(
      AppResult.Ok(TargetPropagationResult()),
      harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
        sourceSetId = pressIds[0],
        anchor = 110.0,
        pinAnchor = false,
        pinReactive = false,
      ),
    )

    val bwRes = harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = bwIds[0],
      anchor = -35.0,
      pinAnchor = true,
    )
    assertEquals(1, (bwRes as AppResult.Ok).value.updatedCount)
    val bwAfter = harness.draftStore.getActiveDraft()!!.sections[1].exercises.single().sets
    assertEquals(-35.0, bwAfter[1].plannedAnchor!!, 1e-6)
    assertTrue(bwAfter[1].isAnchorPinned)
  }
}
