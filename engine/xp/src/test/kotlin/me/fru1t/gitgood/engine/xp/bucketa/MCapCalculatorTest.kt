package me.fru1t.gitgood.engine.xp.bucketa

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.DaySegmentXpInput
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MCapCalculatorTest {

  @Test
  fun piecewiseCurveMatchesApprovedSegments() {
    val cfg = XpEconomyConfig.Default

    // [0, 0.50): flat 0.75 floor
    assertEquals(0.75, MCapCalculator.computeFactor(0.0, cfg), 1e-9)
    assertEquals(0.75, MCapCalculator.computeFactor(0.25, cfg), 1e-9)
    assertEquals(0.75, MCapCalculator.computeFactor(0.4999, cfg), 1e-9)

    // [0.50, 0.80): linear ramp 0.75 -> 1.00
    assertEquals(0.75, MCapCalculator.computeFactor(0.50, cfg), 1e-9)
    assertEquals(0.875, MCapCalculator.computeFactor(0.65, cfg), 1e-9)

    // [0.80, 1.50]: full 1.00 zone
    assertEquals(1.00, MCapCalculator.computeFactor(0.80, cfg), 1e-9)
    assertEquals(1.00, MCapCalculator.computeFactor(1.00, cfg), 1e-9)
    assertEquals(1.00, MCapCalculator.computeFactor(1.50, cfg), 1e-9)

    // r > 1.50: marginal-only taper keeps first 1.50 at 1.00x and tapers excess above 1.50
    val at2 = MCapCalculator.computeFactor(2.00, cfg)
    assertTrue(at2 in 0.80..0.90)
    val at3 = MCapCalculator.computeFactor(3.00, cfg)
    assertTrue(at3 in 0.60..0.75)
    assertTrue(at3 > cfg.mCapOvertrainingFloor)
  }

  @Test
  fun scaledEffectiveWorkIsStrictlyMonotonicallyIncreasingAcrossZeroToFour() {
    val cfg = XpEconomyConfig.Default
    var prevR = 0.05
    var prevWork = MCapCalculator.computeScaledEffectiveWork(prevR, cfg)
    assertTrue(prevWork > 0.0)

    var r = 0.10
    while (r <= 4.0001) {
      val work = MCapCalculator.computeScaledEffectiveWork(r, cfg)
      assertTrue(
        "Expected strictly increasing work at r=$r (prev=$prevWork at $prevR, curr=$work)",
        work > prevWork,
      )
      prevR = r
      prevWork = work
      r += 0.05
    }
  }

  @Test
  fun dayCapacityRatioSumsDistinctTemplatesAndTakesMaxOfRepeatedTemplate() {
    val segA1 = segmentInput("s1", templateId = "tpl_push", systemicLoad = 5.0, expected = 10.0)
    val segA2 = segmentInput("s2", templateId = "tpl_push", systemicLoad = 6.0, expected = 10.0)
    val segB = segmentInput("s3", templateId = "tpl_pull", systemicLoad = 8.0, expected = 8.0)

    // Repeated tpl_push uses max(10.0, 10.0) = 10.0 -> r = (5 + 6) / 10 = 1.1
    assertEquals(1.1, MCapCalculator.computeDayCapacityRatio(listOf(segA1, segA2)), 1e-9)

    // Distinct templates tpl_push + tpl_pull sum baselines: 10 + 8 = 18 -> r = (5 + 8) / 18
    assertEquals(13.0 / 18.0, MCapCalculator.computeDayCapacityRatio(listOf(segA1, segB)), 1e-9)

    // Blank segments without template take max fallback baseline
    val blank1 = segmentInput("b1", templateId = null, systemicLoad = 4.0, expected = 10.0)
    val blank2 = segmentInput("b2", templateId = null, systemicLoad = 6.0, expected = 10.0)
    assertEquals(1.0, MCapCalculator.computeDayCapacityRatio(listOf(blank1, blank2)), 1e-9)
  }

  private fun segmentInput(
    id: String,
    templateId: String?,
    systemicLoad: Double,
    expected: Double?,
  ): DaySegmentXpInput = DaySegmentXpInput(
    segment = CommitSegment(
      id = id,
      commitId = "c1",
      segmentIndex = 0,
      originType = if (templateId != null) OriginType.TEMPLATE else OriginType.BLANK,
      workoutTemplateId = templateId,
      effortSlider = 5,
      startedAtUtc = 1_000L,
      finishedAtUtc = 2_000L,
      elapsedDurationMs = 1_000L,
      templateCompletionStatus = TemplateCompletionStatus.COMPLETE,
      finalizationStatus = FinalizationStatus.FINALIZED,
    ),
    exercises = emptyList(),
    setsByExerciseId = emptyMap(),
    versionsById = emptyMap(),
    muscleLoads = emptyMap(),
    systemicLoad = systemicLoad,
    expectedSystemicLoad = expected,
  )
}
