package me.fru1t.gitgood.feature.datalab.charts

import java.util.Locale
import me.fru1t.gitgood.core.contracts.datalab.ChartDataPoint
import me.fru1t.gitgood.core.contracts.datalab.ChartSeriesData
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.UnitSystem

/** Pure UI-boundary compatibility, validation, and preview formatting for View 20. */
internal object CustomChartBuilderValidator {

  fun allowedScopesFor(metric: ChartMetric): List<ChartScopeType> = when (metric) {
    ChartMetric.EST_1RM,
    ChartMetric.RAW_WEIGHT_REPS,
    -> listOf(ChartScopeType.EXERCISE)

    ChartMetric.MSI -> listOf(ChartScopeType.MUSCLE)

    ChartMetric.BODYWEIGHT,
    ChartMetric.SENTIMENT,
    -> listOf(ChartScopeType.ATHLETE)

    ChartMetric.CAPACITY,
    ChartMetric.DENSITY,
    ChartMetric.XP,
    -> listOf(ChartScopeType.ATHLETE, ChartScopeType.MUSCLE)

    ChartMetric.VOLUME -> ChartScopeType.entries
  }

  fun isScopeCompatible(metric: ChartMetric, scopeType: ChartScopeType): Boolean =
    scopeType in allowedScopesFor(metric)

  fun validateSeries(series: ChartSeriesDraftUi): String? {
    if (!isScopeCompatible(series.metric, series.scopeType)) {
      val allowed = allowedScopesFor(series.metric).joinToString(" / ") { scopeLabel(it) }
      return "${metricLabel(series.metric)} requires $allowed scope."
    }
    return when (series.scopeType) {
      ChartScopeType.ATHLETE -> null
      ChartScopeType.MUSCLE -> {
        val validMuscle = series.scopeId?.let { runCatching { MajorMuscleGroup.valueOf(it) }.getOrNull() }
        if (validMuscle == null) "Select a muscle group." else null
      }
      ChartScopeType.EXERCISE -> {
        if (series.scopeId.isNullOrBlank()) "Select an exercise." else null
      }
    }
  }

  fun validateAndAnnotate(
    content: CustomChartBuilderContentUi,
    requireTitle: Boolean = true,
  ): CustomChartBuilderContentUi {
    val titleError = if (requireTitle && content.title.isBlank()) {
      "Chart title must not be empty."
    } else {
      null
    }
    val primaryValidated = content.primarySeries.copy(
      validationError = validateSeries(content.primarySeries),
    )
    val secondaryValidated = if (content.axisMode == ChartAxisMode.DUAL) {
      val sec = content.secondarySeries ?: ChartSeriesDraftUi(
        metric = ChartMetric.VOLUME,
        scopeType = ChartScopeType.ATHLETE,
      )
      sec.copy(validationError = validateSeries(sec))
    } else {
      null
    }
    val pinLimitError = if (content.pinnedToToday && !content.canPinAnother) {
      "Maximum ${CustomChartBuilderContentUi.MAX_PINNED_CHARTS} charts can be pinned to Today Hub."
    } else {
      null
    }

    val canSave = titleError == null &&
      primaryValidated.validationError == null &&
      (secondaryValidated == null || secondaryValidated.validationError == null) &&
      pinLimitError == null

    return content.copy(
      titleError = titleError,
      primarySeries = primaryValidated,
      secondarySeries = secondaryValidated,
      pinLimitError = pinLimitError,
      canSave = canSave,
    )
  }

  fun isPreviewStructurallyValid(content: CustomChartBuilderContentUi): Boolean {
    if (validateSeries(content.primarySeries) != null) return false
    if (content.axisMode == ChartAxisMode.DUAL) {
      val sec = content.secondarySeries ?: return false
      if (validateSeries(sec) != null) return false
    }
    return true
  }

  fun toConfig(content: CustomChartBuilderContentUi): CustomChartConfig = CustomChartConfig(
    id = content.chartId.orEmpty(),
    title = content.title.trim(),
    axisMode = content.axisMode,
    primarySeries = toSeriesSpec(content.primarySeries),
    secondarySeries = if (content.axisMode == ChartAxisMode.DUAL) {
      content.secondarySeries?.let(::toSeriesSpec)
    } else {
      null
    },
    timeframe = content.timeframe,
    useViewTimeNormalized = content.useViewTimeNormalized,
    pinnedToToday = content.pinnedToToday,
  )

