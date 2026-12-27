package me.fru1t.gitgood.feature.datalab.deepdive

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.datalab.CalibrationInspectorState
import me.fru1t.gitgood.core.contracts.datalab.DecayCurveData
import me.fru1t.gitgood.core.contracts.datalab.ExerciseCalibrationInspectorRow
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveExerciseMapper.filterExercises
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveExerciseMapper.formatAnchor
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveExerciseMapper.formatDecimal
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveExerciseMapper.formatDensity
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveExerciseMapper.formatSeriesVal
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveExerciseMapper.mapPerExercise
import me.fru1t.gitgood.feature.datalab.deepdive.MuscleDeepDiveExerciseMapper.mapSeries

internal object MuscleDeepDiveUiMapper {

  fun map(
    deepDive: MuscleDeepDiveState,
    perExercise: PerExerciseAnalytics?,
    prefs: UserPreferences,
    activeTab: DeepDiveTab,
    activeHeroMetrics: Set<HeroMetricToggle>,
    overlayBodyweight: Boolean,
    hasBodyweightRecords: Boolean,
    subRegionEditor: SubRegionEditorUi?,
    allExerciseOptions: List<ExerciseSearchOptionUi>,
    searchQuery: String,
    debouncedQuery: String,
    selectedExerciseId: String?,
    isCalibrationInspectorOpen: Boolean,
    isSubmitting: Boolean,
  ): MuscleDeepDiveContentUi {
    val unitSystem = prefs.unitSystem
    val unitClass = deepDive.calibrationInspector.anchorUnitClass
    val norm = deepDive.heroSeries.isNormalized

    val hero = HeroSeriesSectionUi(
      timeframe = deepDive.heroSeries.timeframe,
      isNormalized = norm,
      activeMetrics = activeHeroMetrics,
      overlayBodyweight = overlayBodyweight,
      hasBodyweightRecords = hasBodyweightRecords,
      msiPoints = mapSeries(deepDive.heroSeries.msi) { formatSeriesVal(it, norm, unitClass, unitSystem) },
      capacityPoints = mapSeries(deepDive.heroSeries.capacity) { formatDecimal(it, 2) },
      volumePoints = mapSeries(deepDive.heroSeries.volume) {
        if (norm) formatDecimal(it, 2) else UnitFormatters.formatCompactMass(it, unitSystem)
      },
      effortPoints = mapSeries(deepDive.heroSeries.effort) { formatDecimal(it, 1) },
      bodyweightPoints = mapSeries(deepDive.heroSeries.bodyweightOverlay) {
        if (norm) formatDecimal(it, 2) else UnitFormatters.formatWeight(it, unitSystem)
      },
    )

    val calibUi = mapCalibrationInspector(deepDive.calibrationInspector, unitSystem)
    val perExerciseUi = perExercise?.let {
      mapPerExercise(it, unitSystem, calibUi.exerciseParams.firstOrNull { r -> r.exerciseId == it.exercise.uuid })
    }

    return MuscleDeepDiveContentUi(
      selectedMuscle = deepDive.muscleId,
      activeTab = activeTab,
      capacityLabel = formatDecimal(deepDive.capacity42d, 1),
      acuteLabel = formatDecimal(deepDive.acute7d, 1),
      freshnessLabel = "${(deepDive.freshness * 100.0).roundToInt()}%",
      neglectLabel = "A:C ${formatDecimal(deepDive.neglectRatio, 2)}",
      neglectState = deepDive.neglectState,
      isColdStart = deepDive.isColdStart,
      coldStartSessionsCount = deepDive.coldStartSessionsCount,
      populationFloorLabel = deepDive.populationFloorRatio?.let { "${formatDecimal(it, 2)}x floor" },
      activeInjuryNote = deepDive.activeInjuryWindow?.let { w ->
        val suffix = w.note?.takeIf { it.isNotBlank() }?.let { " — $it" }.orEmpty()
        "Active injury window since ${w.startLocalDate}$suffix"
      },
      heroSeries = hero,
      decayCurve = mapDecayCurve(deepDive.decayCurve, unitClass, unitSystem),
      subRegion = mapSubRegion(deepDive, subRegionEditor),
      top3Contenders = mapContenders(deepDive),
      rotationMix = deepDive.rotationMix.map {
        RotationSliceUi(
          exerciseId = it.exerciseId,
          canonicalName = it.canonicalName,
          sharePctLabel = "${(it.stimulusShare * 100.0).roundToInt()}%",
          shareFraction = it.stimulusShare.toFloat().coerceIn(0f, 1f),
        )
      },
      lrAsymmetry = deepDive.lrAsymmetry?.let { lr ->
        val sign = if (lr.meanDeltaPct > 0.0) "+" else ""
        LrAsymmetryUi(
          totalSplitSets = lr.totalSplitSets,
          summaryLabel = "${lr.totalSplitSets} split sets (${lr.totalLeftReactive} L / ${lr.totalRightReactive} R)",
          deltaLabel = "$sign${formatDecimal(lr.meanDeltaPct, 1)}% L vs R",
        )
      },
      densityPoints = mapSeries(deepDive.densityTrend) { formatDensity(it, norm, unitSystem) },
      topExercises = deepDive.topExercises.map { ex ->
        TopExerciseRowUi(
          exerciseId = ex.exerciseId,
          canonicalName = ex.canonicalName,
          roleLabel = if (ex.isPrimary) "Primary" else "Secondary",
          sessionCount = ex.sessionCount,
          latestA1eLabel = ex.latestA1e?.let { formatAnchor(it, unitClass, unitSystem) },
        )
      },
      calibrationInspector = calibUi,
      searchQuery = searchQuery,
      filteredExercises = filterExercises(allExerciseOptions, debouncedQuery),
      selectedExerciseId = selectedExerciseId,
      perExerciseDetail = perExerciseUi,
      isCalibrationInspectorOpen = isCalibrationInspectorOpen,
      isSubmitting = isSubmitting,
    )
  }

