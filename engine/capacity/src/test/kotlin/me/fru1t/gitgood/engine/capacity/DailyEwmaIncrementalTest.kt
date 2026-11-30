package me.fru1t.gitgood.engine.capacity

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.datalab.DailyEwmaState
import me.fru1t.gitgood.core.contracts.datalab.DailyLoadInput
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DailyEwmaIncrementalTest {

  private val engine = CapacityEngineImpl()
  private val d0: LocalDate = LocalDate.of(2026, 1, 1)

  @Test
  fun incrementalDayByDayRollMatchesSingleShotReplayExactly() {
    val loads = mapOf(
      d0 to DailyLoadInput(d0, mapOf(MajorMuscleGroup.CHEST to 3.0), commitCount = 1, qualifyingMuscles = setOf(MajorMuscleGroup.CHEST)),
      d0.plusDays(3) to DailyLoadInput(d0.plusDays(3), mapOf(MajorMuscleGroup.CHEST to 2.5), commitCount = 1, qualifyingMuscles = setOf(MajorMuscleGroup.CHEST)),
      d0.plusDays(52) to DailyLoadInput(d0.plusDays(52), mapOf(MajorMuscleGroup.CHEST to 1.8), commitCount = 1, qualifyingMuscles = setOf(MajorMuscleGroup.CHEST)),
    )
    val windows = listOf(
      RecoveryWindow("deload", RecoveryWindowType.DELOAD, d0.plusDays(4), d0.plusDays(6)),
      RecoveryWindow("vac", RecoveryWindowType.VACATION, d0.plusDays(7), d0.plusDays(9)),
    )
    val endDate = d0.plusDays(68)

    val singleShot = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = endDate,
      dailyLoads = loads,
      recoveryWindows = windows,
      priorState = DailyEwmaState(),
    )

    var incrementalState = DailyEwmaState()
    val incrementalSnapshots = mutableListOf<DerivedDailySnapshot>()
    var cursor = d0
    while (!cursor.isAfter(endDate)) {
      val step = engine.rollDailyEwmas(
        fromDate = cursor,
        toDate = cursor,
        dailyLoads = loads,
        recoveryWindows = windows,
        priorState = incrementalState,
      )
      incrementalSnapshots += step.snapshots
      incrementalState = step.finalState
      cursor = cursor.plusDays(1)
    }

    assertEquals(singleShot.snapshots.size, incrementalSnapshots.size)
    singleShot.snapshots.zip(incrementalSnapshots).forEach { (expected, actual) ->
      assertEquals(expected.localDate, actual.localDate)
      assertEquals(expected.muscleId, actual.muscleId)
      assertEquals(expected.capacity42d, actual.capacity42d, 1e-12)
      assertEquals(expected.acute7d, actual.acute7d, 1e-12)
      assertEquals(expected.freshness, actual.freshness, 1e-12)
      assertEquals(expected.neglectRatio, actual.neglectRatio, 1e-12)
      assertEquals(expected.activeRecoveryMask, actual.activeRecoveryMask)
    }
    assertEquals(singleShot.finalState.consecutiveIdleDays, incrementalState.consecutiveIdleDays)
    assertNull(singleShot.finalState.layoffReentryStartLocalDate)
    assertNull(incrementalState.layoffReentryStartLocalDate)
    val rampSnap = singleShot.snapshots.first {
      it.localDate == d0.plusDays(52) && it.muscleId == MajorMuscleGroup.CHEST
    }
    assertTrue((rampSnap.activeRecoveryMask and RecoveryMaskBits.LAYOFF_REENTRY) != 0)
  }

  @Test
  fun emptyRangeWhenToDateBeforeFromDateReturnsPriorState() {
    val prior = DailyEwmaState(consecutiveIdleDays = 4)
    val result = engine.rollDailyEwmas(
      fromDate = d0,
      toDate = d0.minusDays(1),
      dailyLoads = emptyMap(),
      recoveryWindows = emptyList(),
      priorState = prior,
    )
    assertTrue(result.snapshots.isEmpty())
    assertEquals(prior, result.finalState)
  }
}
