package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import java.time.ZoneOffset
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.datalab.ChartDataPoint
import me.fru1t.gitgood.core.contracts.datalab.ChartSeriesData
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.contracts.workout.PinnedChartPoint
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId

/** Validates [CustomChartConfig] constraints and converts chart series to Today Hub payloads. */
internal object CustomChartValidator {

  const val MAX_PINNED_CHARTS: Int = 5

  fun timeframeStart(timeframe: ChartTimeframe, today: LocalDate): LocalDate = when (timeframe) {
    ChartTimeframe.DAYS_7 -> today.minusDays(6)
    ChartTimeframe.DAYS_30 -> today.minusDays(29)
    ChartTimeframe.DAYS_90 -> today.minusDays(89)
    ChartTimeframe.DAYS_180 -> today.minusDays(179)
    ChartTimeframe.YEAR_1 -> today.minusDays(364)
    ChartTimeframe.SEASON -> SeasonId.fromLocalDate(today).startLocalDate
    ChartTimeframe.ALL_TIME -> LocalDate.of(1970, 1, 1)
  }

  fun validateConfig(
    config: CustomChartConfig,
    requireTitle: Boolean,
  ): AppError.ValidationError? {
    if (requireTitle && config.title.isBlank()) {
      return AppError.ValidationError("title", "Chart title must not be empty.")
    }
    if (config.axisMode == ChartAxisMode.DUAL && config.secondarySeries == null) {
      return AppError.ValidationError("secondarySeries", "Dual axis mode requires a secondary series.")
    }
    validateSeries(config.primarySeries, "primarySeries")?.let { return it }
    config.secondarySeries?.let { sec ->
      validateSeries(sec, "secondarySeries")?.let { return it }
    }
    return null
  }

  private fun validateSeries(
    spec: ChartSeriesSpec,
    field: String,
  ): AppError.ValidationError? {
    val scopeValid = when (spec.metric) {
      ChartMetric.EST_1RM, ChartMetric.RAW_WEIGHT_REPS -> spec.scopeType == ChartScopeType.EXERCISE
      ChartMetric.MSI -> spec.scopeType == ChartScopeType.MUSCLE
      ChartMetric.BODYWEIGHT, ChartMetric.SENTIMENT -> spec.scopeType == ChartScopeType.ATHLETE
      ChartMetric.CAPACITY, ChartMetric.DENSITY, ChartMetric.XP ->
        spec.scopeType == ChartScopeType.MUSCLE || spec.scopeType == ChartScopeType.ATHLETE
      ChartMetric.VOLUME -> true
    }
    if (!scopeValid) {
      return AppError.ValidationError(
        field = field,
        reason = "Metric ${spec.metric} is incompatible with scope ${spec.scopeType}.",
      )
    }
    if (spec.scopeType == ChartScopeType.MUSCLE) {
      val muscle = spec.scopeId?.let { runCatching { MajorMuscleGroup.valueOf(it) }.getOrNull() }
      if (muscle == null) {
        return AppError.ValidationError(field, "Muscle scope requires a valid MajorMuscleGroup scopeId.")
      }
    }
    if (spec.scopeType == ChartScopeType.EXERCISE && spec.scopeId.isNullOrBlank()) {
      return AppError.ValidationError(field, "Exercise scope requires a non-blank exerciseId.")
    }
    return null
  }

  fun toPinnedChartData(seriesData: ChartSeriesData): PinnedChartData = PinnedChartData(
    config = seriesData.config,
    primaryPoints = seriesData.primaryPoints.map { toPinnedPoint(it) },
    secondaryPoints = seriesData.secondaryPoints.map { toPinnedPoint(it) },
  )

  private fun toPinnedPoint(point: ChartDataPoint): PinnedChartPoint = PinnedChartPoint(
    label = point.label.ifBlank { point.localDate.toString() },
    xMillis = point.localDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    yValue = point.value,
  )
}
