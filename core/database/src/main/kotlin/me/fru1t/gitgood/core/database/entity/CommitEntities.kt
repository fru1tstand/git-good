package me.fru1t.gitgood.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenCalibrationDiff
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PrFlags
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.WorkoutSentiment

@Entity(
  tableName = "commits",
  indices = [
    Index(value = ["local_date", "created_at_utc", "id"]),
    Index(value = ["local_date", "utc_offset_minutes", "iana_zone_id"]),
    Index(value = ["season_id"]),
  ],
)
data class CommitEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "local_date")
  val localDate: LocalDate,
  @ColumnInfo(name = "timestamp_utc")
  val timestampUtc: Long,
  @ColumnInfo(name = "created_at_utc")
  val createdAtUtc: Long,
  @ColumnInfo(name = "utc_offset_minutes")
  val utcOffsetMinutes: Int,
  @ColumnInfo(name = "iana_zone_id")
  val ianaZoneId: String,
  @ColumnInfo(name = "season_id")
  val seasonId: SeasonId,
  @ColumnInfo(name = "note")
  val note: String?,
)

@Entity(
  tableName = "commit_segments",
  foreignKeys = [
    ForeignKey(
      entity = CommitEntity::class,
      parentColumns = ["id"],
      childColumns = ["commit_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["commit_id"]),
    Index(value = ["commit_id", "segment_index"]),
    Index(value = ["finalization_status", "lootbox_opened"]),
    Index(value = ["workout_template_id"]),
    Index(value = ["branch_id"]),
  ],
)
data class CommitSegmentEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "commit_id")
  val commitId: String,
  @ColumnInfo(name = "segment_index")
  val segmentIndex: Int,
  @ColumnInfo(name = "origin_type")
  val originType: OriginType,
  @ColumnInfo(name = "workout_template_id")
  val workoutTemplateId: String?,
  @ColumnInfo(name = "branch_id")
  val branchId: String?,
  @ColumnInfo(name = "cycle_id")
  val cycleId: String?,
  @ColumnInfo(name = "effort_slider")
  val effortSlider: Int,
  @ColumnInfo(name = "overall_sentiment")
  val overallSentiment: WorkoutSentiment?,
  @ColumnInfo(name = "debrief_note")
  val debriefNote: String?,
  @ColumnInfo(name = "update_template_requested")
  val updateTemplateRequested: Boolean,
  @ColumnInfo(name = "started_at_utc")
  val startedAtUtc: Long,
  @ColumnInfo(name = "finished_at_utc")
  val finishedAtUtc: Long,
  @ColumnInfo(name = "elapsed_duration_ms")
  val elapsedDurationMs: Long,
  @ColumnInfo(name = "template_completion_status")
  val templateCompletionStatus: TemplateCompletionStatus,
  @ColumnInfo(name = "finalization_status")
  val finalizationStatus: FinalizationStatus,
  @ColumnInfo(name = "lootbox_opened")
  val lootboxOpened: Boolean,
  @ColumnInfo(name = "frozen_loads_json")
  val frozenLoads: FrozenLoads?,
  @ColumnInfo(name = "frozen_calibration_diff_json")
  val frozenCalibrationDiff: FrozenCalibrationDiff?,
)

@Entity(
  tableName = "commit_sections",
  foreignKeys = [
    ForeignKey(
      entity = CommitSegmentEntity::class,
      parentColumns = ["id"],
      childColumns = ["segment_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["segment_id"]),
    Index(value = ["segment_id", "sort_order"]),
  ],
)
data class CommitSectionEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "segment_id")
  val segmentId: String,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int,
  @ColumnInfo(name = "is_superset_group")
  val isSupersetGroup: Boolean,
)

