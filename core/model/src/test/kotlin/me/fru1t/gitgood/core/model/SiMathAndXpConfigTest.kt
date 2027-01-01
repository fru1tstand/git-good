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
    assertEquals(3.0, cfg.cardioZone2MinutesPerSetEq, 1e-9)
    assertEquals(2.4, cfg.cardioZone34MinutesPerSetEq, 1e-9)
    assertEquals(2.0, cfg.cardioZone5MinutesPerSetEq, 1e-9)
    assertEquals(60.0, cfg.cardioSoftCapStartMinutes, 1e-9)
    assertEquals(20.0, cfg.cardioSoftCapLogScaleMinutes, 1e-9)
    assertEquals(0.5, cfg.minSystemicCostFactor, 1e-9)
    assertEquals(2.0, cfg.maxSystemicCostFactor, 1e-9)

    // Standard reference set (R=8, rho=0.80, RIR=2.0) normalizes to exactly 1.0 Stimulus Unit
    val sRawRef = (8.0 / (1.0 + cfg.stimulusRepSaturationCoeff * 8.0)) *
      (cfg.stimulusIntensityBase + cfg.stimulusIntensityWeight * 0.80.pow(cfg.stimulusIntensityExponent)) *
      (1.0 / (1.0 + cfg.stimulusRirCoeff * 2.0))
    assertEquals(1.0, sRawRef / cfg.stimulusReferenceValue, 1e-12)
  }

  @Test
  fun siConversionsSpeedPaceAndPrEpsilon() {
    assertEquals(45.359237, SiConversions.lbToKg(100.0), 1e-6)
    assertEquals(100.0, SiConversions.kgToLb(45.359237), 1e-6)
    assertEquals(1609.344, SiConversions.milesToMeters(1.0), 1e-6)
    assertEquals(1000.0, SiConversions.kmToMeters(1.0), 1e-6)
    assertEquals(4.572, SiConversions.feetToMeters(15.0), 1e-6)
    assertEquals(7.0, SiConversions.siToInput(7.0, InputUnit.INTENSITY), 1e-9)
    assertEquals(7.0, SiConversions.inputToSi(7.0, InputUnit.INTENSITY), 1e-9)

    // Speed & pace round trips
    val tenMphInMps = SiConversions.mphToSpeedMps(10.0)
    assertEquals(10.0, SiConversions.speedMpsToMph(tenMphInMps), 1e-6)
    assertEquals(360.0, SiConversions.speedMpsToPaceSecPerMile(tenMphInMps), 1e-6)
    assertEquals(tenMphInMps, SiConversions.paceSecPerMileToSpeedMps(360.0), 1e-6)

    val twelveKmhInMps = SiConversions.kmhToSpeedMps(12.0)
    assertEquals(12.0, SiConversions.speedMpsToKmh(twelveKmhInMps), 1e-6)
    assertEquals(300.0, SiConversions.speedMpsToPaceSecPerKm(twelveKmhInMps), 1e-6)
    assertEquals(twelveKmhInMps, SiConversions.paceSecPerKmToSpeedMps(300.0), 1e-6)

    val twoMin500mMps = SiConversions.paceSecPer500mToSpeedMps(120.0)
    assertEquals(120.0, SiConversions.speedMpsToPaceSecPer500m(twoMin500mMps), 1e-6)
    assertEquals(0.0, SiConversions.speedMpsToPaceSecPerMile(0.0), 1e-9)

    // lb <-> kg rounding jitter inside 0.25 kg does not manufacture a fake PR
    assertFalse(SiConversions.isStrictlyBetter(100.1, 100.0))
    assertTrue(SiConversions.isStrictlyBetter(100.26, 100.0))
    assertTrue(SiConversions.areApproximatelyEqual(100.0, 100.2))
  }

  @Test
  fun dualEffectiveLoadHandlesAllSevenCatalogSanityCases() {
    // 1. 200 lb Barbell Bench (impl=1, div=2, bw=0) -> total 200, perSide 100
    val barbellBench = EffectiveLoad.computeDual(
      rawInputSi = 200.0,
      pulleyRatio = 1.0,
      implementCount = 1,
      baseWeightSi = 0.0,
      loadMode = LoadMode.COMBINED_BILATERAL,
      bodyweightFraction = 0.0,
      bwEffKg = 180.0,
    )
    assertEquals(200.0, barbellBench.totalEffectiveLoadSi, 1e-9)
    assertEquals(100.0, barbellBench.perSideEffectiveLoadSi, 1e-9)

    // 2. 100 lb DB Bench (impl=2, div=2, bw=0) -> total 200, perSide 100
    val dbBench = EffectiveLoad.computeDual(
      rawInputSi = 100.0,
      pulleyRatio = 1.0,
      implementCount = 2,
      baseWeightSi = 0.0,
      loadMode = LoadMode.SYMMETRIC_PER_SIDE,
      bodyweightFraction = 0.0,
      bwEffKg = null,
    )
    assertEquals(200.0, dbBench.totalEffectiveLoadSi, 1e-9)
    assertEquals(100.0, dbBench.perSideEffectiveLoadSi, 1e-9)

    // 3. 50 lb Goblet Squat (impl=1, div=2, bw=0) -> total 50, perSide 25
    val gobletSquat = EffectiveLoad.computeDual(
      rawInputSi = 50.0,
      pulleyRatio = 1.0,
      implementCount = 1,
      baseWeightSi = 0.0,
      loadMode = LoadMode.COMBINED_BILATERAL,
      bodyweightFraction = 0.0,
      bwEffKg = null,
    )
    assertEquals(50.0, gobletSquat.totalEffectiveLoadSi, 1e-9)
    assertEquals(25.0, gobletSquat.perSideEffectiveLoadSi, 1e-9)

    // 4. 30 lb DBs Bulgarian Split Squat (impl=2, div=1, bw=0) -> total 60, perSide 60
    val splitSquat = EffectiveLoad.computeDual(
      rawInputSi = 30.0,
      pulleyRatio = 1.0,
      implementCount = 2,
      baseWeightSi = 0.0,
      loadMode = LoadMode.INDEPENDENT_PER_SIDE,
      bodyweightFraction = 0.0,
      bwEffKg = null,
    )
    assertEquals(60.0, splitSquat.totalEffectiveLoadSi, 1e-9)
    assertEquals(60.0, splitSquat.perSideEffectiveLoadSi, 1e-9)

    // 5. 180 lb BW Push-Up (bwFrac=0.65, div=2) -> total 117, perSide 58.5
    val pushUp = EffectiveLoad.computeDual(
      rawInputSi = 0.0,
      pulleyRatio = 1.0,
      implementCount = 1,
      baseWeightSi = 0.0,
      loadMode = LoadMode.COMBINED_BILATERAL,
      bodyweightFraction = 0.65,
      bwEffKg = 180.0,
    )
    assertEquals(117.0, pushUp.totalEffectiveLoadSi, 1e-9)
    assertEquals(58.5, pushUp.perSideEffectiveLoadSi, 1e-9)

    // 6. 180 lb BW Pull-Up with -40 lb assist (bwFrac=1.0, div=2) -> total 140, perSide 70
    val assistedPullUp = EffectiveLoad.computeDual(
      rawInputSi = -40.0,
      pulleyRatio = 1.0,
      implementCount = 1,
      baseWeightSi = 0.0,
      loadMode = LoadMode.COMBINED_BILATERAL,
      bodyweightFraction = 1.0,
      bwEffKg = 180.0,
    )
    assertEquals(140.0, assistedPullUp.totalEffectiveLoadSi, 1e-9)
    assertEquals(70.0, assistedPullUp.perSideEffectiveLoadSi, 1e-9)

    // 7. 180 lb BW Standing Calf Raise (div=2 -> 90/leg) vs 1-leg (div=1 -> 180/leg)
    val calfTwoLeg = EffectiveLoad.computeDual(
      rawInputSi = 0.0,
      pulleyRatio = 1.0,
      implementCount = 1,
      baseWeightSi = 0.0,
      loadMode = LoadMode.COMBINED_BILATERAL,
      bodyweightFraction = 1.0,
      bwEffKg = 180.0,
    )
    val calfOneLeg = EffectiveLoad.computeDual(
      rawInputSi = 0.0,
      pulleyRatio = 1.0,
      implementCount = 1,
      baseWeightSi = 0.0,
      loadMode = LoadMode.INDEPENDENT_PER_SIDE,
      bodyweightFraction = 1.0,
      bwEffKg = 180.0,
    )
    assertEquals(90.0, calfTwoLeg.perSideEffectiveLoadSi, 1e-9)
    assertEquals(180.0, calfOneLeg.perSideEffectiveLoadSi, 1e-9)

    // Dual cable 2:1 pulley with 2 implements + base weight, and clamp >= 0
    val dualCable = EffectiveLoad.computeDual(
      rawInputSi = 40.0,
      pulleyRatio = 0.5,
      implementCount = 2,
      baseWeightSi = 10.0,
      loadMode = LoadMode.SYMMETRIC_PER_SIDE,
      bodyweightFraction = 0.0,
      bwEffKg = null,
    )
    assertEquals(50.0, dualCable.totalEffectiveLoadSi, 1e-9)
    assertEquals(25.0, dualCable.perSideEffectiveLoadSi, 1e-9)

    val clamped = EffectiveLoad.computeDual(
      rawInputSi = -200.0,
      pulleyRatio = 1.0,
      implementCount = 1,
      baseWeightSi = 0.0,
      loadMode = LoadMode.COMBINED_BILATERAL,
      bodyweightFraction = 1.0,
      bwEffKg = 80.0,
    )
    assertEquals(0.0, clamped.totalEffectiveLoadSi, 1e-9)
    assertEquals(0.0, clamped.perSideEffectiveLoadSi, 1e-9)
  }

  @Test
  fun reactiveScalingDifferentiatesRepsHoldsCarriesAndCardio() {
    assertEquals(10.0, ReactiveScaling.effectiveReactiveBlocks(10, MeasurementProfile.P01)!!, 1e-9)
    assertFalse(ReactiveScaling.isReactiveInfinity(30, MeasurementProfile.P01))
    assertTrue(ReactiveScaling.isReactiveInfinity(31, MeasurementProfile.P01))

    // P02 holds: 10s blocks, 60s = 6 blocks, 300s = 30 blocks, 310s = infinity
    assertEquals(6.0, ReactiveScaling.effectiveReactiveBlocks(60, MeasurementProfile.P02)!!, 1e-9)
    assertFalse(ReactiveScaling.isReactiveInfinity(300, MeasurementProfile.P02))
    assertTrue(ReactiveScaling.isReactiveInfinity(310, MeasurementProfile.P02))
    assertEquals(60, ReactiveScaling.blocksToRaw(6.0, MeasurementProfile.P02))

    // P03 carries: 10m blocks, 40m = 4 blocks
    assertEquals(4.0, ReactiveScaling.effectiveReactiveBlocks(40, MeasurementProfile.P03)!!, 1e-9)
    assertFalse(ReactiveScaling.isReactiveInfinity(300, MeasurementProfile.P03))
    assertTrue(ReactiveScaling.isReactiveInfinity(310, MeasurementProfile.P03))

    // P05-P10 bypass 1..30 power-law cap completely
    for (profile in listOf(
      MeasurementProfile.P05,
      MeasurementProfile.P06,
      MeasurementProfile.P07,
      MeasurementProfile.P08,
      MeasurementProfile.P09,
      MeasurementProfile.P10,
    )) {
      assertTrue(ReactiveScaling.bypassesRepPowerLaw(profile))
      assertNull(ReactiveScaling.effectiveReactiveBlocks(900, profile))
      assertFalse(ReactiveScaling.isReactiveInfinity(900, profile))
    }
  }

  @Test
  fun bodyweightEffUsesSevenDayAverageWhenAtLeastTwoReadingsElseMostRecent() {
    val target = LocalDate.of(2026, 11, 29)
    assertNull(BodyweightEff.compute(target, emptyList()))

    val futureOnly = listOf(bwRecord("f1", target.plusDays(1), 80.0, WeightUnit.KG))
    assertNull(BodyweightEff.compute(target, futureOnly))

    val singleInWindow = listOf(
      bwRecord("b1", target.minusDays(10), 78.0, WeightUnit.KG),
      bwRecord("b2", target.minusDays(2), 80.0, WeightUnit.KG),
    )
    val fallbackResult = BodyweightEff.compute(target, singleInWindow)
    assertNotNull(fallbackResult)
    assertEquals(BodyweightEffSource.MOST_RECENT_FALLBACK, fallbackResult!!.source)
    assertEquals(80.0, fallbackResult.bwEffKg, 1e-6)
    assertEquals(target.minusDays(2), fallbackResult.latestRecordDate)

    val twoInWindow = listOf(
      bwRecord("b0", target.minusDays(7), 70.0, WeightUnit.KG),
      bwRecord("b1", target.minusDays(6), 80.0, WeightUnit.KG),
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

  @Test
  fun speedDisplayUnitRoundTripsAllFourUnitsWithout500m() {
    assertEquals(
      listOf(
        SpeedDisplayUnit.MIN_PER_MILE,
        SpeedDisplayUnit.MIN_PER_KM,
        SpeedDisplayUnit.MPH,
        SpeedDisplayUnit.KMH,
      ),
      SpeedDisplayUnit.entries,
    )
    assertTrue(SpeedDisplayUnit.MIN_PER_MILE.isInversePace)
    assertTrue(SpeedDisplayUnit.MIN_PER_KM.isInversePace)
    assertFalse(SpeedDisplayUnit.MPH.isInversePace)
    assertFalse(SpeedDisplayUnit.KMH.isInversePace)

    val mpsFromMph = SpeedDisplayUnit.MPH.toSpeedMps(6.5)
    assertEquals(6.5, SpeedDisplayUnit.MPH.fromSpeedMps(mpsFromMph), 1e-6)

    val mpsFromKmh = SpeedDisplayUnit.KMH.toSpeedMps(10.5)
    assertEquals(10.5, SpeedDisplayUnit.KMH.fromSpeedMps(mpsFromKmh), 1e-6)

    val mpsFromPaceMi = SpeedDisplayUnit.MIN_PER_MILE.toSpeedMps(495.0)
    assertEquals(495.0, SpeedDisplayUnit.MIN_PER_MILE.fromSpeedMps(mpsFromPaceMi), 1e-6)

    val mpsFromPaceKm = SpeedDisplayUnit.MIN_PER_KM.toSpeedMps(300.0)
    assertEquals(300.0, SpeedDisplayUnit.MIN_PER_KM.fromSpeedMps(mpsFromPaceKm), 1e-6)
  }
}
