package me.fru1t.gitgood.core.domain.analytics

import org.junit.Assert.assertEquals
import org.junit.Test

class ReadinessCalculatorTest {

  @Test
  fun zeroOrNegativeAcuteReturns100PercentFresh() {
    assertEquals(100f, ReadinessCalculator.computeReadinessPercent(capacity42d = 0.0, acute7d = 0.0), 0.01f)
    assertEquals(100f, ReadinessCalculator.computeReadinessPercent(capacity42d = 12.0, acute7d = 0.0), 0.01f)
    assertEquals(100f, ReadinessCalculator.computeReadinessPercent(capacity42d = 12.0, acute7d = -3.0), 0.01f)
    assertEquals(100f, ReadinessCalculator.computeReadinessPercent(capacity42d = 12.0, acute7d = 1e-9), 0.01f)
  }

  @Test
  fun coldStartUsesMinBaselineCapacityFloor() {
    assertEquals(50f, ReadinessCalculator.computeReadinessPercent(capacity42d = 0.0, acute7d = 6.0), 0.01f)
    assertEquals(75f, ReadinessCalculator.computeReadinessPercent(capacity42d = -4.0, acute7d = 3.0), 0.01f)
    assertEquals(0f, ReadinessCalculator.computeReadinessPercent(capacity42d = 0.0, acute7d = 12.0), 0.01f)
  }

  @Test
  fun scalesLinearlyWithAcuteToChronicRatioAndClampsToZero() {
    assertEquals(50f, ReadinessCalculator.computeReadinessPercent(capacity42d = 10.0, acute7d = 10.0), 0.01f)
    assertEquals(30f, ReadinessCalculator.computeReadinessPercent(capacity42d = 10.0, acute7d = 14.0), 0.01f)
    assertEquals(0f, ReadinessCalculator.computeReadinessPercent(capacity42d = 10.0, acute7d = 20.0), 0.01f)
    assertEquals(0f, ReadinessCalculator.computeReadinessPercent(capacity42d = 10.0, acute7d = 30.0), 0.01f)
  }
}
