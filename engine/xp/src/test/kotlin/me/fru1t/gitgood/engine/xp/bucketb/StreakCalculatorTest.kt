package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.StreakState
import me.fru1t.gitgood.core.contracts.character.StreakStatus
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StreakCalculatorTest {

  private val baseDate = LocalDate.of(2026, 3, 1)

  @Test
  fun deriveFreeRestAllowed_maps42dCadenceTo1Through3Days() {
    assertEquals(1, StreakCalculator.deriveFreeRestAllowed(30))
    assertEquals(1, StreakCalculator.deriveFreeRestAllowed(26))
    assertEquals(2, StreakCalculator.deriveFreeRestAllowed(20))
    assertEquals(2, StreakCalculator.deriveFreeRestAllowed(16))
    assertEquals(3, StreakCalculator.deriveFreeRestAllowed(12))
    assertEquals(3, StreakCalculator.deriveFreeRestAllowed(0))
  }

  @Test
  fun isQualifyingStreakDay_rejectsSoleZeroRepAndWarmupOnlySets() {
    val zeroRepWorking = commitSet(rawReactive = 0, attributes = SetAttributes(failure = true))
    val warmupWithReps = commitSet(rawReactive = 10, attributes = SetAttributes(warmup = true))
    val normalWorking = commitSet(rawReactive = 8, attributes = SetAttributes())
    val unilateralWorking = commitSet(
      rawReactive = 0,
      isUnilateralSplit = true,
      actualReactiveLeft = 6,
      actualReactiveRight = 6,
    )

    assertFalse(StreakCalculator.isQualifyingStreakDay(listOf(zeroRepWorking)))
    assertFalse(StreakCalculator.isQualifyingStreakDay(listOf(warmupWithReps)))
    assertTrue(StreakCalculator.isQualifyingStreakDay(listOf(zeroRepWorking, normalWorking)))
    assertTrue(StreakCalculator.isQualifyingStreakDay(listOf(unilateralWorking)))
  }

  @Test
  fun rollDailyStreak_graceDecayThroughDay7_andHardResetOnDay8() {
    var state = StreakState(
      effectiveStreak = 10.0,
      consecutiveMissedDays = 0,
      freeRestAllowed = 2,
      freeRestRemaining = 2,
      lastActiveLocalDate = baseDate,
    )

    // Missed days 1 & 2: absorbed by 2-day personal rest grace
    val day1 = StreakCalculator.rollDailyStreak(baseDate.plusDays(1), false, emptyList(), state)
    assertEquals(StreakStatus.ACTIVE, day1.status)
    assertEquals(10.0, day1.updatedState.effectiveStreak, 1e-9)
    assertEquals(1, day1.updatedState.freeRestRemaining)
    assertEquals(1, day1.updatedState.consecutiveMissedDays)
    state = day1.updatedState

    val day2 = StreakCalculator.rollDailyStreak(baseDate.plusDays(2), false, emptyList(), state)
    assertEquals(StreakStatus.ACTIVE, day2.status)
    assertEquals(10.0, day2.updatedState.effectiveStreak, 1e-9)
    assertEquals(0, day2.updatedState.freeRestRemaining)
    assertEquals(2, day2.updatedState.consecutiveMissedDays)
    state = day2.updatedState

    // Missed days 3..7: exponential decay * 0.65 each day (day 7 still decays, not reset)
    var expected = 10.0
    for (offset in 3L..7L) {
      expected *= 0.65
      val res = StreakCalculator.rollDailyStreak(baseDate.plusDays(offset), false, emptyList(), state)
      assertEquals(StreakStatus.DECAYING, res.status)
      assertEquals(expected, res.updatedState.effectiveStreak, 1e-9)
      assertEquals(offset.toInt(), res.updatedState.consecutiveMissedDays)
      assertFalse(res.layoffTriggered)
      state = res.updatedState
    }

    // Missed day 8: hard reset to 0.0
    val day8 = StreakCalculator.rollDailyStreak(baseDate.plusDays(8), false, emptyList(), state)
    assertEquals(StreakStatus.RESET, day8.status)
    assertEquals(0.0, day8.updatedState.effectiveStreak, 1e-9)
    assertEquals(8, day8.updatedState.consecutiveMissedDays)
    assertFalse(day8.layoffTriggered)
  }

  @Test
  fun rollDailyStreak_vacationAndDeloadFreeze_injuryDoesNotFreeze() {
    val startState = StreakState(
      effectiveStreak = 7.0,
      consecutiveMissedDays = 0,
      freeRestAllowed = 1,
      freeRestRemaining = 0,
      lastActiveLocalDate = baseDate,
    )
    val deload = RecoveryWindow(
      id = "deload-1",
      type = RecoveryWindowType.DELOAD,
      startLocalDate = baseDate.plusDays(1),
      endLocalDate = baseDate.plusDays(7),
    )
    val injury = RecoveryWindow(
      id = "injury-1",
      type = RecoveryWindowType.INJURY,
      startLocalDate = baseDate.plusDays(1),
      endLocalDate = baseDate.plusDays(14),
    )

    val frozen = StreakCalculator.rollDailyStreak(
      date = baseDate.plusDays(1),
      hadWorkoutCommit = false,
      recoveryWindows = listOf(deload),
      priorState = startState,
    )
    assertEquals(StreakStatus.FROZEN_RECOVERY, frozen.status)
    assertEquals(7.0, frozen.updatedState.effectiveStreak, 1e-9)
    assertEquals(0, frozen.updatedState.consecutiveMissedDays)

    val injuredMissed = StreakCalculator.rollDailyStreak(
      date = baseDate.plusDays(1),
      hadWorkoutCommit = false,
      recoveryWindows = listOf(injury),
      priorState = startState,
    )
    assertEquals(StreakStatus.DECAYING, injuredMissed.status)
    assertEquals(7.0 * 0.65, injuredMissed.updatedState.effectiveStreak, 1e-9)
  }

  @Test
  fun rollDailyStreak_layoffTriggeredAt42DaysMissedOr42DayVacation() {
    val preLayoffState = StreakState(
      effectiveStreak = 0.0,
      consecutiveMissedDays = 41,
      freeRestAllowed = 1,
      freeRestRemaining = 0,
      lastActiveLocalDate = baseDate,
    )
    val day42Missed = StreakCalculator.rollDailyStreak(
      date = baseDate.plusDays(42),
      hadWorkoutCommit = false,
      recoveryWindows = emptyList(),
      priorState = preLayoffState,
    )
    assertTrue(day42Missed.layoffTriggered)

    val longVacation = RecoveryWindow(
      id = "vac-1",
      type = RecoveryWindowType.VACATION,
      startLocalDate = baseDate,
      endLocalDate = baseDate.plusDays(50),
    )
    val vacDay41 = StreakCalculator.rollDailyStreak(
      date = baseDate.plusDays(40),
      hadWorkoutCommit = false,
      recoveryWindows = listOf(longVacation),
      priorState = StreakState(effectiveStreak = 5.0),
    )
    assertFalse(vacDay41.layoffTriggered)

    val vacDay42 = StreakCalculator.rollDailyStreak(
      date = baseDate.plusDays(41),
      hadWorkoutCommit = false,
      recoveryWindows = listOf(longVacation),
      priorState = StreakState(effectiveStreak = 5.0),
    )
    assertEquals(StreakStatus.FROZEN_RECOVERY, vacDay42.status)
    assertTrue(vacDay42.layoffTriggered)
  }

  @Test
  fun rollDailyStreak_qualifyingCommitIncrementsOncePerDayAndReplenishesGrace() {
    val prior = StreakState(
      effectiveStreak = 4.0,
      consecutiveMissedDays = 2,
      freeRestAllowed = 2,
      freeRestRemaining = 0,
      lastActiveLocalDate = baseDate,
    )
    val commitDate = baseDate.plusDays(3)
    val first = StreakCalculator.rollDailyStreak(commitDate, true, emptyList(), prior)
    assertEquals(StreakStatus.ACTIVE, first.status)
    assertEquals(5.0, first.updatedState.effectiveStreak, 1e-9)
    assertEquals(0, first.updatedState.consecutiveMissedDays)
    assertEquals(2, first.updatedState.freeRestRemaining)

    // Same-day second segment does not double-increment streak
    val second = StreakCalculator.rollDailyStreak(commitDate, true, emptyList(), first.updatedState)
    assertEquals(5.0, second.updatedState.effectiveStreak, 1e-9)
  }

  @Test
  fun computeDailyStreakXp_andDisplayStreakDays_matchSpec() {
    assertEquals(0, StreakCalculator.computeDailyStreakXp(0.0))
    assertEquals(25, StreakCalculator.computeDailyStreakXp(1.0))
    assertEquals(45, StreakCalculator.computeDailyStreakXp(5.0))
    assertEquals(70, StreakCalculator.computeDailyStreakXp(10.0))
    assertEquals(70, StreakCalculator.computeDailyStreakXp(50.0))
    assertEquals(0, StreakCalculator.computeDailyStreakXp(5.0, isQualifyingCommitDay = false))

    assertEquals(0, StreakCalculator.displayStreakDays(0.0))
    assertEquals(1, StreakCalculator.displayStreakDays(0.45))
    assertEquals(1, StreakCalculator.displayStreakDays(1.0))
    assertEquals(5, StreakCalculator.displayStreakDays(5.9))
  }

  private fun commitSet(
    rawReactive: Int,
    attributes: SetAttributes = SetAttributes(),
    isUnilateralSplit: Boolean = false,
    actualReactiveLeft: Int? = null,
    actualReactiveRight: Int? = null,
  ): CommitSet = CommitSet(
    id = "set-1",
    commitExerciseId = "ex-1",
    sequenceIndex = 0,
    exerciseVersionId = "ver-1",
    rawAnchor = 60.0,
    rawReactive = rawReactive,
    isUnilateralSplit = isUnilateralSplit,
    actualReactiveLeft = actualReactiveLeft,
    actualReactiveRight = actualReactiveRight,
    stationSnapshot = StationSnapshot(loadMode = LoadMode.COMBINED_BILATERAL),
    effectiveLoadSi = 60.0,
    attributes = attributes,
    completedAtUtc = 1_000L,
    setStimulus = if (rawReactive > 0 && !attributes.warmup) 1.0 else 0.0,
  )
}
