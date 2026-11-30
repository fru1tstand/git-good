package me.fru1t.gitgood.engine.calibration

import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.NOW_UTC
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeContender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class ReferenceAnchorTest {
  private val engine = CalibrationEngineImpl()

  @Test
  fun selectReferenceAnchor_enforcesPlusTwoHysteresisAndTieBreakers() {
    val incumbent = makeContender("ex-bench", qualifyingSessionCount = 5, totalWorkingSets = 15, isCurrentReference = true)
    val plusOneChallenger = makeContender("ex-incline", qualifyingSessionCount = 6, totalWorkingSets = 30)
    val tiedSetsChallenger = makeContender("ex-db", qualifyingSessionCount = 5, totalWorkingSets = 40)

    // +1 session is NOT enough to dethrone incumbent
    val stayIncumbent = engine.selectReferenceAnchor(
      muscleId = MajorMuscleGroup.CHEST,
      unitClass = AnchorUnitClass.MASS_KG,
      currentReferenceExerciseId = "ex-bench",
      isManualOverride = false,
      contenders13w = listOf(incumbent, plusOneChallenger, tiedSetsChallenger),
    )
    assertEquals("ex-bench", stayIncumbent?.exerciseId)

    // +2 sessions dethrones incumbent
    val plusTwoChallenger = makeContender("ex-incline", qualifyingSessionCount = 7, totalWorkingSets = 21)
    val switched = engine.selectReferenceAnchor(
      muscleId = MajorMuscleGroup.CHEST,
      unitClass = AnchorUnitClass.MASS_KG,
      currentReferenceExerciseId = "ex-bench",
      isManualOverride = false,
      contenders13w = listOf(incumbent, plusTwoChallenger),
    )
    assertEquals("ex-incline", switched?.exerciseId)
  }

  @Test
  fun selectReferenceAnchor_coldStart_breaksTiesBySessionsThenWorkingSets() {
    val a = makeContender("ex-a", qualifyingSessionCount = 4, totalWorkingSets = 12)
    val b = makeContender("ex-b", qualifyingSessionCount = 4, totalWorkingSets = 16)
    val psi = makeContender("ex-psi", unitClass = AnchorUnitClass.PRESSURE_PSI, qualifyingSessionCount = 20)

    val selected = engine.selectReferenceAnchor(
      muscleId = MajorMuscleGroup.CHEST,
      unitClass = AnchorUnitClass.MASS_KG,
      currentReferenceExerciseId = null,
      isManualOverride = false,
      contenders13w = listOf(a, b, psi),
    )
    assertEquals("ex-b", selected?.exerciseId)
  }

  @Test
  fun selectReferenceAnchor_manualOverridePreventsSwitching() {
    val incumbent = makeContender("ex-bench", qualifyingSessionCount = 2, isCurrentReference = true)
    val dominant = makeContender("ex-incline", qualifyingSessionCount = 15)

    val selected = engine.selectReferenceAnchor(
      muscleId = MajorMuscleGroup.CHEST,
      unitClass = AnchorUnitClass.MASS_KG,
      currentReferenceExerciseId = "ex-bench",
      isManualOverride = true,
      contenders13w = listOf(incumbent, dominant),
    )
    assertEquals("ex-bench", selected?.exerciseId)
  }

  @Test
  fun rescaleForReferenceChange_preservesExactEstimated1RmInvarianceAcrossAllExercises() {
    val priorMsi = 120.0
    val priorState = CalibrationSnapshot(
      muscleScales = listOf(
        ExerciseMuscleScale("ex-bench", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 100L),
        ExerciseMuscleScale("ex-incline", "", MajorMuscleGroup.CHEST, sem = 0.80, updatedAtUtc = 100L),
        ExerciseMuscleScale("ex-fly", "", MajorMuscleGroup.CHEST, sem = 0.45, updatedAtUtc = 100L),
        ExerciseMuscleScale("ex-squat", "", MajorMuscleGroup.LEGS, sem = 1.0, updatedAtUtc = 100L),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex-bench", msi = priorMsi, updatedAtUtc = 100L),
        MuscleStrengthIndex(MajorMuscleGroup.LEGS, AnchorUnitClass.MASS_KG, "ex-squat", msi = 160.0, updatedAtUtc = 100L),
      ),
    )

    val priorA1 = priorState.muscleScales
      .filter { it.muscleId == MajorMuscleGroup.CHEST }
      .associate { it.exerciseId to (priorMsi * it.sem) }

    val rescaled = engine.rescaleForReferenceChange(
      muscleId = MajorMuscleGroup.CHEST,
      unitClass = AnchorUnitClass.MASS_KG,
      newReferenceExerciseId = "ex-incline",
      priorState = priorState,
      nowUtcMillis = NOW_UTC,
    )

    val newChestMsi = rescaled.muscleStrengthIndices
      .firstOrNull { it.muscleId == MajorMuscleGroup.CHEST && it.anchorUnitClass == AnchorUnitClass.MASS_KG }
    assertNotNull(newChestMsi)
    assertEquals("ex-incline", newChestMsi!!.referenceExerciseId)
    assertEquals(96.0, newChestMsi.msi, 1e-9)

    val newInclineScale = rescaled.muscleScales.first { it.exerciseId == "ex-incline" }
    assertEquals(1.0, newInclineScale.sem, 1e-9)

    for ((exerciseId, expectedA1) in priorA1) {
      val newScale = rescaled.muscleScales.first { it.exerciseId == exerciseId }.sem
      val newA1 = newChestMsi.msi * newScale
      assertEquals("A_{1,e} invariance failed for $exerciseId", expectedA1, newA1, 1e-9)
    }

    // Unrelated muscle remains untouched
    val legsMsi = rescaled.muscleStrengthIndices.first { it.muscleId == MajorMuscleGroup.LEGS }
    assertEquals(160.0, legsMsi.msi, 1e-9)
    assertEquals(1.0, rescaled.muscleScales.first { it.exerciseId == "ex-squat" }.sem, 1e-9)
  }
}
