package me.fru1t.gitgood.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import me.fru1t.gitgood.core.database.entity.AchievementProgressEntity
import me.fru1t.gitgood.core.database.entity.BodyweightRecordEntity
import me.fru1t.gitgood.core.database.entity.LedgerEntryEntity
import me.fru1t.gitgood.core.database.entity.QuarterlyRewindSnapshotEntity
import me.fru1t.gitgood.core.database.entity.RecoveryWindowEntity
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpBucket

data class MuscleXpSumRow(
  val muscleId: MajorMuscleGroup,
  val totalXp: Int,
)

data class DailyXpSumRow(
  val localDate: LocalDate,
  val totalXp: Int,
)

@Dao
interface ProgressionRecoveryDao {
  @Query(
    """
    SELECT * FROM ledger_entries
    WHERE (:bucket IS NULL OR bucket = :bucket)
      AND (:sourceType IS NULL OR source_type = :sourceType)
      AND (:muscleId IS NULL OR muscle_id = :muscleId)
      AND (:seasonId IS NULL OR season_id = :seasonId)
      AND (
        :cursorDate IS NULL
        OR local_date < :cursorDate
        OR (local_date = :cursorDate AND (
          created_at_utc < :cursorCreatedAt
          OR (created_at_utc = :cursorCreatedAt AND id < :cursorId)
        ))
      )
    ORDER BY local_date DESC, created_at_utc DESC, id DESC
    LIMIT :limit
    """,
  )
  suspend fun getLedgerKeysetPage(
    bucket: XpBucket?,
    sourceType: LedgerSourceType?,
    muscleId: MajorMuscleGroup?,
    seasonId: SeasonId?,
    cursorDate: LocalDate?,
    cursorCreatedAt: Long?,
    cursorId: String?,
    limit: Int,
  ): List<LedgerEntryEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertLedgerEntries(entries: List<LedgerEntryEntity>)

  @Query("SELECT * FROM ledger_entries WHERE commit_id = :commitId ORDER BY created_at_utc ASC, id ASC")
  suspend fun getEntriesForCommit(commitId: String): List<LedgerEntryEntity>

  @Query("SELECT * FROM ledger_entries ORDER BY local_date ASC, created_at_utc ASC, id ASC")
  suspend fun getAllLedgerEntries(): List<LedgerEntryEntity>

  @Query("SELECT COALESCE(SUM(xp_delta), 0) FROM ledger_entries")
  suspend fun getAthleteLifetimeXp(): Int

  @Query(
    """
    SELECT COALESCE(SUM(xp_delta), 0) FROM ledger_entries
    WHERE season_id = :seasonId AND counts_toward_seasonal = 1
    """,
  )
  suspend fun getAthleteSeasonalXp(seasonId: SeasonId): Int

  @Query(
    """
    SELECT muscle_id AS muscleId, COALESCE(SUM(xp_delta), 0) AS totalXp
    FROM ledger_entries
    WHERE bucket = 'A' AND muscle_id IS NOT NULL
    GROUP BY muscle_id
    """,
  )
  suspend fun getMuscleLifetimeXp(): List<MuscleXpSumRow>

  @Query(
    """
    SELECT muscle_id AS muscleId, COALESCE(SUM(xp_delta), 0) AS totalXp
    FROM ledger_entries
    WHERE bucket = 'A' AND muscle_id IS NOT NULL
      AND season_id = :seasonId AND counts_toward_seasonal = 1
    GROUP BY muscle_id
    """,
  )
  suspend fun getMuscleSeasonalXp(seasonId: SeasonId): List<MuscleXpSumRow>

  @Query(
    """
    SELECT local_date AS localDate, COALESCE(SUM(xp_delta), 0) AS totalXp
    FROM ledger_entries
    WHERE local_date >= :fromDate AND local_date <= :toDate
    GROUP BY local_date
    """,
  )
  fun observeDailyLedgerXpInRange(fromDate: LocalDate, toDate: LocalDate): Flow<List<DailyXpSumRow>>

