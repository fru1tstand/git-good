package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.SubRegionSetInput
import me.fru1t.gitgood.core.model.BiologicalSex
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleSubRegion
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
  fun computeNonagonUsesMedianAnchoringZeroMedianFallbackAndCardioIsolation() {
    val zeroResult = engine.computeNonagon(
      capacities = emptyMap(),
      targetShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
    assertEquals(9, zeroResult.vertices.size)
    assertTrue(zeroResult.vertices.all { it.nonagonNormalizedScore == 0.0 && !it.activeThresholdMet })
    assertNull(zeroResult.pushPullRatio)
    assertNull(zeroResult.posteriorQuadsRatio)

    // 2 active muscles (< 5): overall 9-muscle median is 0 -> falls back to median of positive u_m
    val twoMuscles = engine.computeNonagon(
      capacities = mapOf(
        MajorMuscleGroup.CHEST to 12.0, // u = 12 / 0.12 = 100
        MajorMuscleGroup.BACK to 30.0,  // u = 30 / 0.15 = 200
      ),
      targetShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
    // median([100, 200]) = 150 -> chest = 100/150, back = 200/150
    assertEquals(100.0 / 150.0, twoMuscles.vertices.first { it.muscleId == MajorMuscleGroup.CHEST }.nonagonNormalizedScore, 1e-9)
    assertEquals(200.0 / 150.0, twoMuscles.vertices.first { it.muscleId == MajorMuscleGroup.BACK }.nonagonNormalizedScore, 1e-9)
    assertEquals(0.0, twoMuscles.vertices.first { it.muscleId == MajorMuscleGroup.LEGS }.nonagonNormalizedScore, 1e-9)

    // All 9 active with huge cardio: median(u_1..u_9) stays 100.0 so strength scores do NOT shrink
    val hugeCardioCaps = MajorMuscleGroup.defaultNonagonTargetShares().mapValues { (m, share) ->
      if (m == MajorMuscleGroup.CARDIO) 500.0 else share * 100.0
    }
    val cardioRobust = engine.computeNonagon(
      capacities = hugeCardioCaps,
      targetShares = MajorMuscleGroup.defaultNonagonTargetShares(),
    )
    assertEquals(2.0, cardioRobust.vertices.first { it.muscleId == MajorMuscleGroup.CARDIO }.nonagonNormalizedScore, 1e-9)
    assertEquals(1.0, cardioRobust.vertices.first { it.muscleId == MajorMuscleGroup.CHEST }.nonagonNormalizedScore, 1e-9)
    assertEquals(1.0, cardioRobust.vertices.first { it.muscleId == MajorMuscleGroup.LEGS }.nonagonNormalizedScore, 1e-9)

    val capacities = mapOf(
      MajorMuscleGroup.LEGS to 18.0,   // u = 18 / 0.22 = 81.818...
      MajorMuscleGroup.BACK to 16.0,   // u = 16 / 0.15 = 106.667
      MajorMuscleGroup.CHEST to 52.0,  // u = 52 / 0.12 = 433.333
      MajorMuscleGroup.SHOULDERS to 12.0, // u = 12 / 0.11 = 109.091
      MajorMuscleGroup.CARDIO to 12.0, // u = 12 / 0.12 = 100.0
      MajorMuscleGroup.CORE to 8.0,    // u = 8 / 0.07 = 114.286
      MajorMuscleGroup.TRICEPS to 8.0, // u = 8 / 0.08 = 100.0
      MajorMuscleGroup.BICEPS to 8.0,  // u = 8 / 0.08 = 100.0
      MajorMuscleGroup.FOREARMS to 5.0, // u = 5 / 0.05 = 100.0
    )
    val result = engine.computeNonagon(
      capacities = capacities,
      targetShares = MajorMuscleGroup.defaultNonagonTargetShares(),
      populationFloors = mapOf(MajorMuscleGroup.CHEST to 3.0),
    )

    // 5th sorted element = 100.0
    val chest = result.vertices.first { it.muscleId == MajorMuscleGroup.CHEST }
    assertEquals(2.0, chest.nonagonNormalizedScore, 1e-12)
    assertEquals(52.0 / 3.0, chest.populationFloorRatio!!, 1e-9)
    assertTrue(chest.activeThresholdMet)

    val legs = result.vertices.first { it.muscleId == MajorMuscleGroup.LEGS }
    assertEquals((18.0 / 0.22) / 100.0, legs.nonagonNormalizedScore, 1e-9)
    assertFalse(result.vertices.any { !it.activeThresholdMet })

    // Push = 52 + 8 + 12*(0.20+0.45)=67.8; Pull = 16 + 8 + 5 + 12*0.35 = 33.2
    assertEquals(67.8 / 33.2, result.pushPullRatio!!, 1e-9)
    // Posterior = 18*(0.25+0.25) + 16*0.15 = 11.4; Quads = 18*0.35 = 6.3
    assertEquals(11.4 / 6.3, result.posteriorQuadsRatio!!, 1e-9)
  }

  @Test
  fun computeSubRegionBalanceFiltersWindowsRespectsCardioZonesAndExcludesZeroTargetAbductorsFromL1() {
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

    // Cardio: explicit targetZone overrides 100%; unset targetZone uses effectiveSubRegionShares(CARDIO)
    val cardioVersion = CapacityTestFixtures.version(
      exerciseId = "ex-bike",
      majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.CARDIO to mapOf(
          MuscleSubRegion.ZONE_2 to 0.50,
          MuscleSubRegion.ZONE_3_4 to 0.50,
          MuscleSubRegion.ZONE_5 to 0.0,
        ),
      ),
      measurementProfile = MeasurementProfile.P07,
    )
    val cardioSets = listOf(
      SubRegionSetInput(
        localDate = asOf,
        set = CapacityTestFixtures.set(rawAnchor = 5.0, effectiveLoadSi = 0.0, targetZone = CardioZone.ZONE_5, setStimulus = 2.0),
        version = cardioVersion,
      ),
      SubRegionSetInput(
        localDate = asOf,
        set = CapacityTestFixtures.set(rawAnchor = 5.0, effectiveLoadSi = 0.0, targetZone = null, setStimulus = 2.0),
        version = cardioVersion,
      ),
    )
    val cardioView = engine.computeSubRegionBalance(
      muscleId = MajorMuscleGroup.CARDIO,
      sets = cardioSets,
      window = SubRegionWindow.DAYS_7,
      asOfDate = asOf,
      targets = MuscleSubRegion.defaultTargetShares(),
    )
    assertEquals(0.25, cardioView.rows.first { it.subRegion == MuscleSubRegion.ZONE_2 }.actualShare, 1e-9)
    assertEquals(0.25, cardioView.rows.first { it.subRegion == MuscleSubRegion.ZONE_3_4 }.actualShare, 1e-9)
    assertEquals(0.50, cardioView.rows.first { it.subRegion == MuscleSubRegion.ZONE_5 }.actualShare, 1e-9)

    // Legs ABDUCTORS 0%-target non-penalized bonus rule
    val balancedLegsVersion = CapacityTestFixtures.version(
      exerciseId = "ex-legs-bal",
      majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0),
      subRegionShares = mapOf(
        MajorMuscleGroup.LEGS to mapOf(
          MuscleSubRegion.QUADS to 0.35,
          MuscleSubRegion.HAMSTRINGS to 0.25,
          MuscleSubRegion.GLUTES to 0.25,
          MuscleSubRegion.CALVES to 0.10,
          MuscleSubRegion.ADDUCTORS to 0.05,
        ),
      ),
    )
    val abductorsVersion = CapacityTestFixtures.version(
      exerciseId = "ex-abduct",
      majorWeights = mapOf(MajorMuscleGroup.LEGS to 1.0),
      subRegionShares = mapOf(MajorMuscleGroup.LEGS to mapOf(MuscleSubRegion.ABDUCTORS to 1.0)),
    )
    val legSets = listOf(
      SubRegionSetInput(asOf, CapacityTestFixtures.set("l1", setStimulus = 10.0), balancedLegsVersion),
      SubRegionSetInput(asOf, CapacityTestFixtures.set("l2", setStimulus = 2.0), abductorsVersion),
    )
    val legsView = engine.computeSubRegionBalance(
      muscleId = MajorMuscleGroup.LEGS,
      sets = legSets,
      window = SubRegionWindow.DAYS_7,
      asOfDate = asOf,
      targets = MuscleSubRegion.defaultTargetShares(),
    )
    assertEquals(0.0, legsView.l1Error, 1e-9)
    val abductorsRow = legsView.rows.first { it.subRegion == MuscleSubRegion.ABDUCTORS }
    assertEquals(0.0, abductorsRow.deltaShare, 1e-9)
    assertEquals(2.0 / 12.0, abductorsRow.actualShare, 1e-9)
    assertEquals(0.35, legsView.rows.first { it.subRegion == MuscleSubRegion.QUADS }.actualShare, 1e-9)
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
