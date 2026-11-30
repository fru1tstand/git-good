package me.fru1t.gitgood.engine.xp.bucketb

import java.time.DayOfWeek
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.engine.xp.bucketb.BucketBTestFixtures.commitSet
import me.fru1t.gitgood.engine.xp.bucketb.BucketBTestFixtures.exercise
import me.fru1t.gitgood.engine.xp.bucketb.BucketBTestFixtures.segment
import me.fru1t.gitgood.engine.xp.bucketb.BucketBTestFixtures.version
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BucketBBonusCalculatorTest {

  private val today = LocalDate.of(2026, 3, 15)

  @Test
  fun referenceSessionBucketBAudit_totalsExact192Xp() {
    val chestVer = version("ver-chest", MajorMuscleGroup.CHEST)
    val backVer = version("ver-back", MajorMuscleGroup.BACK)
    val shouldersVer = version("ver-shoulders", MajorMuscleGroup.SHOULDERS)

    val exercises = listOf(
      exercise("ex-1", chestVer.id, RirFeedback.MODERATE),
      exercise("ex-2", backVer.id, RirFeedback.HARD),
      exercise("ex-3", shouldersVer.id, RirFeedback.EASY),
    )
    val setsByEx = exercises.associate { ex ->
      ex.id to listOf(commitSet(ex.id, ex.exerciseVersionId, stimulus = 3.0))
    }

    val segInput = DaySegmentXpInput(
      segment = segment(sentiment = WorkoutSentiment.GOOD),
      exercises = exercises,
      setsByExerciseId = setsByEx,
      versionsById = mapOf(
        chestVer.id to chestVer,
        backVer.id to backVer,
        shouldersVer.id to shouldersVer,
      ),
      muscleLoads = mapOf(
        MajorMuscleGroup.CHEST to 6.0,
        MajorMuscleGroup.BACK to 6.0,
        MajorMuscleGroup.SHOULDERS to 3.0,
      ),
      expectedMuscleLoads = mapOf(
        MajorMuscleGroup.CHEST to 6.0,
        MajorMuscleGroup.BACK to 6.0,
        MajorMuscleGroup.SHOULDERS to 6.0,
      ),
      systemicLoad = 15.0,
      expectedSystemicLoad = 15.0,
      sequentialTemplateEarned = true,
      subRegionL1ImprovementMet = setOf(MajorMuscleGroup.CHEST),
      supersetDensityLiftMet = true,
    )

    val streakXp = StreakCalculator.computeDailyStreakXp(effectiveStreakAfterCommit = 5.0)
    val breakdown = BucketBBonusCalculator.computeDayBucketB(
      daySegments = listOf(segInput),
      streakXp = streakXp,
      dayCapacityRatio = 1.0,
    )

    assertEquals(45, breakdown.streakXp)
    assertEquals(32, breakdown.sessionFeedbackXp)
    assertEquals(40, breakdown.multiMuscleXp)
    assertEquals(20, breakdown.sequentialTemplateXp)
    assertEquals(30, breakdown.subRegionBalanceXp)
    assertEquals(25, breakdown.highDensitySupersetXp)
    assertEquals(192, breakdown.totalXp)
  }

  @Test
  fun multiMuscleBonus_requiresPrimaryGroupsAnd25PercentExpectedLoad_cappedAt3() {
    val primaries = setOf(
      MajorMuscleGroup.CHEST,
      MajorMuscleGroup.BACK,
      MajorMuscleGroup.SHOULDERS,
      MajorMuscleGroup.LEGS,
    )
    val expected = mapOf(
      MajorMuscleGroup.CHEST to 10.0,
      MajorMuscleGroup.BACK to 10.0,
      MajorMuscleGroup.SHOULDERS to 10.0,
      MajorMuscleGroup.LEGS to 10.0,
      MajorMuscleGroup.TRICEPS to 4.0,
    )

    assertEquals(
      0,
      BucketBBonusCalculator.computeMultiMuscleSessionXp(
        primaries,
        mapOf(MajorMuscleGroup.CHEST to 5.0, MajorMuscleGroup.BACK to 2.0, MajorMuscleGroup.TRICEPS to 4.0),
        expected,
      ),
    )
    assertEquals(
      20,
      BucketBBonusCalculator.computeMultiMuscleSessionXp(
        primaries,
        mapOf(MajorMuscleGroup.CHEST to 2.5, MajorMuscleGroup.BACK to 2.5),
        expected,
      ),
    )
    assertEquals(
      40,
      BucketBBonusCalculator.computeMultiMuscleSessionXp(
        primaries,
        mapOf(
          MajorMuscleGroup.CHEST to 3.0,
          MajorMuscleGroup.BACK to 3.0,
          MajorMuscleGroup.SHOULDERS to 3.0,
          MajorMuscleGroup.LEGS to 3.0,
        ),
        expected,
      ),
    )
  }

  @Test
  fun shakeOffRust_density_smartImproviser_andFirstCommitOfWeek() {
    assertTrue(
      BucketBBonusCalculator.isShakeOffRustEligible(
        evalDate = today,
        priorNeglectRatio = 0.20,
        sessionCountForMuscle = 6,
        sessionLoad = 5.0,
        expectedSessionLoad = 10.0,
        lastAwardedLocalDate = today.minusDays(14),
      ),
    )
    assertFalse(
      BucketBBonusCalculator.isShakeOffRustEligible(
        evalDate = today,
        priorNeglectRatio = 0.20,
        sessionCountForMuscle = 5,
        sessionLoad = 5.0,
        expectedSessionLoad = 10.0,
        lastAwardedLocalDate = null,
      ),
    )
    assertFalse(
      BucketBBonusCalculator.isShakeOffRustEligible(
        evalDate = today,
        priorNeglectRatio = 0.20,
        sessionCountForMuscle = 6,
        sessionLoad = 5.0,
        expectedSessionLoad = 10.0,
        lastAwardedLocalDate = today.minusDays(13),
      ),
    )
    assertEquals(
      70,
      BucketBBonusCalculator.computeShakeOffRustXp(setOf(MajorMuscleGroup.LEGS, MajorMuscleGroup.BACK)),
    )

    assertTrue(BucketBBonusCalculator.isHighDensitySupersetMet(true, 110.0, 100.0))
    assertFalse(BucketBBonusCalculator.isHighDensitySupersetMet(true, 109.0, 100.0))
    assertFalse(BucketBBonusCalculator.isHighDensitySupersetMet(false, 130.0, 100.0))

    assertTrue(BucketBBonusCalculator.isSmartImproviserMet(true, 80.0, 100.0))
    assertFalse(BucketBBonusCalculator.isSmartImproviserMet(true, 79.0, 100.0))

    val wednesday = LocalDate.of(2026, 3, 11)
    assertTrue(
      BucketBBonusCalculator.isFirstQualifyingCommitOfWeek(
        commitDate = wednesday,
        weekStartDay = DayOfWeek.MONDAY,
        priorQualifyingCommitDates = listOf(LocalDate.of(2026, 3, 8)),
        hasQualifyingWorkingSet = true,
      ),
    )
    assertFalse(
      BucketBBonusCalculator.isFirstQualifyingCommitOfWeek(
        commitDate = wednesday,
        weekStartDay = DayOfWeek.MONDAY,
        priorQualifyingCommitDates = listOf(LocalDate.of(2026, 3, 9)),
        hasQualifyingWorkingSet = true,
      ),
    )
  }
}
