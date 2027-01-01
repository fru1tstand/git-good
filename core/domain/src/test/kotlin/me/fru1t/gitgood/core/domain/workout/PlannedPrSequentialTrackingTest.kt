package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannedPrSequentialTrackingTest {

  private fun seedHistoryCommit(
    commitId: String,
    exerciseId: String,
    anchorLb: Double,
    reps: Int,
  ): CommitAggregate {
    val base = SyntheticFixtures.commitAggregate(commitId = commitId, exerciseId = exerciseId, setCount = 1)
    val seg = base.segments.single()
    val sec = seg.sections.single()
    val ex = sec.exercises.single()
    val effectiveKg = SiConversions.lbToKg(anchorLb)
    val set = ex.sets.single().copy(rawAnchor = anchorLb, rawReactive = reps, effectiveLoadSi = effectiveKg)
    return base.copy(
      segments = listOf(
        seg.copy(sections = listOf(sec.copy(exercises = listOf(ex.copy(sets = listOf(set)))))),
      ),
    )
  }

  private suspend fun seedUniformHistoryAndAddSets(
    harness: WorkoutUseCaseTestHarness,
    historyAnchorKg: Double,
    historyReps: Int,
    plannedPairs: List<Pair<Double, Int>>,
  ): Pair<String, List<String>> {
    harness.commitStore.upsertCommitAggregate(
      seedHistoryCommit("c_hist", "ex_press_1", historyAnchorKg, historyReps),
    )
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    val setIds = ArrayList<String>(plannedPairs.size)
    for ((anchor, reps) in plannedPairs) {
      val added = (harness.mutateDraftUseCase.addPlannedSets(
        dexId,
        AddSetsRequest.Manual(anchor = anchor, reactive = reps, count = 1),
      ) as AppResult.Ok).value
      setIds += added.single()
    }
    return dexId to setIds
  }

  @Test
  fun identicalPlannedPrSetsOnlyFlagFirstSetInView5AndView8() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (dexId, _) = seedUniformHistoryAndAddSets(
      harness,
      historyAnchorKg = 90.0,
      historyReps = 8,
      plannedPairs = listOf(90.0 to 10, 90.0 to 10, 90.0 to 10),
    )

    val view5Sets = harness.observeActiveDraftUseCase.observe().first()!!
      .sections.single().exercises.single().sets
    assertTrue(PrType.REACTIVE_AT_ANCHOR in view5Sets[0].prTypes)
    assertTrue(view5Sets[0].isPrFlagged)
    assertEquals(emptySet<PrType>(), view5Sets[1].prTypes)
    assertFalse(view5Sets[1].isPrFlagged)
    assertEquals(emptySet<PrType>(), view5Sets[2].prTypes)
    assertFalse(view5Sets[2].isPrFlagged)

    val view8Sets = harness.observeExerciseScrimUseCase.observe(dexId).first()!!.todaySets
    assertEquals(view5Sets.map { it.prTypes }, view8Sets.map { it.prTypes })
  }

  @Test
  fun ascendingWeightPlannedSetsFlagEverySetInView5AndView8() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (dexId, _) = seedUniformHistoryAndAddSets(
      harness,
      historyAnchorKg = 85.0,
      historyReps = 10,
      plannedPairs = listOf(90.0 to 10, 95.0 to 10, 100.0 to 10),
    )

    val view5Sets = harness.observeActiveDraftUseCase.observe().first()!!
      .sections.single().exercises.single().sets
    view5Sets.forEach { set ->
      assertTrue("Expected ANCHOR_AT_REACTIVE PR on ${set.setId}", PrType.ANCHOR_AT_REACTIVE in set.prTypes)
      assertTrue(set.isPrFlagged)
    }
    val view8Sets = harness.observeExerciseScrimUseCase.observe(dexId).first()!!.todaySets
    assertEquals(view5Sets.map { it.prTypes }, view8Sets.map { it.prTypes })
  }

  @Test
  fun ascendingRepPlannedSetsFlagEverySet() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    seedUniformHistoryAndAddSets(
      harness,
      historyAnchorKg = 90.0,
      historyReps = 8,
      plannedPairs = listOf(90.0 to 9, 90.0 to 10, 90.0 to 11),
    )

    val view5Sets = harness.observeActiveDraftUseCase.observe().first()!!
      .sections.single().exercises.single().sets
    view5Sets.forEach { set ->
      assertTrue("Expected REACTIVE_AT_ANCHOR PR on ${set.setId}", PrType.REACTIVE_AT_ANCHOR in set.prTypes)
    }
  }

  @Test
  fun nonDominatedMixedPyramidFlagsWeightAndRepPrWithoutShadowingRepeat() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    seedUniformHistoryAndAddSets(
      harness,
      historyAnchorKg = 90.0,
      historyReps = 8,
      plannedPairs = listOf(100.0 to 5, 90.0 to 12, 90.0 to 12),
    )

    val view5Sets = harness.observeActiveDraftUseCase.observe().first()!!
      .sections.single().exercises.single().sets
    assertTrue(PrType.ANCHOR_AT_REACTIVE in view5Sets[0].prTypes)
    assertTrue(PrType.REACTIVE_AT_ANCHOR in view5Sets[1].prTypes)
    assertEquals(emptySet<PrType>(), view5Sets[2].prTypes)
  }

  @Test
  fun warmupAndDropSetsNeverShadowSubsequentWorkingSets() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (_, setIds) = seedUniformHistoryAndAddSets(
      harness,
      historyAnchorKg = 90.0,
      historyReps = 8,
      plannedPairs = listOf(105.0 to 10, 90.0 to 10, 110.0 to 12, 95.0 to 10),
    )
    assertTrue(harness.mutateDraftUseCase.toggleSetAttribute(setIds[0], SetAttribute.WARMUP) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.toggleSetAttribute(setIds[2], SetAttribute.DROP_SET) is AppResult.Ok)

    val view5Sets = harness.observeActiveDraftUseCase.observe().first()!!
      .sections.single().exercises.single().sets
    assertEquals(emptySet<PrType>(), view5Sets[0].prTypes)
    assertTrue(PrType.REACTIVE_AT_ANCHOR in view5Sets[1].prTypes)
    assertEquals(emptySet<PrType>(), view5Sets[2].prTypes)
    assertTrue(PrType.ANCHOR_AT_REACTIVE in view5Sets[3].prTypes)
  }

  @Test
  fun unilateralSplitEvaluatesAndTracksMinSideRepsSequentially() = runTest {
    val (uniEx, uniVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_uni_1",
      canonicalName = "Synthetic Unilateral Press",
      familyId = "fam_press_1",
      defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
    )
    val harness = WorkoutUseCaseTestHarness(
      testScheduler = testScheduler,
      initialExercises = WorkoutUseCaseTestHarness.defaultCatalog() + (uniEx to uniVer),
    )
    harness.commitStore.upsertCommitAggregate(seedHistoryCommit("c_uni", "ex_uni_1", 90.0, 8))
    harness.startBlankAndAddExercises("ex_uni_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id

    val s1 = (harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(90.0, 10, 1)) as AppResult.Ok).value.single()
    val s2 = (harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(90.0, 10, 1)) as AppResult.Ok).value.single()
    val s3 = (harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(90.0, 10, 1)) as AppResult.Ok).value.single()

    // 10:8 (min=8) <= history 8 -> no PR; 10:8 -> no PR; 10:9 -> PR; then change s1=10:9, s2=10:9, s3=10:10
    assertTrue(harness.mutateDraftUseCase.savePlannedSetTarget(s1, anchor = 90.0, left = 10, right = 8, pinAnchor = true, pinReactive = true) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.savePlannedSetTarget(s2, anchor = 90.0, left = 10, right = 8, pinAnchor = true, pinReactive = true) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.savePlannedSetTarget(s3, anchor = 90.0, left = 10, right = 10, pinAnchor = true, pinReactive = true) is AppResult.Ok)

    var sets = harness.observeActiveDraftUseCase.observe().first()!!.sections.single().exercises.single().sets
    assertEquals(emptySet<PrType>(), sets[0].prTypes)
    assertEquals(emptySet<PrType>(), sets[1].prTypes)
    assertTrue(PrType.REACTIVE_AT_ANCHOR in sets[2].prTypes)

    assertTrue(harness.mutateDraftUseCase.savePlannedSetTarget(s1, anchor = 90.0, left = 10, right = 9, pinAnchor = true, pinReactive = true) is AppResult.Ok)
    assertTrue(harness.mutateDraftUseCase.savePlannedSetTarget(s2, anchor = 90.0, left = 10, right = 9, pinAnchor = true, pinReactive = true) is AppResult.Ok)
    sets = harness.observeActiveDraftUseCase.observe().first()!!.sections.single().exercises.single().sets
    assertTrue(PrType.REACTIVE_AT_ANCHOR in sets[0].prTypes)
    assertEquals(emptySet<PrType>(), sets[1].prTypes)
    assertTrue(PrType.REACTIVE_AT_ANCHOR in sets[2].prTypes)
  }

  @Test
  fun mixedCompletedAndPlannedPromotesNextPlannedSetWhenCompletedSetFallsShort() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (_, setIds) = seedUniformHistoryAndAddSets(
      harness,
      historyAnchorKg = 90.0,
      historyReps = 8,
      plannedPairs = listOf(90.0 to 10, 90.0 to 10),
    )

    // Completing Set 1 as planned preserves Set 1 PR and keeps identical Set 2 normal.
    assertTrue(harness.completeSetUseCase.completeAsPlanned(setIds[0]) is AppResult.Ok)
    val afterAsPlanned = harness.observeActiveDraftUseCase.observe().first()!!
      .sections.single().exercises.single().sets
    assertTrue(PrType.REACTIVE_AT_ANCHOR in afterAsPlanned[0].prTypes)
    assertEquals(emptySet<PrType>(), afterAsPlanned[1].prTypes)

    // Uncomplete Set 1 and complete below planned (90 x 7 failure) -> Set 2 automatically promotes to PR!
    assertTrue(harness.completeSetUseCase.uncomplete(setIds[0]) is AppResult.Ok)
    assertTrue(
      harness.completeSetUseCase.completeWithCustom(setIds[0], actualAnchor = 90.0, actualReactive = 7) is AppResult.Ok,
    )
    val afterShortfall = harness.observeActiveDraftUseCase.observe().first()!!
      .sections.single().exercises.single().sets
    assertEquals(emptySet<PrType>(), afterShortfall[0].prTypes)
    assertTrue(PrType.REACTIVE_AT_ANCHOR in afterShortfall[1].prTypes)
  }
}
