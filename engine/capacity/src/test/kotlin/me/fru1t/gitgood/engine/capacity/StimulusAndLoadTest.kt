package me.fru1t.gitgood.engine.capacity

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
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StimulusAndLoadTest {

  private val engine = CapacityEngineImpl()

  @Test
  fun referenceWorkingSetEvaluatesToExactlyOneStimulusUnit() {
    val version = CapacityTestFixtures.version()
    // Bilateral bench: 160 kg total = 80 kg/side vs per-side MSI = 100 kg -> rho = 0.80
    val calib = CapacityTestFixtures.calib(msi = 100.0, sem = 1.0)
    val set = CapacityTestFixtures.set(rawAnchor = 160.0, rawReactive = 8)

    val calibratedStimulus = engine.computeSetStimulus(
      set = set,
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    assertEquals(1.0, calibratedStimulus, 1e-9)

    val tier0Stimulus = engine.computeSetStimulus(
      set = set,
      version = version,
      preFinalizationCalib = CalibrationSnapshot(),
      effectiveRir = 2.0,
    )
    assertEquals(1.0, tier0Stimulus, 1e-9)
  }

  @Test
  fun setStimulusRespectsWarmupZeroRepClampingFailureAndUnilateralMean() {
    val version = CapacityTestFixtures.version()
    val calib = CapacityTestFixtures.calib(msi = 100.0, sem = 1.0)

    val warmup = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(attributes = SetAttributes(warmup = true)),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    assertEquals(0.0, warmup, 1e-12)

    val zeroRep = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawReactive = 0),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    assertEquals(0.0, zeroRep, 1e-12)

    val oneRep = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 200.0, rawReactive = 1),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 0.0,
    )
    assertTrue(oneRep > 0.0 && oneRep.isFinite())

    val thirtyReps = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 160.0, rawReactive = 30),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    val fiftyReps = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 160.0, rawReactive = 50),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    assertEquals(thirtyReps, fiftyReps, 1e-12)

    val failureSet = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 160.0, rawReactive = 8, attributes = SetAttributes(failure = true)),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 4.0,
    )
    val explicitZeroRir = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 160.0, rawReactive = 8),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 0.0,
    )
    assertEquals(explicitZeroRir, failureSet, 1e-12)

    val unilateralSplit = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(
        rawAnchor = 80.0,
        rawReactive = 6,
        stationSnapshot = StationSnapshot(loadMode = LoadMode.INDEPENDENT_PER_SIDE),
        isUnilateralSplit = true,
        actualReactiveLeft = 6,
        actualReactiveRight = 10,
      ),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    assertEquals(1.0, unilateralSplit, 1e-9)
  }

  @Test
  fun durationHoldsAndDistanceCarriesNormalizeTenUnitBlocks() {
    val isoVersion = CapacityTestFixtures.version(
      exerciseId = "ex-plank",
      majorWeights = mapOf(MajorMuscleGroup.CORE to 1.0),
      measurementProfile = MeasurementProfile.P02,
    )
    val isoStimulus = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 80.0, rawReactive = 80),
      version = isoVersion,
      preFinalizationCalib = CalibrationSnapshot(),
      effectiveRir = 2.0,
    )
    assertEquals(1.0, isoStimulus, 1e-9)

    // P02 hold retains 300s (30 blocks) saturation cap
    val holdAt300 = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 80.0, rawReactive = 300),
      version = isoVersion,
      preFinalizationCalib = CalibrationSnapshot(),
      effectiveRir = 2.0,
    )
    val holdAt450 = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 80.0, rawReactive = 450),
      version = isoVersion,
      preFinalizationCalib = CalibrationSnapshot(),
      effectiveRir = 2.0,
    )
    assertEquals(holdAt300, holdAt450, 1e-12)

    // P03 loaded carry uses 10m blocks (40m = 4.0 blocks, 300m = 30 blocks cap)
    val carryVersion = CapacityTestFixtures.version(
      exerciseId = "ex-carry",
      majorWeights = mapOf(MajorMuscleGroup.FOREARMS to 1.0, MajorMuscleGroup.CORE to 0.25),
      measurementProfile = MeasurementProfile.P03,
    )
    val carry40m = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 40.0, rawReactive = 40),
      version = carryVersion,
      preFinalizationCalib = CalibrationSnapshot(),
      effectiveRir = 2.0,
    )
    val rep4Equivalent = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 80.0, rawReactive = 4),
      version = CapacityTestFixtures.version(majorWeights = mapOf(MajorMuscleGroup.FOREARMS to 1.0)),
      preFinalizationCalib = CalibrationSnapshot(),
      effectiveRir = 2.0,
    )
    assertEquals(rep4Equivalent, carry40m, 1e-9)
  }

  @Test
  fun computeSessionLoadsAggregatesMusclesCardioTargetZoneFamilySharesAndDistance() {
    val benchVersion = CapacityTestFixtures.version(
      exerciseId = "ex-bench",
      versionId = "ver-bench",
      majorWeights = mapOf(
        MajorMuscleGroup.CHEST to 1.0,
        MajorMuscleGroup.TRICEPS to 0.5,
      ),
      systemicCostFactor = 1.4,
    )
    val runVersion = CapacityTestFixtures.version(
      exerciseId = "ex-run",
      versionId = "ver-run",
      majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.CARDIO to mapOf(
          MuscleSubRegion.ZONE_2 to 0.70,
          MuscleSubRegion.ZONE_3_4 to 0.25,
          MuscleSubRegion.ZONE_5 to 0.05,
        ),
      ),
      measurementProfile = MeasurementProfile.P06,
      systemicCostFactor = 1.1,
    )
    val calib = CalibrationSnapshot(
      muscleScales = listOf(
        ExerciseMuscleScale("ex-bench", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 1L),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, msi = 100.0, updatedAtUtc = 1L),
      ),
    )

    val benchSets = listOf(
      CapacityTestFixtures.set(id = "w1", rawAnchor = 80.0, rawReactive = 8, attributes = SetAttributes(warmup = true)),
      CapacityTestFixtures.set(id = "s1", rawAnchor = 160.0, rawReactive = 8),
    )
    // c1: explicit ZONE_2 for 12 min (720s) -> 4.0 set-eq 100% ZONE_2, distance = 3.0 * 720 = 2160m
    // c2: unset targetZone for 10 min (600s) -> weighted shares 0.70/0.25/0.05, distance = 4.0 * 600 = 2400m
    val runSets = listOf(
      CapacityTestFixtures.set(
        id = "c1",
        rawAnchor = 3.0,
        rawReactive = 720,
        effectiveLoadSi = 0.0,
        targetZone = CardioZone.ZONE_2,
      ),
      CapacityTestFixtures.set(
        id = "c2",
        rawAnchor = 4.0,
        rawReactive = 600,
        effectiveLoadSi = 0.0,
        targetZone = null,
      ),
    )

    val result = engine.computeSessionLoads(
      segment = CapacityTestFixtures.segment(),
      exercises = listOf(
        SessionExerciseLoadInput(
          exercise = CapacityTestFixtures.exercise(id = "e1", exerciseId = "ex-bench", rirFeedback = RirFeedback.MODERATE),
          version = benchVersion,
          sets = benchSets,
        ),
        SessionExerciseLoadInput(
          exercise = CapacityTestFixtures.exercise(id = "e2", exerciseId = "ex-run", rirFeedback = RirFeedback.MODERATE),
          version = runVersion,
          sets = runSets,
        ),
      ),
      preFinalizationCalib = calib,
    )

    assertEquals(3, result.workingSetCount)
    assertEquals(1.0, result.muscleLoads.getValue(MajorMuscleGroup.CHEST), 1e-9)
    assertEquals(0.5, result.muscleLoads.getValue(MajorMuscleGroup.TRICEPS), 1e-9)
    assertEquals(1280.0, result.effectiveTonnageSi, 1e-9)
    assertEquals(4560.0, result.cardioDistanceSi, 1e-9)

    val expectedC2Stimulus = 10.0 * (0.70 / 3.0 + 0.25 / 2.4 + 0.05 / 2.0)
    val expectedCardioTotal = 4.0 + expectedC2Stimulus
    assertEquals(expectedCardioTotal, result.muscleLoads.getValue(MajorMuscleGroup.CARDIO), 1e-9)
    assertEquals(4.0 + expectedC2Stimulus * 0.70, result.subRegionLoads.getValue(MuscleSubRegion.ZONE_2), 1e-9)
    assertEquals(expectedC2Stimulus * 0.25, result.subRegionLoads.getValue(MuscleSubRegion.ZONE_3_4), 1e-9)
    assertEquals(expectedC2Stimulus * 0.05, result.subRegionLoads.getValue(MuscleSubRegion.ZONE_5), 1e-9)
    assertEquals(1.0 * 1.4 + expectedCardioTotal * 1.1, result.systemicLoad, 1e-9)
  }
}
