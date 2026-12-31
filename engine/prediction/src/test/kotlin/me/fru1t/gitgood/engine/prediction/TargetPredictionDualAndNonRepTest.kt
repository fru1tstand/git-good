package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetPredictionDualAndNonRepTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun tier1ConvertsCanonicalSiToStationLbAndHandlesDualImplementDbLoadModes() {
    val ex = PredictionTestFixtures.exercise()
    val ver = PredictionTestFixtures.version()
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 100.0, rawReactive = 1, effectiveLoadSi = 100.0),
    )

    val lbResult = engine.predictSetTargets(
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = ExerciseCalibration(ex.uuid, "", ke = 0.08, sessionCount = 2, updatedAtUtc = 1L),
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 1,
      targetReactiveMax = 1,
      stationSnapshot = PredictionTestFixtures.lbStation,
    )
    assertEquals(220.0, lbResult.predictedAnchor!!, 1e-6)

    // Dumbbell pair (2x 50kg DBs -> 100 kg total -> 50 kg per side)
    val dbEx = PredictionTestFixtures.exercise(
      id = "ex-db",
      name = "Dumbbell Bench Press",
      equipment = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
    )
    val dbVer = PredictionTestFixtures.version(exerciseId = "ex-db")
    val dbHistory = listOf(
      PredictionTestFixtures.commitSet(
        rawAnchor = 50.0,
        rawReactive = 1,
        effectiveLoadSi = 100.0,
        station = PredictionTestFixtures.dbPairKgStation,
      ),
    )
    val dbPred = engine.predictSetTargets(
      exercise = dbEx,
      activeVersion = dbVer,
      pinnedTupleKey = "",
      history = dbHistory,
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 1,
      targetReactiveMax = 1,
      stationSnapshot = PredictionTestFixtures.dbPairKgStation,
    )
    assertEquals(50.0, dbPred.estimated1RmSi!!, 1e-6)
    assertEquals(50.0, dbPred.predictedAnchor!!, 1e-6)
  }

  @Test
  fun assistedBodyweightPredictsNegativeCounterweightWhileHeavyMachineBaseClampsFloor() {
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
      PredictionTestFixtures.commitSet(rawAnchor = 50.0, rawReactive = 1, effectiveLoadSi = 200.0),
    )

    val assistedResult = engine.predictSetTargets(
      exercise = pullup,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = ExerciseCalibration("ex-pu", "", ke = 0.10, sessionCount = 5, updatedAtUtc = 1L),
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 25,
      targetReactiveMax = 30,
      stationSnapshot = PredictionTestFixtures.kgStation.copy(bodyweightFraction = 1.0),
      bwEffKg = 150.0,
    )
    assertEquals(-7.5, assistedResult.predictedAnchor!!, 1e-6)
    assertFalse(assistedResult.isReactiveInfinity)

    val over30Target = engine.predictSetTargets(
      exercise = pullup,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = ExerciseCalibration("ex-pu", "", ke = 0.10, sessionCount = 5, updatedAtUtc = 1L),
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 35,
      targetReactiveMax = 40,
      stationSnapshot = PredictionTestFixtures.kgStation.copy(bodyweightFraction = 1.0),
      bwEffKg = 80.0,
    )
    assertEquals(30, over30Target.predictedReactive)
    assertTrue(over30Target.isReactiveInfinity)

    val sledEx = PredictionTestFixtures.exercise(id = "ex-sled", name = "Sled Press", bodyweightFraction = 0.0)
    val sledVer = PredictionTestFixtures.version(exerciseId = "ex-sled", majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0))
    val sledStation = PredictionTestFixtures.kgStation.copy(baseWeightSi = 150.0)
    val sledHistory = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 10.0, rawReactive = 1, effectiveLoadSi = 160.0, station = sledStation),
    )
    val floorClamped = engine.predictSetTargets(
      exercise = sledEx,
      activeVersion = sledVer,
      pinnedTupleKey = "",
      history = sledHistory,
      exerciseCalibration = ExerciseCalibration("ex-sled", "", ke = 0.10, sessionCount = 3, updatedAtUtc = 1L),
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 25,
      targetReactiveMax = 30,
      stationSnapshot = sledStation,
    )
    assertEquals(0.0, floorClamped.predictedAnchor!!, 1e-6)
  }

  @Test
  fun nonRepTargetsAbove30DoNotTruncateOrSetInfinityForHoldsCarriesAndCardio() {
    val plank = PredictionTestFixtures.exercise(
      id = "ex-plank",
      name = "Plank",
      defaultLoadMode = LoadMode.WHOLE_BODY,
      bodyweightFraction = 0.65,
    )
    val plankVer = PredictionTestFixtures.version(
      exerciseId = "ex-plank",
      majorWeights = mapOf(MajorMuscleGroup.CORE to 1.0),
      profile = MeasurementProfile.P02,
    )
    val plankStation = PredictionTestFixtures.kgStation.copy(
      loadMode = LoadMode.WHOLE_BODY,
      bodyweightFraction = 0.65,
    )
    val plankHistory = listOf(
      PredictionTestFixtures.commitSet(
        rawAnchor = 10.0,
        rawReactive = 50,
        effectiveLoadSi = 62.0,
        station = plankStation,
      ),
    )
    val plankPred = engine.predictSetTargets(
      exercise = plank,
      activeVersion = plankVer,
      pinnedTupleKey = "",
      history = plankHistory,
      exerciseCalibration = ExerciseCalibration("ex-plank", "", ke = 0.10, sessionCount = 2, updatedAtUtc = 1L),
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 45,
      targetReactiveMax = 60,
      stationSnapshot = plankStation,
      bwEffKg = 80.0,
    )
    assertEquals(50, plankPred.predictedReactive)
    assertFalse(plankPred.isReactiveInfinity)
    assertEquals(10.0, plankPred.predictedAnchor!!, 2.5)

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
    val runHistory = listOf(
      PredictionTestFixtures.commitSet(
        rawAnchor = 3.2,
        rawReactive = 1200,
        effectiveLoadSi = 0.0,
        station = PredictionMath.defaultStationFor(AnchorUnitClass.SPEED_MPS, LoadMode.WHOLE_BODY),
      ),
    )
    val runPred = engine.predictSetTargets(
      exercise = run,
      activeVersion = runVer,
      pinnedTupleKey = "",
      history = runHistory,
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 720,
      targetReactiveMax = 720,
    )
    assertEquals(1, runPred.predictionTier)
    assertEquals(720, runPred.predictedReactive)
    assertFalse(runPred.isReactiveInfinity)
    assertEquals(3.2, runPred.predictedAnchor!!, 1e-6)
  }
}
