package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.MetricPatch
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompleteSetAndFailureRulesTest {

  @Test
  fun autoFailureTriggersAtMostOnceAndManualClearNeverReTriggersOnLaterEdits() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val exId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    harness.mutateDraftUseCase.addPlannedSets(exId, AddSetsRequest.Manual(anchor = 135.0, reactive = 10, count = 1))
    val setId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.single().id

    // Shortfall: 7 < 10 -> auto-triggers [F] and sets autoFailureTriggered = true
    val receipt = (harness.completeSetUseCase.completeWithCustom(setId, 135.0, 7) as AppResult.Ok).value
    assertTrue(receipt.triggeredAutoFailure)
    assertTrue(receipt.triggeredDraftActivation)
    assertEquals(DraftState.ACTIVE, harness.draftStore.getActiveDraft()!!.draft.state)

    var set = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.single()
    assertTrue(set.attributes.failure)
    assertTrue(set.autoFailureTriggered)

    // User manually clears [F]
    harness.mutateDraftUseCase.toggleSetAttribute(setId, SetAttribute.FAILURE)
    set = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.single()
    assertFalse(set.attributes.failure)
    assertTrue(set.autoFailureTriggered)

    // Later edit to an even lower shortfall (e.g. 5 or 0) MUST NOT re-trigger [F]
    harness.mutateDraftUseCase.editSetMetrics(setId, MetricPatch(actualReactive = 5))
    set = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.single()
    assertFalse(set.attributes.failure)
    assertTrue(set.autoFailureTriggered)

    harness.mutateDraftUseCase.editSetMetrics(setId, MetricPatch(actualReactive = 0))
    set = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.single()
    assertFalse(set.attributes.failure)
  }

  @Test
  fun warmupDropSetRestPauseFinisherAndCutShortExcludeAutoFailure() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val exId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id

    val excludedAttrs = listOf(
      SetAttributes(warmup = true),
      SetAttributes(dropSet = true),
      SetAttributes(restPause = true),
      SetAttributes(finisher = true),
    )
    excludedAttrs.forEach { attrs ->
      harness.mutateDraftUseCase.addPlannedSets(
        exId,
        AddSetsRequest.Manual(anchor = 100.0, reactive = 10, count = 1, attributes = attrs),
      )
    }
    // Also add 1 normal working set for Cut Short check
    harness.mutateDraftUseCase.addPlannedSets(exId, AddSetsRequest.Manual(anchor = 100.0, reactive = 10, count = 1))

    val sets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    // Complete first 4 excluded sets with shortfall (3 < 10)
    for (i in 0 until 4) {
      val res = (harness.completeSetUseCase.completeWithCustom(sets[i].id, 100.0, 3) as AppResult.Ok).value
      assertFalse("Excluded attribute $i should not auto-trigger [F]", res.triggeredAutoFailure)
    }

    // Mark exercise Cut Short and complete 5th working set with 0 reps -> still no auto-failure
    harness.mutateDraftUseCase.setExerciseCutShort(exId, cutShort = true)
    val cutRes = (harness.completeSetUseCase.completeWithCustom(sets[4].id, 100.0, 0) as AppResult.Ok).value
    assertFalse(cutRes.triggeredAutoFailure)
    val allSets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertTrue(allSets.none { it.attributes.failure })

    // Manual override on any set is still always allowed
    harness.mutateDraftUseCase.toggleSetAttribute(sets[0].id, SetAttribute.FAILURE)
    assertTrue(harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.first { it.id == sets[0].id }.attributes.failure)
  }

  @Test
  fun warmupDoesNotStartRestTimerWhileWorkingSetsDoAndLogsTelemetry() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val exId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    harness.mutateDraftUseCase.addPlannedSets(exId, AddSetsRequest.Manual(anchor = 70.0, reactive = 8, count = 1, attributes = SetAttributes(warmup = true)))
    harness.mutateDraftUseCase.addPlannedSets(exId, AddSetsRequest.Manual(anchor = 140.0, reactive = 8, count = 1, attributes = SetAttributes()))

    val sets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    val warmupReceipt = (harness.completeSetUseCase.completeAsPlanned(sets[0].id) as AppResult.Ok).value
    assertNull(warmupReceipt.restSecondsToStart)
    assertFalse(harness.timerController.recordedCommands.any { it.startsWith("startRestTimer") })
    assertEquals(0, harness.commitStore.telemetryRecords.size)

    val workingReceipt = (harness.completeSetUseCase.completeAsPlanned(sets[1].id) as AppResult.Ok).value
    assertNotNull(workingReceipt.restSecondsToStart)
    assertTrue(harness.timerController.recordedCommands.any { it.startsWith("startRestTimer") })
    assertEquals(1, harness.commitStore.telemetryRecords.size)
  }

  @Test
  fun outOfOrderCompletionResequencesToBottomOfCompletedBlockAbovePlannedSets() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val exId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    harness.mutateDraftUseCase.addPlannedSets(exId, AddSetsRequest.Manual(anchor = 135.0, reactive = 10, count = 3))

    val initialSets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    val s0 = initialSets[0].id
    val s1 = initialSets[1].id
    val s2 = initialSets[2].id

    // Complete Set 3 (s2) out of order first
    harness.completeSetUseCase.completeAsPlanned(s2)
    var orderedIds = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.map { it.id }
    assertEquals(listOf(s2, s0, s1), orderedIds)

    // Complete Set 1 (s0) next -> moves to BOTTOM of completed block (after s2, above s1)
    harness.completeSetUseCase.completeAsPlanned(s0)
    orderedIds = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.map { it.id }
    assertEquals(listOf(s2, s0, s1), orderedIds)

    // Uncomplete s2 -> moves back into planned block
    harness.completeSetUseCase.uncomplete(s2)
    val setsAfterUndo = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertEquals(s0, setsAfterUndo.first().id)
    assertTrue(setsAfterUndo.first().isCompleted)
    assertFalse(setsAfterUndo.first { it.id == s2 }.isCompleted)
  }

  @Test
  fun prCheckUsesCanonicalSiEpsilonAndTriggersLiveAdjustmentOnSurplus() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    // Prior history: 60 kg x 10
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_prior", exerciseId = "ex_press_1", setCount = 1),
    )
    harness.startBlankAndAddExercises("ex_press_1")
    val exId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    // Station default is LB: 132.28 lb ~= 60.0 kg. 132.5 lb ~= 60.10 kg (within 0.25 kg epsilon -> NO fake PR)
    harness.mutateDraftUseCase.addPlannedSets(exId, AddSetsRequest.Manual(anchor = 132.5, reactive = 10, count = 3))
    val sets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets

    // Within 0.25 kg epsilon at 10 reps: NO PR
    val epsilonReceipt = (harness.completeSetUseCase.completeWithCustom(sets[0].id, 132.5, 10) as AppResult.Ok).value
    assertTrue(epsilonReceipt.triggeredPrTypes.isEmpty())

    // 145 lb (~65.77 kg) x 13 reps -> REACTIVE_AT_ANCHOR + ESTIMATED_MAX + LiveAdjustment chip on Set 3
    val receipt = (harness.completeSetUseCase.completeWithCustom(sets[1].id, 145.0, 13) as AppResult.Ok).value
    assertTrue(PrType.REACTIVE_AT_ANCHOR in receipt.triggeredPrTypes)
    assertTrue(PrType.ESTIMATED_MAX in receipt.triggeredPrTypes)
    assertNotNull(harness.liveAdjustmentCache.chipsFlow.value[sets[2].id])

    // 155 lb (~70.31 kg) x 10 reps -> ANCHOR_AT_REACTIVE + ESTIMATED_MAX (beats 60 kg @ 10 and 65.77 kg @ 13)
    val anchorPrReceipt = (harness.completeSetUseCase.completeWithCustom(sets[2].id, 155.0, 10) as AppResult.Ok).value
    assertTrue(PrType.ANCHOR_AT_REACTIVE in anchorPrReceipt.triggeredPrTypes)
    assertTrue(PrType.ESTIMATED_MAX in anchorPrReceipt.triggeredPrTypes)
  }

  @Test
  fun completeAsPlannedAndCustomPreserveUnilateralPlannedLrDefaults() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val draft = harness.draftStore.getActiveDraft()!!
    val ex = draft.sections.single().exercises.single()
    val station = ex.exercise.stationSnapshot
    val seededSets = listOf(
      me.fru1t.gitgood.core.model.DraftSet(
        id = "uni_asym",
        draftExerciseId = ex.exercise.id,
        sequenceIndex = 0,
        exerciseVersionId = ex.exercise.exerciseVersionId,
        plannedAnchor = 25.0,
        plannedReactive = 9,
        isUnilateralSplit = true,
        plannedReactiveLeft = 10,
        plannedReactiveRight = 9,
        stationSnapshot = station,
      ),
      me.fru1t.gitgood.core.model.DraftSet(
        id = "uni_custom",
        draftExerciseId = ex.exercise.id,
        sequenceIndex = 1,
        exerciseVersionId = ex.exercise.exerciseVersionId,
        plannedAnchor = 25.0,
        plannedReactive = 9,
        isUnilateralSplit = true,
        plannedReactiveLeft = 10,
        plannedReactiveRight = 9,
        stationSnapshot = station,
      ),
      me.fru1t.gitgood.core.model.DraftSet(
        id = "uni_sym",
        draftExerciseId = ex.exercise.id,
        sequenceIndex = 2,
        exerciseVersionId = ex.exercise.exerciseVersionId,
        plannedAnchor = 25.0,
        plannedReactive = 8,
        isUnilateralSplit = true,
        plannedReactiveLeft = null,
        plannedReactiveRight = null,
        stationSnapshot = station,
      ),
    )
    harness.draftStore.upsertDraft(
      draft.copy(
        sections = listOf(
          draft.sections.single().copy(
            exercises = listOf(ex.copy(sets = seededSets)),
          ),
        ),
      ),
    )

    assertTrue(harness.completeSetUseCase.completeAsPlanned("uni_asym") is AppResult.Ok)
    assertTrue(harness.completeSetUseCase.completeWithCustom("uni_custom", 27.5, null, 11, 10) is AppResult.Ok)
    assertTrue(harness.completeSetUseCase.completeAsPlanned("uni_sym") is AppResult.Ok)

    val completedById = harness.draftStore.getActiveDraft()!!
      .sections.single().exercises.single().sets.associateBy { it.id }

    val asym = completedById.getValue("uni_asym")
    assertEquals(10, asym.actualReactiveLeft)
    assertEquals(9, asym.actualReactiveRight)
    assertEquals(9, asym.actualReactive)

    val custom = completedById.getValue("uni_custom")
    assertEquals(11, custom.actualReactiveLeft)
    assertEquals(10, custom.actualReactiveRight)
    assertEquals(10, custom.actualReactive)

    val sym = completedById.getValue("uni_sym")
    assertEquals(8, sym.actualReactiveLeft)
    assertEquals(8, sym.actualReactiveRight)
    assertEquals(8, sym.actualReactive)
  }
}