  @Query("SELECT * FROM achievement_progress ORDER BY achievement_id ASC")
  fun observeAchievements(): Flow<List<AchievementProgressEntity>>

  @Upsert
  suspend fun upsertAchievements(progress: List<AchievementProgressEntity>)

  @Query("SELECT * FROM quarterly_rewind_snapshots ORDER BY start_local_date DESC")
  fun observeArchivedRewinds(): Flow<List<QuarterlyRewindSnapshotEntity>>

  @Query("SELECT * FROM quarterly_rewind_snapshots WHERE season_id = :seasonId LIMIT 1")
  fun observeRewind(seasonId: SeasonId): Flow<QuarterlyRewindSnapshotEntity?>

  @Upsert
  suspend fun upsertRewind(snapshot: QuarterlyRewindSnapshotEntity)

  @Query("UPDATE quarterly_rewind_snapshots SET viewed = 1 WHERE season_id = :seasonId")
  suspend fun markRewindViewed(seasonId: SeasonId)

  @Query("SELECT * FROM bodyweight_records ORDER BY local_date DESC, created_at_utc DESC, id DESC LIMIT 1")
  fun observeLatestBodyweight(): Flow<BodyweightRecordEntity?>

  @Query(
    """
    SELECT * FROM bodyweight_records
    WHERE local_date >= :fromDate AND local_date <= :toDate
    ORDER BY local_date ASC, created_at_utc ASC, id ASC
    """,
  )
  suspend fun getBodyweightRecordsInWindow(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<BodyweightRecordEntity>

  @Query(
    """
    SELECT * FROM bodyweight_records
    WHERE (
      :cursorDate IS NULL
      OR local_date < :cursorDate
      OR (local_date = :cursorDate AND (
        created_at_utc < :cursorCreatedAt
        OR (created_at_utc = :cursorCreatedAt AND id < :cursorId)
      ))
    )
    ORDER BY local_date DESC, created_at_utc DESC, id DESC
    LIMIT :limit
    """,
  )
  suspend fun getBodyweightKeysetPage(
    cursorDate: LocalDate?,
    cursorCreatedAt: Long?,
    cursorId: String?,
    limit: Int,
  ): List<BodyweightRecordEntity>

  @Upsert
  suspend fun upsertBodyweightRecord(record: BodyweightRecordEntity)

  @Query("DELETE FROM bodyweight_records WHERE id = :recordId")
  suspend fun deleteBodyweightRecord(recordId: String)

  @Query(
    """
    SELECT COALESCE(SUM(xp_delta), 0) > 0
    FROM ledger_entries
    WHERE local_date = :localDate AND source_type = 'BODYWEIGHT_CHECKIN'
    """,
  )
  suspend fun hasTodayCheckinLedger(localDate: LocalDate): Boolean

  @Query("SELECT * FROM recovery_windows ORDER BY start_local_date DESC")
  fun observeAllRecoveryWindows(): Flow<List<RecoveryWindowEntity>>

  @Query("SELECT * FROM recovery_windows ORDER BY start_local_date ASC")
  suspend fun getAllRecoveryWindows(): List<RecoveryWindowEntity>

  @Query(
    """
    SELECT * FROM recovery_windows
    WHERE start_local_date <= :toDate
      AND (end_local_date IS NULL OR end_local_date >= :fromDate)
    ORDER BY start_local_date ASC
    """,
  )
  suspend fun getRecoveryWindowsOverlapping(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): List<RecoveryWindowEntity>

  @Upsert
  suspend fun upsertRecoveryWindow(window: RecoveryWindowEntity)

  @Upsert
  suspend fun upsertRecoveryWindows(windows: List<RecoveryWindowEntity>)

  @Query("DELETE FROM recovery_windows WHERE id = :windowId")
  suspend fun deleteRecoveryWindow(windowId: String)

  @Query(
    """
    UPDATE recovery_windows
    SET last_checkin_acknowledged_local_date = :localDate
    WHERE id = :windowId
    """,
  )
  suspend fun acknowledgeInjuryCheckin(windowId: String, localDate: LocalDate)
}
