package me.fru1t.gitgood.engine.xp.ledger

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.MultiplierInputs
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.PrType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.engine.xp.bucketb.BucketBBonusCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DayDeltaMonotonicityTest {

  private val date = LocalDate.of(2026, 2, 10)
  private val seasonId = SeasonId.of(2026, 1)
  private val engine = XpLedgerEngineImpl()
  private val zeroMult = MultiplierInputs(activeMuscleRatio = 0.0, consecutiveOverloadCommits = 0)

  @Test
  fun sameDayMultiSegmentCommit_neverEmitsNegativeDeltasDespiteCycleBonusTaperAndUnratedSecondSegment() {
    val chestVer = LedgerTestFixtures.version("v-chest", "ex-bench", mapOf(MajorMuscleGroup.CHEST to 1.0))
    val legsVer = LedgerTestFixtures.version("v-legs", "ex-squat", mapOf(MajorMuscleGroup.LEGS to 1.0))
    val exChest = LedgerTestFixtures.exercise("ce-1", "ex-bench", chestVer.id, rir = RirFeedback.MODERATE)
    val exLegs = LedgerTestFixtures.exercise("ce-2", "ex-squat", legsVer.id, rir = null, isCutShort = true)

    val seg1 = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-1", commitId = "c-1", segmentIndex = 0, templateId = "tpl-chest", sentiment = WorkoutSentiment.GOOD),
      exercises = listOf(exChest),
      setsByExerciseId = mapOf(
        exChest.id to listOf(
          LedgerTestFixtures.commitSet("s-1", exChest.id, chestVer.id, stimulus = 3.0, prFlags = PrFlags(setOf(PrType.ESTIMATED_MAX))),
        ),
      ),
      versionsById = mapOf(chestVer.id to chestVer),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 10.0),
      expectedMuscleLoads = mapOf(MajorMuscleGroup.CHEST to 10.0),
      systemicLoad = 10.0,
      expectedSystemicLoad = 10.0,
    ).copy(
      sequentialTemplateEarned = true,
      isFirstCommitOfWeek = true,
    )

    val step1 = engine.computeDayAggregationDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      dayFinalizedSegments = listOf(seg1),
      priorDayLedger = emptyList(),
      streakState = StreakState(effectiveStreak = 2.0, lastActiveLocalDate = date.minusDays(1)),
      multipliers = zeroMult,
      nowUtcMillis = 1_000L,
    )
    assertTrue(step1.newLedgerEntries.any { it.id.contains("_b_cycle_") && it.xpDelta == 20 })

    // seg2 drives day r = 40/20 = 2.0 (> 1.8 M_cap taper), has null sentiment, unrated & cut-short exercise,
    // and simulates seg1 passing default cycle/first-commit flags in day-input collection.
    val seg2 = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-2", commitId = "c-1", segmentIndex = 1, templateId = "tpl-legs", sentiment = null),
      exercises = listOf(exLegs),
      setsByExerciseId = mapOf(
        exLegs.id to listOf(LedgerTestFixtures.commitSet("s-2", exLegs.id, legsVer.id, stimulus = 4.0)),
      ),
      versionsById = mapOf(legsVer.id to legsVer),
      muscleLoads = mapOf(MajorMuscleGroup.LEGS to 30.0),
      expectedMuscleLoads = mapOf(MajorMuscleGroup.LEGS to 10.0),
      systemicLoad = 30.0,
      expectedSystemicLoad = 10.0,
    )

    val step2 = engine.computeDayAggregationDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      dayFinalizedSegments = listOf(
        seg1.copy(sequentialTemplateEarned = false, isFirstCommitOfWeek = false),
        seg2,
      ),
      priorDayLedger = step1.newLedgerEntries,
      streakState = step1.updatedStreakState,
      multipliers = zeroMult,
      nowUtcMillis = 2_000L,
    )

    assertTrue("COMMIT must never emit negative deltas: ${step2.newLedgerEntries}", step2.newLedgerEntries.all { it.xpDelta >= 0 })
    assertTrue(step2.bucketBDeltaXp >= 0)
    assertTrue(step2.newLedgerEntries.filter { it.muscleId == MajorMuscleGroup.CHEST }.sumOf { it.xpDelta } >= 0)
  }

  @Test
  fun multiMuscleAndFeedbackRemainMonotonicAcrossDistinctSameDaySegments() {
    val chestVer = LedgerTestFixtures.version("v-chest", "ex-bench", mapOf(MajorMuscleGroup.CHEST to 1.0))
    val backVer = LedgerTestFixtures.version("v-back", "ex-row", mapOf(MajorMuscleGroup.BACK to 1.0))
    val exChest = LedgerTestFixtures.exercise("ce-1", "ex-bench", chestVer.id, rir = RirFeedback.MODERATE)
    val exBack = LedgerTestFixtures.exercise("ce-2", "ex-row", backVer.id, rir = RirFeedback.HARD)
    val exChestLight = LedgerTestFixtures.exercise("ce-3", "ex-bench", chestVer.id, rir = null, isCutShort = true)

    val seg1 = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-1", templateId = "tpl-a", sentiment = WorkoutSentiment.GOOD),
      exercises = listOf(exChest, exBack),
      setsByExerciseId = mapOf(
        exChest.id to listOf(LedgerTestFixtures.commitSet("s-1", exChest.id, chestVer.id, stimulus = 3.0)),
        exBack.id to listOf(LedgerTestFixtures.commitSet("s-2", exBack.id, backVer.id, stimulus = 3.0)),
      ),
      versionsById = mapOf(chestVer.id to chestVer, backVer.id to backVer),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 3.0, MajorMuscleGroup.BACK to 3.0),
      expectedMuscleLoads = mapOf(MajorMuscleGroup.CHEST to 10.0, MajorMuscleGroup.BACK to 10.0),
    )

    val single = BucketBBonusCalculator.computeDayBucketB(listOf(seg1), streakXp = 25, dayCapacityRatio = 1.0)
    assertEquals(20, single.multiMuscleXp)
    assertEquals(32, single.sessionFeedbackXp)

    // Second template also expects CHEST=10.0 but delivers only 1.0 -> combined CHEST ratio = 4/20 = 20% < 25%.
    val seg2 = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-2", templateId = "tpl-b", sentiment = null),
      exercises = listOf(exChestLight),
      setsByExerciseId = mapOf(
        exChestLight.id to listOf(LedgerTestFixtures.commitSet("s-3", exChestLight.id, chestVer.id, stimulus = 1.0)),
      ),
      versionsById = mapOf(chestVer.id to chestVer),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 1.0),
      expectedMuscleLoads = mapOf(MajorMuscleGroup.CHEST to 10.0),
    )

    val combined = BucketBBonusCalculator.computeDayBucketB(listOf(seg1, seg2), streakXp = 25, dayCapacityRatio = 1.0)
    assertTrue(combined.multiMuscleXp >= single.multiMuscleXp)
    assertTrue(combined.sessionFeedbackXp >= single.sessionFeedbackXp)
  }

  @Test
  fun hardDeleteAndAmendDown_stillReverseSignedDeltasAndPreserveCycleEntriesOnAmend() {
    val chestVer = LedgerTestFixtures.version("v-chest", "ex-bench", mapOf(MajorMuscleGroup.CHEST to 1.0))
    val exChest = LedgerTestFixtures.exercise("ce-1", "ex-bench", chestVer.id)
    val seg1 = LedgerTestFixtures.segmentInput(
      segment = LedgerTestFixtures.segment("seg-1", commitId = "c-1", templateId = "tpl-a"),
      exercises = listOf(exChest),
      setsByExerciseId = mapOf(exChest.id to listOf(LedgerTestFixtures.commitSet("s-1", exChest.id, chestVer.id, stimulus = 4.0))),
      versionsById = mapOf(chestVer.id to chestVer),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 10.0),
      expectedMuscleLoads = mapOf(MajorMuscleGroup.CHEST to 10.0),
    ).copy(sequentialTemplateEarned = true)

    val commitStep = engine.computeDayAggregationDelta(
      date, seasonId, true, listOf(seg1), emptyList(), StreakState(), zeroMult, 1_000L,
    )
    assertTrue(commitStep.newLedgerEntries.any { it.id.contains("_b_cycle_") && it.xpDelta == 20 })

    // Amend down (reduced stimulus) with sequentialTemplateEarned still in flags: does NOT re-award cycle bonus
    val reducedSeg = seg1.copy(
      setsByExerciseId = mapOf(exChest.id to listOf(LedgerTestFixtures.commitSet("s-1", exChest.id, chestVer.id, stimulus = 1.0))),
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 3.0),
      systemicLoad = 3.0,
    )
    val amendRes = engine.computeAmendOrDeleteDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = true,
      remainingDayFinalizedSegments = listOf(reducedSeg),
      priorDayLedger = commitStep.newLedgerEntries,
      streakState = commitStep.updatedStreakState,
      multipliers = zeroMult,
      nowUtcMillis = 2_000L,
      attributedCommitId = "c-1",
      attributedSegmentId = "seg-1",
    )
    assertTrue(amendRes.newLedgerEntries.any { it.sourceType == LedgerSourceType.AMEND_DELTA && it.xpDelta < 0 })
    assertFalse(amendRes.newLedgerEntries.any { it.id.contains("_b_cycle_") })

    // Hard delete (empty remaining segments) reverses ALL prior XP including _b_cycle_
    val deleteRes = engine.computeAmendOrDeleteDelta(
      localDate = date,
      seasonId = seasonId,
      countsTowardSeasonal = false,
      remainingDayFinalizedSegments = emptyList(),
      priorDayLedger = commitStep.newLedgerEntries,
      streakState = commitStep.updatedStreakState,
      multipliers = zeroMult,
      nowUtcMillis = 3_000L,
      attributedCommitId = "c-1",
      attributedSegmentId = null,
    )
    assertTrue(deleteRes.newLedgerEntries.all { it.sourceType == LedgerSourceType.AMEND_DELTA && it.xpDelta < 0 })
    assertEquals(-commitStep.totalDeltaXp, deleteRes.totalDeltaXp)
  }
}
