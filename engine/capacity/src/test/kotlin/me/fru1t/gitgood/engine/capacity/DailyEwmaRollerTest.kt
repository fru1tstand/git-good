package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaState
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.XpEconomyConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyEwmaRollerTest {

  private val engine = CapacityEngineImpl()
  private val config = XpEconomyConfig.Default
  private val d0: LocalDate = LocalDate.of(2026, 1, 1)

  @Test
  fun dailyEwmaUsesContinuousDecayAndWeeklyEquivalentRate() {
    val load = DailyLoadInput(
      localDate = d0,
      muscleLoads = mapOf(MajorMuscleGroup.CHEST to 3.0),
      commitCount = 1,
      qualifyingMuscles = setOf(MajorMuscleGroup.CHEST),
    )
    val result = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = d0,
      dailyLoads = mapOf(d0 to load),
      recoveryWindows = emptyList(),
      priorState = DailyEwmaState(),
    )

    val expectedCap = config.ewmaAlpha(42.0) * 3.0 * 7.0
    val expectedAcute = config.ewmaAlpha(7.0) * 3.0 * 7.0

    val chestSnap = result.snapshots.first { it.muscleId == MajorMuscleGroup.CHEST }
    assertEquals(expectedCap, chestSnap.capacity42d, 1e-9)
    assertEquals(expectedAcute, chestSnap.acute7d, 1e-9)
    assertEquals(expectedCap - expectedAcute, chestSnap.freshness, 1e-9)
  }

  @Test
  fun deloadHoldsCapacityFlatWhileAcuteDecaysAndFreshnessRises() {
    val initial = DailyEwmaState(
      capacity42d = mapOf(MajorMuscleGroup.BACK to 10.0),
      acute7d = mapOf(MajorMuscleGroup.BACK to 12.0),
    )
    val deload = RecoveryWindow(
      id = "deload-1",
      type = RecoveryWindowType.DELOAD,
      startLocalDate = d0,
      endLocalDate = d0.plusDays(6),
    )

    val result = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = d0.plusDays(6),
      dailyLoads = emptyMap(),
      recoveryWindows = listOf(deload),
      priorState = initial,
    )

    val finalBack = result.snapshots.last { it.muscleId == MajorMuscleGroup.BACK }
    assertEquals(10.0, finalBack.capacity42d, 1e-9)
    assertTrue(finalBack.acute7d < 12.0)
    assertTrue(finalBack.freshness > -2.0)
    assertEquals(RecoveryMaskBits.DELOAD, finalBack.activeRecoveryMask)
  }

  @Test
  fun vacationUnder42dFreezesDecayWhile42dPlusTriggersLayoff() {
    val initial = DailyEwmaState(
      capacity42d = mapOf(MajorMuscleGroup.LEGS to 14.0),
      acute7d = mapOf(MajorMuscleGroup.LEGS to 9.0),
      consecutiveIdleDays = 5,
    )
    val shortVacation = RecoveryWindow(
      id = "vac-short",
      type = RecoveryWindowType.VACATION,
      startLocalDate = d0,
      endLocalDate = d0.plusDays(9),
    )
    val shortRoll = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = d0.plusDays(9),
      dailyLoads = emptyMap(),
      recoveryWindows = listOf(shortVacation),
      priorState = initial,
    )
    assertEquals(14.0, shortRoll.finalState.capacity42d.getValue(MajorMuscleGroup.LEGS), 1e-9)
    assertEquals(9.0, shortRoll.finalState.acute7d.getValue(MajorMuscleGroup.LEGS), 1e-9)
    assertEquals(5, shortRoll.finalState.consecutiveIdleDays)

    val longVacation = RecoveryWindow(
      id = "vac-long",
      type = RecoveryWindowType.VACATION,
      startLocalDate = d0,
      endLocalDate = d0.plusDays(44),
    )
    val returnDate = d0.plusDays(45)
    val returnCommit = DailyLoadInput(
      localDate = returnDate,
      muscleLoads = mapOf(MajorMuscleGroup.LEGS to 2.0),
      commitCount = 1,
      qualifyingMuscles = setOf(MajorMuscleGroup.LEGS),
    )
    val longRoll = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = returnDate,
      dailyLoads = mapOf(returnDate to returnCommit),
      recoveryWindows = listOf(longVacation),
      priorState = initial,
    )
    val day42Snap = longRoll.snapshots.first {
      it.localDate == d0.plusDays(41) && it.muscleId == MajorMuscleGroup.LEGS
    }
    assertEquals(0.0, day42Snap.acute7d, 1e-9)
    assertEquals(RecoveryMaskBits.LAYOFF_REENTRY, day42Snap.activeRecoveryMask)
    assertEquals(returnDate, longRoll.finalState.layoffReentryStartLocalDate)
  }

  @Test
  fun recoveryPrecedenceEnforcesLayoffOverVacationOverInjuryOverDeload() {
    val initial = DailyEwmaState(
      capacity42d = mapOf(MajorMuscleGroup.SHOULDERS to 10.0, MajorMuscleGroup.CHEST to 10.0),
      acute7d = mapOf(MajorMuscleGroup.SHOULDERS to 8.0, MajorMuscleGroup.CHEST to 8.0),
    )
    val windows = listOf(
      RecoveryWindow("deload", RecoveryWindowType.DELOAD, d0, d0.plusDays(50)),
      RecoveryWindow(
        id = "injury",
        type = RecoveryWindowType.INJURY,
        startLocalDate = d0,
        endLocalDate = d0.plusDays(50),
        targetMuscleIds = setOf(MajorMuscleGroup.SHOULDERS),
      ),
      RecoveryWindow("vac", RecoveryWindowType.VACATION, d0.plusDays(2), d0.plusDays(4)),
    )

    val roll = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = d0.plusDays(50),
      dailyLoads = emptyMap(),
      recoveryWindows = windows,
      priorState = initial,
    )

    val day0Shoulder = roll.snapshots.first { it.localDate == d0 && it.muscleId == MajorMuscleGroup.SHOULDERS }
    val day0Chest = roll.snapshots.first { it.localDate == d0 && it.muscleId == MajorMuscleGroup.CHEST }
    assertEquals(RecoveryMaskBits.INJURY, day0Shoulder.activeRecoveryMask)
    assertEquals(RecoveryMaskBits.DELOAD, day0Chest.activeRecoveryMask)

    val day2Shoulder = roll.snapshots.first { it.localDate == d0.plusDays(2) && it.muscleId == MajorMuscleGroup.SHOULDERS }
    assertEquals(RecoveryMaskBits.VACATION, day2Shoulder.activeRecoveryMask)

    val day44Shoulder = roll.snapshots.first { it.localDate == d0.plusDays(44) && it.muscleId == MajorMuscleGroup.SHOULDERS }
    assertEquals(RecoveryMaskBits.LAYOFF_REENTRY, day44Shoulder.activeRecoveryMask)
    assertEquals(0.0, day44Shoulder.acute7d, 1e-9)

    assertEquals(
      NeglectState.NONE,
      engine.evaluateNeglectState(10.0, 0.5, coldStartSessions = 10, isInjuryFlagged = true),
    )
    assertEquals(
      NeglectState.NEGLECTED,
      engine.evaluateNeglectState(10.0, 2.0, coldStartSessions = 10, isInjuryFlagged = false),
    )
  }

  @Test
  fun subRegionWatermarkResetsUpwardOnlyAfterSevenDaysAndFiveHundredthsDrift() {
    val balanced = mapOf(
      MuscleSubRegion.MID_CHEST to 0.45,
      MuscleSubRegion.UPPER_CHEST to 0.40,
      MuscleSubRegion.LOWER_CHEST to 0.15,
    )
    val skewed = mapOf(
      MuscleSubRegion.MID_CHEST to 1.0,
      MuscleSubRegion.UPPER_CHEST to 0.0,
      MuscleSubRegion.LOWER_CHEST to 0.0,
    )
    val loads = buildMap {
      put(d0, DailyLoadInput(d0, mapOf(MajorMuscleGroup.CHEST to 1.0), balanced, commitCount = 1))
      for (dayOffset in 1L..7L) {
        val date = d0.plusDays(dayOffset)
        put(date, DailyLoadInput(date, mapOf(MajorMuscleGroup.CHEST to 1.0), skewed, commitCount = 1))
      }
    }

    val roll = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = d0.plusDays(7),
      dailyLoads = loads,
      recoveryWindows = emptyList(),
      priorState = DailyEwmaState(),
    )

    val day6Chest = roll.snapshots.first { it.localDate == d0.plusDays(6) && it.muscleId == MajorMuscleGroup.CHEST }
    val day7Chest = roll.snapshots.first { it.localDate == d0.plusDays(7) && it.muscleId == MajorMuscleGroup.CHEST }
    assertEquals(0.0, day6Chest.subRegionWatermark, 1e-9)
    assertTrue(day7Chest.subRegionWatermark > 1.0)
  }

  @Test
  fun subRegionWatermarkIgnoresZeroTargetAbductorsBonusLoad() {
    val balancedLegsWithBonusAbductors = mapOf(
      MuscleSubRegion.QUADS to 3.5,
      MuscleSubRegion.HAMSTRINGS to 2.5,
      MuscleSubRegion.GLUTES to 2.5,
      MuscleSubRegion.CALVES to 1.0,
      MuscleSubRegion.ADDUCTORS to 0.5,
      MuscleSubRegion.ABDUCTORS to 4.0,
    )
    val roll = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = d0,
      dailyLoads = mapOf(
        d0 to DailyLoadInput(d0, mapOf(MajorMuscleGroup.LEGS to 14.0), balancedLegsWithBonusAbductors, commitCount = 1),
      ),
      recoveryWindows = emptyList(),
      priorState = DailyEwmaState(),
    )
    val legsSnap = roll.snapshots.first { it.localDate == d0 && it.muscleId == MajorMuscleGroup.LEGS }
    assertEquals(0.0, legsSnap.subRegionL1Error, 1e-9)
    assertEquals(0.0, legsSnap.subRegionWatermark, 1e-9)
  }
}
