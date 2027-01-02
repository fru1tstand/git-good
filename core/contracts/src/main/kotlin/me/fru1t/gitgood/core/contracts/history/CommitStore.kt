package me.fru1t.gitgood.core.contracts.history

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.LocalDateAsIsoStringSerializer
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.model.WorkoutSentiment

/** Commit exercise bundled with its ordered frozen [CommitSet] rows. */
@Serializable
data class CommitExerciseAggregate(
  val exercise: CommitExercise,
  val sets: List<CommitSet>,
)

/** Commit section (single exercise or superset group) bundled with its exercises. */
@Serializable
data class CommitSectionAggregate(
  val section: CommitSection,
  val exercises: List<CommitExerciseAggregate>,
)

/** Commit segment bundled with its ordered frozen sections. */
@Serializable
data class CommitSegmentAggregate(
  val segment: CommitSegment,
  val sections: List<CommitSectionAggregate>,
)

/** Complete committed workout container tree ordered by segment index. */
@Serializable
data class CommitAggregate(
  val commit: Commit,
  val segments: List<CommitSegmentAggregate>,
)

/** Paginated summary row surfaced in the Workout History Feed (`View 21`). */
@Serializable
data class CommitSummaryRow(
  val commitId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val createdAtUtc: Long,
  val utcOffsetMinutes: Int,
  val ianaZoneId: String,
  val segmentCount: Int,
  val originSummary: String,
  val originTypes: Set<OriginType> = emptySet(),
  val branchName: String? = null,
  val targetedMuscleIds: List<MajorMuscleGroup> = emptyList(),
  val completedSetsCount: Int,
  val totalXpAwarded: Int,
  val prCount: Int = 0,
  val capacityHighCount: Int = 0,
  val overallSentiment: WorkoutSentiment? = null,
  val recoveryModeTags: List<EffectiveRecoveryMode> = emptyList(),
  val hasPendingLootbox: Boolean = false,
  val templateName: String? = null,
  val aiPrompt: String? = null,
  val elapsedDurationMs: Long = 0L,
  val workingSetsByMuscle: Map<MajorMuscleGroup, Int> = emptyMap(),
  val prMuscles: Set<MajorMuscleGroup> = emptySet(),
)

/** Filter criteria applied to keyset-paginated History queries (`View 21`). */
@Serializable
data class CommitFilter(
  val muscleId: MajorMuscleGroup? = null,
  val exerciseId: String? = null,
  val branchId: String? = null,
  val templateId: String? = null,
  val originType: OriginType? = null,
  val recoveryMode: EffectiveRecoveryMode? = null,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val fromLocalDate: LocalDate? = null,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val toLocalDate: LocalDate? = null,
  val includePendingDebrief: Boolean = false,
)

/** Lightweight per-`localDate` calendar cell projection for History Calendar mode (`View 21`). */
@Serializable
data class DailyProjection(
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val commitCount: Int,
  val commitIds: List<String> = emptyList(),
  val totalXpAwarded: Int = 0,
  val totalSystemicLoad: Double = 0.0,
  val activeRecoveryModes: List<EffectiveRecoveryMode> = emptyList(),
  val completedSetsCount: Int = 0,
  val workingSetsCount: Int = 0,
)

/** Reference to a `PENDING_DEBRIEF` commit segment awaiting lazy catch-up or manual close. */
@Serializable
data class CommitSegmentRef(
  val commitId: String,
  val segmentId: String,
  @Serializable(with = LocalDateAsIsoStringSerializer::class)
  val localDate: LocalDate,
  val segmentIndex: Int,
  val originType: OriginType,
  val finishedAtUtc: Long,
)

/** Pure persistence port for frozen commits, segments, and prediction telemetry (zero business math). */
interface CommitStore {
  suspend fun getCommitsPage(
    filter: CommitFilter = CommitFilter(),
    cursor: PageCursor? = null,
    limit: Int = 30,
  ): CursorPage<CommitSummaryRow>

  suspend fun getEarliestCommitDate(): LocalDate?

  fun observeDailyProjectionsRange(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<DailyProjection>>

  fun observeCalendarMonth(yearMonth: YearMonth): Flow<List<DailyProjection>>

  fun observeCommitDetail(commitId: String): Flow<CommitAggregate?>

  suspend fun getCommitByDateAndZone(
    localDate: LocalDate,
    utcOffsetMinutes: Int,
    ianaZoneId: String,
  ): CommitAggregate?

  suspend fun getCommitsByDate(localDate: LocalDate): List<CommitAggregate>

  suspend fun getCommitsFromDate(fromLocalDate: LocalDate): List<CommitAggregate>

  suspend fun getPendingDebriefSegments(): List<CommitSegmentRef>

  fun observePendingLootboxes(): Flow<List<PendingLootboxRef>>

  suspend fun upsertCommitAggregate(aggregate: CommitAggregate)

  suspend fun updateSegmentDebriefInput(
    segmentId: String,
    patch: DebriefInputPatch,
  )

  suspend fun markLootboxOpened(segmentId: String)

  suspend fun hardDeleteCommit(commitId: String)

  suspend fun appendPredictionTelemetry(telemetry: PredictionTelemetry)
}
