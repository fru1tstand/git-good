package me.fru1t.gitgood.engine.calibration

import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.calibration.CalibrationTestFixtures.makeSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RirInferenceTest {
  private val engine = CalibrationEngineImpl()

  @Test
  fun inferSetRirs_excludesWarmups_andBackInfersEasyModerateHardWithCap() {
    val warmup = makeSet(id = "w1", sequenceIndex = 0, attributes = SetAttributes(warmup = true))
    val s1 = makeSet(id = "s1", sequenceIndex = 1)
    val s2 = makeSet(id = "s2", sequenceIndex = 2)
    val s3 = makeSet(id = "s3", sequenceIndex = 3)
    val s4 = makeSet(id = "s4", sequenceIndex = 4)

    // Unsorted input should still back-infer cleanly by sequenceIndex
    val shuffled = listOf(s4, s1, warmup, s3, s2)

    val hardRirs = engine.inferSetRirs(shuffled, RirFeedback.HARD, effortSlider = 5)
    assertFalse(hardRirs.containsKey("w1"))
    assertEquals(2.0, hardRirs.getValue("s1"), 1e-9)
    assertEquals(1.5, hardRirs.getValue("s2"), 1e-9)
    assertEquals(1.0, hardRirs.getValue("s3"), 1e-9)
    assertEquals(0.5, hardRirs.getValue("s4"), 1e-9)

    val modRirs = engine.inferSetRirs(shuffled, RirFeedback.MODERATE, effortSlider = 5)
    assertEquals(3.5, modRirs.getValue("s1"), 1e-9)
    assertEquals(3.0, modRirs.getValue("s2"), 1e-9)
    assertEquals(2.5, modRirs.getValue("s3"), 1e-9)
    assertEquals(2.0, modRirs.getValue("s4"), 1e-9)

    val easyRirs = engine.inferSetRirs(shuffled, RirFeedback.EASY, effortSlider = 5)
    assertEquals(5.0, easyRirs.getValue("s1"), 1e-9) // capped at 5.0 (4.5 + 1.5 = 6.0 -> 5.0)
    assertEquals(5.0, easyRirs.getValue("s2"), 1e-9) // capped at 5.0 (4.5 + 1.0 = 5.5 -> 5.0)
    assertEquals(5.0, easyRirs.getValue("s3"), 1e-9) // 4.5 + 0.5 = 5.0
    assertEquals(4.5, easyRirs.getValue("s4"), 1e-9)
  }

  @Test
  fun inferSetRirs_failureFlagAndZeroReps_overrideToZeroWithoutMutatingInput() {
    val s1 = makeSet(id = "s1", sequenceIndex = 0, rawReactive = 8)
    val s2Fail = makeSet(
      id = "s2",
      sequenceIndex = 1,
      rawReactive = 7,
      attributes = SetAttributes(failure = true),
    )
    val s3 = makeSet(id = "s3", sequenceIndex = 2, rawReactive = 6)
    val s4Zero = makeSet(id = "s4", sequenceIndex = 3, rawReactive = 0)

    val rirs = engine.inferSetRirs(listOf(s1, s2Fail, s3, s4Zero), RirFeedback.HARD, effortSlider = 8)
    assertEquals(0.0, rirs.getValue("s2"), 1e-9)
    assertEquals(0.0, rirs.getValue("s4"), 1e-9)
    // Final non-failure working set is s3 (index 2); s1 is 2 working sets earlier -> 0.5 + 0.5 * 2 = 1.5
    assertEquals(0.5, rirs.getValue("s3"), 1e-9)
    assertEquals(1.5, rirs.getValue("s1"), 1e-9)
    assertFalse(s1.attributes.failure)
    assertTrue(s2Fail.attributes.failure)
  }

  @Test
  fun inferSetRirs_unratedFallsBackToFallbackRir_exceptFailureAndUnilateralZero() {
    val s1 = makeSet(id = "s1", sequenceIndex = 0, rawReactive = 8)
    val s2Fail = makeSet(id = "s2", sequenceIndex = 1, rawReactive = 6, attributes = SetAttributes(failure = true))
    val s3UnilateralZero = makeSet(
      id = "s3",
      sequenceIndex = 2,
      rawReactive = 4,
      isUnilateralSplit = true,
      leftReps = 0,
      rightReps = 4,
    )

    val rirs = engine.inferSetRirs(
      sets = listOf(s1, s2Fail, s3UnilateralZero),
      explicitRirFeedback = null,
      effortSlider = 10,
      config = XpEconomyConfig.Default,
    )
    assertEquals(2.0, rirs.getValue("s1"), 1e-9)
    assertEquals(0.0, rirs.getValue("s2"), 1e-9)
    assertEquals(0.0, rirs.getValue("s3"), 1e-9)
  }
}
