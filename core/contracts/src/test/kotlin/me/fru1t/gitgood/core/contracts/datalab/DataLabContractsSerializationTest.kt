package me.fru1t.gitgood.core.contracts.datalab

import java.time.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.workout.ContributionDaySummary
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.contracts.workout.PinnedChartPoint
import me.fru1t.gitgood.core.contracts.workout.RepMaxPrEntry
import me.fru1t.gitgood.core.contracts.workout.ScrimProjectionPoint
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseCalibration
import me.fru1t.gitgood.core.model.ExerciseCalibrationDelta
import me.fru1t.gitgood.core.model.ExerciseMuscleScale
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleStrengthIndex
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SubRegionWindow
import org.junit.Assert.assertEquals
import org.junit.Test

class DataLabContractsSerializationTest {

  private val json = Json

  @Test
  fun dataLabOverviewAndChartRoundTrip() {
    val chartConfig = CustomChartConfig(
      id = "chart-1",
      title = "Chest MSI vs Capacity",
      axisMode = ChartAxisMode.DUAL,
      primarySeries = ChartSeriesSpec(
        metric = ChartMetric.MSI,
        scopeType = ChartScopeType.MUSCLE,
        scopeId = MajorMuscleGroup.CHEST.name,
      ),
      secondarySeries = ChartSeriesSpec(
        metric = ChartMetric.CAPACITY,
        scopeType = ChartScopeType.MUSCLE,
        scopeId = MajorMuscleGroup.CHEST.name,
      ),
      timeframe = ChartTimeframe.DAYS_90,
      useViewTimeNormalized = true,
      pinnedToToday = true,
      pinOrder = 0,
    )

    val overview = DataLabOverview(
      nonagonVertices = listOf(
        NonagonVertex(
          muscleId = MajorMuscleGroup.CHEST,
          capacity42d = 12.5,
          actualCapacityShare = 0.14,
          targetCapacityShare = 0.13,
          nonagonNormalizedScore = 1.08,
          populationFloorRatio = 1.4,
          activeThresholdMet = true,
        ),
      ),
      pushPullRatio = 1.05,
      posteriorQuadsRatio = 0.92,
      heatmapMuscles = listOf(
        HeatmapMuscleItem(
          muscleId = MajorMuscleGroup.CHEST,
          capacity42d = 12.5,
          acute7d = 10.2,
          freshness = 2.3,
          neglectRatio = 0.82,
          neglectState = NeglectState.NONE,
          isColdStart = false,
          isInjuryFlagged = false,
        ),
      ),
      stickFigureMode = false,
      contributionDays = listOf(
        ContributionDaySummary(
          localDate = LocalDate.of(2026, 11, 29),
          commitCount = 1,
          dailySystemicLoad = 9.4,
          dailyXpAwarded = 310,
          activeRecoveryModes = listOf(EffectiveRecoveryMode.NONE),
        ),
      ),
      archivedRewindsCount = 2,
      pinnedCharts = listOf(
        PinnedChartData(
          config = chartConfig,
          primaryPoints = listOf(PinnedChartPoint("Nov 29", 1_700_000_000_000L, 102.5)),
        ),
      ),
      savedCharts = listOf(chartConfig),
      insights = listOf(
        CachedInsight(
          id = "ins-1",
          ruleId = "REST_INTERVAL_DELTA",
          title = "Longer rest improves top-set anchor",
          summary = "Sample synthetic insight",
          bucketAN = 12,
          bucketBN = 14,
          metricDelta = 0.08,
          dismissed = false,
          computedAtUtc = 1_700_000_000_000L,
        ),
      ),
      totalCommitsCount = 26,
    )

    assertEquals(overview, json.decodeFromString<DataLabOverview>(json.encodeToString(overview)))

    val seriesData = ChartSeriesData(
      config = chartConfig,
      primaryPoints = listOf(ChartDataPoint(LocalDate.of(2026, 11, 29), 102.5, "102.5")),
      secondaryPoints = listOf(ChartDataPoint(LocalDate.of(2026, 11, 29), 12.5, "12.5")),
    )
    assertEquals(seriesData, json.decodeFromString<ChartSeriesData>(json.encodeToString(seriesData)))
  }

