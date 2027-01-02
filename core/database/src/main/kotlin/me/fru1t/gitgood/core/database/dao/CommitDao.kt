package me.fru1t.gitgood.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.database.entity.CommitEntity
import me.fru1t.gitgood.core.database.entity.CommitExerciseEntity
import me.fru1t.gitgood.core.database.entity.CommitSectionEntity
import me.fru1t.gitgood.core.database.entity.CommitSegmentEntity
import me.fru1t.gitgood.core.database.entity.CommitSetEntity
import me.fru1t.gitgood.core.database.entity.PredictionTelemetryEntity
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment

@Dao
interface CommitDao {
  @Query(
    """
    SELECT c.* FROM commits c
    WHERE (:fromDate IS NULL OR c.local_date >= :fromDate)
      AND (:toDate IS NULL OR c.local_date <= :toDate)
      AND (:includePendingDebrief = 1 OR EXISTS (
        SELECT 1 FROM commit_segments seg
        WHERE seg.commit_id = c.id AND seg.finalization_status = 'FINALIZED'
      ))
      AND (:branchId IS NULL OR EXISTS (
        SELECT 1 FROM commit_segments seg
        WHERE seg.commit_id = c.id AND seg.branch_id = :branchId
      ))
      AND (:templateId IS NULL OR EXISTS (
        SELECT 1 FROM commit_segments seg
        WHERE seg.commit_id = c.id AND seg.workout_template_id = :templateId
      ))
      AND (:originType IS NULL OR EXISTS (
        SELECT 1 FROM commit_segments seg
        WHERE seg.commit_id = c.id AND seg.origin_type = :originType
      ))
      AND (:exerciseId IS NULL OR EXISTS (
        SELECT 1 FROM commit_segments seg
        INNER JOIN commit_sections sec ON sec.segment_id = seg.id
        INNER JOIN commit_exercises ex ON ex.section_id = sec.id
        WHERE seg.commit_id = c.id AND ex.exercise_id = :exerciseId
      ))
      AND (
        :cursorDate IS NULL
        OR c.local_date < :cursorDate
        OR (c.local_date = :cursorDate AND (
          c.created_at_utc < :cursorCreatedAt
          OR (c.created_at_utc = :cursorCreatedAt AND c.id < :cursorId)
        ))
      )
    ORDER BY c.local_date DESC, c.created_at_utc DESC, c.id DESC
    LIMIT :limit
    """,
  )
  suspend fun getCommitsKeysetPage(
    fromDate: LocalDate?,
    toDate: LocalDate?,
    includePendingDebrief: Boolean,
    branchId: String?,
    templateId: String?,
    originType: OriginType?,
    exerciseId: String?,
    cursorDate: LocalDate?,
    cursorCreatedAt: Long?,
    cursorId: String?,
    limit: Int,
  ): List<CommitEntity>

  @Query(
    """
    SELECT * FROM commits
    WHERE local_date >= :fromDate AND local_date <= :toDate
    ORDER BY local_date ASC, created_at_utc ASC, id ASC
    """,
  )
  fun observeCommitsInDateRange(fromDate: LocalDate, toDate: LocalDate): Flow<List<CommitEntity>>

