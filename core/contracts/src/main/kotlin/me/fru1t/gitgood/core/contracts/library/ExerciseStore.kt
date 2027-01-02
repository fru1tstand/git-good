package me.fru1t.gitgood.core.contracts.library

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.Exercise
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationPreset

/** Two-path discovery filter for querying the Exercise Library catalog (`View 28`). */
@Serializable
data class CatalogFilter(
  val query: String = "",
  val muscleId: MajorMuscleGroup? = null,
  val movementVerb: MovementVerb? = null,
  val equipmentType: EquipmentType? = null,
  val familyId: String? = null,
  val showHidden: Boolean = false,
)

/** Lightweight [Exercise] paired with its active [ExerciseVersion] and [ExerciseFamily]. */
@Serializable
data class ExerciseWithActiveVersion(
  val exercise: Exercise,
  val activeVersion: ExerciseVersion,
  val family: ExerciseFamily,
)

/** Catalog row displayed in the Exercise Library and Exercise Selector (`Views 10, 28`). */
@Serializable
data class ExerciseListItem(
  val exercise: Exercise,
  val activeVersion: ExerciseVersion,
  val familyName: String,
  val totalCommitsCount: Int = 0,
  val referencedByTemplateIds: List<String> = emptyList(),
)

/** Full [Exercise] detail with all immutable [ExerciseVersion] snapshots (`View 29`). */
@Serializable
data class ExerciseDetail(
  val exercise: Exercise,
  val activeVersion: ExerciseVersion,
  val family: ExerciseFamily,
  val versions: List<ExerciseVersion>,
  val totalCommitsCount: Int = 0,
  val commitsPerVersionId: Map<String, Int> = emptyMap(),
  val referencedByTemplateIds: List<String> = emptyList(),
)

/** Reference to a workout template whose item overrides a station preset. */
@Serializable
data class StationTemplateRef(
  val templateId: String,
  val templateName: String,
)

/** Usage breakdown of a [StationPreset] across logged sets, exercises, and template overrides. */
@Serializable
data class StationPresetUsage(
  val presetId: String,
  val loggedSetCount: Int,
  val defaultExerciseIds: List<String>,
  val defaultExerciseNames: List<String>,
  val templateOverrideRefs: List<StationTemplateRef>,
)

/** Persistence port for exercises, versions, families, consolidation dismissals, and station presets. */
interface ExerciseStore {
  fun observeCatalog(filter: CatalogFilter = CatalogFilter()): Flow<List<ExerciseListItem>>

  suspend fun getExerciseWithVersions(exerciseId: String): ExerciseDetail?

  suspend fun getAllExercises(): List<ExerciseWithActiveVersion>

  suspend fun findLocalDuplicates(
    name: String,
    muscleIds: Set<MajorMuscleGroup>,
  ): List<ExerciseListItem>

  fun observeFamilies(): Flow<List<ExerciseFamily>>

  suspend fun createFamily(
    name: String,
    primaryMuscle: MajorMuscleGroup,
    reactiveDimension: ReactiveDimension,
    defaultSubRegionShares: Map<MuscleSubRegion, Double> =
      MuscleSubRegion.defaultSharesForGroup(primaryMuscle),
  ): ExerciseFamily

  suspend fun upsertExerciseAndVersion(
    exercise: Exercise,
    version: ExerciseVersion,
  )

  suspend fun bulkSetHidden(
    exerciseIds: Set<String>,
    hidden: Boolean,
  )

  fun observeConsolidationDismissals(): Flow<Set<String>>

  suspend fun dismissConsolidation(
    exerciseId: String,
    suggestedCanonicalName: String,
  )

  suspend fun migrateExerciseReferences(
    sourceExerciseId: String,
    targetExerciseId: String,
    targetActiveVersionId: String,
  )

  suspend fun deleteExercise(exerciseId: String)

  fun observeStationPresets(): Flow<List<StationPreset>>

  suspend fun getAllStationPresets(): List<StationPreset>

  suspend fun getStationPresetUsage(presetId: String): StationPresetUsage

  suspend fun upsertStationPreset(preset: StationPreset)

  suspend fun hideStationPresetAndClearDefaults(presetId: String)

  suspend fun unhideStationPreset(presetId: String)

  suspend fun deleteStationPresetAndClearDefaults(presetId: String)

  suspend fun updateExerciseDefaultStation(
    exerciseId: String,
    presetId: String?,
    clearPrompt: Boolean = true,
  )

  suspend fun deleteStationPreset(presetId: String)
}
