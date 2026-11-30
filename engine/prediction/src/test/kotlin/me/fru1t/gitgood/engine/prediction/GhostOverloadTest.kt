package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GhostOverloadTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun ghostOverloadComputesFatigueAdjustedPercentageDelta() {
    val ex = PredictionTestFixtures.exercise()
    val ver = PredictionTestFixtures.version()
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 100.0, rawReactive = 1, effectiveLoadSi = 100.0),
    )
    val calib = ExerciseCalibration(ex.uuid, "", ke = 0.10, sessionCount = 4, updatedAtUtc = 1L)

    // With intraSessionFatigue = 0.90, expected at R=1 is 90.0 kg. Candidate 99.0 kg -> +10.0%
    val preview = engine.computeGhostOverload(
      input = GhostOverloadInput(
        exerciseId = ex.uuid,
        candidateAnchor = 99.0,
        candidateReactive = 1,
        stationSnapshot = PredictionTestFixtures.kgStation,
      ),
      exercise = ex,
      activeVersion = ver,
      history = history,
      todayCompletedSets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      intraSessionFatigue = 0.90,
      deloadActive = false,
    )

    assertEquals(10.0, preview.overloadDeltaPct!!, 1e-6)
    assertEquals(0.90, preview.intraSessionFatigue, 1e-9)
    assertFalse(preview.isReactiveInfinity)
  }

  @Test
  fun ghostOverloadMarksInfinityWhenImpliedOrInputReactiveExceeds30() {
    val pullup = PredictionTestFixtures.exercise(id = "ex-pu", name = "Pullup", isBodyweightRelative = true)
    val ver = PredictionTestFixtures.version(exerciseId = "ex-pu", majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0))
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 120.0, rawReactive = 1, effectiveLoadSi = 200.0),
    )
    val calib = ExerciseCalibration("ex-pu", "", ke = 0.10, sessionCount = 5, updatedAtUtc = 1L)

    val impliedOver30 = engine.computeGhostOverload(
      input = GhostOverloadInput(
        exerciseId = pullup.uuid,
        candidateAnchor = 10.0,
        candidateReactive = null,
        stationSnapshot = PredictionTestFixtures.kgStation,
      ),
      exercise = pullup,
      activeVersion = ver,
      history = history,
      todayCompletedSets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      intraSessionFatigue = 1.0,
      deloadActive = false,
      bwEffKg = 80.0,
    )
    assertEquals(30, impliedOver30.ghostReactive)
    assertTrue(impliedOver30.isReactiveInfinity)
    assertNotNull(impliedOver30.overloadDeltaPct)

    val explicitOver30 = engine.computeGhostOverload(
      input = GhostOverloadInput(
        exerciseId = pullup.uuid,
        candidateAnchor = 10.0,
        candidateReactive = 35,
        stationSnapshot = PredictionTestFixtures.kgStation,
      ),
      exercise = pullup,
      activeVersion = ver,
      history = history,
      todayCompletedSets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      intraSessionFatigue = 1.0,
      deloadActive = false,
      bwEffKg = 80.0,
    )
    assertEquals(30, explicitOver30.ghostReactive)
    assertTrue(explicitOver30.isReactiveInfinity)
  }
}
