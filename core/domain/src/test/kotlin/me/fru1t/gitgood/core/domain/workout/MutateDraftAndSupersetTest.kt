package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MutateDraftAndSupersetTest {

  @Test
  fun riffleMergeUnevenTailsAndExtractFromSuperset() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (secA, secB) = harness.startBlankAndAddExercises("ex_press_1", "ex_row_1")
    val draft0 = harness.draftStore.getActiveDraft()!!
    val dexA = draft0.sections[0].exercises.single().exercise.id
    val dexB = draft0.sections[1].exercises.single().exercise.id

    // A has 4 sets (A1..A4), B has 2 sets (B1..B2) -> riffle: A1, B1, A2, B2, A3, A4
    val aIds = (harness.mutateDraftUseCase.addPlannedSets(dexA, AddSetsRequest.Manual(135.0, 8, count = 4)) as AppResult.Ok).value
    val bIds = (harness.mutateDraftUseCase.addPlannedSets(dexB, AddSetsRequest.Manual(115.0, 10, count = 2)) as AppResult.Ok).value

    assertTrue(harness.mutateDraftUseCase.mergeSuperset(sourceSectionId = secB, targetSectionId = secA) is AppResult.Ok)

    val mergedState = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(1, mergedState.sections.size)
    val superset = mergedState.sections.single()
    assertTrue(superset.isSupersetGroup)
    assertEquals(
      listOf(aIds[0], bIds[0], aIds[1], bIds[1], aIds[2], aIds[3]),
      superset.plannedSets.map { it.setId },
    )

    // Extract dexB -> restores 2 standalone sections, isSupersetGroup = false
    assertTrue(harness.mutateDraftUseCase.extractFromSuperset(secA, dexB) is AppResult.Ok)
    val afterExtract = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(2, afterExtract.sections.size)
    assertFalse(afterExtract.sections[0].isSupersetGroup)
    assertFalse(afterExtract.sections[1].isSupersetGroup)
    assertEquals(aIds, afterExtract.sections[0].plannedSets.map { it.setId })
    assertEquals(bIds, afterExtract.sections[1].plannedSets.map { it.setId })
  }

  @Test
  fun deleteSetWithUndoRestoresWithin5sAndRejectsAfterExpiry() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val setIds = (harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(100.0, 10, count = 2)) as AppResult.Ok).value

    val token = (harness.mutateDraftUseCase.deleteSetWithUndo(setIds[0]) as AppResult.Ok).value
    assertEquals(1, harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.size)

    harness.clock.advanceMillis(3_000L)
    assertTrue(harness.mutateDraftUseCase.restoreDeletedSet(token) is AppResult.Ok)
    assertEquals(2, harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.size)

    val expiredToken = (harness.mutateDraftUseCase.deleteSetWithUndo(setIds[1]) as AppResult.Ok).value
    harness.clock.advanceMillis(6_000L)
    assertTrue(harness.mutateDraftUseCase.restoreDeletedSet(expiredToken) is AppResult.Err)
  }

  @Test
  fun effortSliderRecomputesOnlyUncompletedSetsAndRirNeverMutatesFailure() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_1", exerciseId = "ex_press_1", setCount = 2),
    )
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val setIds = (harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(135.0, 10, count = 2)) as AppResult.Ok).value

    harness.completeSetUseCase.completeWithCustom(setIds[0], 135.0, 10)
    harness.mutateDraftUseCase.toggleSetAttribute(setIds[0], SetAttribute.FAILURE)
    val completedBefore = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0]

    harness.mutateDraftUseCase.setEffortSlider(EffortLevelSpec.MAX)
    val afterMax = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertEquals(completedBefore, afterMax[0])

    // Note: 60 kg history (~132.28 lb) * 1.065 (MAX) * ~0.959 intra-fatigue rounds to 135.0 lb;
    // dropping to MIN (-10%) recomputes set 1 down to ~115.0 lb while leaving completed set 0 frozen.
    harness.mutateDraftUseCase.setEffortSlider(EffortLevelSpec.MIN)
    val afterMin = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertEquals(completedBefore, afterMin[0])
    assertTrue(afterMin[1].plannedAnchor != 135.0)
    assertTrue(afterMin[1].plannedAnchor!! < afterMax[1].plannedAnchor!!)

    // RIR feedback must never touch [F]
    harness.mutateDraftUseCase.setExerciseRir(dexId, RirFeedback.EASY)
    val afterRir = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0]
    assertTrue(afterRir.attributes.failure)
  }

  @Test
  fun restOverrideAndStationApplyMutateDraftOnlyAndLeaveCompletedSetsFrozen() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val setIds = (harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(100.0, 10, count = 2)) as AppResult.Ok).value

    harness.completeSetUseCase.completeAsPlanned(setIds[0])
    val origCompletedStation = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0].stationSnapshot

    harness.mutateDraftUseCase.setDraftRestOverride(dexId, 45)
    assertEquals(45, harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.restSecondsOverride)
    assertEquals(120, harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!.exercise.defaultRestSeconds)

    val customStation = StationSnapshot(
      presetId = "custom_1",
      presetName = "Cable Half",
      pulleyRatio = 0.5,
      loadMode = LoadMode.COMBINED_BILATERAL,
      incrementStep = 2.5,
      inputUnit = InputUnit.KG,
    )
    harness.mutateDraftUseCase.applyStationToDraft(dexId, customStation)
    val sets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertEquals(origCompletedStation, sets.first { it.id == setIds[0] }.stationSnapshot)
    assertEquals(customStation, sets.first { it.id == setIds[1] }.stationSnapshot)

    harness.mutateDraftUseCase.discardDraft()
    assertNull(harness.draftStore.getActiveDraft())
    assertTrue("stopAll()" in harness.timerController.recordedCommands)
  }

  @Test
  fun setExercisePreferredSpeedUnitPersistsWithoutVersionBumpAndReemitsDraftAndScrim() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val versionBefore = harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!.activeVersion.id

    assertNull(harness.observeActiveDraftUseCase.observe().first()!!.sections.single().exercises.single().preferredSpeedUnit)
    assertNull(harness.observeExerciseScrimUseCase.observe(dexId).first()!!.preferredSpeedUnit)

    val result = harness.mutateDraftUseCase.setExercisePreferredSpeedUnit("ex_press_1", SpeedDisplayUnit.KMH)
    assertTrue(result is AppResult.Ok)

    val detailAfter = harness.exerciseStore.getExerciseWithVersions("ex_press_1")!!
    assertEquals(versionBefore, detailAfter.activeVersion.id)
    assertEquals(1, detailAfter.versions.size)
    assertEquals(SpeedDisplayUnit.KMH, detailAfter.exercise.preferredSpeedUnit)
    assertEquals(
      SpeedDisplayUnit.KMH,
      harness.observeActiveDraftUseCase.observe().first()!!.sections.single().exercises.single().preferredSpeedUnit,
    )
    assertEquals(
      SpeedDisplayUnit.KMH,
      harness.observeExerciseScrimUseCase.observe(dexId).first()!!.preferredSpeedUnit,
    )
  }
}
