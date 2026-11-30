package me.fru1t.gitgood.engine.xp.bucketa

import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.SetAttributes
import org.junit.Assert.assertEquals
import org.junit.Test

class BucketAAuditAndDriftTest {

  @Test
  fun referenceSessionAuditMatchesExact582And611XpWithZeroDrift() {
    // Reference Session (XP_ECONOMY.md §6):
    // 6 exercises (S_ex=3.0 -> S_ex_norm=1.0 each), 18 working sets: 18.0 primary + 3.5 secondary = 21.5
    // 4 Successes (80) + 2 Failures (15 + 10 = 25), M_cap = 1.0, 2 Crits (90) -> 582 XP (1.05x -> 611 XP)
    val exSpecs = listOf(
      Triple("ex1", mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.TRICEPS to 0.5), false),
      Triple("ex2", mapOf(MajorMuscleGroup.CHEST to 1.0, MajorMuscleGroup.SHOULDERS to 0.35), false),
      Triple("ex3", mapOf(MajorMuscleGroup.BACK to 1.0, MajorMuscleGroup.BICEPS to 0.3166666667), false),
      Triple("ex4", mapOf(MajorMuscleGroup.BACK to 1.0), false),
      Triple("ex5", mapOf(MajorMuscleGroup.SHOULDERS to 1.0), true),
      Triple("ex6", mapOf(MajorMuscleGroup.CHEST to 1.0), true),
    )
    val versions = mutableMapOf<String, ExerciseVersion>()
    val exercises = mutableListOf<CommitExercise>()
    val setsByEx = mutableMapOf<String, List<CommitSet>>()

    exSpecs.forEachIndexed { idx, (exId, weights, hasFailure) ->
      val verId = "ver_$exId"
      versions[verId] = BucketATestFixtures.version(verId, exId, weights)
      exercises += BucketATestFixtures.commitExercise("ce_$exId", exId, verId, idx)
      setsByEx["ce_$exId"] = (0 until 3).map { sIdx ->
        BucketATestFixtures.commitSet(
          id = "set_${exId}_$sIdx",
          commitExerciseId = "ce_$exId",
          versionId = verId,
          seq = sIdx,
          stimulus = 1.0,
          attributes = SetAttributes(failure = hasFailure && sIdx == 2),
          prFlags = if (exId == "ex1" && sIdx == 0) {
            PrFlags(setOf(PrType.ANCHOR_AT_REACTIVE))
          } else {
            PrFlags()
          },
        )
      }
    }

    val seg = BucketATestFixtures.segmentInput(
      id = "seg_ref",
      exercises = exercises,
      setsByExerciseId = setsByEx,
      versionsById = versions,
      systemicLoad = 10.0,
      expectedSystemicLoad = 10.0,
      capacityHighMuscles = setOf(MajorMuscleGroup.BACK),
    )

    val unmultiplied = BucketACalculator.computeDayBucketA(
      daySegments = listOf(seg),
      multiplierInputs = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 0),
    )
    assertEquals(1.0, unmultiplied.mCapFactor, 1e-9)
    assertEquals(582, unmultiplied.totalBucketAXp)
    assertEquals(582, unmultiplied.perMuscleXp.values.sum())

    val multiplied = BucketACalculator.computeDayBucketA(
      daySegments = listOf(seg),
      multiplierInputs = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 2),
    )
    assertEquals(1.05, multiplied.multiplierBreakdown.combinedMultiplier, 1e-9)
    assertEquals(611, multiplied.totalBucketAXp)
    assertEquals(611, multiplied.perMuscleXp.values.sum())
  }

  @Test
  fun antiFarmingAuditMatches89XpWithLowEffortAndLowMCap() {
    val versions = mutableMapOf<String, ExerciseVersion>()
    val exercises = mutableListOf<CommitExercise>()
    val setsByEx = mutableMapOf<String, List<CommitSet>>()

    for (i in 1..12) {
      val exId = "ex_$i"
      val verId = "ver_$i"
      val muscle = MajorMuscleGroup.entries[i % MajorMuscleGroup.entries.size]
      versions[verId] = BucketATestFixtures.version(verId, exId, mapOf(muscle to 1.0))
      exercises += BucketATestFixtures.commitExercise("ce_$i", exId, verId, i)
      setsByEx["ce_$i"] = listOf(
        BucketATestFixtures.commitSet(
          id = "s_$i",
          commitExerciseId = "ce_$i",
          versionId = verId,
          seq = 0,
          stimulus = 0.4,
        ),
      )
    }

    val seg = BucketATestFixtures.segmentInput(
      id = "seg_farm",
      exercises = exercises,
      setsByExerciseId = setsByEx,
      versionsById = versions,
      systemicLoad = 2.5,
      expectedSystemicLoad = 10.0,
    )

    val result = BucketACalculator.computeDayBucketA(
      daySegments = listOf(seg),
      multiplierInputs = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 0),
    )
    assertEquals(0.75, result.mCapFactor, 1e-9)
    assertEquals(89, result.totalBucketAXp)
    assertEquals(89, result.perMuscleXp.values.sum())
  }

  @Test
  fun largestRemainderGuaranteesZeroRoundingDriftAcrossFractionalMultiMuscleSplits() {
    val ver = BucketATestFixtures.version(
      "v_comp",
      "ex_comp",
      mapOf(
        MajorMuscleGroup.LEGS to 1.0,
        MajorMuscleGroup.BACK to 0.35,
        MajorMuscleGroup.CORE to 0.25,
      ),
    )
    val seg = BucketATestFixtures.segmentInput(
      id = "seg_frac",
      exercises = listOf(BucketATestFixtures.commitExercise("ce1", "ex_comp", "v_comp", 0)),
      setsByExerciseId = mapOf(
        "ce1" to (0 until 4).map { idx ->
          BucketATestFixtures.commitSet(
            id = "s_$idx",
            commitExerciseId = "ce1",
            versionId = "v_comp",
            seq = idx,
            stimulus = 1.23,
            prFlags = if (idx == 0) PrFlags(setOf(PrType.ESTIMATED_MAX)) else PrFlags(),
          )
        },
      ),
      versionsById = mapOf("v_comp" to ver),
      systemicLoad = 12.0,
      expectedSystemicLoad = 10.0,
    )

    for (r in listOf(0.25, 0.63, 1.0, 1.77, 2.85)) {
      val result = BucketACalculator.computeDayBucketA(
        daySegments = listOf(seg),
        multiplierInputs = MultiplierInputs(activeMuscleRatio = 0.59, consecutiveOverloadCommits = 2),
        overrideCapacityRatioR = r,
      )
      assertEquals(
        "Zero drift failed at r=$r",
        result.totalBucketAXp,
        result.perMuscleXp.values.sum(),
      )
    }
  }
}
