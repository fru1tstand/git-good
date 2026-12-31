package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAddFallbackTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun quickAddTier0AndBodyweightFallbacksKeepWarmupSingleStrengthAndEnduranceEnabled() {
    val ex = PredictionTestFixtures.exercise()
    val ver = PredictionTestFixtures.version()

    // Tier 0 with empty todaySets -> WARMUP_SINGLE/STRENGTH/ENDURANCE enabled with null anchor; RAMP/LAST_SET disabled
    val tier0Warmup = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_SINGLE,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(tier0Warmup.enabled)
    assertNull(tier0Warmup.previewSets.single().predictedAnchor)
    assertEquals(8, tier0Warmup.previewSets.single().predictedReactive)

    val tier0Strength = engine.computeQuickAddSets(
      pillType = QuickAddPillType.STRENGTH,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(tier0Strength.enabled)
    assertNull(tier0Strength.previewSets.single().predictedAnchor)
    assertEquals(5, tier0Strength.previewSets.single().predictedReactive)

    val tier0Endurance = engine.computeQuickAddSets(
      pillType = QuickAddPillType.ENDURANCE,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(tier0Endurance.enabled)
    assertNull(tier0Endurance.previewSets.single().predictedAnchor)
    assertEquals(15, tier0Endurance.previewSets.single().predictedReactive)

    val tier0Ramp = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_RAMP,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertFalse(tier0Ramp.enabled)

    // Tier 0 with todaySets fallback (prefers latest completed working set matching pinnedTupleKey)
    val todayWithSets = listOf(
      PredictionTestFixtures.draftSet(
        id = "s_done_other_tuple",
        sequenceIndex = 0,
        plannedAnchor = 200.0,
        actualAnchor = 200.0,
        actualReactive = 5,
        isCompleted = true,
        completedAtUtc = 900L,
      ).copy(pinnedTupleKey = "incline=30"),
      PredictionTestFixtures.draftSet(
        id = "s_done",
        sequenceIndex = 1,
        plannedAnchor = 100.0,
        actualAnchor = 120.0,
        actualReactive = 8,
        isCompleted = true,
        completedAtUtc = 500L,
      ),
      PredictionTestFixtures.draftSet(
        id = "s_planned",
        sequenceIndex = 2,
        plannedAnchor = 140.0,
        plannedReactive = 8,
        isCompleted = false,
      ),
    )
    val fallbackWarmup = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_SINGLE,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = todayWithSets,
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(fallbackWarmup.enabled)
    assertEquals(60.0, fallbackWarmup.previewSets.single().predictedAnchor!!, 1e-6)

    // Bodyweight (0.0) & assisted (-30.0) exercises: WARMUP_SINGLE = 0.0, STRENGTH = 0.0 / -30.0, RAMP disabled
    val pullup = PredictionTestFixtures.exercise(id = "ex-bw", name = "Pull-Up", bodyweightFraction = 1.0)
    val pullupVer = PredictionTestFixtures.version(exerciseId = "ex-bw", majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0))
    val bwStation = PredictionTestFixtures.kgStation.copy(bodyweightFraction = 1.0)

    val bwWarmup = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_SINGLE,
      exercise = pullup,
      activeVersion = pullupVer,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = bwStation,
      bwEffKg = 80.0,
    )
    assertTrue(bwWarmup.enabled)
    assertEquals(0.0, bwWarmup.previewSets.single().predictedAnchor!!, 1e-6)

    val assistedToday = listOf(
      PredictionTestFixtures.draftSet(
        id = "bw_assisted",
        plannedAnchor = -30.0,
        plannedReactive = 8,
        station = bwStation,
      ),
    )
    val assistedStrength = engine.computeQuickAddSets(
      pillType = QuickAddPillType.STRENGTH,
      exercise = pullup,
      activeVersion = pullupVer,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = assistedToday,
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = bwStation,
      bwEffKg = 80.0,
    )
    assertTrue(assistedStrength.enabled)
    assertEquals(-30.0, assistedStrength.previewSets.single().predictedAnchor!!, 1e-6)

    val assistedRamp = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_RAMP,
      exercise = pullup,
      activeVersion = pullupVer,
      pinnedTupleKey = "",
      history = emptyList(),
      todaySets = assistedToday,
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = bwStation,
      bwEffKg = 80.0,
    )
    assertFalse(assistedRamp.enabled)
  }
}
