package me.fru1t.gitgood.engine.calibration

import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.NOW_UTC
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeExercise
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeInput
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeSet
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeVersion
import org.junit.Assert.assertEquals
import org.junit.Test

class CalibrationNonRepAndPsiTest {
  private val engine = CalibrationEngineImpl()

  @Test
  fun updateCalibration_calibratesPsiHoldsCarriesAndCardioWithoutSilentDrops() {
    val psiEx = makeExercise("ex-psi", "Pneumatic Chest Fly")
    val psiVer = makeVersion("ex-psi", primaryMuscles = setOf(MajorMuscleGroup.CHEST), profile = MeasurementProfile.P04)
    val psiRes = engine.updateCalibration(
      workingSets = listOf(
        makeInput(
          set = makeSet(
            id = "s-psi",
            effectiveLoadSi = 0.0,
            rawAnchor = 45.0,
            rawReactive = 1,
            attributes = SetAttributes(failure = true),
          ),
          exercise = psiEx,
          version = psiVer,
        ),
      ),
      sentiment = null,
      priorState = CalibrationSnapshot(),
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )
    val psiMsi = psiRes.updatedSnapshot.muscleStrengthIndices.single()
    assertEquals(AnchorUnitClass.PRESSURE_PSI, psiMsi.anchorUnitClass)
    assertEquals(45.0, psiMsi.msi, 1e-9)

    val plankEx = makeExercise("ex-plank", "Plank", loadMode = LoadMode.WHOLE_BODY)
    val plankVer = makeVersion("ex-plank", primaryMuscles = setOf(MajorMuscleGroup.CORE), profile = MeasurementProfile.P02)
    val holdRes = engine.updateCalibration(
      workingSets = listOf(
        makeInput(
          set = makeSet(
            id = "s-hold-ok",
            effectiveLoadSi = 50.0,
            rawReactive = 45,
            loadMode = LoadMode.WHOLE_BODY,
          ),
          exercise = plankEx,
          version = plankVer,
        ),
        makeInput(
          set = makeSet(
            id = "s-hold-over",
            sequenceIndex = 1,
            effectiveLoadSi = 500.0,
            rawReactive = 310,
            loadMode = LoadMode.WHOLE_BODY,
          ),
          exercise = plankEx,
          version = plankVer,
        ),
      ),
      sentiment = null,
      priorState = CalibrationSnapshot(),
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )
    val coreMsi = holdRes.updatedSnapshot.muscleStrengthIndices.single()
    assertEquals(MajorMuscleGroup.CORE, coreMsi.muscleId)
    assertEquals(50.0 * 6.5.pow(0.18), coreMsi.msi, 1e-6)

    val carryEx = makeExercise("ex-carry", "Farmer's Carry", loadMode = LoadMode.SYMMETRIC_PER_SIDE)
    val carryVer = makeVersion("ex-carry", primaryMuscles = setOf(MajorMuscleGroup.FOREARMS), profile = MeasurementProfile.P03)
    val carryRes = engine.updateCalibration(
      workingSets = listOf(
        makeInput(
          set = makeSet(
            id = "s-carry",
            effectiveLoadSi = 80.0,
            rawAnchor = 40.0,
            rawReactive = 40,
            loadMode = LoadMode.SYMMETRIC_PER_SIDE,
          ),
          exercise = carryEx,
          version = carryVer,
        ),
      ),
      sentiment = null,
      priorState = CalibrationSnapshot(),
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )
    val forearmMsi = carryRes.updatedSnapshot.muscleStrengthIndices.single()
    assertEquals(MajorMuscleGroup.FOREARMS, forearmMsi.muscleId)
    assertEquals(40.0 * 6.0.pow(0.18), forearmMsi.msi, 1e-6)

    val runEx = makeExercise("ex-run", "Outdoor Run", loadMode = LoadMode.WHOLE_BODY)
    val runVer = makeVersion("ex-run", primaryMuscles = setOf(MajorMuscleGroup.CARDIO), profile = MeasurementProfile.P06)
    val runRes = engine.updateCalibration(
      workingSets = listOf(
        makeInput(
          set = makeSet(
            id = "s-run",
            effectiveLoadSi = 0.0,
            rawAnchor = 3.2,
            rawReactive = 1800,
            loadMode = LoadMode.WHOLE_BODY,
          ),
          exercise = runEx,
          version = runVer,
        ),
      ),
      sentiment = null,
      priorState = CalibrationSnapshot(),
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )
    val cardioMsi = runRes.updatedSnapshot.muscleStrengthIndices.single()
    assertEquals(AnchorUnitClass.SPEED_MPS, cardioMsi.anchorUnitClass)
    assertEquals(3.2, cardioMsi.msi, 1e-9)
  }
}
