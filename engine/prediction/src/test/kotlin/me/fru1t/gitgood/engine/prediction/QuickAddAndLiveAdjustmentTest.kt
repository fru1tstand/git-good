package me.fru1t.gitgood.engine.prediction

import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.SetAttributes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickAddAndLiveAdjustmentTest {
  private val engine = PredictionEngineImpl()

  @Test
  fun quickAddWarmupRampUsesTotalEffectiveLoadFor40KgThreshold() {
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
      effortSlider = EffortLevelSpec.NEUTRAL,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(heavyRamp.enabled)
    assertEquals(3, heavyRamp.previewSets.size)
    assertEquals(listOf(8, 5, 3), heavyRamp.previewSets.map { it.predictedReactive })
    assertEquals(listOf(50.0, 65.0, 80.0), heavyRamp.previewSets.map { it.predictedAnchor })

    // Dual-implement DB pair: 25 kg per DB -> 50 kg total effective load (>= 40 kg) -> 3 sets!
    val dbEx = PredictionTestFixtures.exercise(
      id = "ex-db",
      name = "Dumbbell Bench Press",
      equipment = EquipmentType.DUMBBELL,
      defaultLoadMode = LoadMode.SYMMETRIC_PER_SIDE,
    )
    val dbVer = PredictionTestFixtures.version(exerciseId = "ex-db")
    val dbHistory = listOf(
      PredictionTestFixtures.commitSet(
        rawAnchor = 25.0,
        rawReactive = 8,
        effectiveLoadSi = 50.0,
        station = PredictionTestFixtures.dbPairKgStation,
      ),
    )
    val dbRamp = engine.computeQuickAddSets(
      pillType = QuickAddPillType.WARMUP_RAMP,
      exercise = dbEx,
      activeVersion = dbVer,
      pinnedTupleKey = "",
      history = dbHistory,
      todaySets = emptyList(),
      exerciseCalibration = ExerciseCalibration("ex-db", "", ke = 0.08, sessionCount = 3, updatedAtUtc = 1L),
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.NEUTRAL,
      isFirstExerciseOfFreshMajorMuscle = true,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.dbPairKgStation,
    )
    assertTrue(dbRamp.enabled)
    assertEquals(3, dbRamp.previewSets.size)

    // Light working set (30 kg total at 8 reps -> < 40 kg): 2 sets 55%x8, 75%x4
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
      effortSlider = EffortLevelSpec.NEUTRAL,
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
      effortSlider = EffortLevelSpec.NEUTRAL,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertFalse(disabledRamp.enabled)
  }

  @Test
  fun quickAddLastSetPreservesNonRepTargetsAbove30WithoutInfinityFlag() {
    val plank = PredictionTestFixtures.exercise(
      id = "ex-plank",
      name = "Plank",
      defaultLoadMode = LoadMode.WHOLE_BODY,
      bodyweightFraction = 0.65,
    )
    val plankVer = PredictionTestFixtures.version(
      exerciseId = "ex-plank",
      majorWeights = mapOf(MajorMuscleGroup.CORE to 1.0),
      profile = MeasurementProfile.P02,
    )
    val history = listOf(
      PredictionTestFixtures.commitSet(rawAnchor = 0.0, rawReactive = 60, effectiveLoadSi = 52.0),
    )

    val lastSet = engine.computeQuickAddSets(
      pillType = QuickAddPillType.LAST_SET,
      exercise = plank,
      activeVersion = plankVer,
      pinnedTupleKey = "",
      history = history,
      todaySets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = PredictionTestFixtures.kgStation,
    )
    assertTrue(lastSet.enabled)
    assertEquals(60, lastSet.previewSets.single().predictedReactive)
    assertFalse(lastSet.previewSets.single().isReactiveInfinity)

    val cardioStation = PredictionMath.defaultStationFor(AnchorUnitClass.SPEED_MPS, LoadMode.WHOLE_BODY)
    val runVer = PredictionTestFixtures.version(
      exerciseId = "ex-run",
      majorWeights = mapOf(MajorMuscleGroup.CARDIO to 1.0),
      profile = MeasurementProfile.P06,
    )
    val runLastSet = engine.computeQuickAddSets(
      pillType = QuickAddPillType.LAST_SET,
      exercise = PredictionTestFixtures.exercise(id = "ex-run", name = "Run"),
      activeVersion = runVer,
      pinnedTupleKey = "",
      history = listOf(
        PredictionTestFixtures.commitSet(rawAnchor = 3.2, rawReactive = 720, effectiveLoadSi = 0.0, station = cardioStation),
      ),
      todaySets = emptyList(),
      exerciseCalibration = null,
      muscleScales = emptyList(),
      muscleStrengthIndices = emptyList(),
      muscleFreshness = emptyMap(),
      intraSessionFatigue = 1.0,
      effortSlider = EffortLevelSpec.DEFAULT,
      isFirstExerciseOfFreshMajorMuscle = false,
      deloadActive = false,
      stationSnapshot = cardioStation,
    )
    assertTrue(runLastSet.enabled)
    assertEquals(720, runLastSet.previewSets.single().predictedReactive)
    assertFalse(runLastSet.previewSets.single().isReactiveInfinity)
  }

  @Test
  fun liveAdjustmentTriggersAtTwoOrMoreRepsIgnoresWarmupFinisherAndSupportsBodyweight() {
    val ex = PredictionTestFixtures.exercise()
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

    val minorDelta = PredictionTestFixtures.draftSet(
      id = "ds-0",
      plannedAnchor = 100.0,
      plannedReactive = 8,
      actualAnchor = 100.0,
      actualReactive = 9,
      isCompleted = true,
    )
    assertTrue(engine.evaluateLiveAdjustment(minorDelta, listOf(remWorking), ex, ver).isEmpty())

    val warmup = minorDelta.copy(actualReactive = 12, attributes = SetAttributes(warmup = true))
    assertTrue(engine.evaluateLiveAdjustment(warmup, listOf(remWorking), ex, ver).isEmpty())

    val finisher = minorDelta.copy(actualReactive = 4, attributes = SetAttributes(finisher = true))
    assertTrue(engine.evaluateLiveAdjustment(finisher, listOf(remWorking), ex, ver).isEmpty())

    val surplus = minorDelta.copy(actualReactive = 11)
    val surplusChips = engine.evaluateLiveAdjustment(surplus, listOf(remWorking, remFinisher), ex, ver)
    assertEquals(setOf("ds-rem-1"), surplusChips.keys)
    val chip = surplusChips.getValue("ds-rem-1")
    assertTrue(chip.suggestedAnchor > 100.0)
    assertTrue(chip.suggestedReactive in 1..30)

    val shortfall = minorDelta.copy(actualReactive = 5)
    val shortfallChips = engine.evaluateLiveAdjustment(shortfall, listOf(remWorking), ex, ver)
    assertTrue(shortfallChips.getValue("ds-rem-1").suggestedAnchor < 100.0)

    // Bodyweight exercise surplus still scales external added weight when bwEffKg is supplied
    val pullup = PredictionTestFixtures.exercise(id = "ex-pu", name = "Pull-Up", bodyweightFraction = 1.0)
    val pullupVer = PredictionTestFixtures.version(exerciseId = "ex-pu", majorWeights = mapOf(MajorMuscleGroup.BACK to 1.0))
    val bwStation = PredictionTestFixtures.kgStation.copy(bodyweightFraction = 1.0)
    val bwCompleted = PredictionTestFixtures.draftSet(
      id = "bw-0",
      plannedAnchor = 10.0,
      plannedReactive = 8,
      actualAnchor = 10.0,
      actualReactive = 12,
      isCompleted = true,
      station = bwStation,
    )
    val bwRemaining = PredictionTestFixtures.draftSet(
      id = "bw-1",
      sequenceIndex = 1,
      plannedAnchor = 10.0,
      plannedReactive = 8,
      station = bwStation,
    )
    val bwChips = engine.evaluateLiveAdjustment(
      completedWorkingSet = bwCompleted,
      remainingPlannedSets = listOf(bwRemaining),
      exercise = pullup,
      activeVersion = pullupVer,
      bwEffKg = 80.0,
    )
    assertTrue(bwChips.getValue("bw-1").suggestedAnchor > 10.0)
  }
}
