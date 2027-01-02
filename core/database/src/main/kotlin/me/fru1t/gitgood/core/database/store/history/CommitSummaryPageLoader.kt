package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.common.CursorPage
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.database.dao.CalibrationCacheDao
import me.fru1t.gitgood.core.database.dao.CatalogDao
import me.fru1t.gitgood.core.database.dao.CommitDao
import me.fru1t.gitgood.core.database.dao.PlanningDao
import me.fru1t.gitgood.core.database.dao.ProgressionRecoveryDao
import me.fru1t.gitgood.core.database.entity.CommitEntity
import me.fru1t.gitgood.core.database.entity.DerivedDailySnapshotEntity
import me.fru1t.gitgood.core.database.entity.RecoveryWindowEntity
import me.fru1t.gitgood.core.model.MajorMuscleGroup

internal suspend fun loadCommitsSummaryPage(
  filter: CommitFilter,
  cursor: PageCursor?,
  limit: Int,
  commitDao: CommitDao,
  progressionRecoveryDao: ProgressionRecoveryDao,
  planningDao: PlanningDao,
  calibrationCacheDao: CalibrationCacheDao,
  catalogDao: CatalogDao,
): CursorPage<CommitSummaryRow> {
  val safeLimit = limit.coerceAtLeast(1)
  val needsPostFilter = filter.muscleId != null || filter.recoveryMode != null
  val collected = if (!needsPostFilter) {
    fetchSingleSqlPage(filter, cursor, safeLimit, commitDao)
  } else {
    fetchPostFilteredPages(
      filter = filter,
      cursor = cursor,
      safeLimit = safeLimit,
      commitDao = commitDao,
      progressionRecoveryDao = progressionRecoveryDao,
      calibrationCacheDao = calibrationCacheDao,
    )
  }
  if (collected.isEmpty()) return CursorPage.empty()

  val hasMore = collected.size > safeLimit
  val pageCommits = collected.take(safeLimit)
  val rows = mapCommitsToSummaryRows(
    commits = pageCommits,
    commitDao = commitDao,
    progressionRecoveryDao = progressionRecoveryDao,
    planningDao = planningDao,
    calibrationCacheDao = calibrationCacheDao,
    catalogDao = catalogDao,
  )
  val nextCursor = if (hasMore) {
    val last = pageCommits.last()
    PageCursor(last.localDate, last.createdAtUtc, last.id)
  } else {
    null
  }
  return CursorPage(items = rows, nextCursor = nextCursor, hasMore = hasMore)
}

private suspend fun fetchSingleSqlPage(
  filter: CommitFilter,
  cursor: PageCursor?,
  safeLimit: Int,
  commitDao: CommitDao,
): List<CommitEntity> = commitDao.getCommitsKeysetPage(
  fromDate = filter.fromLocalDate,
  toDate = filter.toLocalDate,
  includePendingDebrief = filter.includePendingDebrief,
  branchId = filter.branchId,
  templateId = filter.templateId,
  originType = filter.originType,
  exerciseId = filter.exerciseId,
  cursorDate = cursor?.localDate,
  cursorCreatedAt = cursor?.createdAtUtc,
  cursorId = cursor?.id,
  limit = safeLimit + 1,
)

private suspend fun fetchPostFilteredPages(
  filter: CommitFilter,
  cursor: PageCursor?,
  safeLimit: Int,
  commitDao: CommitDao,
  progressionRecoveryDao: ProgressionRecoveryDao,
  calibrationCacheDao: CalibrationCacheDao,
): List<CommitEntity> {
  val targetCount = safeLimit + 1
  val batchSize = targetCount.coerceAtLeast(32)
  val collected = ArrayList<CommitEntity>(targetCount)
  var sqlCursor = cursor

  while (collected.size < targetCount) {
    val batch = commitDao.getCommitsKeysetPage(
      fromDate = filter.fromLocalDate,
      toDate = filter.toLocalDate,
      includePendingDebrief = filter.includePendingDebrief,
      branchId = filter.branchId,
      templateId = filter.templateId,
      originType = filter.originType,
      exerciseId = filter.exerciseId,
      cursorDate = sqlCursor?.localDate,
      cursorCreatedAt = sqlCursor?.createdAtUtc,
      cursorId = sqlCursor?.id,
      limit = batchSize,
    )
    if (batch.isEmpty()) break

    val segmentsByCommit = chunkedInQuery(batch.map { it.id }, commitDao::getSegmentsForCommitIds)
      .groupBy { it.commitId }
    val (windows, snapshotsByDate) = if (filter.recoveryMode != null) {
      loadRecoveryContext(
        minDate = batch.minOf { it.localDate },
        maxDate = batch.maxOf { it.localDate },
        progressionRecoveryDao = progressionRecoveryDao,
        calibrationCacheDao = calibrationCacheDao,
      )
    } else {
      emptyList<RecoveryWindowEntity>() to emptyMap()
    }

    for (commit in batch) {
      val modes = if (filter.recoveryMode != null) {
        resolveRecoveryModesForDate(
          commit.localDate,
          windows,
          snapshotsByDate[commit.localDate].orEmpty(),
        )
      } else {
        emptyList()
      }
      if (matchesPostSqlCommitFilters(segmentsByCommit[commit.id].orEmpty(), modes, filter)) {
        collected.add(commit)
        if (collected.size == targetCount) break
      }
    }
    if (batch.size < batchSize) break
    val last = batch.last()
    sqlCursor = PageCursor(last.localDate, last.createdAtUtc, last.id)
  }
  return collected
}

