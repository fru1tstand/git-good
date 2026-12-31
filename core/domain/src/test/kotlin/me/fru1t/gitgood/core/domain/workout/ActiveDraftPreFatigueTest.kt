package me.fru1t.gitgood.core.domain.workout

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.workout.AddSetsRequest
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ActiveDraftPreFatigueTest {

  @Test
  fun preFatigueWarnings_excludeSelfSetsAndTriggerOnPriorReadinessBelow45OrCrossExercisePhiAtMost085() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val today = harness.clock.currentLocalDate()
    harness.startBlankAndAddExercises("ex_press_1", "ex_press_db")
    val exercises = harness.draftStore.getActiveDraft()!!.sections.flatMap { it.exercises }
    val dexPrimaryId = exercises[0].exercise.id
    val dexSiblingId = exercises[1].exercise.id

    // Stage uncompleted planned sets on both exercises so both count as upcoming work
    val primarySetIds = (
      harness.mutateDraftUseCase.addPlannedSets(
        dexPrimaryId,
        AddSetsRequest.Manual(anchor = 200.0, reactive = 12, count = 7),
      ) as AppResult.Ok
      ).value
    assertTrue(
      harness.mutateDraftUseCase.addPlannedSets(
        dexSiblingId,
        AddSetsRequest.Manual(anchor = 60.0, reactive = 10, count = 1),
      ) is AppResult.Ok,
    )

    // 1. Fresh: 70% readiness (cap=10, acute=6 -> 70%), phi=1.0 -> ZERO warnings
    harness.derivedCacheStore.replaceSnapshotsFrom(
      today,
      listOf(
        DerivedDailySnapshot(
          localDate = today,
          muscleId = MajorMuscleGroup.CHEST,
          capacity42d = 10.0,
          acute7d = 6.0,
          freshness = -1.2, // old raw freshness trigger would have fired; readiness 70% must NOT
        ),
      ),
    )
    val freshState = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(freshState.synergistPreFatigueWarnings.isEmpty())
    assertTrue(freshState.sections.flatMap { it.exercises }.all { it.preFatigueWarnings.isEmpty() })

    // 2. Prior-day fatigued: 40% readiness (< 45%, otherStim = 0.0) -> warns with readinessPct == 40f
    harness.derivedCacheStore.replaceSnapshotsFrom(
      today,
      listOf(
        DerivedDailySnapshot(
          localDate = today,
          muscleId = MajorMuscleGroup.CHEST,
          capacity42d = 10.0,
          acute7d = 12.0,
        ),
        DerivedDailySnapshot(
          localDate = today,
          muscleId = MajorMuscleGroup.TRICEPS,
          capacity42d = 10.0,
          acute7d = 5.0,
        ),
      ),
    )
    val fatiguedState = harness.observeActiveDraftUseCase.observe().first()!!
    val ex1Warnings = fatiguedState.sections[0].exercises.single().preFatigueWarnings
    assertEquals(listOf(MajorMuscleGroup.CHEST), ex1Warnings.map { it.muscleId })
    assertEquals(40f, ex1Warnings.single().readinessPct, 1e-4f)
    assertEquals(listOf(MajorMuscleGroup.CHEST), fatiguedState.synergistPreFatigueWarnings.map { it.muscleId })

    // 3. Moderate volume on ex_press_1 (0.85 < crossIntraFatigue <= 0.90) at 100% readiness -> ZERO warnings on both
    harness.derivedCacheStore.replaceSnapshotsFrom(
      today,
      listOf(
        DerivedDailySnapshot(localDate = today, muscleId = MajorMuscleGroup.CHEST, capacity42d = 10.0, acute7d = 0.0),
      ),
    )
    for (i in 0 until 4) {
      assertTrue(harness.completeSetUseCase.completeAsPlanned(primarySetIds[i]) is AppResult.Ok)
    }
    val moderateState = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(moderateState.sections[0].exercises.single().preFatigueWarnings.isEmpty())
    assertTrue(moderateState.sections[1].exercises.single().preFatigueWarnings.isEmpty())
    assertTrue(moderateState.synergistPreFatigueWarnings.isEmpty())

    // 4. High volume on ex_press_1 (6 completed sets, 1 remaining -> crossIntraFatigue <= 0.85):
    //    ex_press_1 itself still has ZERO warnings (self-sets excluded), while ex_press_db receives CHEST warning <= 85%
    for (i in 4 until 6) {
      assertTrue(harness.completeSetUseCase.completeAsPlanned(primarySetIds[i]) is AppResult.Ok)
    }
    val crossState = harness.observeActiveDraftUseCase.observe().first()!!
    assertTrue(crossState.sections[0].exercises.single().preFatigueWarnings.isEmpty())
    val siblingChest = crossState.sections[1].exercises.single().preFatigueWarnings
      .single { it.muscleId == MajorMuscleGroup.CHEST }
    assertTrue(siblingChest.intraSessionFatigue <= 0.85)
    assertTrue(siblingChest.readinessPct <= 85f)
    assertTrue(siblingChest.readinessPct < 100f)
    assertEquals(siblingChest.readinessPct, crossState.synergistPreFatigueWarnings.single().readinessPct, 1e-4f)
  }
}