  @Test
  fun deepDivePerExerciseAndRecoveryRoundTrip() {
    val date = LocalDate.of(2026, 11, 29)
    val subRegionBalance = SubRegionBalanceView(
      muscleId = MajorMuscleGroup.CHEST,
      window = SubRegionWindow.DAYS_42,
      rows = listOf(
        SubRegionRow(
          subRegion = MuscleSubRegion.MID_CHEST,
          targetShare = 0.45,
          actualShare = 0.50,
          deltaShare = 0.05,
        ),
      ),
      l1Error = 0.10,
      recentBalanceBonusEarned = true,
    )

    val deepDive = MuscleDeepDiveState(
      muscleId = MajorMuscleGroup.CHEST,
      capacity42d = 14.0,
      acute7d = 12.0,
      freshness = 2.0,
      neglectRatio = 0.85,
      neglectState = NeglectState.NONE,
      coldStartSessionsCount = 8,
      isColdStart = false,
      populationFloorRatio = 1.6,
      activeInjuryWindow = null,
      heroSeries = HeroChartSeries(
        timeframe = ChartTimeframe.DAYS_90,
        isNormalized = true,
        msi = listOf(ChartDataPoint(date, 105.0)),
      ),
      decayCurve = DecayCurveData(
        referenceExerciseId = "ex-bench",
        referenceExerciseName = "Synthetic Press",
        a1e = 105.0,
        ke = 0.08,
        curvePoints = listOf(ScrimProjectionPoint(reactive = 1, projectedAnchor = 105.0)),
        scatterPoints = listOf(DecayScatterPoint(reactive = 8, anchorSi = 88.0, localDate = date)),
      ),
      subRegionBalance = subRegionBalance,
      top3ReferenceContenders = listOf(
        ReferenceContender(
          muscleId = MajorMuscleGroup.CHEST,
          anchorUnitClass = AnchorUnitClass.MASS_KG,
          exerciseId = "ex-bench",
          canonicalName = "Synthetic Press",
          qualifyingSessionCount = 12,
          totalWorkingSets = 36,
          isCurrentReference = true,
          isManualOverride = false,
          hysteresisMarginNeeded = 0,
        ),
      ),
      rotationMix = listOf(ExerciseRotationSlice("ex-bench", "Synthetic Press", 0.75, 10.5)),
      lrAsymmetry = LrAsymmetrySummary(4, 40, 42, 0.05),
      densityTrend = listOf(ChartDataPoint(date, 180.0)),
      topExercises = listOf(MuscleExerciseSummary("ex-bench", "Synthetic Press", true, 12, 105.0)),
      calibrationInspector = CalibrationInspectorState(
        muscleId = MajorMuscleGroup.CHEST,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
        msi = 105.0,
        currentReferenceExerciseId = "ex-bench",
        currentReferenceExerciseName = "Synthetic Press",
        isManualOverride = false,
        exerciseParams = listOf(
          ExerciseCalibrationInspectorRow("ex-bench", "Synthetic Press", "", 1.0, 0.08, 12, 0.05),
        ),
      ),
      hasBodyweightRecords = true,
    )
    assertEquals(deepDive, json.decodeFromString<MuscleDeepDiveState>(json.encodeToString(deepDive)))

    val exercise = Exercise(
      uuid = "ex-bench",
      canonicalName = "Synthetic Press",
      activeVersionId = "ev-1",
      movementVerb = MovementVerb.PRESS,
      equipmentType = EquipmentType.BARBELL,
      createdAtUtc = 1_700_000_000_000L,
    )
    val version = ExerciseVersion(
      id = "ev-1",
      exerciseId = "ex-bench",
      versionNum = 1,
      majorSubregionRatios = MajorSubregionRatios(mapOf(MajorMuscleGroup.CHEST to 1.0)),
      measurementProfile = MeasurementProfile(
        anchorDimension = AnchorDimension.WEIGHT,
        anchorUnitClass = AnchorUnitClass.MASS_KG,
        reactiveDimension = ReactiveDimension.REPS,
      ),
      familyId = "fam-press",
      systemicCostFactor = 1.2,
      createdAtUtc = 1_700_000_000_000L,
    )
    val perEx = PerExerciseAnalytics(
      exercise = exercise,
      activeVersion = version,
      availablePinnedTuples = listOf(""),
      prTable = listOf(RepMaxPrEntry(5, 92.5, 92.5, date, "c-1")),
      latestA1e = 105.0,
    )
    assertEquals(perEx, json.decodeFromString<PerExerciseAnalytics>(json.encodeToString(perEx)))

    val recovery = RecoveryManagerState(
      activeWindows = listOf(
        RecoveryWindow(
          id = "rw-1",
          type = RecoveryWindowType.DELOAD,
          startLocalDate = date,
          endLocalDate = date.plusDays(6),
        ),
      ),
      layoffReentry = LayoffReentryStatus(isActive = false, qualifyingIdleDays = 0, reentryRampDaysRemaining = 0),
      pendingCheckinWindowIds = setOf("rw-2"),
    )
    assertEquals(recovery, json.decodeFromString<RecoveryManagerState>(json.encodeToString(recovery)))

    val catchUp = CatchUpSummary(
      finalizedPendingSegments = 1,
      rolledDaysCount = 3,
      weeklyCloseBonusesAwarded = 1,
      quarterlyRewindGeneratedSeasonId = SeasonId.parse("2026-Q3"),
    )
    assertEquals(catchUp, json.decodeFromString<CatchUpSummary>(json.encodeToString(catchUp)))

    val calibResult = CalibrationUpdateResult(
      updatedSnapshot = CalibrationSnapshot(
        exerciseCalibrations = listOf(ExerciseCalibration("ex-bench", "", 0.08, 12, 1_700_000_000_000L)),
        muscleScales = listOf(ExerciseMuscleScale("ex-bench", "", MajorMuscleGroup.CHEST, 1.0, 1_700_000_000_000L)),
        muscleStrengthIndices = listOf(
          MuscleStrengthIndex(MajorMuscleGroup.CHEST, AnchorUnitClass.MASS_KG, "ex-bench", 105.0, false, 1_700_000_000_000L),
        ),
      ),
      diff = FrozenCalibrationDiff(
        exerciseDeltas = listOf(ExerciseCalibrationDelta("ex-bench", "", 0.082, 0.08)),
      ),
      selectedReferences = mapOf(MajorMuscleGroup.CHEST to "ex-bench"),
    )
    assertEquals(calibResult, json.decodeFromString<CalibrationUpdateResult>(json.encodeToString(calibResult)))
  }
}