  fun formatMuscleName(muscle: MajorMuscleGroup): String = when (muscle) {
    MajorMuscleGroup.CARDIO -> "Cardio / Engine"
    else -> muscle.name.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
  }

  fun formatTimeframeLabel(timeframe: ChartTimeframe): String = when (timeframe) {
    ChartTimeframe.DAYS_7 -> "7d"
    ChartTimeframe.DAYS_30 -> "30d"
    ChartTimeframe.DAYS_90 -> "90d"
    ChartTimeframe.DAYS_180 -> "180d"
    ChartTimeframe.SEASON -> "Season"
    ChartTimeframe.YEAR_1 -> "1Y"
    ChartTimeframe.ALL_TIME -> "All"
  }

  fun formatWindowLabel(window: SubRegionWindow): String = when (window) {
    SubRegionWindow.DAYS_7 -> "7d"
    SubRegionWindow.DAYS_42 -> "42d"
    SubRegionWindow.SEASON -> "Season"
  }

  fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} (${error.id}) was not found."
    is AppError.StorageCorrupt -> error.details
    else -> "Action failed. Please try again."
  }

  private fun mapContenders(deepDive: MuscleDeepDiveState): List<ContenderUi> =
    deepDive.top3ReferenceContenders.map { c ->
      val hysteresis = when {
        c.isManualOverride -> "Manual Override"
        c.isCurrentReference -> "Active Reference"
        else -> "+${c.hysteresisMarginNeeded} sessions needed"
      }
      ContenderUi(
        exerciseId = c.exerciseId,
        canonicalName = c.canonicalName,
        unitClass = c.anchorUnitClass,
        qualifyingSessionCount = c.qualifyingSessionCount,
        totalWorkingSets = c.totalWorkingSets,
        isCurrentReference = c.isCurrentReference,
        isManualOverride = c.isManualOverride,
        hysteresisLabel = hysteresis,
      )
    }

  private fun mapDecayCurve(
    decay: DecayCurveData,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem,
  ): DecayCurveSectionUi = DecayCurveSectionUi(
    referenceExerciseName = decay.referenceExerciseName,
    a1eLabel = decay.a1e?.let { formatAnchor(it, unitClass, unitSystem) },
    keLabel = decay.ke?.let { "k_e = ${formatDecimal(it, 3)}" },
    curvePoints = decay.curvePoints.map { pt ->
      DecayPointUi(
        reactive = pt.reactive,
        projectedLabel = formatAnchor(pt.projectedAnchor, unitClass, unitSystem),
      )
    },
    scatterPoints = decay.scatterPoints.map { s ->
      DecayScatterUi(
        reactive = s.reactive,
        anchorLabel = formatAnchor(s.anchorSi, unitClass, unitSystem),
        dateLabel = s.localDate.toString(),
        excludedFromCurveFit = s.excludedFromCurveFit,
      )
    },
  )

  private fun mapSubRegion(
    deepDive: MuscleDeepDiveState,
    editor: SubRegionEditorUi?,
  ): SubRegionSectionUi {
    val balance = deepDive.subRegionBalance
    val rows = balance.rows.map { r ->
      val isBonusOnly = r.targetShare <= 0.0
      val deltaPct = r.deltaShare * 100.0
      val sign = if (deltaPct > 0.0) "+" else ""
      SubRegionRowUi(
        subRegion = r.subRegion,
        label = MuscleDeepDiveSubRegionHelper.formatSubRegionName(r.subRegion),
        targetPct = r.targetShare * 100.0,
        actualPct = r.actualShare * 100.0,
        deltaLabel = if (isBonusOnly) "Bonus" else "$sign${formatDecimal(deltaPct, 1)}%",
        isBonusOnly = isBonusOnly,
      )
    }
    return SubRegionSectionUi(
      window = balance.window,
      l1ErrorLabel = "L1 Error: ${formatDecimal(balance.l1Error * 100.0, 1)}%",
      recentBalanceBonusEarned = balance.recentBalanceBonusEarned,
      rows = rows,
      editor = editor,
    )
  }

  private fun mapCalibrationInspector(
    state: CalibrationInspectorState,
    unitSystem: UnitSystem,
  ): CalibrationInspectorUi = CalibrationInspectorUi(
    muscleId = state.muscleId,
    unitClass = state.anchorUnitClass,
    msiLabel = state.msi?.let { formatAnchor(it, state.anchorUnitClass, unitSystem) },
    currentReferenceExerciseId = state.currentReferenceExerciseId,
    currentReferenceExerciseName = state.currentReferenceExerciseName,
    isManualOverride = state.isManualOverride,
    exerciseParams = state.exerciseParams.map { mapCalibrationRow(it) },
  )

  private fun mapCalibrationRow(row: ExerciseCalibrationInspectorRow): CalibrationRowUi {
    val clampPct = (row.activeClampPct * 100.0).roundToInt()
    val confidence = when {
      row.sessionCount <= 0 -> "Cold Start"
      row.sessionCount < 6 -> "Low (${row.sessionCount}/6)"
      else -> "Steady (${row.sessionCount})"
    }
    return CalibrationRowUi(
      exerciseId = row.exerciseId,
      canonicalName = row.canonicalName,
      pinnedTupleLabel = row.pinnedTupleKey.ifEmpty { "Default" },
      semLabel = row.sem?.let { formatDecimal(it, 3) } ?: "—",
      keLabel = row.ke?.let { formatDecimal(it, 3) } ?: "—",
      sessionCount = row.sessionCount,
      clampLabel = "±$clampPct%",
      confidenceLabel = confidence,
    )
  }
}