@Entity(
  tableName = "commit_exercises",
  foreignKeys = [
    ForeignKey(
      entity = CommitSectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["section_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["section_id"]),
    Index(value = ["exercise_id"]),
    Index(value = ["exercise_version_id"]),
    Index(value = ["section_id", "sort_order"]),
  ],
)
data class CommitExerciseEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "section_id")
  val sectionId: String,
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "exercise_version_id")
  val exerciseVersionId: String,
  @ColumnInfo(name = "canonical_name_snapshot")
  val canonicalNameSnapshot: String,
  @ColumnInfo(name = "custom_section_title")
  val customSectionTitle: String?,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int,
  @ColumnInfo(name = "rest_seconds_used")
  val restSecondsUsed: Int,
  @ColumnInfo(name = "rir_feedback")
  val rirFeedback: RirFeedback?,
  @ColumnInfo(name = "is_cut_short")
  val isCutShort: Boolean,
  @ColumnInfo(name = "was_swapped")
  val wasSwapped: Boolean,
)

@Entity(
  tableName = "commit_sets",
  foreignKeys = [
    ForeignKey(
      entity = CommitExerciseEntity::class,
      parentColumns = ["id"],
      childColumns = ["commit_exercise_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["commit_exercise_id"]),
    Index(value = ["exercise_version_id"]),
    Index(value = ["commit_exercise_id", "sequence_index"]),
  ],
)
data class CommitSetEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "commit_exercise_id")
  val commitExerciseId: String,
  @ColumnInfo(name = "sequence_index")
  val sequenceIndex: Int,
  @ColumnInfo(name = "exercise_version_id")
  val exerciseVersionId: String,
  @ColumnInfo(name = "pinned_tuple_key")
  val pinnedTupleKey: String,
  @ColumnInfo(name = "pinned_values_json")
  val pinnedValues: Map<MetricDimension, Double>,
  @ColumnInfo(name = "raw_anchor")
  val rawAnchor: Double,
  @ColumnInfo(name = "raw_reactive")
  val rawReactive: Int,
  @ColumnInfo(name = "is_unilateral_split")
  val isUnilateralSplit: Boolean,
  @ColumnInfo(name = "actual_reactive_left")
  val actualReactiveLeft: Int?,
  @ColumnInfo(name = "actual_reactive_right")
  val actualReactiveRight: Int?,
  @ColumnInfo(name = "station_snapshot_json")
  val stationSnapshot: StationSnapshot,
  @ColumnInfo(name = "effective_load_si")
  val effectiveLoadSi: Double,
  @ColumnInfo(name = "per_side_effective_load_si")
  val perSideEffectiveLoadSi: Double,
  @ColumnInfo(name = "target_zone")
  val targetZone: CardioZone? = null,
  @ColumnInfo(name = "attributes_json")
  val attributes: SetAttributes,
  @ColumnInfo(name = "note")
  val note: String?,
  @ColumnInfo(name = "completed_at_utc")
  val completedAtUtc: Long,
  @ColumnInfo(name = "set_stimulus")
  val setStimulus: Double,
  @ColumnInfo(name = "pr_flags_json")
  val prFlags: PrFlags,
)

@Entity(
  tableName = "prediction_telemetry",
  foreignKeys = [
    ForeignKey(
      entity = CommitSetEntity::class,
      parentColumns = ["id"],
      childColumns = ["commit_set_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["commit_set_id"]),
    Index(value = ["exercise_id"]),
    Index(value = ["recorded_at_utc"]),
  ],
)
data class PredictionTelemetryEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "commit_set_id")
  val commitSetId: String?,
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "exercise_version_id")
  val exerciseVersionId: String,
  @ColumnInfo(name = "pinned_tuple_key")
  val pinnedTupleKey: String,
  @ColumnInfo(name = "predicted_anchor")
  val predictedAnchor: Double,
  @ColumnInfo(name = "predicted_reactive")
  val predictedReactive: Int,
  @ColumnInfo(name = "prediction_tier")
  val predictionTier: Int,
  @ColumnInfo(name = "actual_anchor")
  val actualAnchor: Double,
  @ColumnInfo(name = "actual_reactive")
  val actualReactive: Int,
  @ColumnInfo(name = "effort_slider")
  val effortSlider: Int,
  @ColumnInfo(name = "intra_session_fatigue")
  val intraSessionFatigue: Double,
  @ColumnInfo(name = "rir_feedback")
  val rirFeedback: RirFeedback?,
  @ColumnInfo(name = "recorded_at_utc")
  val recordedAtUtc: Long,
)
