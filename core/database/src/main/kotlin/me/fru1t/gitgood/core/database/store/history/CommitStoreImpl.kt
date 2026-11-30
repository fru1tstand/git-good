package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSegmentRef
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.contracts.history.DailyProjection
import me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.database.dao.CommitDao
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.database.entity.CommitEntity
import me.fru1t.gitgood.core.model.PredictionTelemetry

/** Room-backed [CommitStore] implementation (pure persistence, zero business math). */
@Singleton
class CommitStoreImpl @Inject constructor(
  private val commitDao: CommitDao,
  private val progressionRecoveryDao: ProgressionRecoveryDao,
  private val planningDao: PlanningDao,
  private val calibrationCacheDao: CalibrationCacheDao,
  private val transactionRunner: TransactionRunner,
  private val dispatchers: DispatcherProvider,
) : CommitStore {

  override suspend fun getCommitsPage(
    filter: CommitFilter,
    cursor: PageCursor?,
    limit: Int,
  ): CursorPage<CommitSummaryRow> = withContext(dispatchers.io) {
    loadCommitsSummaryPage(
      filter = filter,
      cursor = cursor,
      limit = limit,
      commitDao = commitDao,
      progressionRecoveryDao = progressionRecoveryDao,
      planningDao = planningDao,
      calibrationCacheDao = calibrationCacheDao,
    )
  }

  override fun observeCalendarMonth(yearMonth: YearMonth): Flow<List<DailyProjection>> {
    val fromDate = yearMonth.atDay(1)
    val toDate = yearMonth.atEndOfMonth()
    return combine(
      commitDao.observeCommitsInDateRange(fromDate, toDate),
      commitDao.observeFinalizedSegmentsInDateRange(fromDate, toDate),
      progressionRecoveryDao.observeDailyLedgerXpInRange(fromDate, toDate),
      progressionRecoveryDao.observeAllRecoveryWindows(),
      calibrationCacheDao.observeDailySnapshots(fromDate, toDate),
    ) { commits, finalizedSegments, dailyXpRows, windows, snapshots ->
      val segmentsByCommit = finalizedSegments.groupBy { it.commitId }
      val xpByDate = dailyXpRows.associate { it.localDate to it.totalXp }
      val snapshotsByDate = snapshots.groupBy { it.localDate }

      commits
        .groupBy { it.localDate }
        .toSortedMap()
        .map { (date, dayCommits) ->
          val orderedCommits = dayCommits.sortedWith(
            compareBy<CommitEntity> { it.createdAtUtc }.thenBy { it.id },
          )
          val totalSystemic = orderedCommits.sumOf { commit ->
            segmentsByCommit[commit.id].orEmpty().sumOf { it.frozenLoads?.systemicLoad ?: 0.0 }
          }
          DailyProjection(
            localDate = date,
            commitCount = orderedCommits.size,
            commitIds = orderedCommits.map { it.id },
            totalXpAwarded = xpByDate[date] ?: 0,
            totalSystemicLoad = totalSystemic,
            activeRecoveryModes = resolveRecoveryModesForDate(
              date = date,
              windows = windows,
              snapshotsOnDate = snapshotsByDate[date].orEmpty(),
            ),
          )
        }
    }.flowOn(dispatchers.io)
  }

  override fun observeCommitDetail(commitId: String): Flow<CommitAggregate?> =
    combine(
      commitDao.observeCommitById(commitId),
      commitDao.observeSegmentsForCommit(commitId),
      commitDao.observeSectionsForCommit(commitId),
      commitDao.observeExercisesForCommit(commitId),
      commitDao.observeSetsForCommit(commitId),
    ) { commit, segments, sections, exercises, sets ->
      if (commit == null) {
        null
      } else {
        assembleCommitAggregate(commit, segments, sections, exercises, sets)
      }
    }.flowOn(dispatchers.io)

  override suspend fun getCommitByDateAndZone(
    localDate: LocalDate,
    utcOffsetMinutes: Int,
    ianaZoneId: String,
  ): CommitAggregate? = withContext(dispatchers.io) {
    val commit = commitDao.getCommitByDateAndZone(localDate, utcOffsetMinutes, ianaZoneId)
      ?: return@withContext null
    loadCommitAggregates(listOf(commit), commitDao).firstOrNull()
  }

  override suspend fun getCommitsByDate(localDate: LocalDate): List<CommitAggregate> =
    withContext(dispatchers.io) {
      loadCommitAggregates(commitDao.getCommitsByDate(localDate), commitDao)
    }

  override suspend fun getCommitsFromDate(fromLocalDate: LocalDate): List<CommitAggregate> =
    withContext(dispatchers.io) {
      loadCommitAggregates(commitDao.getCommitsFromDate(fromLocalDate), commitDao)
    }

  override suspend fun getPendingDebriefSegments(): List<CommitSegmentRef> =
    withContext(dispatchers.io) {
      commitDao.getPendingDebriefSegments().map { it.toDomain() }
    }

  override fun observePendingLootboxes(): Flow<List<PendingLootboxRef>> =
    commitDao.observePendingLootboxes()
      .map { rows -> rows.map { it.toDomain() } }
      .flowOn(dispatchers.io)

  override suspend fun upsertCommitAggregate(aggregate: CommitAggregate) {
    withContext(dispatchers.io) {
      val segments = aggregate.segments.map { it.segment.toEntity() }
      val sections = aggregate.segments.flatMap { seg -> seg.sections.map { it.section.toEntity() } }
      val exercises = aggregate.segments.flatMap { seg ->
        seg.sections.flatMap { sec -> sec.exercises.map { it.exercise.toEntity() } }
      }
      val sets = aggregate.segments.flatMap { seg ->
        seg.sections.flatMap { sec ->
          sec.exercises.flatMap { ex -> ex.sets.map { it.toEntity() } }
        }
      }
      commitDao.upsertCommitAggregateTree(
        commit = aggregate.commit.toEntity(),
        segments = segments,
        sections = sections,
        exercises = exercises,
        sets = sets,
      )
    }
  }

  override suspend fun updateSegmentDebriefInput(
    segmentId: String,
    patch: DebriefInputPatch,
  ) {
    withContext(dispatchers.io) {
      transactionRunner.inTransaction {
        val segment = commitDao.getSegmentById(segmentId) ?: return@inTransaction
        val newSentiment = when {
          patch.clearOverallSentiment -> null
          patch.overallSentiment != null -> patch.overallSentiment
          else -> segment.overallSentiment
        }
        val newNote = if (patch.updateDebriefNote) patch.debriefNote else segment.debriefNote
        val newUpdateTemplate = patch.updateTemplateRequested ?: segment.updateTemplateRequested

        commitDao.updateSegmentDebriefFields(
          segmentId = segmentId,
          overallSentiment = newSentiment,
          debriefNote = newNote,
          updateTemplateRequested = newUpdateTemplate,
        )
        patch.exerciseRirUpdates?.forEach { (commitExerciseId, rirFeedback) ->
          commitDao.updateExerciseRir(commitExerciseId, rirFeedback)
        }
        if (patch.updateDebriefNote) {
          val segments = commitDao.getSegmentsForCommit(segment.commitId)
          if (segments.size == 1) {
            commitDao.getCommitById(segment.commitId)?.let { commit ->
              commitDao.upsertCommit(commit.copy(note = patch.debriefNote))
            }
          }
        }
      }
    }
  }

  override suspend fun markLootboxOpened(segmentId: String) {
    withContext(dispatchers.io) {
      commitDao.markLootboxOpened(segmentId)
    }
  }

  override suspend fun hardDeleteCommit(commitId: String) {
    withContext(dispatchers.io) {
      commitDao.hardDeleteCommit(commitId)
    }
  }

  override suspend fun appendPredictionTelemetry(telemetry: PredictionTelemetry) {
    withContext(dispatchers.io) {
      commitDao.insertPredictionTelemetry(telemetry.toEntity())
    }
  }
}
