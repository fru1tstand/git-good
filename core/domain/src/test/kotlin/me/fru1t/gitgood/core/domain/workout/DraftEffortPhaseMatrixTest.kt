package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.TemplateItem
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.WorkoutTemplate
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftEffortPhaseMatrixTest {

  @Test
  fun preLockAndPostLock2x2MatrixSolvesPerCellContract() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 3),
    )
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist_db", exerciseId = "ex_press_db", setCount = 3),
    )
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist_row", exerciseId = "ex_row_1", setCount = 3),
    )
    harness.startBlankAndAddExercises("ex_press_1", clearSeededSets = false)
    val set0 = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0]
    assertEquals(8, set0.targetReactiveMin)
    assertEquals(12, set0.targetReactiveMax)

    // Cell 1 (Pre-Lock Effort + Effort): tighter range 4..8 increases weight & lands reps in 4..8
    val c1 = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, null, null, null, null, isAnchorManual = false, isReactiveManual = false,
      targetReactiveMin = 4, targetReactiveMax = 8,
    ) as AppResult.Ok).value
    assertTrue(c1.anchor!! > set0.plannedAnchor!!)
    assertTrue(c1.reactive!! in 4..8)

    // Cell 2 (Pre-Lock Manual + Effort): fixed light weight solves unconstrained reps (> 8)
    val c2 = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, 95.0, null, null, null, isAnchorManual = true, isReactiveManual = false,
      targetReactiveMin = 4, targetReactiveMax = 8,
    ) as AppResult.Ok).value
    assertEquals(95.0, c2.anchor!!, 1e-6)
    assertTrue(c2.reactive!! > 8)

    // Cell 3 (Pre-Lock Effort + Manual): fixed reps = 5 solves heavier anchor
    val c3 = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, null, 5, null, null, isAnchorManual = false, isReactiveManual = true,
    ) as AppResult.Ok).value
    assertTrue(c3.anchor!! > set0.plannedAnchor!!)
    assertEquals(5, c3.reactive)

    // Cell 4 (Pre-Lock Manual + Manual): keeps both overrides untouched
    val c4 = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, 111.0, 9, null, null, isAnchorManual = true, isReactiveManual = true,
    ) as AppResult.Ok).value
    assertEquals(111.0, c4.anchor!!, 1e-6)
    assertEquals(9, c4.reactive)

    // Lock Effort at 0% (Dismiss) & save 4..8 on set0
    assertTrue(harness.mutateDraftUseCase.lockAndApplyEffortGoal(EffortLevelSpec.NEUTRAL) is AppResult.Ok)
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = set0.id, unpinAnchor = true, unpinReactive = true, targetReactiveMin = 4, targetReactiveMax = 8,
      ) is AppResult.Ok,
    )
    val locked = harness.draftStore.getActiveDraft()!!
    assertTrue(locked.draft.isEffortLocked)
    assertEquals(EffortLevelSpec.NEUTRAL, locked.draft.effortSlider)
    val lockedSet = locked.sections.single().exercises.single().sets[0]
    assertTrue(lockedSet.plannedReactive!! in 4..8)

    // Cell 5 & 6 (Post-Lock): double-progress inside 4..8, and Manual Anchor solves unconstrained reps
    val c5 = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, null, null, null, null, isAnchorManual = false, isReactiveManual = false,
    ) as AppResult.Ok).value
    assertTrue(c5.reactive!! in 4..8)
    val c6 = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, 95.0, null, null, null, isAnchorManual = true, isReactiveManual = false,
    ) as AppResult.Ok).value
    assertTrue(c6.reactive!! > 8)

    // Cell 7 (Post-Lock): reactive edit with non-null anchor NEVER mutates anchor; explicit Anchor reset (null) re-solves
    val c7Safe = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, 120.0, 3, null, null, isAnchorManual = false, isReactiveManual = true,
    ) as AppResult.Ok).value
    assertEquals(120.0, c7Safe.anchor!!, 1e-6)
    assertEquals(3, c7Safe.reactive)
    val c7Reset = (harness.mutateDraftUseCase.previewSetMetricForEffort(
      set0.id, null, 3, null, null, isAnchorManual = false, isReactiveManual = true,
    ) as AppResult.Ok).value
    assertNotEquals(120.0, c7Reset.anchor)
    assertEquals(3, c7Reset.reactive)
  }

  @Test
  fun unilateralPreLockRangeUpdatesSymmetricLrAndPropagationReturnsChangedIds() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (uniEx, uniVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_uni_row", canonicalName = "Synthetic One-Arm Row",
      equipmentType = EquipmentType.DUMBBELL, defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE, familyId = "fam_row_1",
    )
    harness.exerciseStore.upsertExerciseAndVersion(uniEx, uniVer)
    harness.commitStore.upsertCommitAggregate(SyntheticFixtures.commitAggregate(commitId = "c_u", exerciseId = "ex_uni_row", setCount = 3))
    harness.startBlankAndAddExercises("ex_uni_row", clearSeededSets = false)

    val sets = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets
    assertTrue(
      harness.mutateDraftUseCase.savePlannedSetTarget(
        setId = sets[0].id, targetReactiveMin = 4, targetReactiveMax = 6,
      ) is AppResult.Ok,
    )
    val s0After = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().sets[0]
    assertTrue(s0After.isUnilateralSplit)
    assertEquals(s0After.plannedReactive, s0After.plannedReactiveLeft)
    assertEquals(s0After.plannedReactive, s0After.plannedReactiveRight)
    assertTrue(s0After.plannedReactive!! in 4..6)

    // Pre-lock range propagation updates remaining sets' min/max + recomputes targets
    val prop = (harness.mutateDraftUseCase.propagatePlannedTargetToRemainingSets(
      sourceSetId = sets[0].id, targetReactiveMin = 4, targetReactiveMax = 6,
    ) as AppResult.Ok).value
    assertEquals(listOf(sets[1].id, sets[2].id), prop.updatedSetIds)
    assertEquals(setOf(sets[1].id, sets[2].id), prop.reactiveChangedSetIds)
    val observed = harness.observeActiveDraftUseCase.observe().first()!!
    val obsSets = observed.sections.single().exercises.single().sets
    assertEquals(4, obsSets[1].targetReactiveMin)
    assertEquals(6, obsSets[1].targetReactiveMax)
    assertFalse(obsSets[1].isReactivePinned)
  }

  @Test
  fun papMultiWarmupSeedingScalesExternalWeightAndStaysUntouchedAcrossEffortLock() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist", exerciseId = "ex_press_1", setCount = 3),
    )
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist_db", exerciseId = "ex_press_db", setCount = 3),
    )
    harness.commitStore.upsertCommitAggregate(
      SyntheticFixtures.commitAggregate(commitId = "c_hist_row", exerciseId = "ex_row_1", setCount = 3),
    )
    val tpl = WorkoutTemplateWithItems(
      template = WorkoutTemplate("tpl_pap", "PAP Warmup Test", 0L, 0L),
      items = listOf(
        TemplateItem("i1", "tpl_pap", 0, TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_press_1", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12, warmupSetCount = 3),
        TemplateItem("i2", "tpl_pap", 1, TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_press_db", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12, warmupSetCount = 2),
        TemplateItem("i3", "tpl_pap", 2, TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_row_1", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12, warmupSetCount = 1),
        TemplateItem("i4", "tpl_pap", 3, TemplateItemType.EXACT_EXERCISE, exerciseId = "ex_pullup_bw", targetSetCount = 2, reactiveGoalMin = 8, reactiveGoalMax = 12, warmupSetCount = 2),
      ),
    )
    harness.branchTemplateStore.upsertTemplate(tpl)
    assertTrue(harness.startDraftUseCase.start(LaunchSource.FromTemplate("tpl_pap")) is AppResult.Ok)

    val draft = harness.draftStore.getActiveDraft()!!
    val pressSets = draft.sections[0].exercises.single().sets
    val pressWarmups = pressSets.filter { it.attributes.warmup }
    assertEquals(3, pressWarmups.size)
    assertEquals(listOf(8, 5, 3), pressWarmups.map { it.plannedReactive })
    assertTrue(pressWarmups[0].plannedAnchor!! < pressWarmups[1].plannedAnchor!!)
    assertTrue(pressWarmups[1].plannedAnchor!! < pressWarmups[2].plannedAnchor!!)
    assertTrue(pressWarmups.all { it.targetReactiveMin == null && it.targetReactiveMax == null })

    // 2-set PAP ramp (55%x8, 75%x4) and 1-set PAP groove (50%x8) on external weight
    val twoWarmups = draft.sections[1].exercises.single().sets.filter { it.attributes.warmup }
    assertEquals(listOf(8, 4), twoWarmups.map { it.plannedReactive })
    val oneWarmup = draft.sections[2].exercises.single().sets.filter { it.attributes.warmup }
    assertEquals(listOf(8), oneWarmup.map { it.plannedReactive })

    // Bodyweight-relative skips PAP ramp
    val bwWarmups = draft.sections[3].exercises.single().sets.filter { it.attributes.warmup }
    assertEquals(2, bwWarmups.size)
    assertEquals(listOf(8, 8), bwWarmups.map { it.plannedReactive })
    assertNull(bwWarmups[0].plannedAnchor)

    // Locking Effort to MAX leaves [W] sets strictly untouched while updating working sets
    val pressWarmupsBefore = pressWarmups.map { it.plannedAnchor to it.plannedReactive }
    assertTrue(harness.mutateDraftUseCase.lockAndApplyEffortGoal(EffortLevelSpec.MAX) is AppResult.Ok)
    val afterLock = harness.draftStore.getActiveDraft()!!.sections[0].exercises.single().sets
    assertEquals(pressWarmupsBefore, afterLock.filter { it.attributes.warmup }.map { it.plannedAnchor to it.plannedReactive })
  }
}
