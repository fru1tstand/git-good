package me.fru1t.gitgood.engine.calibration

import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.NOW_UTC
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeExercise
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeInput
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeSet
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationConvergenceAndMultiPrimaryTest {
  private val engine = CalibrationEngineImpl()

  @Test
  fun updateCalibration_coldStartMultiExercise_initializesMsiAndSecondaryExerciseScale() {
    val bench = makeExercise("ex-bench", "Bench Press")
    val benchVer = makeVersion("ex-bench", primaryMuscles = setOf(MajorMuscleGroup.CHEST))
    val fly = makeExercise("ex-fly", "Cable Fly")
    val flyVer = makeVersion("ex-fly", primaryMuscles = setOf(MajorMuscleGroup.CHEST))

    // Bench: 100 kg x 1 @ 0 RIR -> A1 = 100.0 -> cold MSI = 100.0, s_bench = 1.0
    // Fly: 40 kg x 1 @ 0 RIR -> A1 = 40.0 -> s_fly = 40.0 / 100.0 = 0.40
    val inputs = listOf(
      makeInput(
        set = makeSet("s1", effectiveLoadSi = 100.0, rawReactive = 1, attributes = SetAttributes(failure = true)),
        exercise = bench,
        version = benchVer,
      ),
      makeInput(
        set = makeSet("s2", effectiveLoadSi = 40.0, rawReactive = 1, attributes = SetAttributes(failure = true)),
        exercise = fly,
        version = flyVer,
      ),
    )

    val result = engine.updateCalibration(
      workingSets = inputs,
      sentiment = WorkoutSentiment.NEUTRAL,
      priorState = CalibrationSnapshot(),
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )

    val chestMsi = result.updatedSnapshot.muscleStrengthIndices.single()
    assertEquals(MajorMuscleGroup.CHEST, chestMsi.muscleId)
    assertEquals("ex-bench", chestMsi.referenceExerciseId)
    assertEquals(100.0, chestMsi.msi, 1e-9)

    val benchScale = result.updatedSnapshot.muscleScales.first { it.exerciseId == "ex-bench" }
    val flyScale = result.updatedSnapshot.muscleScales.first { it.exerciseId == "ex-fly" }
    assertEquals(1.0, benchScale.sem, 1e-9)
    assertEquals(0.40, flyScale.sem, 1e-9)
  }

  @Test
  fun updateCalibration_multiPrimaryExercise_updatesAllPrimaryMuscleScales() {
    val deadlift = makeExercise("ex-dl", "Deadlift")
    val deadliftVer = makeVersion(
      "ex-dl",
      primaryMuscles = setOf(MajorMuscleGroup.BACK, MajorMuscleGroup.LEGS),
    )
    val prior = CalibrationSnapshot(
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.BACK, AnchorUnitClass.MASS_KG, "ex-row", msi = 100.0, updatedAtUtc = 100L),
        MuscleStrengthIndex(MajorMuscleGroup.LEGS, AnchorUnitClass.MASS_KG, "ex-squat", msi = 160.0, updatedAtUtc = 100L),
      ),
    )

    // 160 kg x 1 @ 0 RIR -> A1 = 160.0 -> s_{dl,BACK} = 1.60, s_{dl,LEGS} = 1.00
    val inputs = listOf(
      makeInput(
        set = makeSet("s1", effectiveLoadSi = 160.0, rawReactive = 1, attributes = SetAttributes(failure = true)),
        exercise = deadlift,
        version = deadliftVer,
      ),
    )

    val result = engine.updateCalibration(inputs, null, prior, emptyList(), NOW_UTC)
    val scalesByMuscle = result.updatedSnapshot.muscleScales.associateBy { it.muscleId }
    assertEquals(1.60, scalesByMuscle.getValue(MajorMuscleGroup.BACK).sem, 1e-9)
    assertEquals(1.00, scalesByMuscle.getValue(MajorMuscleGroup.LEGS).sem, 1e-9)
  }

  @Test
  fun updateCalibration_enforcesDownwardClampsAndConvergesViaEma() {
    val ex = makeExercise("ex-row", "Barbell Row")
    val ver = makeVersion("ex-row", primaryMuscles = setOf(MajorMuscleGroup.BACK))
    val msi = MuscleStrengthIndex(MajorMuscleGroup.BACK, AnchorUnitClass.MASS_KG, "ex-pulldown", msi = 100.0, updatedAtUtc = 100L)

    // Tiny load: 10 kg x 1 @ 0 RIR -> observed s = 0.10; prior s = 1.00; EMA = 0.82 (-18%)
    val lowInput = listOf(
      makeInput(
        set = makeSet("s-low", effectiveLoadSi = 10.0, rawReactive = 1, attributes = SetAttributes(failure = true)),
        exercise = ex,
        version = ver,
      ),
    )

    val session3 = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-row", "", ke = 0.18, sessionCount = 2, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-row", "", MajorMuscleGroup.BACK, sem = 1.0, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(msi),
    )
    val clampedDown15 = engine.updateCalibration(lowInput, null, session3, emptyList(), NOW_UTC)
      .updatedSnapshot.muscleScales.single().sem
    assertEquals(0.85, clampedDown15, 1e-9)

    val session7 = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-row", "", ke = 0.18, sessionCount = 6, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-row", "", MajorMuscleGroup.BACK, sem = 1.0, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(msi),
    )
    val clampedDown5 = engine.updateCalibration(lowInput, null, session7, emptyList(), NOW_UTC)
      .updatedSnapshot.muscleScales.single().sem
    assertEquals(0.95, clampedDown5, 1e-9)

    // EMA convergence over 25 sessions toward true s = 1.20 (80 kg x 5 @ 2 RIR -> 120 kg)
    var snapshot = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-row", "", ke = 0.18, sessionCount = 0, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-row", "", MajorMuscleGroup.BACK, sem = 0.80, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(msi),
    )
    val steadyLoad = 120.0 * (5.0 + 2.0).pow(-0.18)
    val steadyInput = listOf(
      makeInput(makeSet("s-steady", effectiveLoadSi = steadyLoad, rawReactive = 5), ex, ver, inferredRir = 2.0),
    )
    repeat(25) { step ->
      snapshot = engine.updateCalibration(steadyInput, null, snapshot, emptyList(), NOW_UTC + step).updatedSnapshot
    }
    val convergedSem = snapshot.muscleScales.single().sem
    assertTrue("Expected convergence near 1.20, got $convergedSem", kotlin.math.abs(convergedSem - 1.20) < 0.01)
  }
}
