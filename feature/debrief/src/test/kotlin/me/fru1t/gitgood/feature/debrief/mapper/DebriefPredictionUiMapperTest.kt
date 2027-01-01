package me.fru1t.gitgood.feature.debrief.mapper

import kotlin.math.pow
import me.fru1t.gitgood.core.contracts.debrief.DebriefCurvePoint
import me.fru1t.gitgood.core.contracts.debrief.ExerciseDiffItem
import me.fru1t.gitgood.core.contracts.debrief.ExercisePredictionCurveData
import me.fru1t.gitgood.core.contracts.debrief.WorkoutDiffSummary
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MuscleScaleDelta
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.CurveScatterStyle
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.finalizedSnapshot
import me.fru1t.gitgood.feature.debrief.contract.CalibrationExerciseDiffUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DebriefPredictionUiMapperTest {

  @Test
  fun formatBestSetSummary_localizesUnitsAndAvoidsRawKgLeak() {
    val bench = ExerciseDiffItem(
      exerciseId = "ex_bench",
      canonicalName = "Barbell Bench Press",
      currentVolumeSi = 2000.0,
      bestSetSummary = "83.91458845 kg x 8",
      bestSetRawAnchor = 185.0,
      bestSetEffectiveLoadSi = 83.91458845,
      bestSetReactive = 8,
      bestSetStationSnapshot = StationSnapshot(inputUnit = InputUnit.LB),
      measurementProfile = MeasurementProfile.P01,
      bodyweightFraction = 0.0,
    )
    assertEquals("185 lb × 8", DebriefPredictionUiMapper.formatBestSetSummary(bench, UnitSystem.IMPERIAL))

    val metricBench = bench.copy(
      bestSetRawAnchor = 84.0,
      bestSetStationSnapshot = StationSnapshot(inputUnit = InputUnit.KG),
    )
    assertEquals("84 kg × 8", DebriefPredictionUiMapper.formatBestSetSummary(metricBench, UnitSystem.METRIC))

    val pushUp = bench.copy(
      exerciseId = "ex_pushup",
      canonicalName = "Push-Up",
      bestSetRawAnchor = 0.0,
      bestSetReactive = 13,
      bodyweightFraction = 0.3,
    )
    assertEquals("30% BW × 13", DebriefPredictionUiMapper.formatBestSetSummary(pushUp, UnitSystem.IMPERIAL))

    val weightedDip = bench.copy(
      exerciseId = "ex_dip",
      canonicalName = "Weighted Dip",
      bestSetRawAnchor = 25.0,
      bestSetReactive = 8,
      bestSetStationSnapshot = StationSnapshot(inputUnit = InputUnit.LB, loadMode = LoadMode.WHOLE_BODY),
      bodyweightFraction = 1.0,
    )
    assertEquals("BW + 25 lb × 8", DebriefPredictionUiMapper.formatBestSetSummary(weightedDip, UnitSystem.IMPERIAL))
  }

  @Test
  fun mapPredictionCurve_strengthPriorAndSessionOneAndBwBasis() {
    val priorPoints = (1..30).map { r ->
      DebriefCurvePoint(r.toDouble(), 240.0 * r.toDouble().pow(-0.185))
    }
    val updatedPoints = (1..30).map { r ->
      DebriefCurvePoint(r.toDouble(), 250.0 * r.toDouble().pow(-0.180))
    }
    val multiSessionData = ExercisePredictionCurveData(
      measurementProfile = MeasurementProfile.P01,
      stationSnapshot = StationSnapshot(inputUnit = InputUnit.LB),
      isPowerLaw = true,
      hasPriorBaseline = true,
      priorA1ePlotAnchor = 240.0,
      updatedA1ePlotAnchor = 250.0,
      priorKe = 0.185,
      updatedKe = 0.180,
      priorCurvePoints = priorPoints,
      updatedCurvePoints = updatedPoints,
      todaySetPoints = listOf(DebriefCurvePoint(8.0, 170.0)),
      priorHistoryPoints = listOf(DebriefCurvePoint(10.0, 155.0)),
      xMin = 1.0,
      xMax = 30.0,
    )
    val multiUi = DebriefPredictionUiMapper.mapPredictionCurve(multiSessionData, UnitSystem.IMPERIAL)
    assertTrue(multiUi.hasPriorBaseline)
    assertNull(multiUi.baselineNote)
    assertEquals(1f, multiUi.chartData.xMin, 0.001f)
    assertEquals(30f, multiUi.chartData.xMax, 0.001f)
    assertEquals("reps", multiUi.chartData.xUnitLabel)
    assertEquals("lb", multiUi.chartData.yUnitLabel)
    assertEquals(30, multiUi.chartData.priorCurve.size)
    assertEquals(30, multiUi.chartData.updatedCurve.size)
    assertTrue(multiUi.chartData.scatterPoints.any { it.style == CurveScatterStyle.PRIOR_HISTORY })
    assertTrue(multiUi.chartData.scatterPoints.any { it.style == CurveScatterStyle.TODAY_HIGHLIGHT })

    val sessionOneBwData = multiSessionData.copy(
      hasPriorBaseline = false,
      isEffectiveLoadBasis = true,
      bodyweightFraction = 1.0,
      priorCurvePoints = priorPoints, // even if present, hasPriorBaseline=false omits it
      updatedCurvePoints = listOf(DebriefCurvePoint(1.0, 100.0), DebriefCurvePoint(10.0, 66.0)),
      todaySetPoints = listOf(DebriefCurvePoint(8.0, 70.0)),
      priorHistoryPoints = emptyList(),
    )
    val bwUi = DebriefPredictionUiMapper.mapPredictionCurve(sessionOneBwData, UnitSystem.IMPERIAL)
    assertFalse(bwUi.hasPriorBaseline)
    assertEquals("Baseline established", bwUi.baselineNote)
    assertTrue(bwUi.chartData.priorCurve.isEmpty())
    assertEquals("eff lb", bwUi.chartData.yUnitLabel)
    assertEquals(SiConversions.kgToLb(100.0).toFloat(), bwUi.chartData.updatedCurve.first().y, 0.05f)
  }

  @Test
  fun mapPredictionCurve_cardioFlatBaselineAndPaceFormatter() {
    val intensityCardio = ExercisePredictionCurveData(
      measurementProfile = MeasurementProfile.P07,
      stationSnapshot = StationSnapshot(inputUnit = InputUnit.INTENSITY),
      isPowerLaw = false,
      hasPriorBaseline = false,
      updatedCurvePoints = listOf(DebriefCurvePoint(0.0, 8.0), DebriefCurvePoint(1200.0, 8.0)),
      todaySetPoints = listOf(DebriefCurvePoint(900.0, 8.0)),
      xMin = 0.0,
      xMax = 1200.0,
    )
    val intensityUi = DebriefPredictionUiMapper.mapPredictionCurve(intensityCardio, UnitSystem.IMPERIAL)
    assertFalse(intensityUi.isPowerLaw)
    assertEquals("min", intensityUi.chartData.xUnitLabel)
    assertEquals("Intensity", intensityUi.chartData.yUnitLabel)
    assertEquals(2, intensityUi.chartData.updatedCurve.size)
    assertEquals(intensityUi.chartData.updatedCurve[0].y, intensityUi.chartData.updatedCurve[1].y, 0.001f)
    assertEquals(15f, intensityUi.chartData.scatterPoints.single().x, 0.001f)

    val paceCardio = ExercisePredictionCurveData(
      measurementProfile = MeasurementProfile.P06,
      stationSnapshot = StationSnapshot(),
      isPowerLaw = false,
      hasPriorBaseline = true,
      priorCurvePoints = listOf(DebriefCurvePoint(0.0, 3.0), DebriefCurvePoint(1800.0, 3.0)),
      updatedCurvePoints = listOf(DebriefCurvePoint(0.0, 3.2), DebriefCurvePoint(1800.0, 3.2)),
      todaySetPoints = listOf(DebriefCurvePoint(1500.0, 3.2)),
      xMin = 0.0,
      xMax = 1800.0,
    )
    val paceUi = DebriefPredictionUiMapper.mapPredictionCurve(paceCardio, UnitSystem.IMPERIAL)
    assertEquals("/mi", paceUi.chartData.yUnitLabel)
    assertEquals(
      UnitFormatters.formatSpeedValue(3.2, UnitSystem.IMPERIAL),
      paceUi.chartData.yValueFormatter(3.2f),
    )

    val mphCardio = paceCardio.copy(preferredSpeedUnit = SpeedDisplayUnit.MPH)
    val mphUi = DebriefPredictionUiMapper.mapPredictionCurve(mphCardio, UnitSystem.IMPERIAL)
    assertEquals("mph", mphUi.chartData.yUnitLabel)
    assertEquals(
      UnitFormatters.formatSpeedValue(3.2, SpeedDisplayUnit.MPH),
      mphUi.chartData.yValueFormatter(3.2f),
    )
  }

  @Test
  fun enrichCalibrationDiff_alignsA1eBasisAndNonReferenceSemVisibility() {
    val curve = ExercisePredictionCurveData(
      measurementProfile = MeasurementProfile.P01,
      stationSnapshot = StationSnapshot(inputUnit = InputUnit.LB),
      isPowerLaw = true,
      hasPriorBaseline = true,
      priorA1eSi = 57.0,
      updatedA1eSi = 59.0,
      priorA1ePlotAnchor = 252.0,
      updatedA1ePlotAnchor = 260.0,
      priorKe = 0.185,
      updatedKe = 0.178,
      updatedCurvePoints = listOf(DebriefCurvePoint(1.0, 260.0), DebriefCurvePoint(30.0, 142.0)),
    )
    val exDiff = ExerciseDiffItem(
      exerciseId = "ex_press_1",
      canonicalName = "Barbell Bench Press",
      currentVolumeSi = 2000.0,
      bestSetRawAnchor = 185.0,
      bestSetReactive = 8,
      bestSetStationSnapshot = StationSnapshot(inputUnit = InputUnit.LB),
      predictionCurve = curve,
    )
    val snapshot = finalizedSnapshot().copy(
      workoutDiff = WorkoutDiffSummary(exerciseDiffs = listOf(exDiff), totalWorkingSets = 3),
      calibrationDiff = FrozenCalibrationDiff(
        exerciseDeltas = listOf(
          ExerciseCalibrationDelta(
            exerciseId = "ex_press_1",
            previousKe = 0.185,
            newKe = 0.178,
            muscleScaleDeltas = listOf(MuscleScaleDelta(MajorMuscleGroup.CHEST, 1.000, 1.032, 114.0, 117.6)),
            previousA1eSi = 57.0,
            newA1eSi = 59.0,
          ),
        ),
      ),
    )
    val mapped = DebriefUiMapper.map(snapshot, DebriefLaunchMode.LIVE, UnitSystem.IMPERIAL)
    val calib = mapped.calibrationDiffItems.single()
    assertEquals("252 lb", calib.previousA1eLabel)
    assertEquals("260 lb", calib.newA1eLabel)
    assertNotNull(calib.a1eDeltaLabel)
    assertTrue(calib.showSemRow)
    assertEquals("Chest", calib.primarySemMuscleLabel)
    assertEquals("1.000", calib.primarySemBeforeLabel)
    assertEquals("1.032", calib.primarySemAfterLabel)

    val refOnly = DebriefPredictionUiMapper.enrichCalibrationDiff(
      base = CalibrationExerciseDiffUi("ex_ref", "Ref", "", "Initial", "0.180", "±15%", emptyList()),
      delta = ExerciseCalibrationDelta(
        exerciseId = "ex_ref",
        previousKe = null,
        newKe = 0.180,
        muscleScaleDeltas = listOf(MuscleScaleDelta(MajorMuscleGroup.CHEST, null, 1.000)),
      ),
      exDiff = null,
      unitSystem = UnitSystem.IMPERIAL,
    )
    assertFalse(refOnly.showSemRow)
  }
}
