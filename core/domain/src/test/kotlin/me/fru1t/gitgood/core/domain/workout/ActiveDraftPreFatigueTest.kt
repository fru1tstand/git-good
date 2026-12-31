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
  fun preFatigueWarnings_triggerBelow45ReadinessOrIntraFatigueAtMost090AndStayQuietWhenFresh() = runTest {
    val harness = WorkoutUseCaseTestHarness(testScheduler)
    val today = harness.clock.currentLocalDate()
    harness.startBlankAndAddExercises("ex_press_1")
    val dexId = harness.draftStore.getActiveDraft()!!.sections.single().exercises.single().exercise.id
    // Stage an uncompleted planned set so ex_press_1 counts as upcoming work for pre-fatigue alerts
    assertTrue(
      harness.mutateDraftUseCase.addPlannedSets(
        dexId,
        AddSetsRequest.Manual(anchor = 100.0, reactive = 8, count = 1),
      ) is AppResult.Ok,
    )

    // Fresh: 70% readiness (cap=10, acute=6 -> 1 - 6/10/2 = 70%), phi=1.0 -> ZERO warnings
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
    assertTrue(freshState.sections.single().exercises.single().preFatigueWarnings.isEmpty())

    // Fatigued: 40% readiness (cap=10, acute=12 -> 1 - 12/10/2 = 40% < 45%) -> warns on exercise & session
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
    val exWarnings = fatiguedState.sections.single().exercises.single().preFatigueWarnings
    assertEquals(listOf(MajorMuscleGroup.CHEST), exWarnings.map { it.muscleId })
    assertEquals(40f, exWarnings.single().readinessPct, 1e-4f)
    assertEquals(listOf(MajorMuscleGroup.CHEST), fatiguedState.synergistPreFatigueWarnings.map { it.muscleId })

    // Intra-session fatigue <= 0.90 triggers even at 100% readiness
    harness.derivedCacheStore.replaceSnapshotsFrom(
      today,
      listOf(
        DerivedDailySnapshot(localDate = today, muscleId = MajorMuscleGroup.CHEST, capacity42d = 10.0, acute7d = 0.0),
      ),
    )
    val highStimIds = (
      harness.mutateDraftUseCase.addPlannedSets(
        dexId,
        AddSetsRequest.Manual(anchor = 200.0, reactive = 12, count = 5),
      ) as AppResult.Ok
      ).value
    for (i in 0 until 4) {
      assertTrue(harness.completeSetUseCase.completeAsPlanned(highStimIds[i]) is AppResult.Ok)
    }
    val intraState = harness.observeActiveDraftUseCase.observe().first()!!
    val intraWarnings = intraState.sections.single().exercises.single().preFatigueWarnings
    assertTrue(intraWarnings.any { it.muscleId == MajorMuscleGroup.CHEST && it.intraSessionFatigue <= 0.90 })
  }
}
