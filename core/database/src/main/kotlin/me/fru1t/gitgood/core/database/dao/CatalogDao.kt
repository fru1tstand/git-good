package me.fru1t.gitgood.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.database.entity.AppMetadataEntity
import me.fru1t.gitgood.core.database.entity.ExerciseEntity
import me.fru1t.gitgood.core.database.entity.ExerciseFamilyEntity
import me.fru1t.gitgood.core.database.entity.ExerciseVersionEntity
import me.fru1t.gitgood.core.database.entity.SoftConsolidationDismissalEntity
import me.fru1t.gitgood.core.database.entity.StationPresetEntity

data class ExerciseCommitCountRow(
  val exerciseId: String,
  val commitCount: Int,
)

data class VersionCommitCountRow(
  val versionId: String,
  val commitCount: Int,
)

data class ExerciseTemplateRefRow(
  val exerciseId: String,
  val templateId: String,
)

@Dao
interface CatalogDao {
  @Query("SELECT * FROM exercises ORDER BY canonical_name ASC")
  fun observeAllExercises(): Flow<List<ExerciseEntity>>

  @Query("SELECT * FROM exercise_versions ORDER BY exercise_id ASC, version_num ASC")
  fun observeAllExerciseVersions(): Flow<List<ExerciseVersionEntity>>

  @Query("SELECT * FROM exercise_families ORDER BY name ASC")
  fun observeAllFamilies(): Flow<List<ExerciseFamilyEntity>>

  @Query(
    """
    SELECT ce.exercise_id AS exerciseId, COUNT(DISTINCT cseg.commit_id) AS commitCount
    FROM commit_exercises ce
    INNER JOIN commit_sections csec ON ce.section_id = csec.id
    INNER JOIN commit_segments cseg ON csec.segment_id = cseg.id
    GROUP BY ce.exercise_id
    """,
  )
  fun observeExerciseCommitCounts(): Flow<List<ExerciseCommitCountRow>>

  @Query(
    """
    SELECT DISTINCT exercise_id AS exerciseId, template_id AS templateId
    FROM template_items
    WHERE exercise_id IS NOT NULL
    """,
  )
  fun observeExerciseTemplateReferences(): Flow<List<ExerciseTemplateRefRow>>

  @Query("SELECT * FROM exercises WHERE uuid = :uuid LIMIT 1")
  suspend fun getExerciseById(uuid: String): ExerciseEntity?

  @Query("SELECT * FROM exercises ORDER BY canonical_name ASC")
  suspend fun getAllExercises(): List<ExerciseEntity>

  @Query("SELECT uuid FROM exercises")
  suspend fun getExistingExerciseUuids(): List<String>

  @Query("SELECT * FROM exercise_versions WHERE exercise_id = :exerciseId ORDER BY version_num ASC")
  suspend fun getVersionsForExercise(exerciseId: String): List<ExerciseVersionEntity>

  @Query("SELECT * FROM exercise_versions ORDER BY exercise_id ASC, version_num ASC")
  suspend fun getAllVersions(): List<ExerciseVersionEntity>

  @Query("SELECT * FROM exercise_families WHERE id = :id LIMIT 1")
  suspend fun getFamilyById(id: String): ExerciseFamilyEntity?

  @Query("SELECT * FROM exercise_families ORDER BY name ASC")
  suspend fun getAllFamilies(): List<ExerciseFamilyEntity>

  @Query(
    """
    SELECT cs.exercise_version_id AS versionId, COUNT(DISTINCT cseg.commit_id) AS commitCount
    FROM commit_sets cs
    INNER JOIN commit_exercises ce ON cs.commit_exercise_id = ce.id
    INNER JOIN commit_sections csec ON ce.section_id = csec.id
    INNER JOIN commit_segments cseg ON csec.segment_id = cseg.id
    WHERE ce.exercise_id = :exerciseId
    GROUP BY cs.exercise_version_id
    """,
  )
  suspend fun getCommitCountsPerVersion(exerciseId: String): List<VersionCommitCountRow>

  @Query(
    """
    SELECT DISTINCT template_id
    FROM template_items
    WHERE exercise_id = :exerciseId
    """,
  )
  suspend fun getTemplateIdsForExercise(exerciseId: String): List<String>

  @Upsert
  suspend fun upsertFamily(family: ExerciseFamilyEntity)

