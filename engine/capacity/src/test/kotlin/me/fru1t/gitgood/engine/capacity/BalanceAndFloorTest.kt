package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.SubRegionSetInput
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SubRegionWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BalanceAndFloorTest {

  private val engine = CapacityEngineImpl()
  private val asOf: LocalDate = LocalDate.of(2026, 5, 15)

  @Test
  fun computeNonagonNormalizesCapsClampsAtTwoAndComputesStructuralRatios() {
    val zeroResult = engine.computeNonagon(
      capacities = emptyMap(),
      targetShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
    assertEquals(9, zeroResult.vertices.size)
    assertTrue(zeroResult.vertices.all { it.nonagonNormalizedScore == 0.0 && !it.activeThresholdMet })
    assertNull(zeroResult.pushPullRatio)
    assertNull(zeroResult.posteriorQuadsRatio)

    val capacities = mapOf(
      MajorMuscleGroup.LEGS to 18.0,
      MajorMuscleGroup.BACK to 16.0,
      MajorMuscleGroup.CHEST to 52.0,
      MajorMuscleGroup.SHOULDERS to 12.0,
      MajorMuscleGroup.CARDIO to 12.0,
      MajorMuscleGroup.CORE to 8.0,
      MajorMuscleGroup.TRICEPS to 8.0,
      MajorMuscleGroup.BICEPS to 8.0,
      MajorMuscleGroup.FOREARMS to 5.0,
    )
    val total = capacities.values.sum()
    val result = engine.computeNonagon(
      capacities = capacities,
      targetShares = MajorMuscleGroup.defaultNonagonTargetShares(),
      populationFloors = mapOf(MajorMuscleGroup.CHEST to 3.0),
    )

    val chest = result.vertices.first { it.muscleId == MajorMuscleGroup.CHEST }
    val rawChestScore = (52.0 / total) / 0.13
    assertTrue(rawChestScore > 2.0)
    assertEquals(2.0, chest.nonagonNormalizedScore, 1e-12)
    assertEquals(52.0 / 3.0, chest.populationFloorRatio!!, 1e-9)
    assertTrue(chest.activeThresholdMet)

    val legs = result.vertices.first { it.muscleId == MajorMuscleGroup.LEGS }
    assertEquals((18.0 / total) / 0.18, legs.nonagonNormalizedScore, 1e-9)
    assertFalse(result.vertices.any { !it.activeThresholdMet })

    // Push = 52 + 8 + 12*(0.20+0.45)=67.8; Pull = 16 + 8 + 5 + 12*0.35 = 33.2
    assertEquals(67.8 / 33.2, result.pushPullRatio!!, 1e-9)
    // Posterior = 18*(0.25+0.25) + 16*0.15 = 11.4; Quads = 18*0.35 = 6.3
    assertEquals(11.4 / 6.3, result.posteriorQuadsRatio!!, 1e-9)
  }

  @Test
  fun computeSubRegionBalanceFiltersWindowsAndComputesL1ErrorAndCardioZones() {
    val chestVersion = CapacityTestFixtures.version(
      majorWeights = mapOf(MajorMuscleGroup.CHEST to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.CHEST to mapOf(
          MuscleSubRegion.MID_CHEST to 1.0,
          MuscleSubRegion.UPPER_CHEST to 0.0,
          MuscleSubRegion.LOWER_CHEST to 0.0,
        ),
      ),
    )
    val sets = listOf(
      SubRegionSetInput(asOf, CapacityTestFixtures.set(id = "s1", setStimulus = 2.0), chestVersion),
      SubRegionSetInput(asOf.minusDays(10), CapacityTestFixtures.set(id = "s2", setStimulus = 2.0), chestVersion),
      SubRegionSetInput(asOf.minusDays(50), CapacityTestFixtures.set(id = "s3", setStimulus = 10.0), chestVersion),
    )

    val view7d = engine.computeSubRegionBalance(
      muscleId = MajorMuscleGroup.CHEST,
      sets = sets,
      window = SubRegionWindow.DAYS_7,
      asOfDate = asOf,
      targets = MuscleSubRegion.defaultTargetShares(),
    )
    val mid7d = view7d.rows.first { it.subRegion == MuscleSubRegion.MID_CHEST }
    assertEquals(1.0, mid7d.actualShare, 1e-9)
    // L1 = |1.0 - 0.45| + |0.0 - 0.40| + |0.0 - 0.15| = 1.10
    assertEquals(1.10, view7d.l1Error, 1e-9)

    val viewSeason = engine.computeSubRegionBalance(
      muscleId = MajorMuscleGroup.CHEST,
      sets = sets,
      window = SubRegionWindow.SEASON, // Q2 starts Apr 1; asOf - 50d is Mar 26 -> excluded
      asOfDate = asOf,
      targets = MuscleSubRegion.defaultTargetShares(),
    )
    assertEquals(1.10, viewSeason.l1Error, 1e-9)

    val cardioVersion = CapacityTestFixtures.version(
      exerciseId = "ex-bike",
      majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0),
      anchorDimension = AnchorDimension.SPEED,
      anchorUnitClass = AnchorUnitClass.SPEED_MPS,
      reactiveDimension = ReactiveDimension.DURATION,
    )
    val cardioSets = listOf(
      SubRegionSetInput(
        localDate = asOf,
        set = CapacityTestFixtures.set(rawAnchor = 3.0, effectiveLoadSi = 0.0, setStimulus = 3.0),
        version = cardioVersion,
        anchor1RmSi = 5.0,
      ),
      SubRegionSetInput(
        localDate = asOf,
        set = CapacityTestFixtures.set(rawAnchor = 4.5, effectiveLoadSi = 0.0, setStimulus = 1.0),
        version = cardioVersion,
        anchor1RmSi = 5.0,
      ),
    )
    val cardioView = engine.computeSubRegionBalance(
      muscleId = MajorMuscleGroup.CARDIO,
      sets = cardioSets,
      window = SubRegionWindow.DAYS_7,
      asOfDate = asOf,
      targets = MuscleSubRegion.defaultTargetShares(),
    )
    assertEquals(0.75, cardioView.rows.first { it.subRegion == MuscleSubRegion.ZONE_2 }.actualShare, 1e-9)
    assertEquals(0.25, cardioView.rows.first { it.subRegion == MuscleSubRegion.ZONE_5 }.actualShare, 1e-9)
  }

  @Test
  fun computeWorkoutDensityIncludesPreSetFortyFiveSecondCredit() {
    assertEquals(1000.0 / 60.75, engine.computeWorkoutDensity(1000.0, 3_600_000L), 1e-9)
    assertEquals(750.0 / 0.75, engine.computeWorkoutDensity(750.0, 0L), 1e-9)
  }

  @Test
  fun computePopulationFloorAppliesSizeAgeAndSexFactors() {
    assertEquals(3.0, engine.computePopulationFloor(MajorMuscleGroup.LEGS, age = 28, sex = BiologicalSex.MALE), 1e-9)
    assertEquals(1.5, engine.computePopulationFloor(MajorMuscleGroup.BICEPS, age = null, sex = null), 1e-9)
    assertEquals(3.0 * 0.92, engine.computePopulationFloor(MajorMuscleGroup.BACK, age = 45, sex = BiologicalSex.MALE), 1e-9)
    assertEquals(3.0 * 0.68, engine.computePopulationFloor(MajorMuscleGroup.CHEST, age = 75, sex = BiologicalSex.UNSPECIFIED), 1e-9)
    assertEquals(3.0 * 0.68, engine.computePopulationFloor(MajorMuscleGroup.CHEST, age = 90, sex = BiologicalSex.MALE), 1e-9)
    assertEquals(3.0 * 0.68 * 0.85, engine.computePopulationFloor(MajorMuscleGroup.LEGS, age = 75, sex = BiologicalSex.FEMALE), 1e-9)
    assertEquals(1.5 * 0.85, engine.computePopulationFloor(MajorMuscleGroup.TRICEPS, age = 30, sex = BiologicalSex.FEMALE), 1e-9)
  }
}
