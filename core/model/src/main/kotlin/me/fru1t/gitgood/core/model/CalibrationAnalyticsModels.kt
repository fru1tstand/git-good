package me.fru1t.gitgood.core.model

import java.time.LocalDate
import kotlinx.serialization.Serializable

/** Per-exercise decay slope calibration parameter (`k_e`) keyed by `(exerciseId, pinnedTupleKey)`. */
@Serializable
data class ExerciseCalibration(
  val exerciseId: String,
  val pinnedTupleKey: String = "",
  val ke: Double,
  val sessionCount: Int = 0,
  val updatedAtUtc: Long,
)

/** Per-exercise per-muscle strength scaling parameter (`s_{e,m}`) keyed by `(exerciseId, pinnedTupleKey, muscleId)`. */
@Serializable
data class ExerciseMuscleScale(
  val exerciseId: String,
  val pinnedTupleKey: String = "",
  val muscleId: MajorMuscleGroup,
  val sem: Double,
  val updatedAtUtc: Long,
)

/** Muscle Strength Index benchmark for a `(muscleId, anchorUnitClass)` pair. */
@Serializable
data class MuscleStrengthIndex(
  val muscleId: MajorMuscleGroup,
  val anchorUnitClass: AnchorUnitClass,
  val referenceExerciseId: String? = null,
  val msi: Double,
  val isManualOverride: Boolean = false,
  val updatedAtUtc: Long,
)

/** Per-`(templateId, muscleId)` expected session load EWMA (`B_{t,m}`). */
@Serializable
data class TemplateMuscleBaseline(
  val templateId: String,
  val muscleId: MajorMuscleGroup,
  val expectedLoad: Double,
  val qualifyingSessionCount: Int = 0,
  val updatedAtUtc: Long,
)

/** Neglect alert classification derived from Acute:Chronic ratio (`A_m / C_m`). */
@Serializable
enum class NeglectState {
  NONE,
  WARNING,
  NEGLECTED,
}

/** Lookback window options for Sub-Region Target-vs-Actual comparisons. */
@Serializable
enum class SubRegionWindow {
  DAYS_7,
  DAYS_42,
  SEASON,
}

/** Materialized daily capacity, acute load, freshness, and XP snapshot per `(localDate, muscleId)`. */
@Serializable
data class DerivedDailySnapshot(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val muscleId: MajorMuscleGroup,
  val dailyLoad: Double = 0.0,
  val capacity42d: Double = 0.0,
  val acute7d: Double = 0.0,
  val freshness: Double = 0.0,
  val neglectRatio: Double = 0.0,
  val dailySystemicLoad: Double = 0.0,
  val dailyXp: Int = 0,
  val commitCount: Int = 0,
  val activeRecoveryMask: Int = 0,
  val subRegionL1Error: Double = 0.0,
  val subRegionWatermark: Double = 0.0,
)

/** Metric plotted by a [ChartSeriesSpec] in the Custom Chart Builder. */
@Serializable
enum class ChartMetric {
  MSI,
  CAPACITY,
  EST_1RM,
  RAW_WEIGHT_REPS,
  VOLUME,
  BODYWEIGHT,
  SENTIMENT,
  DENSITY,
  XP,
}

/** Whether a custom chart displays one or two y-axes. */
@Serializable
enum class ChartAxisMode {
  SINGLE,
  DUAL,
}

/** Entity scope targeted by a [ChartSeriesSpec]. */
@Serializable
enum class ChartScopeType {
  ATHLETE,
  MUSCLE,
  EXERCISE,
}

/** Timeframe window displayed by a [CustomChartConfig]. */
@Serializable
enum class ChartTimeframe {
  DAYS_7,
  DAYS_30,
  DAYS_90,
  DAYS_180,
  YEAR_1,
  SEASON,
  ALL_TIME,
}

/** Configuration for a single data series inside a [CustomChartConfig]. */
@Serializable
data class ChartSeriesSpec(
  val metric: ChartMetric,
  val scopeType: ChartScopeType,
  val scopeId: String? = null,
  val pinnedTupleKey: String? = null,
)

/** User-defined analytics chart (max 2 series per chart, max 5 pinned to Today Hub). */
@Serializable
data class CustomChartConfig(
  val id: String,
  val title: String,
  val axisMode: ChartAxisMode = ChartAxisMode.SINGLE,
  val primarySeries: ChartSeriesSpec,
  val secondarySeries: ChartSeriesSpec? = null,
  val timeframe: ChartTimeframe = ChartTimeframe.DAYS_90,
  val useViewTimeNormalized: Boolean = false,
  val pinnedToToday: Boolean = false,
  val pinOrder: Int? = null,
)

/** Deterministic statistical correlation insight surfaced when both buckets have `N >= 10`. */
@Serializable
data class CachedInsight(
  val id: String,
  val ruleId: String,
  val title: String,
  val summary: String,
  val bucketAN: Int,
  val bucketBN: Int,
  val metricDelta: Double,
  val dismissed: Boolean = false,
  val computedAtUtc: Long,
)
