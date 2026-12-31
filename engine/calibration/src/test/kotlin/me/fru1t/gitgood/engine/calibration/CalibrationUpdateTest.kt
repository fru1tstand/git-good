package me.fru1t.gitgood.engine.calibration

import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.NOW_UTC
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeContender
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeExercise
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeInput
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeSet
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CalibrationUpdateTest {
  private val engine = CalibrationEngineImpl()

  @Test
  fun updateCalibration_excludesOver30Reps_specialAttributes_andCutShort() {
    val prior = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-bench", "", ke = 0.18, sessionCount = 3, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-bench", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex-bench", msi = 50.0, updatedAtUtc = 100L),
      ),
    )

    val excludedInputs = listOf(
      makeInput(makeSet("s-over30", sequenceIndex = 0, effectiveLoadSi = 50.0, rawReactive = 31)),
      makeInput(makeSet("s-warmup", sequenceIndex = 1, effectiveLoadSi = 60.0, rawReactive = 8, attributes = SetAttributes(warmup = true))),
      makeInput(makeSet("s-drop", sequenceIndex = 2, effectiveLoadSi = 80.0, rawReactive = 10, attributes = SetAttributes(dropSet = true))),
      makeInput(makeSet("s-rp", sequenceIndex = 3, effectiveLoadSi = 90.0, rawReactive = 4, attributes = SetAttributes(restPause = true))),
      makeInput(makeSet("s-fin", sequenceIndex = 4, effectiveLoadSi = 70.0, rawReactive = 15, attributes = SetAttributes(finisher = true))),
      makeInput(makeSet("s-cut", sequenceIndex = 5, effectiveLoadSi = 110.0, rawReactive = 5), isCutShort = true),
    )

    val result = engine.updateCalibration(
      workingSets = excludedInputs,
      sentiment = WorkoutSentiment.NEUTRAL,
      priorState = prior,
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )

    assertEquals(prior, result.updatedSnapshot)
    assertTrue(result.diff.exerciseDeltas.isEmpty())
  }

  @Test
  fun updateCalibration_appliesZeroRepUpperBoundCap_andUnilateralMinLR() {
    val ex = makeExercise("ex-db", "DB Curl", loadMode = LoadMode.SYMMETRIC_PER_SIDE)
    val ver = makeVersion("ex-db", primaryMuscles = setOf(MajorMuscleGroup.BICEPS))
    val prior = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-db", "", ke = 0.18, sessionCount = 2, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-db", "", MajorMuscleGroup.BICEPS, sem = 0.50, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.BICEPS, AnchorUnitClass.MASS_KG, "ex-barbell-curl", msi = 50.0, updatedAtUtc = 100L),
      ),
    )

    val inputs = listOf(
      makeInput(
        set = makeSet(
          id = "s1",
          sequenceIndex = 0,
          effectiveLoadSi = 40.0,
          rawReactive = 8,
          isUnilateralSplit = true,
          leftReps = 5,
          rightReps = 8,
        ),
        exercise = ex,
        version = ver,
      ),
      makeInput(
        set = makeSet(id = "s2", sequenceIndex = 1, effectiveLoadSi = 48.0, rawReactive = 0),
        exercise = ex,
        version = ver,
      ),
    )

    val result = engine.updateCalibration(
      workingSets = inputs,
      sentiment = WorkoutSentiment.NEUTRAL,
      priorState = prior,
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )

    val newSem = result.updatedSnapshot.muscleScales.first { it.exerciseId == "ex-db" }.sem
    assertEquals(0.496, newSem, 1e-6)

    val highFailInputs = listOf(
      makeInput(makeSet("s-fail-high", effectiveLoadSi = 80.0, rawReactive = 0), exercise = ex, version = ver),
    )
    val noUpwardPull = engine.updateCalibration(
      workingSets = highFailInputs,
      sentiment = null,
      priorState = prior,
      refContenders13w = emptyList(),
      nowUtcMillis = NOW_UTC,
    )
    assertEquals(0.50, noUpwardPull.updatedSnapshot.muscleScales.first { it.exerciseId == "ex-db" }.sem, 1e-9)
  }

  @Test
  fun updateCalibration_enforces15PercentClampSessions1To5_and5PercentSession6Plus() {
    val ex = makeExercise("ex-incline", "Incline DB Press")
    val ver = makeVersion("ex-incline", primaryMuscles = setOf(MajorMuscleGroup.CHEST))
    val msi = MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex-bench", msi = 50.0, updatedAtUtc = 100L)

    val session4State = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-incline", "", ke = 0.18, sessionCount = 4, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-incline", "", MajorMuscleGroup.CHEST, sem = 0.50, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(msi),
    )
    val hugeSet = listOf(
      makeInput(
        set = makeSet("s1", effectiveLoadSi = 100.0, rawReactive = 8, attributes = SetAttributes(failure = true)),
        exercise = ex,
        version = ver,
      ),
    )

    val session5Result = engine.updateCalibration(hugeSet, WorkoutSentiment.NEUTRAL, session4State, emptyList(), NOW_UTC)
    val s5 = session5Result.updatedSnapshot.muscleScales.first().sem
    assertEquals(0.50 * 1.15, s5, 1e-9)

    val session5State = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-incline", "", ke = 0.18, sessionCount = 5, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-incline", "", MajorMuscleGroup.CHEST, sem = 0.50, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(msi),
    )
    val session6Result = engine.updateCalibration(hugeSet, WorkoutSentiment.NEUTRAL, session5State, emptyList(), NOW_UTC)
    val s6 = session6Result.updatedSnapshot.muscleScales.first().sem
    assertEquals(0.50 * 1.05, s6, 1e-9)
  }

  @Test
  fun updateCalibration_updatesKeWithMultipleDistinctReps_andModulatesBySentimentAndFatigue() {
    val ex = makeExercise("ex-squat", "Back Squat")
    val ver = makeVersion("ex-squat", primaryMuscles = setOf(MajorMuscleGroup.LEGS))
    val trueA1Total = 150.0
    val trueKe = 0.25
    val prior = CalibrationSnapshot(
      exerciseCalibrations = listOf(ExerciseCalibration("ex-squat", "", ke = 0.18, sessionCount = 1, updatedAtUtc = 100L)),
      muscleScales = listOf(ExerciseMuscleScale("ex-squat", "", MajorMuscleGroup.LEGS, sem = 1.0, updatedAtUtc = 100L)),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(MajorMuscleGroup.LEGS, AnchorUnitClass.MASS_KG, "ex-squat", msi = 60.0, updatedAtUtc = 100L),
      ),
    )

    val loadSet1 = trueA1Total * (5.0 + 2.0).pow(-trueKe)
    val loadSet2 = trueA1Total * (12.0 + 2.0).pow(-trueKe) * 0.90
    val sets = listOf(
      makeInput(makeSet("s1", sequenceIndex = 0, effectiveLoadSi = loadSet1, rawReactive = 5), ex, ver, inferredRir = 2.0, intraSessionFatigue = 1.0),
      makeInput(makeSet("s2", sequenceIndex = 1, effectiveLoadSi = loadSet2, rawReactive = 12), ex, ver, inferredRir = 2.0, intraSessionFatigue = 0.90),
    )

    val drainedRes = engine.updateCalibration(sets, WorkoutSentiment.DRAINED, prior, emptyList(), NOW_UTC)
    val neutralRes = engine.updateCalibration(sets, WorkoutSentiment.NEUTRAL, prior, emptyList(), NOW_UTC)
    val greatRes = engine.updateCalibration(sets, WorkoutSentiment.GREAT, prior, emptyList(), NOW_UTC)

    val newKe = neutralRes.updatedSnapshot.exerciseCalibrations.first().ke
    assertEquals(0.194, newKe, 1e-6)

    val drainedMsi = drainedRes.updatedSnapshot.muscleStrengthIndices.first().msi
    val neutralMsi = neutralRes.updatedSnapshot.muscleStrengthIndices.first().msi
    val greatMsi = greatRes.updatedSnapshot.muscleStrengthIndices.first().msi
    assertTrue(drainedMsi < neutralMsi && neutralMsi < greatMsi)
  }

  @Test
  fun updateCalibration_autoReanchorsAndRescalesWhenChallengerLeadsByTwo_andHonorsManualOverride() {
    val exIncline = makeExercise("ex-incline", "Incline Press")
    val verIncline = makeVersion("ex-incline", primaryMuscles = setOf(MajorMuscleGroup.CHEST))
    val prior = CalibrationSnapshot(
      exerciseCalibrations = listOf(
        ExerciseCalibration("ex-bench", "", ke = 0.18, sessionCount = 3, updatedAtUtc = 100L),
        ExerciseCalibration("ex-incline", "", ke = 0.18, sessionCount = 4, updatedAtUtc = 100L),
      ),
      muscleScales = listOf(
        ExerciseMuscleScale("ex-bench", "", MajorMuscleGroup.CHEST, sem = 1.0, updatedAtUtc = 100L),
        ExerciseMuscleScale("ex-incline", "", MajorMuscleGroup.CHEST, sem = 0.80, updatedAtUtc = 100L),
      ),
      muscleStrengthIndices = listOf(
        MuscleStrengthIndex(
          muscleId = MajorMuscleGroup.CHEST,
          anchorUnitClass = AnchorUnitClass.MASS_KG,
          referenceExerciseId = "ex-bench",
          msi = 60.0,
          isManualOverride = false,
          updatedAtUtc = 100L,
        ),
      ),
    )

    val inputs = listOf(
      makeInput(
        set = makeSet("s1", effectiveLoadSi = 80.0, rawReactive = 5),
        exercise = exIncline,
        version = verIncline,
        explicitRir = RirFeedback.MODERATE,
      ),
    )
    val contenders = listOf(
      makeContender("ex-bench", qualifyingSessionCount = 3, isCurrentReference = true),
      makeContender("ex-incline", qualifyingSessionCount = 5),
    )

    val result = engine.updateCalibration(inputs, WorkoutSentiment.NEUTRAL, prior, contenders, NOW_UTC)

    assertEquals("ex-incline", result.selectedReferences[MajorMuscleGroup.CHEST])
    val newMsi = result.updatedSnapshot.muscleStrengthIndices.first()
    assertEquals("ex-incline", newMsi.referenceExerciseId)
    val newInclineScale = result.updatedSnapshot.muscleScales.first { it.exerciseId == "ex-incline" }.sem
    val newBenchScale = result.updatedSnapshot.muscleScales.first { it.exerciseId == "ex-bench" }.sem
    assertEquals(1.0, newInclineScale, 1e-9)
    assertEquals(60.0, newMsi.msi * newBenchScale, 1e-9)
    assertTrue(result.diff.exerciseDeltas.any { it.exerciseId == "ex-bench" })
    assertTrue(result.diff.exerciseDeltas.any { it.exerciseId == "ex-incline" })

    val lockedPrior = prior.copy(
      muscleStrengthIndices = listOf(prior.muscleStrengthIndices.first().copy(isManualOverride = true)),
    )
    val lockedResult = engine.updateCalibration(inputs, WorkoutSentiment.NEUTRAL, lockedPrior, contenders, NOW_UTC)
    assertEquals("ex-bench", lockedResult.selectedReferences[MajorMuscleGroup.CHEST])
    assertEquals("ex-bench", lockedResult.updatedSnapshot.muscleStrengthIndices.first().referenceExerciseId)
  }

  @Test
  fun updateCalibration_populatesMsiAndA1eSiOnSession1AndSession2() {
    val ex = makeExercise("ex-bench", "Barbell Bench Press")
    val ver = makeVersion("ex-bench", primaryMuscles = setOf(MajorMuscleGroup.CHEST))
    val session1Inputs = listOf(
      makeInput(makeSet("s1-1", sequenceIndex = 0, effectiveLoadSi = 100.0, rawReactive = 8), ex, ver),
    )

    val s1Result = engine.updateCalibration(
      workingSets = session1Inputs,
      sentiment = WorkoutSentiment.NEUTRAL,
      priorState = CalibrationSnapshot(),
      refContenders13w = listOf(makeContender("ex-bench", qualifyingSessionCount = 1)),
      nowUtcMillis = NOW_UTC,
    )
    val s1Delta = s1Result.diff.exerciseDeltas.single()
    org.junit.Assert.assertNull(s1Delta.previousKe)
    org.junit.Assert.assertNull(s1Delta.previousA1eSi)
    org.junit.Assert.assertNotNull(s1Delta.newA1eSi)
    val s1ScaleDelta = s1Delta.muscleScaleDeltas.single()
    org.junit.Assert.assertNull(s1ScaleDelta.previousMsi)
    org.junit.Assert.assertNotNull(s1ScaleDelta.newMsi)
    assertEquals(s1ScaleDelta.newSem * s1ScaleDelta.newMsi!!, s1Delta.newA1eSi!!, 1e-9)

    val session2Inputs = listOf(
      makeInput(makeSet("s2-1", sequenceIndex = 0, effectiveLoadSi = 105.0, rawReactive = 8), ex, ver),
    )
    val s2Result = engine.updateCalibration(
      workingSets = session2Inputs,
      sentiment = WorkoutSentiment.GOOD,
      priorState = s1Result.updatedSnapshot,
      refContenders13w = listOf(makeContender("ex-bench", qualifyingSessionCount = 2, isCurrentReference = true)),
      nowUtcMillis = NOW_UTC + 86_400_000L,
    )
    val s2Delta = s2Result.diff.exerciseDeltas.single()
    org.junit.Assert.assertNotNull(s2Delta.previousKe)
    org.junit.Assert.assertNotNull(s2Delta.previousA1eSi)
    org.junit.Assert.assertNotNull(s2Delta.newA1eSi)
    val s2ScaleDelta = s2Delta.muscleScaleDeltas.single()
    assertEquals(s1ScaleDelta.newMsi!!, s2ScaleDelta.previousMsi!!, 1e-9)
    assertEquals(s2ScaleDelta.previousSem!! * s2ScaleDelta.previousMsi!!, s2Delta.previousA1eSi!!, 1e-9)
    assertEquals(s2ScaleDelta.newSem * s2ScaleDelta.newMsi!!, s2Delta.newA1eSi!!, 1e-9)
  }
}
