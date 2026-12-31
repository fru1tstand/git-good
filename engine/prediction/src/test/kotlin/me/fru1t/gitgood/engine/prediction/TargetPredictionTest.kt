package me.fru1t.gitgood.engine.prediction

import kotlin.math.pow
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetPredictionTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun tier0ColdStartReturnsPromptMessageAndNullAnchor() {
    val ex = PredictionTestFixtures.exercise()
    val ver = PredictionTestFixtures.version()

    val result = engine.predictSetTargets(
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )

    assertEquals(0, result.predictionTier)
    assertNull(result.predictedAnchor)
    assertNull(result.estimated1RmSi)
    assertEquals(10, result.predictedReactive)
    assertEquals("No baseline yet — log Set 1 to calibrate", result.rationale)
  }

  @Test
  fun tier1EvaluatesPowerLawAtR1WithPerSideEst1RmAndAppliesModifiers() {
    val ex = PredictionTestFixtures.exercise()
    val ver = PredictionTestFixtures.version()
    val ke = 0.10
    val calib = ExerciseCalibration(exerciseId = ex.uuid, ke = ke, sessionCount = 3, updatedAtUtc = 100L)
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 100.0, rawReactive = 1, effectiveLoadSi = 100.0),
    )

    val r1Base = engine.predictSetTargets(
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 1,
      targetReactiveMax = 1,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(1, r1Base.predictionTier)
    assertEquals(100.0, r1Base.predictedAnchor!!, 1e-6)
    assertEquals(50.0, r1Base.estimated1RmSi!!, 1e-6)
    assertEquals(1, r1Base.predictedReactive)
    assertFalse(r1Base.isReactiveInfinity)

    val fatigue = PredictionMath.computeIntraSessionFatigue(4.0)
    assertEquals(0.90, fatigue, 1e-9)
    val expectedTotalSi = 100.0 * 1.065 * 0.90 * 0.90 * 5.0.pow(-ke)
    val expectedRounded = PredictionMath.roundToIncrement(expectedTotalSi, 2.5)

    val modified = engine.predictSetTargets(
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = mapOf(MajorMuscleGroup.CHEST to 0.0),
      intraSessionFatigue = fatigue,
      effortSlider = EffortLevelSpec.MAX,
      deloadActive = true,
      targetReactiveMin = 5,
      targetReactiveMax = 5,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(expectedRounded, modified.predictedAnchor!!, 1e-6)
    // Discrete 2.5 kg rounding drops 73.44 kg -> 72.5 kg; residual-rep solver computes ~5.69 -> 6 reps
    // (75.0 kg yields 4 reps < targetReactiveMin = 5, so promotion does not trigger).
    assertEquals(6, modified.predictedReactive)
  }

  @Test
  fun tier2UsesSinglePrimaryMuscleAndFallsBackToTier0OnIncompatibleUnitClass() {
    val deadlift = PredictionTestFixtures.exercise(id = "ex-dl", name = "Romanian Deadlift")
    val dlVersion = PredictionTestFixtures.version(
      exerciseId = "ex-dl",
      majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.LEGS to 0.5),
    )
    val scales = listOf(
      ExerciseMuscleScale("ex-dl", "", MajorMuscleGroup.BACK, sem = 1.1, updatedAtUtc = 1L),
    )
    val msis = listOf(
      MuscleStrengthIndex(MajorMuscleGroup.LEGS, AnchorUnitClass.MASS_KG, msi = 160.0, updatedAtUtc = 1L),
      MuscleStrengthIndex(MajorMuscleGroup.BACK, AnchorUnitClass.MASS_KG, msi = 120.0, updatedAtUtc = 1L),
    )

    val tier2 = engine.predictSetTargets(
      exercise = deadlift,
      activeVersion = dlVersion,
      pinnedTupleKey = "",
      history = emptyList(),
      exerciseCalibration = ExerciseCalibration("ex-dl", "", ke = 0.08, sessionCount = 1, updatedAtUtc = 1L),
      muscleScales = scales,
      muscleStrengthIndices = msis,
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 0.90,
      effortSlider = EffortLevelSpec.NEUTRAL,
      deloadActive = false,
      targetReactiveMin = 1,
      targetReactiveMax = 1,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(2, tier2.predictionTier)
    assertEquals(132.0, tier2.estimated1RmSi!!, 1e-6)
    assertEquals(PredictionMath.roundToIncrement(132.0 * 2.0 * 0.90, 2.5), tier2.predictedAnchor!!, 1e-6)

    val psiVersion = PredictionTestFixtures.version(
      exerciseId = "ex-dl",
      majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0),
      anchorDimension = AnchorDimension.PRESSURE,
      anchorUnitClass = AnchorUnitClass.PRESSURE_PSI,
    )
    val fallback = engine.predictSetTargets(
      exercise = deadlift,
      activeVersion = psiVersion,
      pinnedTupleKey = "",
      history = emptyList(),
      exerciseCalibration = null,
      muscleScales = scales,
      muscleStrengthIndices = msis,
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(0, fallback.predictionTier)
    assertNull(fallback.predictedAnchor)
  }

  @Test
  fun layoff14dRampHelperScalesLinearlyFrom85PctTo100Pct() {
    assertEquals(0.85, PredictionMath.computeLayoffRampScale(1), 1e-9)
    assertEquals(0.85 + 0.15 * 6.0 / 13.0, PredictionMath.computeLayoffRampScale(7), 1e-9)
    assertEquals(1.0, PredictionMath.computeLayoffRampScale(14), 1e-9)
    assertEquals(1.0, PredictionMath.computeLayoffRampScale(15), 1e-9)
    assertEquals(1.0, PredictionMath.computeLayoffRampScale(0), 1e-9)
  }

  @Test
  fun discreteIncrementSolverDifferentiatesEffortTicksPromotesAndUnloads() {
    val dbEx = PredictionTestFixtures.exercise(
      id = "ex-db-curl",
      name = "Dumbbell Curl",
      equipment = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
    )
    val dbVer = PredictionTestFixtures.version(exerciseId = "ex-db-curl")
    val dbStation = StationSnapshot(
      pulleyRatio = 1.0,
      implementCount = 2,
      loadMode = LoadMode.SYMMETRIC_PER_SIDE,
      incrementStep = 5.0,
      inputUnit = InputUnit.LB,
    )
    val calib = ExerciseCalibration(dbEx.uuid, "", ke = 0.075, sessionCount = 3, updatedAtUtc = 1L)

    // 5 lb x 8 across +1.5%, +3.0%, +5.0%, +6.5% stays at 5 lb and yields strictly increasing reps
    val lightHistory = listOf(
      PredictionTestFixtures.commitSet(
        rawAnchor = 5.0,
        rawReactive = 8,
        effectiveLoadSi = SiConversions.lbToKg(10.0),
        station = dbStation,
      ),
    )
    val repsByTick = (3..6).map { tick ->
      val pred = engine.predictSetTargets(
        exercise = dbEx,
        activeVersion = dbVer,
        pinnedTupleKey = "",
        history = lightHistory,
        exerciseCalibration = calib,
        muscleScales = emptyList(),
        muscleStrengthIndices = emptyList(),
        muscleFreshness = emptyMap(),
        intraSessionFatigue = 1.0,
        effortSlider = tick,
        deloadActive = false,
        targetReactiveMin = 8,
        targetReactiveMax = 12,
        stationSnapshot = dbStation,
      )
      assertEquals(5.0, pred.predictedAnchor!!, 1e-6)
      pred.predictedReactive!!
    }
    assertTrue(repsByTick.zipWithNext().all { (a, b) -> b > a })

    // 60 lb x 11 at To Failure (+6.5%) exceeds maxR=12 at 60 lb -> promotes to 65 lb x lower reps in 8..12
    val ceilingHistory = listOf(
      PredictionTestFixtures.commitSet(
        rawAnchor = 60.0,
        rawReactive = 11,
        effectiveLoadSi = SiConversions.lbToKg(120.0),
        station = dbStation,
      ),
    )
    val promoted = engine.predictSetTargets(
      exercise = dbEx,
      activeVersion = dbVer,
      pinnedTupleKey = "",
      history = ceilingHistory,
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.MAX,
      deloadActive = false,
      targetReactiveMin = 8,
      targetReactiveMax = 12,
      stationSnapshot = dbStation,
    )
    assertEquals(65.0, promoted.predictedAnchor!!, 1e-6)
    assertTrue(promoted.predictedReactive!! in 8..12)

    // Recovery (-10%) on a coarse 25 lb step drops reps below targetReactiveMin=8 instead of clamping up
    val coarseStation = dbStation.copy(incrementStep = 25.0)
    val recoveryHistory = listOf(
      PredictionTestFixtures.commitSet(
        rawAnchor = 50.0,
        rawReactive = 8,
        effectiveLoadSi = SiConversions.lbToKg(100.0),
        station = coarseStation,
      ),
    )
    val recovery = engine.predictSetTargets(
      exercise = dbEx,
      activeVersion = dbVer,
      pinnedTupleKey = "",
      history = recoveryHistory,
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      deloadActive = false,
      targetReactiveMin = 8,
      targetReactiveMax = 12,
      stationSnapshot = coarseStation,
    )
    assertEquals(50.0, recovery.predictedAnchor!!, 1e-6)
    assertTrue(recovery.predictedReactive!! < 8)
  }

  @Test
  fun discreteIncrementSolverPromotesAndUnloadsIntoTight4To8RepBand() {
    val dbEx = PredictionTestFixtures.exercise(
      id = "ex-db-press", name = "Dumbbell Press", equipment = EquipmentType.DUMBBELL, defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
    )
    val dbVer = PredictionTestFixtures.version(exerciseId = "ex-db-press")
    val dbStation = StationSnapshot(
      pulleyRatio = 1.0, implementCount = 2, loadMode = LoadMode.SYMMETRIC_PER_SIDE, incrementStep = 5.0, inputUnit = InputUnit.LB,
    )
    val calib = ExerciseCalibration(dbEx.uuid, "", ke = 0.075, sessionCount = 3, updatedAtUtc = 1L)

    // 60 lb x 8 at +3.0% promotes +5 lb to 65 lb and lands reps inside 4..8
    val promoteHistory = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 60.0, rawReactive = 8, effectiveLoadSi = SiConversions.lbToKg(120.0), station = dbStation),
    )
    val promoted = engine.predictSetTargets(
      exercise = dbEx, activeVersion = dbVer, pinnedTupleKey = "", history = promoteHistory,
      exerciseCalibration = calib, muscleScales = emptyList(), muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(), intraSessionFatigue = 1.0, effortSlider = 4, deloadActive = false,
      targetReactiveMin = 4, targetReactiveMax = 8, stationSnapshot = dbStation,
    )
    assertEquals(65.0, promoted.predictedAnchor!!, 1e-6)
    assertTrue(promoted.predictedReactive!! in 4..8)

    // 50 lb x 5 on 4..8 at Recovery (-10%) unloads to 45 lb and lands reps inside 4..8
    val unloadHistory = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 50.0, rawReactive = 5, effectiveLoadSi = SiConversions.lbToKg(100.0), station = dbStation),
    )
    val unloaded = engine.predictSetTargets(
      exercise = dbEx, activeVersion = dbVer, pinnedTupleKey = "", history = unloadHistory,
      exerciseCalibration = calib, muscleScales = emptyList(), muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(), intraSessionFatigue = 1.0, effortSlider = 0, deloadActive = false,
      targetReactiveMin = 4, targetReactiveMax = 8, stationSnapshot = dbStation,
    )
    assertEquals(45.0, unloaded.predictedAnchor!!, 1e-6)
    assertTrue(unloaded.predictedReactive!! in 4..8)
  }
}
