package me.fru1t.gitgood.engine.xp.bucketb

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SubRegionBalanceEvaluatorTest {

  private val day0 = LocalDate.of(2026, 3, 1)

  @Test
  fun firstQualifyingImprovement_awards30XpAndSetsWatermark() {
    val res = SubRegionBalanceEvaluator.evaluateSubRegionBalance(
      evalDate = day0,
      l1Before = 0.40,
      l1After = 0.30,
      priorState = SubRegionWatermarkState(),
    )
    assertTrue(res.qualified)
    assertEquals(30, res.bonusAwardedXp)
    assertEquals(0.30, res.updatedState.watermarkL1!!, 1e-9)
    assertEquals(day0, res.updatedState.lastBonusLocalDate)
  }

  @Test
  fun cooldownAndOscillationHysteresis_blockFarming() {
    val initial = SubRegionBalanceEvaluator.evaluateSubRegionBalance(
      evalDate = day0,
      l1Before = 0.40,
      l1After = 0.30,
      priorState = SubRegionWatermarkState(),
    ).updatedState

    // 3 days later: further improvement blocked by 7d cooldown
    val duringCooldown = SubRegionBalanceEvaluator.evaluateSubRegionBalance(
      evalDate = day0.plusDays(3),
      l1Before = 0.30,
      l1After = 0.25,
      priorState = initial,
    )
    assertFalse(duringCooldown.qualified)
    assertEquals(0, duringCooldown.bonusAwardedXp)

    // 7 days later: oscillated up to 0.36 then back down to 0.31 (still >= 0.30 watermark!) -> blocked
    val oscillated = SubRegionBalanceEvaluator.evaluateSubRegionBalance(
      evalDate = day0.plusDays(7),
      l1Before = 0.36,
      l1After = 0.31,
      priorState = initial,
    )
    assertFalse(oscillated.qualified)
    assertEquals(0, oscillated.bonusAwardedXp)
  }

  @Test
  fun watermarkUpwardReset_requiresAtLeast7DaysAnd005UpwardDrift() {
    val afterAward = SubRegionBalanceEvaluator.evaluateSubRegionBalance(
      evalDate = day0,
      l1Before = 0.40,
      l1After = 0.30,
      priorState = SubRegionWatermarkState(),
    ).updatedState

    // Day 7: user drifted upward to 0.36 (>= +0.05 above 0.30) -> drift clock starts, no reset yet
    val driftStart = SubRegionBalanceEvaluator.evaluateSubRegionBalance(
      evalDate = day0.plusDays(7),
      l1Before = 0.36,
      l1After = 0.36,
      priorState = afterAward,
    )
    assertFalse(driftStart.qualified)
    assertEquals(day0.plusDays(7), driftStart.updatedState.driftAboveThresholdSinceDate)

    // Day 14 (7 days of sustained >= +0.05 drift): watermark resets to 0.36, recovery to 0.32 earns +30 XP
    val recovered = SubRegionBalanceEvaluator.evaluateSubRegionBalance(
      evalDate = day0.plusDays(14),
      l1Before = 0.36,
      l1After = 0.32,
      priorState = driftStart.updatedState,
    )
    assertTrue(recovered.qualified)
    assertEquals(30, recovered.bonusAwardedXp)
    assertEquals(0.32, recovered.updatedState.watermarkL1!!, 1e-9)
  }
}