private suspend fun mapCommitsToSummaryRows(
  commits: List<CommitEntity>,
  commitDao: CommitDao,
  progressionRecoveryDao: ProgressionRecoveryDao,
  planningDao: PlanningDao,
  calibrationCacheDao: CalibrationCacheDao,
  catalogDao: CatalogDao,
): List<CommitSummaryRow> {
  val commitIds = commits.map { it.id }
  val segments = chunkedInQuery(commitIds, commitDao::getSegmentsForCommitIds)
  val sections = chunkedInQuery(segments.map { it.id }, commitDao::getSectionsForSegmentIds)
  val exercises = chunkedInQuery(sections.map { it.id }, commitDao::getExercisesForSectionIds)
  val sets = chunkedInQuery(exercises.map { it.id }, commitDao::getSetsForExerciseIds)

  val segmentsByCommit = segments.groupBy { it.commitId }
  val segmentToCommit = segments.associate { it.id to it.commitId }
  val sectionToCommit = sections.mapNotNull { sec ->
    segmentToCommit[sec.segmentId]?.let { sec.id to it }
  }.toMap()
  val exerciseToCommit = exercises.mapNotNull { ex ->
    sectionToCommit[ex.sectionId]?.let { ex.id to it }
  }.toMap()
  val setsByCommit = sets.groupBy { exerciseToCommit[it.commitExerciseId] }

  val branchIds = segments.mapNotNull { it.branchId }.distinct()
  val branchNames = branchIds.mapNotNull { id ->
    planningDao.getBranchById(id)?.let { id to it.name }
  }.toMap()
  val templateIds = segments.mapNotNull { it.workoutTemplateId }.distinct()
  val templateNames = chunkedInQuery(templateIds, planningDao::getTemplatesByIds)
    .associate { it.id to it.name }
  val versionIds = sets.map { it.exerciseVersionId }.distinct()
  val primaryMuscleByVersionId = chunkedInQuery(versionIds, catalogDao::getVersionsByIds)
    .mapNotNull { ver ->
      val primary = ver.majorSubregionRatios.primaryMuscleOrNull()
        ?: ver.majorSubregionRatios.majorWeights.maxByOrNull { it.value }?.key
      primary?.let { ver.id to it }
    }
    .toMap()
  val (windows, snapshotsByDate) = loadRecoveryContext(
    minDate = commits.minOf { it.localDate },
    maxDate = commits.maxOf { it.localDate },
    progressionRecoveryDao = progressionRecoveryDao,
    calibrationCacheDao = calibrationCacheDao,
  )

  return commits.map { commit ->
    val commitSegments = segmentsByCommit[commit.id].orEmpty()
    val orderedSegments = commitSegments.sortedBy { it.segmentIndex }
    val branchId = orderedSegments.firstNotNullOfOrNull { it.branchId }
    val templateId = orderedSegments.firstNotNullOfOrNull { it.workoutTemplateId }
    val commitSets = setsByCommit[commit.id].orEmpty()
    val workingSetsByMuscle = LinkedHashMap<MajorMuscleGroup, Int>()
    val prMuscles = LinkedHashSet<MajorMuscleGroup>()
    for (set in commitSets) {
      val muscle = primaryMuscleByVersionId[set.exerciseVersionId] ?: continue
      if (set.attributes.isWorkingSet) {
        workingSetsByMuscle[muscle] = (workingSetsByMuscle[muscle] ?: 0) + 1
      }
      if (set.prFlags.hasAnyPr) {
        prMuscles.add(muscle)
      }
    }
    val xpAwarded = progressionRecoveryDao.getEntriesForCommit(commit.id).sumOf { it.xpDelta }
    val recoveryModes = resolveRecoveryModesForDate(
      date = commit.localDate,
      windows = windows,
      snapshotsOnDate = snapshotsByDate[commit.localDate].orEmpty(),
    )
    buildCommitSummaryRow(
      commit = commit,
      segments = commitSegments,
      sets = commitSets,
      totalXpAwarded = xpAwarded,
      branchName = branchId?.let { branchNames[it] },
      recoveryModes = recoveryModes,
      templateName = templateId?.let { templateNames[it] },
      workingSetsByMuscle = workingSetsByMuscle,
      prMuscles = prMuscles,
    )
  }
}

private suspend fun loadRecoveryContext(
  minDate: LocalDate,
  maxDate: LocalDate,
  progressionRecoveryDao: ProgressionRecoveryDao,
  calibrationCacheDao: CalibrationCacheDao,
): Pair<List<RecoveryWindowEntity>, Map<LocalDate, List<DerivedDailySnapshotEntity>>> {
  val windows = progressionRecoveryDao.getRecoveryWindowsOverlapping(minDate, maxDate)
  val snapshots = calibrationCacheDao.observeDailySnapshots(minDate, maxDate).first()
    .groupBy { it.localDate }
  return windows to snapshots
}
