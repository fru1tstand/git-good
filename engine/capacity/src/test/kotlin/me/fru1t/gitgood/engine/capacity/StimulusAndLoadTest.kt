package me.fru1t.gitgood.engine.capacity

import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StimulusAndLoadTest {

  private val engine = CapacityEngineImpl()

  @Test
  fun referenceWorkingSetEvaluatesToExactlyOneStimulusUnit() {
    val version = CapacityTestFixtures.version()
    val calib = CapacityTestFixtures.calib(msi = 100.0, sem = 1.0)
    val set = CapacityTestFixtures.set(rawAnchor = 80.0, rawReactive = 8)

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
      set = CapacityTestFixtures.set(rawAnchor = 100.0, rawReactive = 1),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 0.0,
    )
    assertTrue(oneRep > 0.0 && oneRep.isFinite())

    val thirtyReps = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawReactive = 30),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    val fiftyReps = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawReactive = 50),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 2.0,
    )
    assertEquals(thirtyReps, fiftyReps, 1e-12)

    val failureSet = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawReactive = 8, attributes = SetAttributes(failure = true)),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 4.0,
    )
    val explicitZeroRir = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawReactive = 8),
      version = version,
      preFinalizationCalib = calib,
      effectiveRir = 0.0,
    )
    assertEquals(explicitZeroRir, failureSet, 1e-12)

    val unilateralSplit = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(
        rawReactive = 6,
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
  fun durationReactiveNormalizesTenSecondBlocksAndMultiPrimaryUsesLimitingMuscle() {
    val isoVersion = CapacityTestFixtures.version(
      exerciseId = "ex-plank",
      majorWeights = mapOf(MajorMuscleGroup.CORE to 1.0),
      anchorDimension = AnchorDimension.LOAD,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val isoStimulus = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 80.0, rawReactive = 80),
      version = isoVersion,
      preFinalizationCalib = CalibrationSnapshot(),
      effectiveRir = 2.0,
    )
    assertEquals(1.0, isoStimulus, 1e-9)

    val deadliftVersion = CapacityTestFixtures.version(
      exerciseId = "ex-dl",
      majorWeights = mapOf(
        MajorMuscleGroup.LEGS to 1.0,
        MajorMuscleGroup.BACK to 1.0,
      ),
    )
    val multiCalib = CalibrationSnapshot(
      muscleScales = listOf(
        ExerciseMuscleScale("ex-dl", "", MajorMuscleGroup.LEGS, sem = 1.5, updatedAtUtc = 1L),
        ExerciseMuscleScale("ex-dl", "", MajorMuscleGroup.BACK, sem = 1.0, updatedAtUtc = 1L),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.LEGS, AnchorUnitClass.MASS_KG, msi = 120.0, updatedAtUtc = 1L),
        MuscleStrengthIndex(MajorMuscleGroup.BACK, AnchorUnitClass.MASS_KG, msi = 100.0, updatedAtUtc = 1L),
      ),
    )
    val multiStimulus = engine.computeSetStimulus(
      set = CapacityTestFixtures.set(rawAnchor = 80.0, rawReactive = 8),
      version = deadliftVersion,
      preFinalizationCalib = multiCalib,
      effectiveRir = 2.0,
    )
    assertEquals(1.0, multiStimulus, 1e-9)
  }

  @Test
  fun computeSessionLoadsAggregatesMusclesSubRegionsCardioZonesSystemicAndTonnage() {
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
      anchorDimension = AnchorDimension.SPEED,
      anchorUnitClass = AnchorUnitClass.SPEED_MPS,
      reactiveDimension = ReactiveDimension.DURATION,
      systemicCostFactor = 1.1,
    )
    val calib = CalibrationSnapshot(
      muscleScales = listOf(
        ExerciseMuscleScale("ex-bench", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 1L),
        ExerciseMuscleScale("ex-run", "", MajorMuscleGroup.CARDIO, sem = 1.0, updatedAtUtc = 1L),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, msi = 100.0, updatedAtUtc = 1L),
        MuscleStrengthIndex(MajorMuscleGroup.CARDIO, AnchorUnitClass.SPEED_MPS, msi = 5.0, updatedAtUtc = 1L),
      ),
    )

    val benchSets = listOf(
      CapacityTestFixtures.set(id = "w1", rawAnchor = 40.0, rawReactive = 8, attributes = SetAttributes(warmup = true)),
      CapacityTestFixtures.set(id = "s1", rawAnchor = 80.0, rawReactive = 8),
    )
    val runSets = listOf(
      CapacityTestFixtures.set(id = "c1", rawAnchor = 3.0, rawReactive = 80, effectiveLoadSi = 0.0)
        .copy(pinnedValues = mapOf(MetricDimension.DISTANCE_M to 240.0)),
      CapacityTestFixtures.set(id = "c2", rawAnchor = 4.0, rawReactive = 80, effectiveLoadSi = 0.0)
        .copy(pinnedValues = mapOf(MetricDimension.DISTANCE_M to 320.0)),
      CapacityTestFixtures.set(id = "c3", rawAnchor = 4.6, rawReactive = 80, effectiveLoadSi = 0.0)
        .copy(pinnedValues = mapOf(MetricDimension.DISTANCE_M to 368.0)),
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

    assertEquals(4, result.workingSetCount)
    assertEquals(1.0, result.muscleLoads.getValue(MajorMuscleGroup.CHEST), 1e-9)
    assertEquals(0.5, result.muscleLoads.getValue(MajorMuscleGroup.TRICEPS), 1e-9)
    assertEquals(640.0, result.effectiveTonnageSi, 1e-9)
    assertEquals(928.0, result.cardioDistanceSi, 1e-9)
    assertTrue(result.subRegionLoads.getValue(MuscleSubRegion.ZONE_2) > 0.0)
    assertTrue(result.subRegionLoads.getValue(MuscleSubRegion.ZONE_3_4) > 0.0)
    assertTrue(result.subRegionLoads.getValue(MuscleSubRegion.ZONE_5) > 0.0)
    val cardioSum = result.subRegionLoads.getValue(MuscleSubRegion.ZONE_2) +
      result.subRegionLoads.getValue(MuscleSubRegion.ZONE_3_4) +
      result.subRegionLoads.getValue(MuscleSubRegion.ZONE_5)
    assertEquals(result.muscleLoads.getValue(MajorMuscleGroup.CARDIO), cardioSum, 1e-9)
    assertEquals(1.0 * 1.4 + cardioSum * 1.1, result.systemicLoad, 1e-9)
  }
}
