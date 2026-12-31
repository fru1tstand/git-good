package me.fru1t.gitgood.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.DraftMuscleSlot
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.SetAttributes
import me.fru1t.gitgood.core.model.StationSnapshot

@Entity(tableName = "drafts")
data class DraftEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "state")
  val state: DraftState,
  @ColumnInfo(name = "origin_type")
  val originType: OriginType,
  @ColumnInfo(name = "origin_local_date")
  val originLocalDate: LocalDate,
  @ColumnInfo(name = "workout_template_id")
  val workoutTemplateId: String?,
  @ColumnInfo(name = "branch_id")
  val branchId: String?,
  @ColumnInfo(name = "copied_from_template_name")
  val copiedFromTemplateName: String?,
  @ColumnInfo(name = "effort_slider")
  val effortSlider: Int,
  @ColumnInfo(name = "started_at_utc")
  val startedAtUtc: Long,
  @ColumnInfo(name = "last_activity_at_utc")
  val lastActivityAtUtc: Long,
  @ColumnInfo(name = "first_set_timestamp_utc")
  val firstSetTimestampUtc: Long?,
  @ColumnInfo(name = "elapsed_ms")
  val elapsedMs: Long,
  @ColumnInfo(name = "set_count_mode", defaultValue = "'FIXED_3'")
  val setCountMode: DraftSetCountMode = DraftSetCountMode.FIXED_3,
  @ColumnInfo(name = "muscle_slots_json", defaultValue = "'[]'")
  val muscleSlots: List<DraftMuscleSlot> = emptyList(),
  @ColumnInfo(name = "effort_locked", defaultValue = "0")
  val isEffortLocked: Boolean = false,
)

@Entity(
  tableName = "draft_sections",
  foreignKeys = [
    ForeignKey(
      entity = DraftEntity::class,
      parentColumns = ["id"],
      childColumns = ["draft_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["draft_id"]),
    Index(value = ["draft_id", "sort_order"]),
  ],
)
data class DraftSectionEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "draft_id")
  val draftId: String,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int,
  @ColumnInfo(name = "is_superset_group")
  val isSupersetGroup: Boolean,
)

@Entity(
  tableName = "draft_exercises",
  foreignKeys = [
    ForeignKey(
      entity = DraftSectionEntity::class,
      parentColumns = ["id"],
      childColumns = ["section_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["section_id"]),
    Index(value = ["exercise_id"]),
    Index(value = ["section_id", "sort_order"]),
  ],
)
data class DraftExerciseEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "section_id")
  val sectionId: String,
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "exercise_version_id")
  val exerciseVersionId: String,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int,
  @ColumnInfo(name = "custom_section_title")
  val customSectionTitle: String?,
  @ColumnInfo(name = "rest_seconds_override")
  val restSecondsOverride: Int?,
  @ColumnInfo(name = "station_snapshot_json")
  val stationSnapshot: StationSnapshot,
  @ColumnInfo(name = "target_zone")
  val targetZone: CardioZone? = null,
  @ColumnInfo(name = "is_cut_short")
  val isCutShort: Boolean,
  @ColumnInfo(name = "rir_feedback")
  val rirFeedback: RirFeedback?,
  @ColumnInfo(name = "auto_filled_from_muscle_slot_id")
  val autoFilledFromMuscleSlotId: String?,
  @ColumnInfo(name = "is_set_count_manually_edited", defaultValue = "0")
  val isSetCountManuallyEdited: Boolean = false,
  @ColumnInfo(name = "setup_notes_override")
  val setupNotesOverride: String? = null,
)

@Entity(
  tableName = "draft_sets",
  foreignKeys = [
    ForeignKey(
      entity = DraftExerciseEntity::class,
      parentColumns = ["id"],
      childColumns = ["draft_exercise_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["draft_exercise_id"]),
    Index(value = ["draft_exercise_id", "sequence_index"]),
  ],
)
data class DraftSetEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "draft_exercise_id")
  val draftExerciseId: String,
  @ColumnInfo(name = "sequence_index")
  val sequenceIndex: Int,
  @ColumnInfo(name = "exercise_version_id")
  val exerciseVersionId: String,
  @ColumnInfo(name = "pinned_tuple_key")
  val pinnedTupleKey: String,
  @ColumnInfo(name = "pinned_values_json")
  val pinnedValues: Map<MetricDimension, Double>,
  @ColumnInfo(name = "planned_anchor")
  val plannedAnchor: Double?,
  @ColumnInfo(name = "planned_reactive")
  val plannedReactive: Int?,
  @ColumnInfo(name = "actual_anchor")
  val actualAnchor: Double?,
  @ColumnInfo(name = "actual_reactive")
  val actualReactive: Int?,
  @ColumnInfo(name = "is_completed")
  val isCompleted: Boolean,
  @ColumnInfo(name = "completed_at_utc")
  val completedAtUtc: Long?,
  @ColumnInfo(name = "is_unilateral_split")
  val isUnilateralSplit: Boolean,
  @ColumnInfo(name = "actual_reactive_left")
  val actualReactiveLeft: Int?,
  @ColumnInfo(name = "actual_reactive_right")
  val actualReactiveRight: Int?,
  @ColumnInfo(name = "station_snapshot_json")
  val stationSnapshot: StationSnapshot,
  @ColumnInfo(name = "target_zone")
  val targetZone: CardioZone? = null,
  @ColumnInfo(name = "attributes_json")
  val attributes: SetAttributes,
  @ColumnInfo(name = "auto_failure_triggered")
  val autoFailureTriggered: Boolean,
  @ColumnInfo(name = "was_swapped")
  val wasSwapped: Boolean,
  @ColumnInfo(name = "prediction_tier")
  val predictionTier: Int,
  @ColumnInfo(name = "is_anchor_pinned", defaultValue = "0")
  val isAnchorPinned: Boolean = false,
  @ColumnInfo(name = "is_reactive_pinned", defaultValue = "0")
  val isReactivePinned: Boolean = false,
  @ColumnInfo(name = "base_planned_anchor")
  val basePlannedAnchor: Double? = null,
  @ColumnInfo(name = "base_planned_reactive")
  val basePlannedReactive: Int? = null,
  @ColumnInfo(name = "planned_reactive_left")
  val plannedReactiveLeft: Int? = null,
  @ColumnInfo(name = "planned_reactive_right")
  val plannedReactiveRight: Int? = null,
  @ColumnInfo(name = "target_reactive_min")
  val targetReactiveMin: Int? = null,
  @ColumnInfo(name = "target_reactive_max")
  val targetReactiveMax: Int? = null,
)
