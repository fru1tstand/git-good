package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.contracts.workout.SwapFilters
import me.fru1t.gitgood.core.contracts.workout.SwapScope
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PinnedTupleKey
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScrimAndSwapUseCaseTest {

  @Test
  fun swapThisSetOnlyAndRemainingSetsPreserveCompletedAndSupersetMembership() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val (secA, secB) = harness.startBlankAndAddExercises("ex_press_1", "ex_row_1")
    val draft0 = harness.draftStore.getActiveDraft()!!
    val dexA = draft0.sections[0].exercises.single().exercise.id
    val dexB = draft0.sections[1].exercises.single().exercise.id
    val aIds = (harness.mutateDraftUseCase.addPlannedSets(dexA, AddSetsRequest.Manual(135.0, 10, count = 3)) as AppResult.Ok).value
    harness.mutateDraftUseCase.addPlannedSets(dexB, AddSetsRequest.Manual(115.0, 10, count = 2))
    harness.mutateDraftUseCase.mergeSuperset(secB, secA)

    // Complete A1 first
    harness.completeSetUseCase.completeAsPlanned(aIds[0])

    // Ranked candidates should prioritize same-family Dumbbell Press
    val candidates = (harness.applySwapUseCase.getRankedCandidates(aIds[1], SwapFilters(sameFamilyOnly = true)) as AppResult.Ok).value
    assertEquals(1, candidates.size)
    assertEquals("ex_press_db", candidates.single().exerciseId)

    // THIS_SET_ONLY on A2 marks wasSwapped=true on A2 only while leaving A3 untouched
    assertTrue(harness.applySwapUseCase.applySwap(aIds[1], "ex_press_db", SwapScope.THIS_SET_ONLY) is AppResult.Ok)
    val stateAfterSingle = harness.observeActiveDraftUseCase.observe().first()!!
    val a2Item = stateAfterSingle.sections.single().plannedSets.first { it.setId == aIds[1] }
    val a3Item = stateAfterSingle.sections.single().plannedSets.first { it.setId == aIds[2] }
    assertTrue(a2Item.wasSwapped)
    assertEquals("ex_press_db", a2Item.exerciseId)
    assertFalse(a3Item.wasSwapped)
    assertEquals("ex_press_1", a3Item.exerciseId)

    // REMAINING_SETS on A3 splits uncompleted A2/A3 into swapped exercise inside same superset group
    assertTrue(harness.applySwapUseCase.applySwap(aIds[2], "ex_press_db", SwapScope.REMAINING_SETS) is AppResult.Ok)
    val draftAfterRemaining = harness.draftStore.getActiveDraft()!!
    val superset = draftAfterRemaining.sections.single()
    assertTrue(superset.section.isSupersetGroup)
    val completedA1 = superset.exercises.first { it.exercise.exerciseId == "ex_press_1" }.sets.single()
    assertTrue(completedA1.isCompleted)
    assertFalse(completedA1.wasSwapped)
    val swappedEx = superset.exercises.first { it.exercise.exerciseId == "ex_press_db" }
    assertEquals(2, swappedEx.sets.size)
    assertTrue(swappedEx.sets.all { it.wasSwapped && !it.isCompleted })
  }

  @Test
  fun observeExerciseScrimIncludesProjectionCurveExactOver30PrsAndGhostPreview() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val histDate = harness.clock.currentLocalDate().minusDays(3)
    val station = SyntheticFixtures.stationSnapshot()
    val commit = CommitAggregate(
      commit = Commit(
        id = "c_scrim",
        localDate = histDate,
        timestampUtc = harness.clock.nowUtcMillis() - 259_200_000L,
        createdAtUtc = harness.clock.nowUtcMillis() - 259_200_000L,
        utcOffsetMinutes = 0,
        ianaZoneId = "UTC",
        seasonId = SeasonId.fromLocalDate(histDate),
      ),
      segments = listOf(
        CommitSegmentAggregate(
          segment = CommitSegment(
            id = "c_scrim_seg",
            commitId = "c_scrim",
            segmentIndex = 0,
            originType = OriginType.BLANK,
            effortSlider = 5,
            startedAtUtc = 1000L,
            finishedAtUtc = 2000L,
            elapsedDurationMs = 1000L,
            templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
            finalizationStatus = FinalizationStatus.FINALIZED,
          ),
          sections = listOf(
            CommitSectionAggregate(
              section = CommitSection("c_sec", "c_scrim_seg", 0),
              exercises = listOf(
                CommitExerciseAggregate(
                  exercise = CommitExercise("c_ex", "c_sec", "ex_press_1", "ex_press_1_v1", "Synthetic Bench Press", sortOrder = 0, restSecondsUsed = 120),
                  sets = listOf(
                    CommitSet("cs_1", "c_ex", 0, "ex_press_1_v1", rawAnchor = 185.0, rawReactive = 5, stationSnapshot = station, effectiveLoadSi = 83.91, completedAtUtc = 1500L),
                    CommitSet("cs_2", "c_ex", 1, "ex_press_1_v1", rawAnchor = 95.0, rawReactive = 35, stationSnapshot = station, effectiveLoadSi = 43.09, completedAtUtc = 1800L),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    harness.commitStore.upsertCommitAggregate(commit)

    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    harness.mutateDraftUseCase.addPlannedSets(dexId, AddSetsRequest.Manual(185.0, 5, count = 1))

    val ctx = harness.observeExerciseScrimUseCase.observe(dexId).first()!!
    assertEquals(30, ctx.projectionCurvePoints.size)
    assertEquals(1, ctx.projectionCurvePoints.first().reactive)
    assertEquals(30, ctx.projectionCurvePoints.last().reactive)
    assertEquals(1, ctx.multiDayHistory.size)
    // Exact-rep PR table includes R = 35 (> 30) alongside R = 5
    assertEquals(listOf(5, 35), ctx.prTable.map { it.reactiveCount })
    assertEquals(5, ctx.quickAddPills.size)
    assertTrue(ctx.quickAddPills.first { it.type == QuickAddPillType.LAST_SET }.enabled)

    val ghost = harness.observeExerciseScrimUseCase.computeGhostPreview(
      dexId,
      GhostOverloadInput(exerciseId = "ex_press_1", candidateAnchor = 190.0, candidateReactive = 5),
    )
    assertEquals(1, ghost.predictionTier)
    assertNotNull(ghost.overloadDeltaPct)
  }

  @Test
  fun quickAddWithPinnedTupleKeyPrependsWarmupsInSupersetPopulatesUnilateralAndExposesBwEffKg() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val today = harness.clock.currentLocalDate()
    harness.bodyweightStore.upsertRecord(
      BodyweightRecord(
        id = "bw_today",
        timestampUtc = harness.clock.nowUtcMillis(),
        createdAtUtc = harness.clock.nowUtcMillis(),
        utcOffsetMinutes = 0,
        ianaZoneId = "UTC",
        localDate = today,
        rawValue = 80.0,
        unit = WeightUnit.KG,
      ),
    )

    val (uniEx, uniVer) = SyntheticFixtures.exerciseWithVersion(
      id = "ex_uni_row",
      canonicalName = "Synthetic Unilateral Row",
      equipmentType = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.INDEPENDENT_PER_SIDE,
      familyId = "fam_row_1",
    )
    harness.exerciseStore.upsertExerciseAndVersion(uniEx, uniVer)

    val pinnedMap = mapOf(MetricDimension.INCLINE to 15.0)
    val tupleKey = PinnedTupleKey.format(pinnedMap)
    val station = SyntheticFixtures.stationSnapshot(loadMode = LoadMode.INDEPENDENT_PER_SIDE)
    val histDay = today.minusDays(3)
    val commit = CommitAggregate(
      commit = Commit(
        id = "c_tuple_hist",
        localDate = histDay,
        timestampUtc = 1000L,
        createdAtUtc = 1000L,
        utcOffsetMinutes = 0,
        ianaZoneId = "UTC",
        seasonId = SeasonId.fromLocalDate(histDay),
      ),
      segments = listOf(
        CommitSegmentAggregate(
          segment = CommitSegment(
            id = "seg_th",
            commitId = "c_tuple_hist",
            segmentIndex = 0,
            originType = OriginType.BLANK,
            effortSlider = 5,
            startedAtUtc = 1000L,
            finishedAtUtc = 2000L,
            elapsedDurationMs = 1000L,
            templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
            finalizationStatus = FinalizationStatus.FINALIZED,
          ),
          sections = listOf(
            CommitSectionAggregate(
              section = CommitSection("sec_th", "seg_th", 0),
              exercises = listOf(
                CommitExerciseAggregate(
                  exercise = CommitExercise("cex_th", "sec_th", "ex_uni_row", uniVer.id, uniEx.canonicalName, sortOrder = 0, restSecondsUsed = 90),
                  sets = listOf(
                    CommitSet(
                      id = "cs_th_1",
                      commitExerciseId = "cex_th",
                      sequenceIndex = 0,
                      exerciseVersionId = uniVer.id,
                      pinnedTupleKey = tupleKey,
                      pinnedValues = pinnedMap,
                      rawAnchor = 60.0,
                      rawReactive = 8,
                      isUnilateralSplit = true,
                      actualReactiveLeft = 8,
                      actualReactiveRight = 8,
                      stationSnapshot = station,
                      effectiveLoadSi = SiConversions.inputToSi(60.0, station.inputUnit),
                      completedAtUtc = 1500L,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    )
    harness.commitStore.upsertCommitAggregate(commit)

    val (secA, secB) = harness.startBlankAndAddExercises("ex_press_1", "ex_uni_row")
    val draft0 = harness.draftStore.getActiveDraft()!!
    val dexA = draft0.sections[0].exercises.single().exercise.id
    val dexB = draft0.sections[1].exercises.single().exercise.id

    // Add 1 working set to A and 1 working set to B, then merge into a superset
    harness.mutateDraftUseCase.addPlannedSets(dexA, AddSetsRequest.Manual(135.0, 8, count = 1))
    harness.mutateDraftUseCase.addPlannedSets(dexB, AddSetsRequest.Manual(50.0, 8, count = 1, pinnedValues = pinnedMap))
    harness.mutateDraftUseCase.mergeSuperset(sourceSectionId = secB, targetSectionId = secA)

    val withZone = harness.draftStore.getActiveDraft()!!.let { d ->
      d.copy(
        sections = d.sections.map { sec ->
          sec.copy(
            exercises = sec.exercises.map { exAgg ->
              if (exAgg.exercise.id == dexB) {
                exAgg.copy(exercise = exAgg.exercise.copy(targetZone = CardioZone.ZONE_2))
              } else {
                exAgg
              }
            },
          )
        },
      )
    }
    harness.draftStore.upsertDraft(withZone)

    val addWarmupResult = harness.mutateDraftUseCase.addPlannedSets(
      dexB,
      AddSetsRequest.QuickAdd(QuickAddPillType.WARMUP_SINGLE, pinnedTupleKey = tupleKey),
    )
    assertTrue(addWarmupResult is AppResult.Ok)
    val warmupId = (addWarmupResult as AppResult.Ok).value.single()

    val activeState = harness.observeActiveDraftUseCase.observe().first()!!
    assertEquals(80.0, activeState.bwEffKg!!, 1e-6)

    val superset = activeState.sections.single()
    // Warmup added to Exercise B must land at index 0 of incomplete sets, before Exercise A's set
    assertEquals(warmupId, superset.plannedSets.first().setId)
    val warmupSet = superset.plannedSets.first()
    assertTrue(warmupSet.attributes.warmup)
    assertEquals(tupleKey, warmupSet.pinnedTupleKey)
    assertEquals(pinnedMap, warmupSet.pinnedValues)
    assertEquals(30.0, warmupSet.plannedAnchor!!, 1e-6)
    assertEquals(8, warmupSet.plannedReactive)
    assertTrue(warmupSet.isUnilateralSplit)
    assertEquals(8, warmupSet.plannedReactiveLeft)
    assertEquals(8, warmupSet.plannedReactiveRight)
    assertEquals(CardioZone.ZONE_2, warmupSet.targetZone)

    // Tier-0 bodyweight STRENGTH quick-add succeeds with 0.0 anchor and 5 reps
    harness.mutateDraftUseCase.addExerciseSection("ex_pullup_bw")
    val bwDexId = harness.draftStore.getActiveDraft()!!.sections.last().exercises.single().exercise.id
    val bwAdd = harness.mutateDraftUseCase.addPlannedSets(
      bwDexId,
      AddSetsRequest.QuickAdd(QuickAddPillType.STRENGTH),
    )
    assertTrue(bwAdd is AppResult.Ok)
    val bwAddedId = (bwAdd as AppResult.Ok).value.single()
    val bwSet = harness.draftStore.getActiveDraft()!!.sections.last().exercises.single().sets.first { it.id == bwAddedId }
    assertEquals(0.0, bwSet.plannedAnchor!!, 1e-6)
    assertEquals(5, bwSet.plannedReactive)
  }
}
