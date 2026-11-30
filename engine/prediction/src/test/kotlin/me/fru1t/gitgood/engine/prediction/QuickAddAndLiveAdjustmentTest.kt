package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.SetAttributes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAddAndLiveAdjustmentTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun quickAddWarmupRampUses3SetsAtOrAbove40KgAnd2SetsBelow40Kg() {
    val ex = PredictionTestFixtures.exercise()
    val ver = PredictionTestFixtures.version()
    val calib = ExerciseCalibration(ex.uuid, "", ke = 0.08, sessionCount = 3, updatedAtUtc = 1L)

    // Heavy working set (~100 kg at 8 reps -> >= 40 kg): 50%x8, 65%x5, 80%x3
    val heavyHistory = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 100.0, rawReactive = 8, effectiveLoadSi = 100.0),
    )
    val heavyRamp = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_RAMP,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = heavyHistory,
      todaySets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(heavyRamp.enabled)
    assertEquals(3, heavyRamp.previewSets.size)
    assertEquals(listOf(8, 5, 3), heavyRamp.previewSets.map { it.predictedReactive })
    assertEquals(listOf(50.0, 65.0, 80.0), heavyRamp.previewSets.map { it.predictedAnchor })

    // Light working set (30 kg at 8 reps -> < 40 kg): 2 sets 55%x8, 75%x4
    val lightHistory = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 30.0, rawReactive = 8, effectiveLoadSi = 30.0),
    )
    val lightRamp = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_RAMP,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = lightHistory,
      todaySets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(lightRamp.enabled)
    assertEquals(2, lightRamp.previewSets.size)
    assertEquals(listOf(8, 4), lightRamp.previewSets.map { it.predictedReactive })
    assertEquals(listOf(17.5, 22.5), lightRamp.previewSets.map { it.predictedAnchor })

    // Disabled when not first exercise of fresh major muscle
    val disabledRamp = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_RAMP,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = heavyHistory,
      todaySets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertFalse(disabledRamp.enabled)
  }

  @Test
  fun quickAddWarmupSingleStrengthEnduranceAndLastSetBehaveAsSpecified() {
    val ex = PredictionTestFixtures.exercise()
    val ver = PredictionTestFixtures.version()
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 100.0, rawReactive = 8, effectiveLoadSi = 100.0),
    )
    val calib = ExerciseCalibration(ex.uuid, "", ke = 0.08, sessionCount = 3, updatedAtUtc = 1L)

    val warmupSingle = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_SINGLE,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      todaySets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(warmupSingle.enabled)
    assertEquals(1, warmupSingle.previewSets.size)
    assertEquals(50.0, warmupSingle.previewSets.first().predictedAnchor!!, 1e-6)
    assertEquals(8, warmupSingle.previewSets.first().predictedReactive)

    val strength = engine.computeQuickAddSets(
      pillType = QuickAddPillType.STRENGTH,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      todaySets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(5, strength.previewSets.first().predictedReactive)

    val endurance = engine.computeQuickAddSets(
      pillType = QuickAddPillType.ENDURANCE,
      exercise = ex,
      activeVersion = ver,
      pinnedTupleKey = "",
      history = history,
      todaySets = emptyList(),
      exerciseCalibration = calib,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = 0,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertEquals(15, endurance.previewSets.first().predictedReactive)
    assertTrue(strength.previewSets.first().predictedAnchor!! > endurance.previewSets.first().predictedAnchor!!)

    val coldLastSet = engine.computeQuickAddSets(
      pillType = QuickAddPillType.LAST_SET,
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
      effortSlider = 5,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertFalse(coldLastSet.enabled)
    assertTrue(coldLastSet.previewSets.isEmpty())
  }

  @Test
  fun liveAdjustmentTriggersAtTwoOrMoreRepsAndIgnoresWarmupAndFinisher() {
    val ver = PredictionTestFixtures.version()
    val remWorking = PredictionTestFixtures.draftSet(
      id = "ds-rem-1",
      sequenceIndex = 1,
      plannedAnchor = 100.0,
      plannedReactive = 8,
    )
    val remFinisher = PredictionTestFixtures.draftSet(
      id = "ds-rem-fin",
      sequenceIndex = 2,
      plannedAnchor = 80.0,
      plannedReactive = 15,
      attributes = SetAttributes(finisher = true),
    )

    // 1 rep divergence -> no chips
    val minorDelta = PredictionTestFixtures.draftSet(
      id = "ds-0",
      plannedAnchor = 100.0,
      plannedReactive = 8,
      actualAnchor = 100.0,
      actualReactive = 9,
      isCompleted = true,
    )
    assertTrue(engine.evaluateLiveAdjustment(minorDelta, listOf(remWorking), ver).isEmpty())

    // Warmup with +4 rep divergence -> ignored
    val warmup = minorDelta.copy(actualReactive = 12, attributes = SetAttributes(warmup = true))
    assertTrue(engine.evaluateLiveAdjustment(warmup, listOf(remWorking), ver).isEmpty())

    // Finisher with -4 rep divergence -> ignored
    val finisher = minorDelta.copy(actualReactive = 4, attributes = SetAttributes(finisher = true))
    assertTrue(engine.evaluateLiveAdjustment(finisher, listOf(remWorking), ver).isEmpty())

    // Working set surplus +3 -> chip generated for remWorking only (finisher excluded)
    val surplus = minorDelta.copy(actualReactive = 11)
    val surplusChips = engine.evaluateLiveAdjustment(surplus, listOf(remWorking, remFinisher), ver)
    assertEquals(setOf("ds-rem-1"), surplusChips.keys)
    val chip = surplusChips.getValue("ds-rem-1")
    assertTrue(chip.suggestedAnchor > 100.0)
    assertTrue(chip.suggestedReactive in 1..30)

    // Working set shortfall -3 -> chip dials back load
    val shortfall = minorDelta.copy(actualReactive = 5)
    val shortfallChips = engine.evaluateLiveAdjustment(shortfall, listOf(remWorking), ver)
    assertTrue(shortfallChips.getValue("ds-rem-1").suggestedAnchor < 100.0)
  }
}
