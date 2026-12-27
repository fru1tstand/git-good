package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.engine.xp.bucketb.BucketBTestFixtures.commitSet
import me.fru1t.gitgood.engine.xp.bucketb.BucketBTestFixtures.exercise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SessionFeedbackAndWeeklyTest {

  private val today = LocalDate.of(2026, 3, 15)
  private val season = SeasonId.of(2026, 1)

  @Test
  fun antiFarmingSessionFeedback_scalesWithRAndStimulusShare() {
    val exercises = (1..12).map { i -> exercise("ex-$i", "ver-1", rir = RirFeedback.MODERATE) }
    val setsByEx = exercises.associate { ex -> ex.id to listOf(commitSet(ex.id, "ver-1", 0.4)) }

    val xpAtQuarterRatio = SessionFeedbackCalculator.computeSessionFeedbackXp(
      exercises = exercises,
      setsByExerciseId = setsByEx,
      overallSentiment = WorkoutSentiment.GOOD,
      capacityRatio = 0.25,
    )
    assertEquals(8, xpAtQuarterRatio)

    // Partial feedback: 1 of 2 equal-stimulus exercises rated, no sentiment, cut short -> 12 XP
    val partialExercises = listOf(
      exercise("a", "ver-1", rir = RirFeedback.HARD, isCutShort = false),
      exercise("b", "ver-1", rir = null, isCutShort = true),
    )
    val partialSets = mapOf(
      "a" to listOf(commitSet("a", "ver-1", 3.0)),
      "b" to listOf(commitSet("b", "ver-1", 3.0)),
    )
    val partialXp = SessionFeedbackCalculator.computeSessionFeedbackXp(
      exercises = partialExercises,
      setsByExerciseId = partialSets,
      overallSentiment = null,
      capacityRatio = 1.5,
    )
    assertEquals(12, partialXp)
  }

  @Test
  fun branchCompletionBonus_excludesInjuredAndRenormalizesTargets() {
    val fullTargets = MajorMuscleGroup.entries.associateWith {
      when (it) {
        MajorMuscleGroup.CHEST -> 0.40
        MajorMuscleGroup.BACK -> 0.40
        MajorMuscleGroup.LEGS -> 0.20
        else -> 0.0
      }
    }
    val actual = mapOf(
      MajorMuscleGroup.CHEST to 50.0,
      MajorMuscleGroup.BACK to 50.0,
      MajorMuscleGroup.LEGS to 0.0,
    )
    val score = CycleAndWeeklyBonusCalculator.computeBranchCycleBalanceScore(
      actualCycleStimulus = actual,
      targetShares = fullTargets,
      injuredMuscles = setOf(MajorMuscleGroup.LEGS),
    )
    assertEquals(1.0, score, 1e-9)
    assertEquals(150, CycleAndWeeklyBonusCalculator.computeBranchCompletionXp(score))

    val zeroBalance = CycleAndWeeklyBonusCalculator.computeBranchCycleBalanceScore(
      actualCycleStimulus = mapOf(MajorMuscleGroup.BICEPS to 10.0),
      targetShares = fullTargets,
      injuredMuscles = emptySet(),
    )
    assertEquals(0.0, zeroBalance, 1e-9)
    assertEquals(40, CycleAndWeeklyBonusCalculator.computeBranchCompletionXp(zeroBalance))
    assertEquals(50, CycleAndWeeklyBonusCalculator.computeSequentialBranchXp(true))

    val defaultTargets = MajorMuscleGroup.defaultNonagonTargetShares()
    assertEquals(0.22, defaultTargets.getValue(MajorMuscleGroup.LEGS), 1e-9)
    val perfectDefaultScore = CycleAndWeeklyBonusCalculator.computeBranchCycleBalanceScore(
      actualCycleStimulus = defaultTargets.mapValues { it.value * 100.0 },
      targetShares = defaultTargets,
      injuredMuscles = emptySet(),
    )
    assertEquals(1.0, perfectDefaultScore, 1e-9)
  }

  @Test
  fun weeklyCloseBonus_awards35XpOnlyWhenAllNonInjuredMusclesReach015() {
    val allActive = MajorMuscleGroup.entries.associateWith { 0.15 }
    val entry = CycleAndWeeklyBonusCalculator.computeWeeklyCloseBonus(
      weekEndDate = today,
      seasonId = season,
      capacities = allActive,
      injuredMuscles = emptySet(),
      nowUtcMillis = 5_000L,
    )
    assertNotNull(entry)
    assertEquals(35, entry!!.xpDelta)
    assertEquals(XpBucket.B, entry.bucket)
    assertEquals(LedgerSourceType.WEEKLY_CLOSE, entry.sourceType)
    assertNull(entry.muscleId)

    val injuredBelow = allActive + (MajorMuscleGroup.LEGS to 0.05)
    assertNotNull(
      CycleAndWeeklyBonusCalculator.computeWeeklyCloseBonus(
        weekEndDate = today,
        seasonId = season,
        capacities = injuredBelow,
        injuredMuscles = setOf(MajorMuscleGroup.LEGS),
        nowUtcMillis = 5_000L,
      ),
    )
    assertNull(
      CycleAndWeeklyBonusCalculator.computeWeeklyCloseBonus(
        weekEndDate = today,
        seasonId = season,
        capacities = injuredBelow,
        injuredMuscles = emptySet(),
        nowUtcMillis = 5_000L,
      ),
    )
  }

  @Test
  fun bodyweightCheckin_awards20XpAtMostOncePerLocalDate() {
    val first = CycleAndWeeklyBonusCalculator.computeBodyweightCheckinLedgerEntry(
      localDate = today,
      seasonId = season,
      countsTowardSeasonal = true,
      hasExistingCheckinXpOnDate = false,
      nowUtcMillis = 9_000L,
    )
    assertNotNull(first)
    assertEquals(20, first!!.xpDelta)
    assertNull(
      CycleAndWeeklyBonusCalculator.computeBodyweightCheckinLedgerEntry(
        localDate = today,
        seasonId = season,
        countsTowardSeasonal = true,
        hasExistingCheckinXpOnDate = true,
        nowUtcMillis = 9_000L,
      ),
    )
  }
}
