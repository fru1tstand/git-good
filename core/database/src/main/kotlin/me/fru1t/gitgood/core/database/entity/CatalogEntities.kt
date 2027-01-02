package me.fru1t.gitgood.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.UnitIncrementSteps

@Entity(tableName = "station_presets")
data class StationPresetEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "name")
  val name: String,
  @ColumnInfo(name = "pulley_ratio")
  val pulleyRatio: Double,
  @ColumnInfo(name = "base_weight_si")
  val baseWeightSi: Double,
  @ColumnInfo(name = "steps_by_unit_json")
  val stepsByUnit: Map<InputUnit, UnitIncrementSteps>,
  @ColumnInfo(name = "equipment_category", defaultValue = "'OTHER'")
  val equipmentCategory: StationEquipmentCategory = StationEquipmentCategory.OTHER,
  @ColumnInfo(name = "supported_equipment_types_json", defaultValue = "'[]'")
  val supportedEquipmentTypes: Set<EquipmentType> = emptySet(),
  @ColumnInfo(name = "is_hidden", defaultValue = "0")
  val isHidden: Boolean = false,
)

@Entity(
  tableName = "exercise_families",
  indices = [Index(value = ["name"])],
)
data class ExerciseFamilyEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "name")
  val name: String,
  @ColumnInfo(name = "primary_muscle")
  val primaryMuscle: MajorMuscleGroup,
  @ColumnInfo(name = "reactive_dimension")
  val reactiveDimension: ReactiveDimension,
  @ColumnInfo(name = "default_sub_region_shares_json")
  val defaultSubRegionShares: Map<MuscleSubRegion, Double>,
)

@Entity(
  tableName = "exercises",
  foreignKeys = [
    ForeignKey(
      entity = StationPresetEntity::class,
      parentColumns = ["id"],
      childColumns = ["default_station_preset_id"],
      onDelete = ForeignKey.SET_NULL,
    ),
  ],
  indices = [
    Index(value = ["active_version_id"]),
    Index(value = ["default_station_preset_id"]),
    Index(value = ["catalog_slug"]),
    Index(value = ["canonical_name"]),
    Index(value = ["movement_verb"]),
    Index(value = ["equipment_type"]),
    Index(value = ["is_hidden"]),
  ],
)
data class ExerciseEntity(
  @PrimaryKey
  @ColumnInfo(name = "uuid")
  val uuid: String,
  @ColumnInfo(name = "canonical_name")
  val canonicalName: String,
  @ColumnInfo(name = "catalog_slug")
  val catalogSlug: String?,
  @ColumnInfo(name = "synonyms_json")
  val synonyms: List<String>,
  /** Plain indexed reference to avoid circular SQLite FK failure with [ExerciseVersionEntity]. */
  @ColumnInfo(name = "active_version_id")
  val activeVersionId: String,
  @ColumnInfo(name = "movement_verb")
  val movementVerb: MovementVerb,
  @ColumnInfo(name = "equipment_type")
  val equipmentType: EquipmentType,
  @ColumnInfo(name = "default_load_mode")
  val defaultLoadMode: LoadMode,
  @ColumnInfo(name = "bodyweight_fraction")
  val bodyweightFraction: Double,
  @ColumnInfo(name = "fixtures_json")
  val fixtures: List<FixtureTag>,
  @ColumnInfo(name = "is_hidden")
  val isHidden: Boolean,
  @ColumnInfo(name = "is_user_edited")
  val isUserEdited: Boolean,
  @ColumnInfo(name = "setup_notes")
  val setupNotes: String?,
  @ColumnInfo(name = "default_rest_seconds")
  val defaultRestSeconds: Int?,
  @ColumnInfo(name = "default_station_preset_id")
  val defaultStationPresetId: String?,
  @ColumnInfo(name = "created_at_utc")
  val createdAtUtc: Long,
  @ColumnInfo(name = "preferred_speed_unit")
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
  @ColumnInfo(name = "default_implement_count", defaultValue = "1")
  val defaultImplementCount: Int = 1,
  @ColumnInfo(name = "needs_station_default_prompt", defaultValue = "0")
  val needsStationDefaultPrompt: Boolean = false,
)

@Entity(
  tableName = "exercise_versions",
  foreignKeys = [
    ForeignKey(
      entity = ExerciseEntity::class,
      parentColumns = ["uuid"],
      childColumns = ["exercise_id"],
      onDelete = ForeignKey.CASCADE,
    ),
    ForeignKey(
      entity = ExerciseFamilyEntity::class,
      parentColumns = ["id"],
      childColumns = ["family_id"],
      onDelete = ForeignKey.RESTRICT,
    ),
  ],
  indices = [
    Index(value = ["exercise_id"]),
    Index(value = ["family_id"]),
    Index(value = ["exercise_id", "version_num"], unique = true),
  ],
)
data class ExerciseVersionEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "version_num")
  val versionNum: Int,
  @ColumnInfo(name = "major_subregion_ratios_json")
  val majorSubregionRatios: MajorSubregionRatios,
  @ColumnInfo(name = "measurement_profile_json")
  val measurementProfile: MeasurementProfile,
  @ColumnInfo(name = "family_id")
  val familyId: String,
  @ColumnInfo(name = "systemic_cost_factor")
  val systemicCostFactor: Double,
  @ColumnInfo(name = "created_at_utc")
  val createdAtUtc: Long,
  @ColumnInfo(name = "preferred_speed_unit")
  val preferredSpeedUnit: SpeedDisplayUnit? = null,
)

@Entity(
  tableName = "soft_consolidation_dismissals",
  foreignKeys = [
    ForeignKey(
      entity = ExerciseEntity::class,
      parentColumns = ["uuid"],
      childColumns = ["exercise_id"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["exercise_id"])],
)
data class SoftConsolidationDismissalEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "exercise_id")
  val exerciseId: String,
  @ColumnInfo(name = "suggested_canonical_name")
  val suggestedCanonicalName: String,
  @ColumnInfo(name = "dismissed_at_utc")
  val dismissedAtUtc: Long,
)

@Entity(tableName = "app_metadata")
data class AppMetadataEntity(
  @PrimaryKey
  @ColumnInfo(name = "key")
  val key: String,
  @ColumnInfo(name = "value")
  val value: String,
)
