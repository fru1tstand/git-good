package me.fru1t.gitgood.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.CycleStatus
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.TemplateItemType

@Entity(tableName = "branches")
data class BranchEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "name")
  val name: String,
  @ColumnInfo(name = "per_muscle_focus_overrides_json")
  val perMuscleFocusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  @ColumnInfo(name = "created_at_utc")
  val createdAtUtc: Long,
  @ColumnInfo(name = "updated_at_utc")
  val updatedAtUtc: Long,
)

@Entity(tableName = "workout_templates")
data class WorkoutTemplateEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "name")
  val name: String,
  @ColumnInfo(name = "created_at_utc")
  val createdAtUtc: Long,
  @ColumnInfo(name = "updated_at_utc")
  val updatedAtUtc: Long,
)

@Entity(
  tableName = "branch_template_links",
  primaryKeys = ["branch_id", "template_id"],
  foreignKeys = [
    ForeignKey(
      entity = BranchEntity::class,
      parentColumns = ["id"],
      childColumns = ["branch_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = WorkoutTemplateEntity::class,
      parentColumns = ["id"],
      childColumns = ["template_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["template_id"]),
    Index(value = ["branch_id", "sort_order"]),
  ],
)
data class BranchTemplateLinkEntity(
  @ColumnInfo(name = "branch_id")
  val branchId: String,
  @ColumnInfo(name = "template_id")
  val templateId: String,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int,
)

@Entity(
  tableName = "template_items",
  foreignKeys = [
    ForeignKey(
      entity = WorkoutTemplateEntity::class,
      parentColumns = ["id"],
      childColumns = ["template_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["template_id"]),
    Index(value = ["exercise_id"]),
    Index(value = ["slot_family_id"]),
    Index(value = ["template_id", "sort_order"]),
  ],
)
data class TemplateItemEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "template_id")
  val templateId: String,
  @ColumnInfo(name = "sort_order")
  val sortOrder: Int,
  @ColumnInfo(name = "item_type")
  val itemType: TemplateItemType,
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String?,
  @ColumnInfo(name = "slot_family_id")
  val slotFamilyId: String? = null,
  @ColumnInfo(name = "slot_major_muscle_id")
  val slotMajorMuscleId: MajorMuscleGroup?,
  @ColumnInfo(name = "slot_sub_region_id")
  val slotSubRegionId: MuscleSubRegion?,
  @ColumnInfo(name = "slot_movement_verb")
  val slotMovementVerb: MovementVerb?,
  @ColumnInfo(name = "custom_section_title")
  val customSectionTitle: String?,
  @ColumnInfo(name = "target_set_count")
  val targetSetCount: Int,
  @ColumnInfo(name = "reactive_goal_min")
  val reactiveGoalMin: Int,
  @ColumnInfo(name = "reactive_goal_max")
  val reactiveGoalMax: Int,
  @ColumnInfo(name = "warmup_set_count")
  val warmupSetCount: Int,
  @ColumnInfo(name = "warmup_flags_json")
  val warmupFlags: List<Boolean>,
  @ColumnInfo(name = "rest_seconds_override")
  val restSecondsOverride: Int?,
  @ColumnInfo(name = "superset_group_id")
  val supersetGroupId: String?,
  @ColumnInfo(name = "target_zone")
  val targetZone: CardioZone? = null,
  @ColumnInfo(name = "station_preset_override_id")
  val stationPresetOverrideId: String? = null,
  @ColumnInfo(name = "setup_notes_override")
  val setupNotesOverride: String? = null,
  @ColumnInfo(name = "needs_station_default_prompt", defaultValue = "0")
  val needsStationDefaultPrompt: Boolean = false,
)

@Entity(
  tableName = "branch_cycles",
  foreignKeys = [
    ForeignKey(
      entity = BranchEntity::class,
      parentColumns = ["id"],
      childColumns = ["branch_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["branch_id"]),
    Index(value = ["branch_id", "status"]),
  ],
)
data class BranchCycleEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "branch_id")
  val branchId: String,
  @ColumnInfo(name = "status")
  val status: CycleStatus,
  @ColumnInfo(name = "started_local_date")
  val startedLocalDate: LocalDate,
  @ColumnInfo(name = "closed_local_date")
  val closedLocalDate: LocalDate?,
  @ColumnInfo(name = "sequence_intact")
  val sequenceIntact: Boolean,
)

@Entity(
  tableName = "cycle_template_states",
  primaryKeys = ["cycle_id", "template_id"],
  foreignKeys = [
    ForeignKey(
      entity = BranchCycleEntity::class,
      parentColumns = ["id"],
      childColumns = ["cycle_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = WorkoutTemplateEntity::class,
      parentColumns = ["id"],
      childColumns = ["template_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [
    Index(value = ["cycle_id"]),
    Index(value = ["template_id"]),
  ],
)
data class CycleTemplateStateEntity(
  @ColumnInfo(name = "cycle_id")
  val cycleId: String,
  @ColumnInfo(name = "template_id")
  val templateId: String,
  @ColumnInfo(name = "status")
  val status: CycleTemplateStatus,
  @ColumnInfo(name = "completed_segment_id")
  val completedSegmentId: String?,
)
