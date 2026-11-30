package me.fru1t.gitgood.engine.xp.bucketa

import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SetAttributes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BucketACalculatorTest {

  @Test
  fun warmupAndSoleZeroRepSetsEarnZeroXpAndCutShortEarnsZeroOutcome() {
    val ver = BucketATestFixtures.version("v1", "ex1", mapOf(MajorMuscleGroup.LEGS to 1.0))
    val exZeroRep = BucketATestFixtures.commitExercise("ce_zero", "ex1", "v1", 0)
    val exWarmupOnly = BucketATestFixtures.commitExercise("ce_warm", "ex2", "v1", 1)
    val exCutShort = BucketATestFixtures.commitExercise("ce_cut", "ex3", "v1", 2, isCutShort = true)

    val seg = BucketATestFixtures.segmentInput(
      id = "seg1",
      exercises = listOf(exZeroRep, exWarmupOnly, exCutShort),
      setsByExerciseId = mapOf(
        "ce_zero" to listOf(
          BucketATestFixtures.commitSet(
            id = "s_zero",
            commitExerciseId = "ce_zero",
            versionId = "v1",
            seq = 0,
            rawReactive = 0,
            stimulus = 0.0,
            attributes = SetAttributes(failure = true),
            prFlags = PrFlags(setOf(PrType.ANCHOR_AT_REACTIVE)),
          ),
        ),
        "ce_warm" to listOf(
          BucketATestFixtures.commitSet(
            id = "s_warm",
            commitExerciseId = "ce_warm",
            versionId = "v1",
            seq = 0,
            rawReactive = 10,
            stimulus = 1.0,
            attributes = SetAttributes(warmup = true, failure = true),
            prFlags = PrFlags(setOf(PrType.ANCHOR_AT_REACTIVE)),
          ),
        ),
        "ce_cut" to listOf(
          BucketATestFixtures.commitSet(
            id = "s_cut",
            commitExerciseId = "ce_cut",
            versionId = "v1",
            seq = 0,
            rawReactive = 8,
            stimulus = 1.0,
            attributes = SetAttributes(dropSet = true),
            prFlags = PrFlags(setOf(PrType.ANCHOR_AT_REACTIVE)),
          ),
        ),
      ),
      versionsById = mapOf("v1" to ver),
      systemicLoad = 10.0,
      expectedSystemicLoad = 10.0,
    )

    val result = BucketACalculator.computeDayBucketA(
      daySegments = listOf(seg),
      multiplierInputs = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 0),
    )
    assertEquals(18, result.totalBucketAXp)
    assertEquals(18, result.perMuscleXp.getValue(MajorMuscleGroup.LEGS))
    assertEquals(18, result.perMuscleXp.values.sum())
  }

  @Test
  fun outcomeBonusCapsNormAtOnePointFiveAndUsesFloorAfterFirstFailure() {
    val ver = BucketATestFixtures.version("v1", "ex1", mapOf(MajorMuscleGroup.BACK to 1.0))
    val ex1 = BucketATestFixtures.commitExercise("ce1", "ex1", "v1", 0)
    val ex2 = BucketATestFixtures.commitExercise("ce2", "ex2", "v1", 1)
    val ex3 = BucketATestFixtures.commitExercise("ce3", "ex3", "v1", 2)

    val seg = BucketATestFixtures.segmentInput(
      id = "seg_fail",
      exercises = listOf(ex1, ex2, ex3),
      setsByExerciseId = mapOf(
        // S_ex = 6.0 -> S_ex_norm capped at 1.5 -> Base = 108, 1st failure = 15 * 1.5 = 22.5
        "ce1" to listOf(
          BucketATestFixtures.commitSet(
            id = "s1",
            commitExerciseId = "ce1",
            versionId = "v1",
            seq = 0,
            stimulus = 6.0,
            attributes = SetAttributes(failure = true),
          ),
        ),
        // S_ex = 3.0 -> S_ex_norm = 1.0 -> Base = 54, 2nd failure = 10.0
        "ce2" to listOf(
          BucketATestFixtures.commitSet(
            id = "s2",
            commitExerciseId = "ce2",
            versionId = "v1",
            seq = 0,
            stimulus = 3.0,
            attributes = SetAttributes(failure = true),
          ),
        ),
        // S_ex = 3.0 -> S_ex_norm = 1.0 -> Base = 54, 3rd failure = 10.0
        "ce3" to listOf(
          BucketATestFixtures.commitSet(
            id = "s3",
            commitExerciseId = "ce3",
            versionId = "v1",
            seq = 0,
            stimulus = 3.0,
            attributes = SetAttributes(failure = true),
          ),
        ),
      ),
      versionsById = mapOf("v1" to ver),
      systemicLoad = 10.0,
      expectedSystemicLoad = 10.0,
    )

    val result = BucketACalculator.computeDayBucketA(
      daySegments = listOf(seg),
      multiplierInputs = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 0),
    )
    // Base = 12 * 18 = 216; Outcome = 22.5 + 10 + 10 = 42.5 -> 258.5 -> round = 259 (or exact check)
    assertEquals(258.5, result.exactTotalBucketAXp, 1e-9)
    assertEquals(259, result.totalBucketAXp)
    assertEquals(259, result.perMuscleXp.values.sum())
  }

  @Test
  fun perDayCritCapsAndDampenersWorkAcrossSameDaySplitSegments() {
    val verBench = BucketATestFixtures.version(
      "v_bench",
      "ex_bench",
      mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5),
    )
    val seg1 = BucketATestFixtures.segmentInput(
      id = "seg1",
      exercises = listOf(BucketATestFixtures.commitExercise("ce1", "ex_bench", "v_bench", 0)),
      setsByExerciseId = mapOf(
        "ce1" to listOf(
          BucketATestFixtures.commitSet(
            id = "s1",
            commitExerciseId = "ce1",
            versionId = "v_bench",
            seq = 0,
            stimulus = 3.0,
            prFlags = PrFlags(setOf(PrType.ANCHOR_AT_REACTIVE)),
          ),
        ),
      ),
      versionsById = mapOf("v_bench" to verBench),
      systemicLoad = 5.0,
      expectedSystemicLoad = 10.0,
      capacityHighMuscles = setOf(MajorMuscleGroup.CHEST),
    )
    val seg2 = BucketATestFixtures.segmentInput(
      id = "seg2",
      exercises = listOf(BucketATestFixtures.commitExercise("ce2", "ex_bench", "v_bench", 0)),
      setsByExerciseId = mapOf(
        "ce2" to listOf(
          BucketATestFixtures.commitSet(
            id = "s2",
            commitExerciseId = "ce2",
            versionId = "v_bench",
            seq = 0,
            stimulus = 1.0,
            prFlags = PrFlags(setOf(PrType.REACTIVE_AT_ANCHOR)),
          ),
        ),
      ),
      versionsById = mapOf("v_bench" to verBench),
      systemicLoad = 5.0,
      expectedSystemicLoad = 10.0,
      capacityHighMuscles = setOf(MajorMuscleGroup.CHEST),
    )

    val res = BucketACalculator.computeDayBucketA(
      daySegments = listOf(seg1, seg2),
      multiplierInputs = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 0),
      dampenerContext = CapacityHighDampenerContext(
        qualifyingSessionsByMuscle = mapOf(MajorMuscleGroup.CHEST to 3),
        layoffReentryDay = 7,
      ),
      overrideCapacityRatioR = 0.25,
    )

    assertEquals(setOf("ex_bench"), res.prCritExercisesAwarded)
    assertEquals(setOf(MajorMuscleGroup.CHEST), res.capacityHighMusclesAwarded)
    assertEquals(157.25, res.exactTotalBucketAXp, 1e-6)
    assertEquals(157, res.totalBucketAXp)
    assertEquals(157, res.perMuscleXp.values.sum())
    assertTrue(
      res.perMuscleXp.getValue(MajorMuscleGroup.CHEST) >
        res.perMuscleXp.getValue(MajorMuscleGroup.TRICEPS),
    )

    // Cold-start & layoff boundaries
    assertEquals(0.0, BucketACalculator.computeColdStartFactor(0), 1e-9)
    assertEquals(1.0, BucketACalculator.computeColdStartFactor(6), 1e-9)
    assertEquals(1.0 / 14.0, BucketACalculator.computeLayoffRampFactor(1), 1e-9)
    assertEquals(1.0, BucketACalculator.computeLayoffRampFactor(14), 1e-9)
  }
}