  fun formatPreview(
    data: ChartSeriesData,
    unitSystem: UnitSystem,
  ): ChartPreviewUi {
    val p = data.primaryPoints
    val s = data.secondaryPoints
    val isEmpty = p.isEmpty() && s.isEmpty()
    return ChartPreviewUi(
      isLoading = false,
      isEmpty = isEmpty,
      errorMessage = null,
      primaryPointsCount = p.size,
      primarySummary = summarizePoints("Primary", p, unitSystem),
      secondaryPointsCount = s.size,
      secondarySummary = if (data.config.axisMode == ChartAxisMode.DUAL) {
        summarizePoints("Secondary", s, unitSystem)
      } else {
        null
      },
    )
  }

  fun metricLabel(metric: ChartMetric): String = when (metric) {
    ChartMetric.MSI -> "MSI"
    ChartMetric.CAPACITY -> "Capacity"
    ChartMetric.EST_1RM -> "Est. 1RM"
    ChartMetric.RAW_WEIGHT_REPS -> "Raw Weight x Reps"
    ChartMetric.VOLUME -> "Volume"
    ChartMetric.BODYWEIGHT -> "Bodyweight"
    ChartMetric.SENTIMENT -> "Sentiment"
    ChartMetric.DENSITY -> "Density"
    ChartMetric.XP -> "XP"
  }

  fun scopeLabel(scopeType: ChartScopeType): String = when (scopeType) {
    ChartScopeType.ATHLETE -> "Whole Body"
    ChartScopeType.MUSCLE -> "Muscle"
    ChartScopeType.EXERCISE -> "Exercise"
  }

  fun buildInitialContent(
    existing: CustomChartConfig?,
    pinnedCharts: List<CustomChartConfig>,
    unitSystem: UnitSystem,
    exercises: List<ExerciseOptionUi>,
  ): CustomChartBuilderContentUi {
    val initial = if (existing != null) {
      CustomChartBuilderContentUi(
        chartId = existing.id,
        isEditMode = true,
        title = existing.title,
        axisMode = existing.axisMode,
        primarySeries = existing.primarySeries.toDraft(),
        secondarySeries = existing.secondarySeries?.toDraft(),
        timeframe = existing.timeframe,
        useViewTimeNormalized = existing.useViewTimeNormalized,
        pinnedToToday = existing.pinnedToToday,
        existingPinnedCount = pinnedCharts.count { it.id != existing.id },
        wasOriginallyPinned = existing.pinnedToToday,
        unitSystem = unitSystem,
        availableExercises = exercises,
      )
    } else {
      CustomChartBuilderContentUi(
        chartId = null,
        isEditMode = false,
        existingPinnedCount = pinnedCharts.size,
        wasOriginallyPinned = false,
        unitSystem = unitSystem,
        availableExercises = exercises,
      )
    }
    return validateAndAnnotate(initial, requireTitle = false)
  }

  fun formatError(error: me.fru1t.gitgood.core.contracts.common.AppError): String = when (error) {
    is me.fru1t.gitgood.core.contracts.common.AppError.ValidationError -> error.reason
    is me.fru1t.gitgood.core.contracts.common.AppError.InvariantBlocked -> error.reason
    is me.fru1t.gitgood.core.contracts.common.AppError.NotFound -> "${error.entity} (${error.id}) was not found."
    else -> "Unable to save custom chart."
  }

  private fun ChartSeriesSpec.toDraft(): ChartSeriesDraftUi = ChartSeriesDraftUi(
    metric = metric,
    scopeType = scopeType,
    scopeId = scopeId,
    pinnedTupleKey = pinnedTupleKey.orEmpty(),
  )

  private fun toSeriesSpec(draft: ChartSeriesDraftUi): ChartSeriesSpec = ChartSeriesSpec(
    metric = draft.metric,
    scopeType = draft.scopeType,
    scopeId = when (draft.scopeType) {
      ChartScopeType.ATHLETE -> null
      ChartScopeType.MUSCLE, ChartScopeType.EXERCISE -> draft.scopeId
    },
    pinnedTupleKey = draft.pinnedTupleKey.trim().ifBlank { null },
  )

  private fun summarizePoints(
    prefix: String,
    points: List<ChartDataPoint>,
    unitSystem: UnitSystem,
  ): String? {
    if (points.isEmpty()) return null
    val latest = points.last()
    val minVal = points.minOf { it.value }
    val maxVal = points.maxOf { it.value }
    return "$prefix: ${points.size} pts · Latest ${formatDecimal(latest.value)} (${latest.localDate}) · " +
      "Range ${formatDecimal(minVal)}–${formatDecimal(maxVal)} [${unitSystem.name.lowercase()}]"
  }

  private fun formatDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)
}
