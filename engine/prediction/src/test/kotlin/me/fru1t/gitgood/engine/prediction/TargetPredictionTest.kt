package me.fru1t.gitgood.engine.prediction

import kotlin.math.pow
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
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
      effortSlider = 5,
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
  fun tier1EvaluatesPowerLawAtR1AndAppliesEffortFatigueFreshnessAndDeload() {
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
      effortSlider = 0,
      deloadActive = false,
      targetReactiveMin = 1,
      targetReactiveMax = 1,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(1, r1Base.predictionTier)
    assertEquals(100.0, r1Base.predictedAnchor!!, 1e-6)
    assertEquals(100.0, r1Base.estimated1RmSi!!, 1e-6)
    assertEquals(1, r1Base.predictedReactive)
    assertFalse(r1Base.isReactiveInfinity)

    val fatigue = PredictionMath.computeIntraSessionFatigue(4.0)
    assertEquals(0.90, fatigue, 1e-9)
    val expectedSi = 100.0 * 1.04 * 0.90 * 0.90 * 5.0.pow(-ke)
    val expectedRounded = PredictionMath.roundToIncrement(expectedSi, 2.5)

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
      effortSlider = 10,
      deloadActive = true,
      targetReactiveMin = 5,
      targetReactiveMax = 5,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(expectedRounded, modified.predictedAnchor!!, 1e-6)
    assertEquals(5, modified.predictedReactive)
  }

  @Test
  fun tier1ConvertsCanonicalSiToStationLbAndRoundsToIncrementStep() {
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
      effortSlider = 0,
      deloadActive = false,
      targetReactiveMin = 1,
      targetReactiveMax = 1,
      stationSnapshot = PredictionTestFixtures.lbStation,
    )

    assertEquals(220.0, lbResult.predictedAnchor!!, 1e-6)
  }

  @Test
  fun tier2UsesLimitingPrimaryMuscleAndFallsBackToTier0OnIncompatibleUnitClass() {
    val deadlift = PredictionTestFixtures.exercise(id = "ex-dl", name = "Deadlift")
    val dlVersion = PredictionTestFixtures.version(
      exerciseId = "ex-dl",
      majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0, MajorMuscleGroup.BACK to 1.0),
    )
    val scales = listOf(
      ExerciseMuscleScale("ex-dl", "", MajorMuscleGroup.LEGS, sem = 1.0, updatedAtUtc = 1L),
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
      effortSlider = 0,
      deloadActive = false,
      targetReactiveMin = 1,
      targetReactiveMax = 1,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(2, tier2.predictionTier)
    assertEquals(132.0, tier2.estimated1RmSi!!, 1e-6)
    assertEquals(PredictionMath.roundToIncrement(132.0 * 0.90, 2.5), tier2.predictedAnchor!!, 1e-6)

    val psiVersion = PredictionTestFixtures.version(
      exerciseId = "ex-dl",
      majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0),
      anchorDimension = AnchorDimension.RESISTANCE_PSI,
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
      effortSlider = 5,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(0, fallback.predictionTier)
    assertNull(fallback.predictedAnchor)
  }

  @Test
  fun reactiveOver30SetsInfinityFlagOnTargetPrediction() {
    val pullup = PredictionTestFixtures.exercise(id = "ex-pu", name = "Pullup", isBodyweightRelative = true)
    val ver = PredictionTestFixtures.version(exerciseId = "ex-pu", majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0))
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 120.0, rawReactive = 1, effectiveLoadSi = 200.0),
    )

    val bwFloorResult = engine.predictSetTargets(
      exercise = pullup,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      exerciseCalibration = ExerciseCalibration("ex-pu", "", ke = 0.10, sessionCount = 5, updatedAtUtc = 1L),
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      deloadActive = false,
      targetReactiveMin = 25,
      targetReactiveMax = 30,
      stationSnapshot = PredictionTestFixtures.kgStation,
      bwEffKg = 150.0,
    )
    assertEquals(0.0, bwFloorResult.predictedAnchor!!, 1e-6)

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
      effortSlider = 0,
      deloadActive = false,
      targetReactiveMin = 35,
      targetReactiveMax = 40,
      stationSnapshot = PredictionTestFixtures.kgStation,
      bwEffKg = 80.0,
    )
    assertEquals(30, over30Target.predictedReactive)
    assertTrue(over30Target.isReactiveInfinity)
  }

  @Test
  fun layoff14dRampHelperScalesLinearlyFrom85PctTo100Pct() {
    assertEquals(0.85, PredictionMath.computeLayoffRampScale(1), 1e-9)
    assertEquals(0.85 + 0.15 * 6.0 / 13.0, PredictionMath.computeLayoffRampScale(7), 1e-9)
    assertEquals(1.0, PredictionMath.computeLayoffRampScale(14), 1e-9)
    assertEquals(1.0, PredictionMath.computeLayoffRampScale(15), 1e-9)
    assertEquals(1.0, PredictionMath.computeLayoffRampScale(0), 1e-9)
  }
}
