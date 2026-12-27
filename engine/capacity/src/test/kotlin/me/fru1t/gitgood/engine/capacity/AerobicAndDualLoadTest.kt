package me.fru1t.gitgood.engine.capacity

import kotlin.math.ln
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.StationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AerobicAndDualLoadTest {

  private val engine = CapacityEngineImpl()

  @Test
  fun aerobicCurveCoversP06ThroughP10AndP05WithSmoothLogTaperAboveSixtyMinutes() {
    val p06 = CapacityTestFixtures.version("ex-p06", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P06)
    val p07 = CapacityTestFixtures.version("ex-p07", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P07)
    val p08 = CapacityTestFixtures.version("ex-p08", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P08)
    val p09 = CapacityTestFixtures.version("ex-p09", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P09)
    val p10 = CapacityTestFixtures.version("ex-p10", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P10)
    val p05 = CapacityTestFixtures.version(
      exerciseId = "ex-p05",
      majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.CARDIO to mapOf(
          MuscleSubRegion.ZONE_2 to 0.40,
          MuscleSubRegion.ZONE_3_4 to 0.45,
          MuscleSubRegion.ZONE_5 to 0.15,
        ),
      ),
      measurementProfile = MeasurementProfile.P05,
    )

    // Explicit targetZone rates below 60 min: Z2=3.0, Z3_4=2.4, Z5=2.0
    assertEquals(
      4.0,
      engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 3.0, rawReactive = 720, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_2), p06, CalibrationSnapshot(), 2.0),
      1e-9,
    )
    assertEquals(
      5.0,
      engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 8.0, rawReactive = 720, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_3_4), p07, CalibrationSnapshot(), 2.0),
      1e-9,
    )
    assertEquals(
      6.0,
      engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 4.0, rawReactive = 720, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_5), p09, CalibrationSnapshot(), 2.0),
      1e-9,
    )

    // P08 Speed x Distance: 5000m @ 5 m/s = 1000s = 16.6667 min -> Z2 = 16.6667 / 3.0
    assertEquals(
      (1000.0 / 60.0) / 3.0,
      engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 5.0, rawReactive = 5000, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_2), p08, CalibrationSnapshot(), 2.0),
      1e-9,
    )

    // P10 Distance x Duration: 15 min (900s) @ Z2 = 5.0 set-eq
    assertEquals(
      5.0,
      engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 3000.0, rawReactive = 900, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_2), p10, CalibrationSnapshot(), 2.0),
      1e-9,
    )

    // P05 Duration x Cycles: 3 cycles * 120s/cycle = 6 min; unset targetZone uses family shares {0.40, 0.45, 0.15}
    val expectedP05 = 6.0 * (0.40 / 3.0 + 0.45 / 2.4 + 0.15 / 2.0)
    assertEquals(
      expectedP05,
      engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 120.0, rawReactive = 3, effectiveLoadSi = 0.0, targetZone = null), p05, CalibrationSnapshot(), 2.0),
      1e-9,
    )

    // Boundary at 60 min & smooth 60 + 20 * ln(1 + (min - 60) / 20) taper at 90m and 180m
    val at60 = engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 3.0, rawReactive = 3600, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_2), p06, CalibrationSnapshot(), 2.0)
    val at90 = engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 3.0, rawReactive = 5400, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_2), p06, CalibrationSnapshot(), 2.0)
    val at180 = engine.computeSetStimulus(CapacityTestFixtures.set(rawAnchor = 3.0, rawReactive = 10800, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_2), p06, CalibrationSnapshot(), 2.0)

    assertEquals(20.0, at60, 1e-9)
    val eff90 = 60.0 + 20.0 * ln(1.0 + 30.0 / 20.0)
    val eff180 = 60.0 + 20.0 * ln(1.0 + 120.0 / 20.0)
    assertEquals(eff90 / 3.0, at90, 1e-9)
    assertEquals(eff180 / 3.0, at180, 1e-9)
    assertTrue(at60 < at90 && at90 < at180)
    assertTrue(at90 < 90.0 / 3.0 && at180 < 180.0 / 3.0)
  }

  @Test
  fun cardioDistanceDerivationSupportsP06P08P09AndP10() {
    val p08 = CapacityTestFixtures.version("ex-p08", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P08)
    val p09 = CapacityTestFixtures.version("ex-p09", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P09)
    val p10 = CapacityTestFixtures.version("ex-p10", majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0), measurementProfile = MeasurementProfile.P10)

    val loads = engine.computeSessionLoads(
      segment = CapacityTestFixtures.segment(),
      exercises = listOf(
        SessionExerciseLoadInput(CapacityTestFixtures.exercise("e8", "ex-p08", p08.id), p08, listOf(CapacityTestFixtures.set("s8", p08.id, rawAnchor = 4.0, rawReactive = 5000, effectiveLoadSi = 0.0))),
        SessionExerciseLoadInput(CapacityTestFixtures.exercise("e9", "ex-p09", p09.id), p09, listOf(CapacityTestFixtures.set("s9", p09.id, rawAnchor = 2.5, rawReactive = 600, effectiveLoadSi = 0.0))),
        SessionExerciseLoadInput(CapacityTestFixtures.exercise("e10", "ex-p10", p10.id), p10, listOf(CapacityTestFixtures.set("s10", p10.id, rawAnchor = 1200.0, rawReactive = 600, effectiveLoadSi = 0.0))),
      ),
      preFinalizationCalib = CalibrationSnapshot(),
    )
    assertEquals(5000.0 + (2.5 * 600.0) + 1200.0, loads.cardioDistanceSi, 1e-9)
  }

  @Test
  fun dualEffectiveLoadUsesTotalForTonnageAndPerSideForRhoCalibration() {
    val calib = CalibrationSnapshot(
      muscleScales = listOf(
        ExerciseMuscleScale("ex-bi", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 1L),
        ExerciseMuscleScale("ex-sym", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 1L),
        ExerciseMuscleScale("ex-uni", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 1L),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, msi = 100.0, updatedAtUtc = 1L),
      ),
    )

    // 160 kg total bilateral == 80 kg x 2 DB symmetric -> both have perSide = 80 kg (rho = 0.80 -> 1.0 stimulus)
    val biVer = CapacityTestFixtures.version("ex-bi", "v-bi", majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0))
    val symVer = CapacityTestFixtures.version("ex-sym", "v-sym", majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0))
    val uniVer = CapacityTestFixtures.version("ex-uni", "v-uni", majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0))

    val biSet = CapacityTestFixtures.set(
      rawAnchor = 160.0,
      rawReactive = 8,
      stationSnapshot = StationSnapshot(implementCount = 1, loadMode = LoadMode.COMBINED_BILATERAL),
      effectiveLoadSi = 160.0,
      perSideEffectiveLoadSi = 80.0,
    )
    val symSet = CapacityTestFixtures.set(
      rawAnchor = 80.0,
      rawReactive = 8,
      stationSnapshot = StationSnapshot(implementCount = 2, loadMode = LoadMode.SYMMETRIC_PER_SIDE),
      effectiveLoadSi = 160.0,
      perSideEffectiveLoadSi = 80.0,
    )
    val uniSet = CapacityTestFixtures.set(
      rawAnchor = 80.0,
      rawReactive = 8,
      stationSnapshot = StationSnapshot(implementCount = 1, loadMode = LoadMode.INDEPENDENT_PER_SIDE),
      effectiveLoadSi = 80.0,
      perSideEffectiveLoadSi = 80.0,
    )

    assertEquals(1.0, engine.computeSetStimulus(biSet, biVer, calib, 2.0), 1e-9)
    assertEquals(1.0, engine.computeSetStimulus(symSet, symVer, calib, 2.0), 1e-9)
    assertEquals(1.0, engine.computeSetStimulus(uniSet, uniVer, calib, 2.0), 1e-9)

    val biLoads = engine.computeSessionLoads(CapacityTestFixtures.segment(), listOf(SessionExerciseLoadInput(CapacityTestFixtures.exercise(exerciseId = "ex-bi", versionId = "v-bi"), biVer, listOf(biSet))), calib)
    val uniLoads = engine.computeSessionLoads(CapacityTestFixtures.segment(), listOf(SessionExerciseLoadInput(CapacityTestFixtures.exercise(exerciseId = "ex-uni", versionId = "v-uni"), uniVer, listOf(uniSet))), calib)
    assertEquals(1280.0, biLoads.effectiveTonnageSi, 1e-9)
    assertEquals(640.0, uniLoads.effectiveTonnageSi, 1e-9)
  }
}