  @Query(
    """
    SELECT seg.* FROM commit_segments seg
    INNER JOIN commits c ON seg.commit_id = c.id
    WHERE c.local_date >= :fromDate AND c.local_date <= :toDate
      AND seg.finalization_status = 'FINALIZED'
    ORDER BY c.local_date ASC, seg.segment_index ASC
    """,
  )
  fun observeFinalizedSegmentsInDateRange(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<CommitSegmentEntity>>

  @Query("SELECT MIN(local_date) FROM commits")
  suspend fun getEarliestCommitDate(): LocalDate?

  @Query(
    """
    SELECT c.local_date AS localDate, cset.attributes_json AS attributes_json
    FROM commit_sets cset
    INNER JOIN commit_exercises ex ON cset.commit_exercise_id = ex.id
    INNER JOIN commit_sections sec ON ex.section_id = sec.id
    INNER JOIN commit_segments seg ON sec.segment_id = seg.id
    INNER JOIN commits c ON seg.commit_id = c.id
    WHERE c.local_date >= :fromDate AND c.local_date <= :toDate
    """,
  )
  fun observeSetAttributesInDateRange(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<DailySetAttributesRow>>

  @Query("SELECT * FROM commits WHERE id = :commitId LIMIT 1")
  fun observeCommitById(commitId: String): Flow<CommitEntity?>

  @Query("SELECT * FROM commits WHERE id = :commitId LIMIT 1")
  suspend fun getCommitById(commitId: String): CommitEntity?

  @Query("SELECT * FROM commit_segments WHERE commit_id = :commitId ORDER BY segment_index ASC")
  fun observeSegmentsForCommit(commitId: String): Flow<List<CommitSegmentEntity>>

  @Query("SELECT * FROM commit_segments WHERE commit_id = :commitId ORDER BY segment_index ASC")
  suspend fun getSegmentsForCommit(commitId: String): List<CommitSegmentEntity>

  @Query(
    """
    SELECT sec.* FROM commit_sections sec
    INNER JOIN commit_segments seg ON sec.segment_id = seg.id
    WHERE seg.commit_id = :commitId
    ORDER BY seg.segment_index ASC, sec.sort_order ASC
    """,
  )
  fun observeSectionsForCommit(commitId: String): Flow<List<CommitSectionEntity>>

  @Query(
    """
    SELECT ex.* FROM commit_exercises ex
    INNER JOIN commit_sections sec ON ex.section_id = sec.id
    INNER JOIN commit_segments seg ON sec.segment_id = seg.id
    WHERE seg.commit_id = :commitId
    ORDER BY seg.segment_index ASC, sec.sort_order ASC, ex.sort_order ASC
    """,
  )
  fun observeExercisesForCommit(commitId: String): Flow<List<CommitExerciseEntity>>

  @Query(
    """
    SELECT cset.* FROM commit_sets cset
    INNER JOIN commit_exercises ex ON cset.commit_exercise_id = ex.id
    INNER JOIN commit_sections sec ON ex.section_id = sec.id
    INNER JOIN commit_segments seg ON sec.segment_id = seg.id
    WHERE seg.commit_id = :commitId
    ORDER BY seg.segment_index ASC, sec.sort_order ASC, ex.sort_order ASC, cset.sequence_index ASC
    """,
  )
  fun observeSetsForCommit(commitId: String): Flow<List<CommitSetEntity>>

  @Query(
    """
    SELECT * FROM commits
    WHERE local_date = :localDate
      AND utc_offset_minutes = :utcOffsetMinutes
      AND iana_zone_id = :ianaZoneId
    LIMIT 1
    """,
  )
  suspend fun getCommitByDateAndZone(
    localDate: LocalDate,
    utcOffsetMinutes: Int,
    ianaZoneId: String,
  ): CommitEntity?

  @Query("SELECT * FROM commits WHERE local_date = :localDate ORDER BY created_at_utc ASC, id ASC")
  suspend fun getCommitsByDate(localDate: LocalDate): List<CommitEntity>

  @Query("SELECT * FROM commits WHERE local_date >= :fromLocalDate ORDER BY local_date ASC, created_at_utc ASC, id ASC")
  suspend fun getCommitsFromDate(fromLocalDate: LocalDate): List<CommitEntity>

  @Query("SELECT * FROM commit_segments WHERE commit_id IN (:commitIds) ORDER BY commit_id ASC, segment_index ASC")
  suspend fun getSegmentsForCommitIds(commitIds: List<String>): List<CommitSegmentEntity>

  @Query("SELECT * FROM commit_sections WHERE segment_id IN (:segmentIds) ORDER BY segment_id ASC, sort_order ASC")
  suspend fun getSectionsForSegmentIds(segmentIds: List<String>): List<CommitSectionEntity>

  @Query("SELECT * FROM commit_exercises WHERE section_id IN (:sectionIds) ORDER BY section_id ASC, sort_order ASC")
  suspend fun getExercisesForSectionIds(sectionIds: List<String>): List<CommitExerciseEntity>

  @Query("SELECT * FROM commit_sets WHERE commit_exercise_id IN (:exerciseIds) ORDER BY commit_exercise_id ASC, sequence_index ASC")
  suspend fun getSetsForExerciseIds(exerciseIds: List<String>): List<CommitSetEntity>

  @Query(
    """
    SELECT c.id AS commitId, s.id AS segmentId, c.local_date AS localDate,
           s.segment_index AS segmentIndex, s.origin_type AS originType,
           s.finished_at_utc AS finishedAtUtc
    FROM commit_segments s
    INNER JOIN commits c ON s.commit_id = c.id
    WHERE s.finalization_status = 'PENDING_DEBRIEF'
    ORDER BY c.local_date ASC, s.finished_at_utc ASC, s.segment_index ASC
    """,
  )
  suspend fun getPendingDebriefSegments(): List<PendingDebriefSegmentRow>

  @Query(
    """
    SELECT c.id AS commitId, s.id AS segmentId, c.local_date AS localDate,
           s.origin_type AS originType,
           COALESCE((SELECT SUM(l.xp_delta) FROM ledger_entries l WHERE l.segment_id = s.id), 0) AS xpDeltaTotal
    FROM commit_segments s
    INNER JOIN commits c ON s.commit_id = c.id
    WHERE s.finalization_status = 'FINALIZED' AND s.lootbox_opened = 0
    ORDER BY c.local_date DESC, s.finished_at_utc DESC, s.segment_index DESC
    """,
  )
  fun observePendingLootboxes(): Flow<List<PendingLootboxQueryRow>>

  @Upsert
  suspend fun upsertCommit(commit: CommitEntity)

  @Query("DELETE FROM commit_segments WHERE commit_id = :commitId")
  suspend fun deleteSegmentsForCommit(commitId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSegments(segments: List<CommitSegmentEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSections(sections: List<CommitSectionEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertExercises(exercises: List<CommitExerciseEntity>)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSets(sets: List<CommitSetEntity>)

  @Transaction
  suspend fun upsertCommitAggregateTree(
    commit: CommitEntity,
    segments: List<CommitSegmentEntity>,
    sections: List<CommitSectionEntity>,
    exercises: List<CommitExerciseEntity>,
    sets: List<CommitSetEntity>,
  ) {
    upsertCommit(commit)
    deleteSegmentsForCommit(commit.id)
    if (segments.isNotEmpty()) insertSegments(segments)
    if (sections.isNotEmpty()) insertSections(sections)
    if (exercises.isNotEmpty()) insertExercises(exercises)
    if (sets.isNotEmpty()) insertSets(sets)
  }

  @Query("SELECT * FROM commit_segments WHERE id = :segmentId LIMIT 1")
  suspend fun getSegmentById(segmentId: String): CommitSegmentEntity?

  @Upsert
  suspend fun upsertSegment(segment: CommitSegmentEntity)

  @Query("UPDATE commit_exercises SET rir_feedback = :rirFeedback WHERE id = :commitExerciseId")
  suspend fun updateExerciseRir(commitExerciseId: String, rirFeedback: RirFeedback?)

  @Query(
    """
    UPDATE commit_segments
    SET overall_sentiment = :overallSentiment,
        debrief_note = :debriefNote,
        update_template_requested = :updateTemplateRequested
    WHERE id = :segmentId
    """,
  )
  suspend fun updateSegmentDebriefFields(
    segmentId: String,
    overallSentiment: WorkoutSentiment?,
    debriefNote: String?,
    updateTemplateRequested: Boolean,
  )

  @Query("UPDATE commit_segments SET lootbox_opened = 1 WHERE id = :segmentId")
  suspend fun markLootboxOpened(segmentId: String)

  @Query("DELETE FROM commits WHERE id = :commitId")
  suspend fun hardDeleteCommit(commitId: String)

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertPredictionTelemetry(telemetry: PredictionTelemetryEntity)

  @Query("SELECT * FROM prediction_telemetry WHERE id = :id LIMIT 1")
  suspend fun getTelemetryById(id: String): PredictionTelemetryEntity?

  @Query("SELECT * FROM prediction_telemetry ORDER BY recorded_at_utc ASC")
  suspend fun getAllPredictionTelemetry(): List<PredictionTelemetryEntity>
}
