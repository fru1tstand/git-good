package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.domain.management.PortabilitySnapshotMapper
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftPinningModeAndSlotsTest {

  @Test
  fun savePlannedSetTargetPinsFieldsAndEffortSliderAppliesCrossMetricMath() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 3),
    )
    harness.startBlankAndAddExercises("ex_press_1", clearSeededSets = false)

    val initialDraft = harness.draftStore.getActiveDraft()!!
    val dex = initialDraft.sections.single().exercises.single()
    assertEquals(3, dex.sets.size)
    val setBothPinned = dex.sets[0].id
    val setAnchorPinned = dex.sets[1].id
    val setReactivePinned = dex.sets[2].id
    val baseAnchorBefore = dex.sets[0].plannedAnchor!!
    val baseReactiveBefore = dex.sets[0].plannedReactive!!

    // Set 0: pin BOTH anchor and reactive (without completing)
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = setBothPinned,
        anchor = 150.0,
        reactive = 6,
        pinAnchor = true,
        pinReactive = true,
      ) is AppResult.Ok,
    )
    // Set 1: pin ANCHOR only -> slider must hold weight fixed and scale reps along A(R)
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = setAnchorPinned,
        anchor = 135.0,
        pinAnchor = true,
        pinReactive = false,
      ) is AppResult.Ok,
    )
    // Set 2: pin REACTIVE only -> slider must hold reps fixed and scale weight
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = setReactivePinned,
        reactive = 12,
        pinAnchor = false,
        pinReactive = true,
      ) is AppResult.Ok,
    )

    val observedAfterPin = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(observedAfterPin.hasManualPins)
    assertEquals(0, observedAfterPin.completedSetRowsCount)
    val s0Pinned = observedAfterPin.sections.single().plannedSets.first { it.setId == setBothPinned }
    assertTrue(s0Pinned.isAnchorPinned && s0Pinned.isReactivePinned)
    assertFalse(s0Pinned.isCompleted)

    // Move effort slider to max (6)
    assertTrue(harness.mutateDraftUseCase.setEffortSlider(EffortLevelSpec.MAX) is AppResult.Ok)
    val atHighEffort = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.associateBy { it.id }

    // Both pinned: strictly untouched
    assertEquals(150.0, atHighEffort[setBothPinned]!!.plannedAnchor!!, 1e-6)
    assertEquals(6, atHighEffort[setBothPinned]!!.plannedReactive)
    assertEquals(baseAnchorBefore, atHighEffort[setBothPinned]!!.basePlannedAnchor!!, 1e-6)
    assertEquals(baseReactiveBefore, atHighEffort[setBothPinned]!!.basePlannedReactive)

    // Anchor pinned only: weight stays 135.0, reps increase at higher effort
    assertEquals(135.0, atHighEffort[setAnchorPinned]!!.plannedAnchor!!, 1e-6)
    val repsAtEffort10 = atHighEffort[setAnchorPinned]!!.plannedReactive!!

    // Reactive pinned only: reps stay 12, anchor computed for 12 reps at effort 10
    assertEquals(12, atHighEffort[setReactivePinned]!!.plannedReactive)
    val anchorAtEffort10 = atHighEffort[setReactivePinned]!!.plannedAnchor!!

    // Move effort slider to 0 (recovery)
    assertTrue(harness.mutateDraftUseCase.setEffortSlider(0) is AppResult.Ok)
    val atLowEffort = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.associateBy { it.id }

    assertEquals(150.0, atLowEffort[setBothPinned]!!.plannedAnchor!!, 1e-6)
    assertEquals(6, atLowEffort[setBothPinned]!!.plannedReactive)
    assertEquals(135.0, atLowEffort[setAnchorPinned]!!.plannedAnchor!!, 1e-6)
    val repsAtEffort0 = atLowEffort[setAnchorPinned]!!.plannedReactive!!
    assertTrue("Higher effort must produce more reps at pinned anchor ($repsAtEffort10 > $repsAtEffort0)", repsAtEffort10 > repsAtEffort0)
    assertTrue("Scaled reps must remain >= 1", repsAtEffort0 >= 1)

    assertEquals(12, atLowEffort[setReactivePinned]!!.plannedReactive)
    val anchorAtEffort0 = atLowEffort[setReactivePinned]!!.plannedAnchor!!
    assertTrue("Higher effort must produce >= anchor at pinned reps ($anchorAtEffort10 >= $anchorAtEffort0)", anchorAtEffort10 >= anchorAtEffort0)

    // Reset manual pins clears all pins and restores recomputed baseline
    assertTrue(harness.mutateDraftUseCase.resetManualPins() is AppResult.Ok)
    val afterReset = harness.observeActiveDraftUseCase.observe().first()!!
    assertFalse(afterReset.hasManualPins)
    val resetSets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertTrue(resetSets.none { it.isAnchorPinned || it.isReactivePinned })
    assertTrue(resetSets.all { it.basePlannedAnchor == null && it.basePlannedReactive == null })
    assertNotEquals(150.0, resetSets.first { it.id == setBothPinned }.plannedAnchor)
  }

  @Test
  fun setCountModeFixed3VsAutoScalesUneditedExercisesAndRespectsManualEditsAndDeload() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startDraftUseCase.start(LaunchSource.BlankSlate, effortSlider = EffortLevelSpec.DEFAULT)
    assertTrue(harness.mutateDraftUseCase.addExerciseSection("ex_press_1") is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.addExerciseSection("ex_row_1") is AppResult.Ok)

    var draft = harness.draftStore.getActiveDraft()!!
    assertEquals(DraftSetCountMode.FIXED_3, draft.draft.setCountMode)
    assertEquals(3, draft.sections[0].exercises.single().sets.size)
    assertEquals(3, draft.sections[1].exercises.single().sets.size)

    // In FIXED_3, effort slider MAX does NOT change working set count
    harness.mutateDraftUseCase.setEffortSlider(EffortLevelSpec.MAX)
    draft = harness.draftStore.getActiveDraft()!!
    assertEquals(3, draft.sections[0].exercises.single().sets.size)

    // Manually add 1 working set to ex_row_1 -> marks isSetCountManuallyEdited = true (4 sets)
    val rowExId = draft.sections[1].exercises.single().exercise.id
    harness.mutateDraftUseCase.addPlannedSets(rowExId, AddSetsRequest.Manual(100.0, 10, count = 1))
    draft = harness.draftStore.getActiveDraft()!!
    assertTrue(draft.sections[1].exercises.single().exercise.isSetCountManuallyEdited)
    assertEquals(4, draft.sections[1].exercises.single().sets.size)

    // Switch to AUTO at effort MAX -> unedited ex_press_1 scales to 4; manually edited ex_row_1 stays 4
    harness.mutateDraftUseCase.setSetCountMode(DraftSetCountMode.AUTO)
    draft = harness.draftStore.getActiveDraft()!!
    assertEquals(DraftSetCountMode.AUTO, draft.draft.setCountMode)
    assertEquals(4, draft.sections[0].exercises.single().sets.size)
    assertEquals(4, draft.sections[1].exercises.single().sets.size)

    // Slide effort down to 1 in AUTO -> unedited ex_press_1 drops to 2; manually edited ex_row_1 stays 4!
    harness.mutateDraftUseCase.setEffortSlider(1)
    draft = harness.draftStore.getActiveDraft()!!
    assertEquals(2, draft.sections[0].exercises.single().sets.size)
    assertEquals(4, draft.sections[1].exercises.single().sets.size)

    // Switch back to FIXED_3 -> unedited ex_press_1 resets to 3; manually edited ex_row_1 stays 4!
    harness.mutateDraftUseCase.setSetCountMode(DraftSetCountMode.FIXED_3)
    draft = harness.draftStore.getActiveDraft()!!
    assertEquals(3, draft.sections[0].exercises.single().sets.size)
    assertEquals(4, draft.sections[1].exercises.single().sets.size)

    // Deleting a working set marks manually edited, and undo restores previous flag
    val pressSetId = draft.sections[0].exercises.single().sets.first().id
    val undoToken = (harness.mutateDraftUseCase.deleteSetWithUndo(pressSetId) as AppResult.Ok).value
    assertTrue(harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().exercise.isSetCountManuallyEdited)
    assertTrue(harness.mutateDraftUseCase.restoreDeletedSet(undoToken) is AppResult.Ok)
    assertFalse(harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().exercise.isSetCountManuallyEdited)

    // Deload active reduces newly seeded FIXED_3 exercises from 3 to 2 working sets
    val today = harness.clock.currentLocalDate()
    harness.recoveryStore.upsertWindow(
      SyntheticFixtures.recoveryWindow(
        id = "rec_deload",
        type = RecoveryWindowType.DELOAD,
        startLocalDate = today,
        endLocalDate = today.plusDays(5),
      ),
    )
    assertTrue(harness.mutateDraftUseCase.addExerciseSection("ex_press_db") is AppResult.Ok)
    assertEquals(2, harness.draftStore.getActiveDraft()!!.sections[2].exercises.single().sets.size)
  }

  @Test
  fun launchFromMusclesAndSlotMutationsAutoFillAvoidingInjuriesAndStagedExercises() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val today = harness.clock.currentLocalDate()
    harness.recoveryStore.upsertWindow(
      SyntheticFixtures.recoveryWindow(
        id = "rec_inj_bench",
        type = RecoveryWindowType.INJURY,
        startLocalDate = today,
        endLocalDate = null,
        targetExerciseIds = setOf("ex_press_1"),
      ),
    )

    val startRes = harness.startDraftUseCase.start(
      LaunchSource.FromMuscles(
        muscleIds = listOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.BACK),
        targetWorkingSetsPerSlot = 3,
      ),
      effortSlider = 6,
    )
    assertTrue(startRes is AppResult.Ok)

    val initialState = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(DraftState.DRAFT, initialState.state)
    assertEquals(OriginType.BLANK, initialState.originType)
    assertEquals(0, initialState.completedSetRowsCount)
    assertEquals(2, initialState.muscleSlots.size)
    // Chest slot must suggest ex_press_db because ex_press_1 is injured
    assertEquals("ex_press_db", initialState.muscleSlots[0].suggestedExerciseId)
    assertNotNull(initialState.muscleSlots[1].suggestedExerciseId)

    // Add a 3rd muscle slot mid-draft and remove it
    val extraSlotId = (harness.mutateDraftUseCase.addMuscleSlot(MajorMuscleGroup.BACK, targetWorkingSets = 4) as AppResult.Ok).value
    assertEquals(3, harness.draftStore.getActiveDraft()!!.muscleSlots.size)
    assertTrue(harness.mutateDraftUseCase.removeMuscleSlot(extraSlotId) is AppResult.Ok)
    assertEquals(2, harness.draftStore.getActiveDraft()!!.muscleSlots.size)

    // Auto-fill Chest slot (exerciseId = null) -> stages ex_press_db with 3 working sets and removes slot
    val chestSlotId = initialState.muscleSlots[0].slotId
    assertTrue(harness.mutateDraftUseCase.fillMuscleSlot(chestSlotId, exerciseId = null) is AppResult.Ok)
    val afterAutoFill = harness.draftStore.getActiveDraft()!!
    assertEquals(1, afterAutoFill.muscleSlots.size)
    assertEquals(1, afterAutoFill.sections.size)
    val chestEx = afterAutoFill.sections.single().exercises.single()
    assertEquals("ex_press_db", chestEx.exercise.exerciseId)
    assertEquals(chestSlotId, chestEx.exercise.autoFilledFromMuscleSlotId)
    assertEquals(3, chestEx.sets.size)

    // Explicit fill Back slot with ex_row_1
    val backSlotId = afterAutoFill.muscleSlots.single().id
    assertTrue(harness.mutateDraftUseCase.fillMuscleSlot(backSlotId, exerciseId = "ex_row_1") is AppResult.Ok)
    val afterExplicit = harness.draftStore.getActiveDraft()!!
    assertTrue(afterExplicit.muscleSlots.isEmpty())
    assertEquals(2, afterExplicit.sections.size)
    assertEquals("ex_row_1", afterExplicit.sections[1].exercises.single().exercise.exerciseId)
    assertEquals(3, afterExplicit.sections[1].exercises.single().sets.size)

    // PortabilitySnapshotMapper preserves draftMuscleSlots on rebuild
    val snap = FullDataSnapshot(
      exportedAtUtc = 1L,
      appVersion = "1.0.0",
      drafts = listOf(afterExplicit.draft),
      draftMuscleSlots = listOf(
        DraftMuscleSlot(id = "ms_b", majorMuscleId = MajorMuscleGroup.BACK, targetWorkingSets = 4, sortOrder = 1),
        DraftMuscleSlot(id = "ms_a", majorMuscleId = MajorMuscleGroup.CHEST, targetWorkingSets = 3, sortOrder = 0),
      ),
    )
    val rebuilt = PortabilitySnapshotMapper.rebuildDraftAggregate(snap)!!
    assertEquals(listOf("ms_a", "ms_b"), rebuilt.muscleSlots.map { it.id })
    assertNull(PortabilitySnapshotMapper.validateSnapshot(snap))
  }

  @Test
  fun unilateralLoadModeDefaultsIsUnilateralSplitAcrossDraftLifecycle() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val uniPreset = SyntheticFixtures.stationPreset(id = "station_uni_db", name = "Unilateral DB", implementCount = 1)
    harness.exerciseStore.upsertStationPreset(uniPreset)
    val (uniEx, uniVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_uni_curl",
      canonicalName = "Synthetic Unilateral Curl",
      equipmentType = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
      familyId = "fam_row_1",
    )
    harness.exerciseStore.upsertExerciseAndVersion(uniEx.copy(defaultStationPresetId = uniPreset.id), uniVer)
    harness.commitStore.upsertCommitAggregate(SyntheticFixtures.commitAggregate(commitId = "c_uni_hist", exerciseId = "ex_uni_curl", setCount = 3))

    assertTrue(harness.startDraftUseCase.start(LaunchSource.BlankSlate, effortSlider = EffortLevelSpec.DEFAULT) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.addExerciseSection("ex_uni_curl") is AppResult.Ok)
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    assertTrue(harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.let { it.size == 3 && it.all { s -> s.isUnilateralSplit } })

    assertTrue(harness.mutateDraftUseCase.setEffortSlider(EffortLevelSpec.MAX) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.setSetCountMode(DraftSetCountMode.AUTO) is AppResult.Ok)
    assertTrue(harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.let { it.size == 4 && it.all { s -> s.isUnilateralSplit } })

    assertTrue(harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.QuickAdd(QuickAddPillType.WARMUP_SINGLE)) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 25.0, reactive = 10, count = 1)) is AppResult.Ok)
    assertTrue(harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets.let { it.size == 6 && it.all { s -> s.isUnilateralSplit } })

    assertTrue(harness.mutateDraftUseCase.addExerciseSection("ex_press_1") is AppResult.Ok)
    val pressEx = harness.draftStore.getActiveDraft()!!.sections[1].exercises.single()
    assertTrue(pressEx.sets.none { it.isUnilateralSplit })
    val attemptedUniSnap = SyntheticFixtures.stationSnapshot(presetId = uniPreset.id, loadMode = LoadMode.INDEPENDENT_PER_SIDE)
    assertTrue(harness.mutateDraftUseCase.applyStationToDraft(pressEx.exercise.id, attemptedUniSnap) is AppResult.Ok)
    val afterStation = harness.draftStore.getActiveDraft()!!.sections[1].exercises.single()
    assertEquals(LoadMode.COMBINED_BILATERAL, afterStation.exercise.stationSnapshot.loadMode)
    assertTrue(afterStation.sets.none { it.isUnilateralSplit })
  }
}
