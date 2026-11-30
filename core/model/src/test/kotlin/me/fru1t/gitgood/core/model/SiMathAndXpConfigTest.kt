package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SiMathAndXpConfigTest {

  @Test
  fun xpEconomyConfigMirrorsApprovedDefaults() {
    val cfg = XpEconomyConfig.Default
    assertEquals(42.0, cfg.capacityTauDays, 1e-9)
    assertEquals(7.0, cfg.acuteTauDays, 1e-9)
    assertEquals(0.5, cfg.minBaselineCredit, 1e-9)
    assertEquals(0.50, cfg.neglectWarningRatio, 1e-9)
    assertEquals(0.25, cfg.neglectNeglectedRatio, 1e-9)
    assertEquals(0.15, cfg.activeMuscleCapacityThreshold, 1e-9)
    assertEquals(0.80, cfg.templateCompletionThresholdNormal, 1e-9)
    assertEquals(0.50, cfg.templateCompletionThresholdDeload, 1e-9)
    assertEquals(90, cfg.capacityHighLookbackDays)
    assertEquals(0.05, cfg.capacityHighMinMargin, 1e-9)
    assertEquals(6, cfg.coldStartSessionThreshold)
    assertEquals(42, cfg.layoffThresholdDays)
    assertEquals(14, cfg.layoffRampDays)
    assertEquals(0.75, cfg.mCapLowFloor, 1e-9)
    assertEquals(0.25, cfg.mCapOvertrainingFloor, 1e-9)
    assertEquals(2.0, cfg.fallbackRir, 1e-9)
    assertEquals(0.20, cfg.calibrationAlpha, 1e-9)
    assertEquals(0.15, cfg.calibrationInitialClamp, 1e-9)
    assertEquals(5, cfg.calibrationInitialClampSessionCount)
    assertEquals(0.05, cfg.calibrationSteadyClamp, 1e-9)
    assertEquals(91, cfg.referenceRollingWindowDays)
    assertEquals(2, cfg.referenceHysteresisMargin)
    assertEquals(0.25, cfg.prEpsilonKg, 1e-9)
    assertEquals(1.20, cfg.maxCombinedMultiplier, 1e-9)

    // Standard reference set (R=8, rho=0.80, RIR=2.0) normalizes to exactly 1.0 Stimulus Unit
    val sRawRef = (8.0 / (1.0 + cfg.stimulusRepSaturationCoeff * 8.0)) *
      (cfg.stimulusIntensityBase + cfg.stimulusIntensityWeight * 0.80.pow(cfg.stimulusIntensityExponent)) *
      (1.0 / (1.0 + cfg.stimulusRirCoeff * 2.0))
    assertEquals(1.0, sRawRef / cfg.stimulusReferenceValue, 1e-12)
  }

  @Test
  fun siConversionsAndPrEpsilon() {
    assertEquals(45.359237, SiConversions.lbToKg(100.0), 1e-6)
    assertEquals(100.0, SiConversions.kgToLb(45.359237), 1e-6)
    assertEquals(1609.344, SiConversions.milesToMeters(1.0), 1e-6)
    assertEquals(1000.0, SiConversions.kmToMeters(1.0), 1e-6)
    assertEquals(4.572, SiConversions.feetToMeters(15.0), 1e-6)

    // lb <-> kg rounding jitter inside 0.25 kg does not manufacture a fake PR
    assertFalse(SiConversions.isStrictlyBetter(100.1, 100.0))
    assertTrue(SiConversions.isStrictlyBetter(100.26, 100.0))
    assertTrue(SiConversions.areApproximatelyEqual(100.0, 100.2))
  }

  @Test
  fun effectiveLoadHandlesModesPulleyBaseAndBodyweight() {
    assertEquals(
      100.0,
      EffectiveLoad.compute(
        rawInputSi = 100.0,
        pulleyRatio = 1.0,
        baseWeightSi = 0.0,
        loadMode = LoadMode.TOTAL,
        isBodyweightRelative = false,
        bwEffKg = 80.0,
      ),
      1e-9,
    )
    assertEquals(
      50.0,
      EffectiveLoad.compute(
        rawInputSi = 25.0,
        pulleyRatio = 1.0,
        baseWeightSi = 0.0,
        loadMode = LoadMode.PER_HAND,
        isBodyweightRelative = false,
        bwEffKg = null,
      ),
      1e-9,
    )
    assertEquals(
      25.0,
      EffectiveLoad.compute(
        rawInputSi = 25.0,
        pulleyRatio = 1.0,
        baseWeightSi = 0.0,
        loadMode = LoadMode.UNILATERAL,
        isBodyweightRelative = false,
        bwEffKg = null,
      ),
      1e-9,
    )
    assertEquals(
      55.0,
      EffectiveLoad.compute(
        rawInputSi = 80.0,
        pulleyRatio = 0.5,
        baseWeightSi = 15.0,
        loadMode = LoadMode.TOTAL,
        isBodyweightRelative = false,
        bwEffKg = null,
      ),
      1e-9,
    )
    // Assisted pull-up (-30 kg at 80 kg bodyweight = 50 kg), plus clamp >= 0
    assertEquals(
      50.0,
      EffectiveLoad.compute(
        rawInputSi = -30.0,
        pulleyRatio = 1.0,
        baseWeightSi = 0.0,
        loadMode = LoadMode.TOTAL,
        isBodyweightRelative = true,
        bwEffKg = 80.0,
      ),
      1e-9,
    )
    assertEquals(
      0.0,
      EffectiveLoad.compute(
        rawInputSi = -100.0,
        pulleyRatio = 1.0,
        baseWeightSi = 0.0,
        loadMode = LoadMode.TOTAL,
        isBodyweightRelative = true,
        bwEffKg = 80.0,
      ),
      1e-9,
    )
  }

  @Test
  fun bodyweightEffUsesSevenDayAverageWhenAtLeastTwoReadingsElseMostRecent() {
    val target = LocalDate.of(2026, 11, 29)
    assertNull(BodyweightEff.compute(target, emptyList()))

    // Future records are ignored
    val futureOnly = listOf(bwRecord("f1", target.plusDays(1), 80.0, WeightUnit.KG))
    assertNull(BodyweightEff.compute(target, futureOnly))

    // Single record in window + older record outside window -> fallback to single most recent
    val singleInWindow = listOf(
      bwRecord("b1", target.minusDays(10), 78.0, WeightUnit.KG),
      bwRecord("b2", target.minusDays(2), 80.0, WeightUnit.KG),
    )
    val fallbackResult = BodyweightEff.compute(target, singleInWindow)
    assertNotNull(fallbackResult)
    assertEquals(BodyweightEffSource.MOST_RECENT_FALLBACK, fallbackResult!!.source)
    assertEquals(80.0, fallbackResult.bwEffKg, 1e-6)
    assertEquals(target.minusDays(2), fallbackResult.latestRecordDate)

    // >= 2 readings inside [target - 6, target] -> 7-day average in canonical kg
    val twoInWindow = listOf(
      bwRecord("b0", target.minusDays(7), 70.0, WeightUnit.KG), // outside 7d window
      bwRecord("b1", target.minusDays(6), 80.0, WeightUnit.KG), // boundary inclusive
      bwRecord("b2", target, SiConversions.kgToLb(82.0), WeightUnit.LB),
    )
    val avgResult = BodyweightEff.compute(target, twoInWindow)
    assertNotNull(avgResult)
    assertEquals(BodyweightEffSource.TRAILING_7D_AVERAGE, avgResult!!.source)
    assertEquals(2, avgResult.sampleCount)
    assertEquals(81.0, avgResult.bwEffKg, 1e-6)
    assertEquals(target, avgResult.latestRecordDate)
  }

  private fun bwRecord(
    id: String,
    localDate: LocalDate,
    rawValue: Double,
    unit: WeightUnit,
  ): BodyweightRecord = BodyweightRecord(
    id = id,
    timestampUtc = localDate.toEpochDay() * 86_400_000L,
    createdAtUtc = localDate.toEpochDay() * 86_400_000L,
    utcOffsetMinutes = 0,
    ianaZoneId = "UTC",
    localDate = localDate,
    rawValue = rawValue,
    unit = unit,
  )
}
