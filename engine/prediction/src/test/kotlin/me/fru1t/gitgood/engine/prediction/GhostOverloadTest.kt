package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.GhostOverloadInput
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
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

    // With intraSessionFatigue = 0.90, expected at R=1 is 90.0 kg total (45.0 kg/side).
    // Candidate 99.0 kg total (49.5 kg/side) -> +10.0%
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
  fun ghostOverloadMarksInfinityWhenImpliedOrInputRepsExceed30() {
    val pullup = PredictionTestFixtures.exercise(
      id = "ex-pu",
      name = "Pull-Up",
      bodyweightFraction = 1.0,
    )
    val ver = PredictionTestFixtures.version(
      exerciseId = "ex-pu",
      majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0),
    )
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 120.0, rawReactive = 1, effectiveLoadSi = 200.0),
    )
    val calib = ExerciseCalibration("ex-pu", "", ke = 0.10, sessionCount = 5, updatedAtUtc = 1L)

    val impliedOver30 = engine.computeGhostOverload(
      input = GhostOverloadInput(
        exerciseId = pullup.uuid,
        candidateAnchor = 10.0,
        candidateReactive = null,
        stationSnapshot = PredictionTestFixtures.kgStation.copy(bodyweightFraction = 1.0),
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
        stationSnapshot = PredictionTestFixtures.kgStation.copy(bodyweightFraction = 1.0),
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

  @Test
  fun ghostOverloadHandlesHoldBlocksAndSteadyStateCardioWithout30Cap() {
    val run = PredictionTestFixtures.exercise(
      id = "ex-run",
      name = "Outdoor Run",
      equipment = EquipmentType.OTHER,
      defaultLoadMode = LoadMode.WHOLE_BODY,
    )
    val runVer = PredictionTestFixtures.version(
      exerciseId = "ex-run",
      majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0),
      profile = MeasurementProfile.P06,
    )
    val station = PredictionMath.defaultStationFor(AnchorUnitClass.SPEED_MPS, LoadMode.WHOLE_BODY)
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 3.0, rawReactive = 1200, effectiveLoadSi = 0.0, station = station),
    )

    val cardioPreview = engine.computeGhostOverload(
      input = GhostOverloadInput(
        exerciseId = run.uuid,
        candidateAnchor = 3.3,
        candidateReactive = 1800,
        stationSnapshot = station,
      ),
      exercise = run,
      activeVersion = runVer,
      history = history,
      todayCompletedSets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      intraSessionFatigue = 1.0,
      deloadActive = false,
    )
    assertEquals(1800, cardioPreview.ghostReactive)
    assertFalse(cardioPreview.isReactiveInfinity)
    assertEquals(10.0, cardioPreview.overloadDeltaPct!!, 1e-6)
  }
}
