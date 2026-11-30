package me.fru1t.gitgood.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.database.entity.DraftEntity
import me.fru1t.gitgood.core.database.entity.DraftExerciseEntity
import me.fru1t.gitgood.core.database.entity.DraftSectionEntity
import me.fru1t.gitgood.core.database.entity.DraftSetEntity

@Dao
interface DraftDao {
  @Query("SELECT * FROM drafts LIMIT 1")
  fun observeActiveDraft(): Flow<DraftEntity?>

  @Query("SELECT * FROM drafts LIMIT 1")
  suspend fun getActiveDraft(): DraftEntity?

  @Query("SELECT * FROM draft_sections WHERE draft_id = :draftId ORDER BY sort_order ASC")
  fun observeSectionsForDraft(draftId: String): Flow<List<DraftSectionEntity>>

  @Query("SELECT * FROM draft_sections WHERE draft_id = :draftId ORDER BY sort_order ASC")
  suspend fun getSectionsForDraft(draftId: String): List<DraftSectionEntity>

  @Query(
    """
    SELECT de.* FROM draft_exercises de
    INNER JOIN draft_sections ds ON de.section_id = ds.id
    WHERE ds.draft_id = :draftId
    ORDER BY ds.sort_order ASC, de.sort_order ASC
    """,
  )
  fun observeExercisesForDraft(draftId: String): Flow<List<DraftExerciseEntity>>

  @Query(
    """
    SELECT de.* FROM draft_exercises de
    INNER JOIN draft_sections ds ON de.section_id = ds.id
    WHERE ds.draft_id = :draftId
    ORDER BY ds.sort_order ASC, de.sort_order ASC
    """,
  )
  suspend fun getExercisesForDraft(draftId: String): List<DraftExerciseEntity>

  @Query(
    """
    SELECT dset.* FROM draft_sets dset
    INNER JOIN draft_exercises de ON dset.draft_exercise_id = de.id
    INNER JOIN draft_sections ds ON de.section_id = ds.id
    WHERE ds.draft_id = :draftId
    ORDER BY ds.sort_order ASC, de.sort_order ASC, dset.sequence_index ASC
    """,
  )
  fun observeSetsForDraft(draftId: String): Flow<List<DraftSetEntity>>

  @Query(
    """
    SELECT dset.* FROM draft_sets dset
    INNER JOIN draft_exercises de ON dset.draft_exercise_id = de.id
    INNER JOIN draft_sections ds ON de.section_id = ds.id
    WHERE ds.draft_id = :draftId
    ORDER BY ds.sort_order ASC, de.sort_order ASC, dset.sequence_index ASC
    """,
  )
  suspend fun getSetsForDraft(draftId: String): List<DraftSetEntity>

  @Upsert
  suspend fun upsertDraft(draft: DraftEntity)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSections(sections: List<DraftSectionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExercises(exercises: List<DraftExerciseEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSets(sets: List<DraftSetEntity>)

  @Query("DELETE FROM drafts WHERE id = :draftId")
  suspend fun deleteDraftById(draftId: String)

  @Query("DELETE FROM drafts")
  suspend fun deleteAllDrafts()

  @Transaction
  suspend fun replaceActiveDraftTree(
    draft: DraftEntity,
    sections: List<DraftSectionEntity>,
    exercises: List<DraftExerciseEntity>,
    sets: List<DraftSetEntity>,
  ) {
    deleteAllDrafts()
    upsertDraft(draft)
    if (sections.isNotEmpty()) insertSections(sections)
    if (exercises.isNotEmpty()) insertExercises(exercises)
    if (sets.isNotEmpty()) insertSets(sets)
  }
}
