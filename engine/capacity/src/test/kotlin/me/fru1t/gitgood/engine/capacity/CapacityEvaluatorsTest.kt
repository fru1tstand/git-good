package me.fru1t.gitgood.engine.capacity

import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapacityEvaluatorsTest {

  private val engine = CapacityEngineImpl()

  @Test
  fun intraSessionFatigueAttenuationAndDropSetWeightFollowFormula() {
    assertEquals(1.0, engine.computeIntraSessionFatiguePhi(0.0), 1e-12)
    assertEquals(0.90, engine.computeIntraSessionFatiguePhi(4.0), 1e-12)
    assertEquals(0.75, engine.computeIntraSessionFatiguePhi(10.0), 1e-12)
    assertEquals(0.75, engine.computeIntraSessionFatiguePhi(20.0), 1e-12)

    val dropWeight = CapacityEvaluators.effectiveFatigueContribution(
      set = CapacityTestFixtures.set(attributes = SetAttributes(dropSet = true)),
      setStimulus = 1.0,
      config = XpEconomyConfig.Default,
    )
    assertEquals(0.75, dropWeight, 1e-12)
  }

  @Test
  fun capacityHighAppliesNinetyDayMarginAndColdStartPlusLayoffDampeners() {
    val high = engine.evaluateCapacityHigh(
      sessionLoad = 10.5,
      prior90dMaxLoad = 10.0,
      qualifyingSessionCountBeforeCommit = 3,
      layoffReentryStartDate = CapacityTestFixtures.BASE_DATE,
      commitLocalDate = CapacityTestFixtures.BASE_DATE.plusDays(6),
    )
    assertTrue(high.isCapacityHigh)
    assertEquals(0.5, high.coldStartDampener, 1e-9)
    assertEquals(0.5, high.layoffDampener, 1e-9)
    assertEquals(0.25, high.combinedDampener, 1e-9)

    val notHigh = engine.evaluateCapacityHigh(
      sessionLoad = 10.4,
      prior90dMaxLoad = 10.0,
      qualifyingSessionCountBeforeCommit = 6,
      layoffReentryStartDate = null,
      commitLocalDate = CapacityTestFixtures.BASE_DATE,
    )
    assertFalse(notHigh.isCapacityHigh)
  }

  @Test
  fun templateCompletionChecksNormalDeloadInjuryAndSoleZeroRep() {
    val targets = setOf(MajorMuscleGroup.CHEST, MajorMuscleGroup.SHOULDERS)
    val expected = mapOf(MajorMuscleGroup.CHEST to 10.0, MajorMuscleGroup.SHOULDERS to 10.0)

    assertEquals(
      TemplateCompletionStatus.COMPLETE,
      engine.evaluateTemplateCompletion(
        hasTemplate = true,
        targetedMuscles = targets,
        sessionMuscleLoads = mapOf(MajorMuscleGroup.CHEST to 8.0, MajorMuscleGroup.SHOULDERS to 8.0),
        expectedMuscleLoads = expected,
        isDeloadActive = false,
      ),
    )
    assertEquals(
      TemplateCompletionStatus.INCOMPLETE,
      engine.evaluateTemplateCompletion(
        hasTemplate = true,
        targetedMuscles = targets,
        sessionMuscleLoads = mapOf(MajorMuscleGroup.CHEST to 8.0, MajorMuscleGroup.SHOULDERS to 5.0),
        expectedMuscleLoads = expected,
        isDeloadActive = false,
      ),
    )
    assertEquals(
      TemplateCompletionStatus.COMPLETE,
      engine.evaluateTemplateCompletion(
        hasTemplate = true,
        targetedMuscles = targets,
        sessionMuscleLoads = mapOf(MajorMuscleGroup.CHEST to 5.0, MajorMuscleGroup.SHOULDERS to 0.0),
        expectedMuscleLoads = expected,
        isDeloadActive = true,
        injuredMuscles = setOf(MajorMuscleGroup.SHOULDERS),
      ),
    )
    assertEquals(
      TemplateCompletionStatus.INCOMPLETE,
      engine.evaluateTemplateCompletion(
        hasTemplate = true,
        targetedMuscles = targets,
        sessionMuscleLoads = emptyMap(),
        expectedMuscleLoads = emptyMap(),
        isDeloadActive = false,
      ),
    )
  }
}