  @Upsert
  suspend fun upsertFamilies(families: List<ExerciseFamilyEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertFamiliesIfAbsent(families: List<ExerciseFamilyEntity>): List<Long>

  @Upsert
  suspend fun upsertExercise(exercise: ExerciseEntity)

  @Upsert
  suspend fun upsertExercises(exercises: List<ExerciseEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertExercisesIfAbsent(exercises: List<ExerciseEntity>): List<Long>

  @Upsert
  suspend fun upsertVersion(version: ExerciseVersionEntity)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertVersionsIfAbsent(versions: List<ExerciseVersionEntity>): List<Long>

  @Transaction
  suspend fun upsertExerciseAndVersion(
    exercise: ExerciseEntity,
    version: ExerciseVersionEntity,
  ) {
    upsertExercise(exercise)
    upsertVersion(version)
  }

  @Query("UPDATE exercises SET is_hidden = :hidden WHERE uuid IN (:exerciseIds)")
  suspend fun setHiddenForIds(exerciseIds: List<String>, hidden: Boolean)

  @Query("SELECT exercise_id FROM soft_consolidation_dismissals")
  fun observeConsolidationDismissedExerciseIds(): Flow<List<String>>

  @Query("SELECT * FROM soft_consolidation_dismissals")
  suspend fun getAllConsolidationDismissals(): List<SoftConsolidationDismissalEntity>

  @Upsert
  suspend fun upsertConsolidationDismissal(dismissal: SoftConsolidationDismissalEntity)

  @Query("UPDATE template_items SET exercise_id = :targetExerciseId WHERE exercise_id = :sourceExerciseId")
  suspend fun migrateTemplateItemsExerciseRef(sourceExerciseId: String, targetExerciseId: String)

  @Query(
    """
    UPDATE draft_sets
    SET exercise_version_id = :targetActiveVersionId
    WHERE draft_exercise_id IN (
      SELECT id FROM draft_exercises WHERE exercise_id = :sourceExerciseId
    )
    """,
  )
  suspend fun migrateDraftSetsVersionRef(sourceExerciseId: String, targetActiveVersionId: String)

  @Query(
    """
    UPDATE draft_exercises
    SET exercise_id = :targetExerciseId, exercise_version_id = :targetActiveVersionId
    WHERE exercise_id = :sourceExerciseId
    """,
  )
  suspend fun migrateDraftExercisesRef(
    sourceExerciseId: String,
    targetExerciseId: String,
    targetActiveVersionId: String,
  )

  @Query(
    """
    UPDATE commit_sets
    SET exercise_version_id = :targetActiveVersionId
    WHERE commit_exercise_id IN (
      SELECT id FROM commit_exercises WHERE exercise_id = :sourceExerciseId
    )
    """,
  )
  suspend fun migrateCommitSetsVersionRef(sourceExerciseId: String, targetActiveVersionId: String)

  @Query(
    """
    UPDATE commit_exercises
    SET exercise_id = :targetExerciseId, exercise_version_id = :targetActiveVersionId
    WHERE exercise_id = :sourceExerciseId
    """,
  )
  suspend fun migrateCommitExercisesRef(
    sourceExerciseId: String,
    targetExerciseId: String,
    targetActiveVersionId: String,
  )

  @Query(
    """
    UPDATE prediction_telemetry
    SET exercise_id = :targetExerciseId, exercise_version_id = :targetActiveVersionId
    WHERE exercise_id = :sourceExerciseId
    """,
  )
  suspend fun migrateTelemetryExerciseRef(
    sourceExerciseId: String,
    targetExerciseId: String,
    targetActiveVersionId: String,
  )

  @Query(
    """
    UPDATE OR IGNORE exercise_calibrations
    SET exercise_id = :targetExerciseId
    WHERE exercise_id = :sourceExerciseId
    """,
  )
  suspend fun migrateExerciseCalibrations(sourceExerciseId: String, targetExerciseId: String)

  @Query("DELETE FROM exercise_calibrations WHERE exercise_id = :sourceExerciseId")
  suspend fun deleteRemainingExerciseCalibrations(sourceExerciseId: String)

  @Query(
    """
    UPDATE OR IGNORE exercise_muscle_scales
    SET exercise_id = :targetExerciseId
    WHERE exercise_id = :sourceExerciseId
    """,
  )
  suspend fun migrateExerciseMuscleScales(sourceExerciseId: String, targetExerciseId: String)

  @Query("DELETE FROM exercise_muscle_scales WHERE exercise_id = :sourceExerciseId")
  suspend fun deleteRemainingExerciseMuscleScales(sourceExerciseId: String)

  @Query(
    """
    UPDATE muscle_strength_indices
    SET reference_exercise_id = :targetExerciseId
    WHERE reference_exercise_id = :sourceExerciseId
    """,
  )
  suspend fun migrateMsiReferenceExercise(sourceExerciseId: String, targetExerciseId: String)

  @Transaction
  suspend fun migrateExerciseReferences(
    sourceExerciseId: String,
    targetExerciseId: String,
    targetActiveVersionId: String,
  ) {
    migrateTemplateItemsExerciseRef(sourceExerciseId, targetExerciseId)
    migrateDraftSetsVersionRef(sourceExerciseId, targetActiveVersionId)
    migrateDraftExercisesRef(sourceExerciseId, targetExerciseId, targetActiveVersionId)
    migrateCommitSetsVersionRef(sourceExerciseId, targetActiveVersionId)
    migrateCommitExercisesRef(sourceExerciseId, targetExerciseId, targetActiveVersionId)
    migrateTelemetryExerciseRef(sourceExerciseId, targetExerciseId, targetActiveVersionId)
    migrateExerciseCalibrations(sourceExerciseId, targetExerciseId)
    deleteRemainingExerciseCalibrations(sourceExerciseId)
    migrateExerciseMuscleScales(sourceExerciseId, targetExerciseId)
    deleteRemainingExerciseMuscleScales(sourceExerciseId)
    migrateMsiReferenceExercise(sourceExerciseId, targetExerciseId)
  }

  @Query("DELETE FROM exercises WHERE uuid = :exerciseId")
  suspend fun deleteExerciseById(exerciseId: String)

  @Query("SELECT * FROM station_presets ORDER BY name ASC")
  fun observeStationPresets(): Flow<List<StationPresetEntity>>

  @Query("SELECT * FROM station_presets ORDER BY name ASC")
  suspend fun getAllStationPresets(): List<StationPresetEntity>

  @Upsert
  suspend fun upsertStationPreset(preset: StationPresetEntity)

  @Upsert
  suspend fun upsertStationPresets(presets: List<StationPresetEntity>)

  @Insert(onConflict = OnConflictStrategy.IGNORE)
  suspend fun insertStationPresetsIfAbsent(presets: List<StationPresetEntity>): List<Long>

  @Query("DELETE FROM station_presets WHERE id = :presetId")
  suspend fun deleteStationPresetById(presetId: String)

  @Query("SELECT value FROM app_metadata WHERE `key` = :key LIMIT 1")
  suspend fun getMetadata(key: String): String?

  @Upsert
  suspend fun upsertMetadata(entry: AppMetadataEntity)
}
