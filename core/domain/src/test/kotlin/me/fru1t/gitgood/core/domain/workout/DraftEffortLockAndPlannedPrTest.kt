package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftEffortLockAndPlannedPrTest {

  @Test
  fun effortDismissUnlockAndLockApplyFollowContract() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 3),
    )
    assertTrue(harness.startDraftUseCase.start(LaunchSource.BlankSlate, effortSlider = 0) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.addExerciseSection("ex_press_1") is AppResult.Ok)

    val initialState = harness.observeActiveDraftUseCase.observe().first()!!
    assertFalse(initialState.isEffortLocked)
    val initialAnchor = initialState.sections.single().exercises.single().sets.first().plannedAnchor!!

    // Dismiss locks without modifying effort or planned set targets.
    assertTrue(harness.mutateDraftUseCase.setEffortLocked(true) is AppResult.Ok)
    val dismissed = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(dismissed.isEffortLocked)
    assertEquals(initialState.effortSlider, dismissed.effortSlider)
    assertEquals(initialAnchor, dismissed.sections.single().exercises.single().sets.first().plannedAnchor!!, 1e-6)

    // Hold to Unlock re-opens without modifying targets.
    assertTrue(harness.mutateDraftUseCase.setEffortLocked(false) is AppResult.Ok)
    val unlocked = harness.observeActiveDraftUseCase.observe().first()!!
    assertFalse(unlocked.isEffortLocked)

    // Pin Set 1 manually, then Lock & Set Goal to 10 -> Set 1 keeps pin, Set 2+3 recompute & lock.
    val set1Id = unlocked.sections.single().exercises.single().sets[0].setId
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = set1Id,
        anchor = 155.0,
        reactive = 8,
        pinAnchor = true,
        pinReactive = true,
      ) is AppResult.Ok,
    )
    assertTrue(harness.mutateDraftUseCase.lockAndApplyEffortGoal(EffortLevelSpec.MAX) is AppResult.Ok)

    val locked = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(locked.isEffortLocked)
    assertEquals(EffortLevelSpec.MAX, locked.effortSlider)
    val sets = locked.sections.single().exercises.single().sets
    assertEquals(155.0, sets[0].plannedAnchor!!, 1e-6)
    assertTrue(sets[1].plannedAnchor!! > initialAnchor)
  }

  @Test
  fun completingSetWhileUnlockedAutoLocksEffortWithoutRecomputingTargets() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val ids = (harness.mutateDraftUseCase.addPlannedSets(
      dexId,
      AddSetsRequest.Manual(anchor = 100.0, reactive = 8, count = 2),
    ) as AppResult.Ok).value

    assertFalse(harness.draftStore.getActiveDraft()!!.draft.isEffortLocked)
    assertTrue(harness.completeSetUseCase.completeAsPlanned(ids[0]) is AppResult.Ok)

    val after = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(after.isEffortLocked)
    val remaining = after.sections.single().exercises.single().sets.first { !it.isCompleted }
    assertEquals(100.0, remaining.plannedAnchor!!, 1e-6)
    assertEquals(8, remaining.plannedReactive)
  }

  @Test
  fun plannedAndCompletedPrTypesEvaluatedWithoutUncompletedShadowing() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    // Historical baseline: default SyntheticFixtures.commitAggregate = 60.0 kg (~132.28 lb) x 10 reps.
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(
        commitId = "c_base",
        exerciseId = "ex_press_1",
        setCount = 1,
      ),
    )
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id

    // Set 1: planned weight PR (150 lb ~68.0 kg x 10)
    // Set 2: planned rep PR (135 lb ~61.2 kg x 12) -> must NOT be shadowed by uncompleted Set 1!
    // Set 3: sub-baseline (115 lb ~52.2 kg x 8) -> no PR
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 150.0, reactive = 10, count = 1))
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 135.0, reactive = 12, count = 1))
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(anchor = 115.0, reactive = 8, count = 1))

    val activeState = harness.observeActiveDraftUseCase.observe().first()!!
    val activeSets = activeState.sections.single().exercises.single().sets
    assertTrue(PrType.ANCHOR_AT_REACTIVE in activeSets[0].prTypes)
    assertTrue(activeSets[0].isPrFlagged)
    assertTrue(PrType.REACTIVE_AT_ANCHOR in activeSets[1].prTypes)
    assertTrue(activeSets[1].isPrFlagged)
    assertTrue(activeSets[2].prTypes.isEmpty())
    assertFalse(activeSets[2].isPrFlagged)

    // Pin Set 1 and verify ExerciseScrim mirrors prTypes and pin flags.
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = activeSets[0].setId,
        anchor = 150.0,
        pinAnchor = true,
      ) is AppResult.Ok,
    )
    val scrim = harness.observeExerciseScrimUseCase.observe(dexId).first()!!
    assertTrue(PrType.ANCHOR_AT_REACTIVE in scrim.todaySets[0].prTypes)
    assertTrue(scrim.todaySets[0].isAnchorPinned)
    assertTrue(PrType.REACTIVE_AT_ANCHOR in scrim.todaySets[1].prTypes)

    // Complete Set 1 at 110 x 8 -> completed set keeps ANCHOR_AT_REACTIVE PR flag.
    assertTrue(harness.completeSetUseCase.completeAsPlanned(activeSets[0].setId) is AppResult.Ok)
    val afterComplete = harness.observeActiveDraftUseCase.observe().first()!!
    val completedSet = afterComplete.sections.single().exercises.single().sets.first { it.isCompleted }
    assertTrue(PrType.ANCHOR_AT_REACTIVE in completedSet.prTypes)
  }

  @Test
  fun lockedEffortPreviewAndSave_isOneWayAnchorToReactiveAndNoOpsTier0AndWarmup() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 2),
    )
    harness.startBlankAndAddExercises("ex_press_1", "ex_row_1", clearSeededSets = false)
    assertTrue(harness.mutateDraftUseCase.lockAndApplyEffortGoal(EffortLevelSpec.DEFAULT) is AppResult.Ok)

    val draft = harness.draftStore.getActiveDraft()!!
    val pressSets = draft.sections[0].exercises.single().sets
    val tier1Set = pressSets[0]
    val warmupSet = pressSets[1]
    assertTrue(harness.mutateDraftUseCase.toggleSetAttribute(warmupSet.id, SetAttribute.WARMUP) is AppResult.Ok)

    // Tier-1 Anchor edit previews lower reps AND persists without marking reactive pinned
    val anchorPreview = (
      harness.mutateDraftUseCase.previewSetMetricForEffort(
        setId = tier1Set.id,
        anchorOverride = 180.0,
        reactiveOverride = tier1Set.plannedReactive,
        leftOverride = null,
        rightOverride = null,
        isAnchorManual = true,
        isReactiveManual = false,
      ) as AppResult.Ok
      ).value
    assertEquals(180.0, anchorPreview.anchor!!, 1e-6)
    assertTrue(anchorPreview.reactive!! < tier1Set.plannedReactive!!)

    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = tier1Set.id,
        anchor = 180.0,
        pinAnchor = true,
        pinReactive = false,
      ) is AppResult.Ok,
    )
    val afterAnchorSave = harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().sets[0]
    assertEquals(180.0, afterAnchorSave.plannedAnchor!!, 1e-6)
    assertEquals(anchorPreview.reactive, afterAnchorSave.plannedReactive)
    assertTrue(afterAnchorSave.isAnchorPinned)
    assertFalse(afterAnchorSave.isReactivePinned)

    // Failure-set counterexample: editing Reactive NEVER mutates Anchor
    val reactivePreview = (
      harness.mutateDraftUseCase.previewSetMetricForEffort(
        setId = tier1Set.id,
        anchorOverride = 180.0,
        reactiveOverride = 3,
        leftOverride = null,
        rightOverride = null,
        isAnchorManual = false,
        isReactiveManual = true,
      ) as AppResult.Ok
      ).value
    assertEquals(180.0, reactivePreview.anchor!!, 1e-6)
    assertEquals(3, reactivePreview.reactive)

    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = tier1Set.id,
        reactive = 3,
        pinAnchor = false,
        pinReactive = true,
      ) is AppResult.Ok,
    )
    val afterReactiveSave = harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().sets[0]
    assertEquals(180.0, afterReactiveSave.plannedAnchor!!, 1e-6)
    assertEquals(3, afterReactiveSave.plannedReactive)
    assertTrue(afterReactiveSave.isReactivePinned)

    // Warmup set & Tier-0 set strictly no-op reactive
    val warmupBefore = harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().sets[1]
    val warmupPreview = (
      harness.mutateDraftUseCase.previewSetMetricForEffort(
        setId = warmupBefore.id,
        anchorOverride = 95.0,
        reactiveOverride = 10,
        leftOverride = null,
        rightOverride = null,
        isAnchorManual = true,
        isReactiveManual = false,
      ) as AppResult.Ok
      ).value
    assertEquals(10, warmupPreview.reactive)

    val tier0Set = draft.sections[1].exercises.single().sets[0]
    assertEquals(0, tier0Set.predictionTier)
    assertNull(tier0Set.plannedAnchor)
    val tier0Preview = (
      harness.mutateDraftUseCase.previewSetMetricForEffort(
        setId = tier0Set.id,
        anchorOverride = 135.0,
        reactiveOverride = tier0Set.plannedReactive,
        leftOverride = null,
        rightOverride = null,
        isAnchorManual = true,
        isReactiveManual = false,
      ) as AppResult.Ok
      ).value
    assertEquals(tier0Set.plannedReactive, tier0Preview.reactive)
  }

  @Test
  fun perMetricUnpin_ignoresIncomingValueAndRestoresEffortBaseline() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 2),
    )
    harness.startBlankAndAddExercises("ex_press_1", clearSeededSets = false)
    val initialSet = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0]
    val baseAnchor = initialSet.plannedAnchor!!
    val baseReactive = initialSet.plannedReactive!!

    // Pin both metrics to custom values
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = initialSet.id,
        anchor = 185.0,
        reactive = 4,
        pinAnchor = true,
        pinReactive = true,
      ) is AppResult.Ok,
    )

    // Unpin anchor only: incoming anchor=999.0 is ignored and effort baseline is restored while reactive stays 4
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = initialSet.id,
        anchor = 999.0,
        unpinAnchor = true,
      ) is AppResult.Ok,
    )
    val afterUnpinAnchor = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0]
    assertFalse(afterUnpinAnchor.isAnchorPinned)
    assertTrue(afterUnpinAnchor.isReactivePinned)
    assertEquals(4, afterUnpinAnchor.plannedReactive)
    assertTrue(afterUnpinAnchor.plannedAnchor!! != 185.0 && afterUnpinAnchor.plannedAnchor!! != 999.0)

    // Unpin reactive only: incoming reactive=99 is ignored and baseline reactive is restored
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = initialSet.id,
        reactive = 99,
        unpinReactive = true,
      ) is AppResult.Ok,
    )
    val afterUnpinReactive = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0]
    assertFalse(afterUnpinAnchor.isAnchorPinned)
    assertFalse(afterUnpinReactive.isReactivePinned)
    assertEquals(baseAnchor, afterUnpinReactive.plannedAnchor!!, 1e-6)
    assertEquals(baseReactive, afterUnpinReactive.plannedReactive)
    assertNull(afterUnpinReactive.basePlannedAnchor)
    assertNull(afterUnpinReactive.basePlannedReactive)
  }
}
