package me.fru1t.gitgood.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.MajorMuscleGroup

@Entity(
  tableName = "exercise_calibrations",
  primaryKeys = ["exercise_id", "pinned_tuple_key"],
  indices = [Index(value = ["exercise_id"])],
)
data class ExerciseCalibrationEntity(
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "pinned_tuple_key")
  val pinnedTupleKey: String,
  @ColumnInfo(name = "k_e")
  val ke: Double,
  @ColumnInfo(name = "session_count")
  val sessionCount: Int,
  @ColumnInfo(name = "updated_at_utc")
  val updatedAtUtc: Long,
)

@Entity(
  tableName = "exercise_muscle_scales",
  primaryKeys = ["exercise_id", "pinned_tuple_key", "muscle_id"],
  indices = [Index(value = ["exercise_id"])],
)
data class ExerciseMuscleScaleEntity(
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "pinned_tuple_key")
  val pinnedTupleKey: String,
  @ColumnInfo(name = "muscle_id")
  val muscleId: MajorMuscleGroup,
  @ColumnInfo(name = "s_em")
  val sem: Double,
  @ColumnInfo(name = "updated_at_utc")
  val updatedAtUtc: Long,
)

@Entity(
  tableName = "muscle_strength_indices",
  primaryKeys = ["muscle_id", "anchor_unit_class"],
  indices = [Index(value = ["reference_exercise_id"])],
)
data class MuscleStrengthIndexEntity(
  @ColumnInfo(name = "muscle_id")
  val muscleId: MajorMuscleGroup,
  @ColumnInfo(name = "anchor_unit_class")
  val anchorUnitClass: AnchorUnitClass,
  @ColumnInfo(name = "reference_exercise_id")
  val referenceExerciseId: String?,
  @ColumnInfo(name = "msi")
  val msi: Double,
  @ColumnInfo(name = "is_manual_override")
  val isManualOverride: Boolean,
  @ColumnInfo(name = "updated_at_utc")
  val updatedAtUtc: Long,
)

@Entity(
  tableName = "template_muscle_baselines",
  primaryKeys = ["template_id", "muscle_id"],
  foreignKeys = [
    ForeignKey(
      entity = WorkoutTemplateEntity::class,
      parentColumns = ["id"],
      childColumns = ["template_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["template_id"])],
)
data class TemplateMuscleBaselineEntity(
  @ColumnInfo(name = "template_id")
  val templateId: String,
  @ColumnInfo(name = "muscle_id")
  val muscleId: MajorMuscleGroup,
  @ColumnInfo(name = "expected_load")
  val expectedLoad: Double,
  @ColumnInfo(name = "qualifying_session_count")
  val qualifyingSessionCount: Int,
  @ColumnInfo(name = "updated_at_utc")
  val updatedAtUtc: Long,
)

@Entity(
  tableName = "derived_daily_snapshots",
  primaryKeys = ["local_date", "muscle_id"],
  indices = [Index(value = ["local_date"])],
)
data class DerivedDailySnapshotEntity(
  @ColumnInfo(name = "local_date")
  val localDate: LocalDate,
  @ColumnInfo(name = "muscle_id")
  val muscleId: MajorMuscleGroup,
  @ColumnInfo(name = "daily_load")
  val dailyLoad: Double,
  @ColumnInfo(name = "capacity_42d")
  val capacity42d: Double,
  @ColumnInfo(name = "acute_7d")
  val acute7d: Double,
  @ColumnInfo(name = "freshness")
  val freshness: Double,
  @ColumnInfo(name = "neglect_ratio")
  val neglectRatio: Double,
  @ColumnInfo(name = "daily_systemic_load")
  val dailySystemicLoad: Double,
  @ColumnInfo(name = "daily_xp")
  val dailyXp: Int,
  @ColumnInfo(name = "commit_count")
  val commitCount: Int,
  @ColumnInfo(name = "active_recovery_mask")
  val activeRecoveryMask: Int,
  @ColumnInfo(name = "sub_region_l1_error")
  val subRegionL1Error: Double,
  @ColumnInfo(name = "sub_region_watermark")
  val subRegionWatermark: Double,
)

@Entity(
  tableName = "custom_chart_configs",
  indices = [Index(value = ["pinned_to_today", "pin_order"])],
)
data class CustomChartConfigEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "axis_mode")
  val axisMode: ChartAxisMode,
  @ColumnInfo(name = "primary_series_json")
  val primarySeries: ChartSeriesSpec,
  @ColumnInfo(name = "secondary_series_json")
  val secondarySeries: ChartSeriesSpec?,
  @ColumnInfo(name = "timeframe")
  val timeframe: ChartTimeframe,
  @ColumnInfo(name = "use_view_time_normalized")
  val useViewTimeNormalized: Boolean,
  @ColumnInfo(name = "pinned_to_today")
  val pinnedToToday: Boolean,
  @ColumnInfo(name = "pin_order")
  val pinOrder: Int?,
)

@Entity(tableName = "cached_insights")
data class CachedInsightEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "rule_id")
  val ruleId: String,
  @ColumnInfo(name = "title")
  val title: String,
  @ColumnInfo(name = "summary")
  val summary: String,
  @ColumnInfo(name = "bucket_a_n")
  val bucketAN: Int,
  @ColumnInfo(name = "bucket_b_n")
  val bucketBN: Int,
  @ColumnInfo(name = "metric_delta")
  val metricDelta: Double,
  @ColumnInfo(name = "dismissed")
  val dismissed: Boolean,
  @ColumnInfo(name = "computed_at_utc")
  val computedAtUtc: Long,
)
