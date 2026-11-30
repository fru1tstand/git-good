package me.fru1t.gitgood.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.RewindHighlights
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.model.XpBucket

@Entity(
  tableName = "ledger_entries",
  indices = [
    Index(value = ["local_date", "created_at_utc", "id"]),
    Index(value = ["commit_id"]),
    Index(value = ["season_id"]),
    Index(value = ["bucket"]),
    Index(value = ["muscle_id"]),
    Index(value = ["source_type"]),
  ],
)
data class LedgerEntryEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "local_date")
  val localDate: LocalDate,
  @ColumnInfo(name = "created_at_utc")
  val createdAtUtc: Long,
  @ColumnInfo(name = "season_id")
  val seasonId: SeasonId,
  @ColumnInfo(name = "counts_toward_seasonal")
  val countsTowardSeasonal: Boolean,
  @ColumnInfo(name = "source_type")
  val sourceType: LedgerSourceType,
  @ColumnInfo(name = "bucket")
  val bucket: XpBucket,
  @ColumnInfo(name = "xp_delta")
  val xpDelta: Int,
  @ColumnInfo(name = "muscle_id")
  val muscleId: MajorMuscleGroup?,
  /** Non-cascading audit ref: survives parent Commit hard-delete intact. */
  @ColumnInfo(name = "commit_id")
  val commitId: String?,
  /** Non-cascading audit ref: survives parent CommitSegment hard-delete intact. */
  @ColumnInfo(name = "segment_id")
  val segmentId: String?,
  @ColumnInfo(name = "description")
  val description: String,
)

@Entity(tableName = "achievement_progress")
data class AchievementProgressEntity(
  @PrimaryKey
  @ColumnInfo(name = "achievement_id")
  val achievementId: AchievementId,
  @ColumnInfo(name = "completion_count")
  val completionCount: Int,
  @ColumnInfo(name = "current_si_progress")
  val currentSiProgress: Double,
  @ColumnInfo(name = "next_si_target")
  val nextSiTarget: Double,
  @ColumnInfo(name = "last_unlocked_at_utc")
  val lastUnlockedAtUtc: Long?,
)

@Entity(tableName = "quarterly_rewind_snapshots")
data class QuarterlyRewindSnapshotEntity(
  @PrimaryKey
  @ColumnInfo(name = "season_id")
  val seasonId: SeasonId,
  @ColumnInfo(name = "start_local_date")
  val startLocalDate: LocalDate,
  @ColumnInfo(name = "end_local_date")
  val endLocalDate: LocalDate,
  @ColumnInfo(name = "viewed")
  val viewed: Boolean,
  @ColumnInfo(name = "final_seasonal_athlete_level")
  val finalSeasonalAthleteLevel: Int,
  @ColumnInfo(name = "total_seasonal_xp")
  val totalSeasonalXp: Int,
  @ColumnInfo(name = "muscle_final_levels_json")
  val muscleFinalLevels: Map<MajorMuscleGroup, Int>,
  @ColumnInfo(name = "total_commits")
  val totalCommits: Int,
  @ColumnInfo(name = "total_working_sets")
  val totalWorkingSets: Int,
  @ColumnInfo(name = "total_effective_tonnage_si")
  val totalEffectiveTonnageSi: Double,
  @ColumnInfo(name = "total_cardio_distance_si")
  val totalCardioDistanceSi: Double,
  @ColumnInfo(name = "longest_effective_streak")
  val longestEffectiveStreak: Double,
  @ColumnInfo(name = "completed_branch_cycles_count")
  val completedBranchCyclesCount: Int,
  @ColumnInfo(name = "highlights_json")
  val highlights: RewindHighlights,
  @ColumnInfo(name = "generated_at_utc")
  val generatedAtUtc: Long,
)

@Entity(
  tableName = "bodyweight_records",
  indices = [Index(value = ["local_date", "created_at_utc", "id"])],
)
data class BodyweightRecordEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "timestamp_utc")
  val timestampUtc: Long,
  @ColumnInfo(name = "created_at_utc")
  val createdAtUtc: Long,
  @ColumnInfo(name = "utc_offset_minutes")
  val utcOffsetMinutes: Int,
  @ColumnInfo(name = "iana_zone_id")
  val ianaZoneId: String,
  @ColumnInfo(name = "local_date")
  val localDate: LocalDate,
  @ColumnInfo(name = "raw_value")
  val rawValue: Double,
  @ColumnInfo(name = "unit")
  val unit: WeightUnit,
)

@Entity(
  tableName = "recovery_windows",
  indices = [Index(value = ["start_local_date", "end_local_date"])],
)
data class RecoveryWindowEntity(
  @PrimaryKey
  @ColumnInfo(name = "id")
  val id: String,
  @ColumnInfo(name = "type")
  val type: RecoveryWindowType,
  @ColumnInfo(name = "start_local_date")
  val startLocalDate: LocalDate,
  @ColumnInfo(name = "end_local_date")
  val endLocalDate: LocalDate?,
  @ColumnInfo(name = "target_muscle_ids_json")
  val targetMuscleIds: Set<MajorMuscleGroup>,
  @ColumnInfo(name = "target_exercise_ids_json")
  val targetExerciseIds: Set<String>,
  @ColumnInfo(name = "checkin_14d_enabled")
  val checkin14dEnabled: Boolean,
  @ColumnInfo(name = "last_checkin_acknowledged_local_date")
  val lastCheckinAcknowledgedLocalDate: LocalDate?,
  @ColumnInfo(name = "note")
  val note: String?,
)
