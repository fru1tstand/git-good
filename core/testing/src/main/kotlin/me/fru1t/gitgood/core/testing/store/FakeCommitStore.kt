package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSegmentRef
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.contracts.history.DailyProjection
import me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PredictionTelemetry
import me.fru1t.gitgood.core.testing.common.SnapshotCapableFake

/**
 * In-memory [CommitStore] implementing exact `(localDate DESC, createdAtUtc DESC, id DESC)` keyset
 * pagination, calendar projections, pending lootbox queries, and [PredictionTelemetry] retention
 * (`commitSetId = null`) on commit hard-delete.
 */
@Singleton
class FakeCommitStore(
  initialCommits: List<CommitAggregate> = emptyList(),
  initialTelemetry: List<PredictionTelemetry> = emptyList(),
  private val xpByCommitResolver: (String) -> Int = { 0 },
  private val xpBySegmentResolver: (String) -> Int = { 0 },
  private val branchNameResolver: (String) -> String? = { null },
  private val recoveryModesResolver: (LocalDate) -> List<EffectiveRecoveryMode> = { emptyList() },
  private val templateNameResolver: (String) -> String? = { null },
  private val exercisePrimaryMuscleResolver: (String) -> MajorMuscleGroup? = { null },
) : CommitStore, SnapshotCapableFake {
  @Inject
  constructor() : this(emptyList())

  private val commitsFlow = MutableStateFlow(initialCommits.associateBy { it.commit.id })
  private val telemetryFlow = MutableStateFlow(initialTelemetry)

  val telemetryRecords: List<PredictionTelemetry>
    get() = telemetryFlow.value

  override suspend fun getCommitsPage(
    filter: CommitFilter,
    cursor: PageCursor?,
    limit: Int,
  ): CursorPage<CommitSummaryRow> {
    val matching = commitsFlow.value.values.filter {
      commitMatchesFilter(it, filter, recoveryModesResolver)
    }
    return paginateKeysetDesc(
      items = matching,
      cursor = cursor,
      limit = limit,
      localDateOf = { it.commit.localDate },
      createdAtUtcOf = { it.commit.createdAtUtc },
      idOf = { it.commit.id },
      mapper = {
        commitToSummaryRow(
          agg = it,
          xpByCommitResolver = xpByCommitResolver,
          branchNameResolver = branchNameResolver,
          recoveryModesResolver = recoveryModesResolver,
          templateNameResolver = templateNameResolver,
          exercisePrimaryMuscleResolver = exercisePrimaryMuscleResolver,
        )
      },
    )
  }

  override suspend fun getEarliestCommitDate(): LocalDate? =
    commitsFlow.value.values.minOfOrNull { it.commit.localDate }

  override fun observeDailyProjectionsRange(
    fromDate: LocalDate,
    toDate: LocalDate,
  ): Flow<List<DailyProjection>> {
    if (fromDate.isAfter(toDate)) return flowOf(emptyList())
    return commitsFlow.map { commitsMap ->
      buildDailyProjectionsInRange(
        commits = commitsMap.values,
        fromDate = fromDate,
        toDate = toDate,
        xpByCommitResolver = xpByCommitResolver,
        recoveryModesResolver = recoveryModesResolver,
      )
    }
  }

  override fun observeCalendarMonth(yearMonth: YearMonth): Flow<List<DailyProjection>> =
    observeDailyProjectionsRange(yearMonth.atDay(1), yearMonth.atEndOfMonth())

  override fun observeCommitDetail(commitId: String): Flow<CommitAggregate?> =
    commitsFlow.map { it[commitId] }

  override suspend fun getCommitByDateAndZone(
    localDate: LocalDate,
    utcOffsetMinutes: Int,
    ianaZoneId: String,
  ): CommitAggregate? = commitsFlow.value.values.firstOrNull { agg ->
    agg.commit.localDate == localDate &&
      agg.commit.utcOffsetMinutes == utcOffsetMinutes &&
      agg.commit.ianaZoneId == ianaZoneId
  }

  override suspend fun getCommitsByDate(localDate: LocalDate): List<CommitAggregate> =
    commitsFlow.value.values
      .filter { it.commit.localDate == localDate }
      .sortedWith(
        compareByDescending<CommitAggregate> { it.commit.createdAtUtc }
          .thenByDescending { it.commit.id },
      )

  override suspend fun getCommitsFromDate(fromLocalDate: LocalDate): List<CommitAggregate> =
    commitsFlow.value.values
      .filter { !it.commit.localDate.isBefore(fromLocalDate) }
      .sortedWith(
        compareBy<CommitAggregate> { it.commit.localDate }
          .thenBy { it.commit.createdAtUtc }
          .thenBy { it.commit.id },
      )

  override suspend fun getPendingDebriefSegments(): List<CommitSegmentRef> =
    commitsFlow.value.values
      .flatMap { agg ->
        agg.segments
          .filter { it.segment.finalizationStatus == FinalizationStatus.PENDING_DEBRIEF }
          .map { segAgg ->
            CommitSegmentRef(
              commitId = agg.commit.id,
              segmentId = segAgg.segment.id,
              localDate = agg.commit.localDate,
              segmentIndex = segAgg.segment.segmentIndex,
              originType = segAgg.segment.originType,
              finishedAtUtc = segAgg.segment.finishedAtUtc,
            )
          }
      }
      .sortedWith(compareBy<CommitSegmentRef> { it.localDate }.thenBy { it.finishedAtUtc })

  override fun observePendingLootboxes(): Flow<List<PendingLootboxRef>> =
    commitsFlow.map { commitsMap ->
      commitsMap.values
        .flatMap { agg ->
          agg.segments
            .filter {
              it.segment.finalizationStatus == FinalizationStatus.FINALIZED &&
                !it.segment.lootboxOpened
            }
            .map { segAgg ->
              PendingLootboxRef(
                commitId = agg.commit.id,
                segmentId = segAgg.segment.id,
                localDate = agg.commit.localDate,
                originType = segAgg.segment.originType,
                xpDeltaTotal = xpBySegmentResolver(segAgg.segment.id),
              )
            }
        }
        .sortedWith(
          compareByDescending<PendingLootboxRef> { it.localDate }
            .thenByDescending { it.segmentId },
        )
    }

  override suspend fun upsertCommitAggregate(aggregate: CommitAggregate) {
    commitsFlow.value = commitsFlow.value + (aggregate.commit.id to aggregate)
  }

  override suspend fun updateSegmentDebriefInput(segmentId: String, patch: DebriefInputPatch) {
    commitsFlow.value = commitsFlow.value.mapValues { (_, agg) ->
      if (agg.segments.none { it.segment.id == segmentId }) {
        agg
      } else {
        val newSegments = agg.segments.map { segAgg ->
          if (segAgg.segment.id == segmentId) applyDebriefPatchToSegment(segAgg, patch) else segAgg
        }
        val mirroredCommitNote = if (newSegments.size == 1 && patch.updateDebriefNote) {
          patch.debriefNote
        } else {
          agg.commit.note
        }
        agg.copy(commit = agg.commit.copy(note = mirroredCommitNote), segments = newSegments)
      }
    }
  }

  override suspend fun markLootboxOpened(segmentId: String) {
    commitsFlow.value = commitsFlow.value.mapValues { (_, agg) ->
      if (agg.segments.none { it.segment.id == segmentId }) {
        agg
      } else {
        agg.copy(
          segments = agg.segments.map { segAgg ->
            if (segAgg.segment.id == segmentId) {
              segAgg.copy(segment = segAgg.segment.copy(lootboxOpened = true))
            } else {
              segAgg
            }
          },
        )
      }
    }
  }

  override suspend fun hardDeleteCommit(commitId: String) {
    val existing = commitsFlow.value[commitId] ?: return
    val deletedSetIds = existing.segments
      .flatMap { it.sections }
      .flatMap { it.exercises }
      .flatMap { it.sets }
      .mapTo(HashSet()) { it.id }

    commitsFlow.value = commitsFlow.value - commitId
    if (deletedSetIds.isNotEmpty()) {
      telemetryFlow.value = telemetryFlow.value.map { telemetry ->
        if (telemetry.commitSetId in deletedSetIds) telemetry.copy(commitSetId = null) else telemetry
      }
    }
  }

  override suspend fun appendPredictionTelemetry(telemetry: PredictionTelemetry) {
    telemetryFlow.value = telemetryFlow.value + telemetry
  }

  fun clear() {
    commitsFlow.value = emptyMap()
    telemetryFlow.value = emptyList()
  }

  override fun captureSnapshot(): Any = Snapshot(commitsFlow.value, telemetryFlow.value)

  override fun restoreSnapshot(snapshot: Any) {
    val snap = snapshot as Snapshot
    commitsFlow.value = snap.commits
    telemetryFlow.value = snap.telemetry
  }

  private data class Snapshot(
    val commits: Map<String, CommitAggregate>,
    val telemetry: List<PredictionTelemetry>,
  )
}
