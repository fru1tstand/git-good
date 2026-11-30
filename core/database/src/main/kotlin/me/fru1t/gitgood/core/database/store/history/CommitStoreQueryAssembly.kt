package me.fru1t.gitgood.core.database.store.history

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.database.dao.CommitDao
import me.fru1t.gitgood.core.database.entity.CommitEntity
import me.fru1t.gitgood.core.database.entity.CommitExerciseEntity
import me.fru1t.gitgood.core.database.entity.CommitSectionEntity
import me.fru1t.gitgood.core.database.entity.CommitSegmentEntity
import me.fru1t.gitgood.core.database.entity.CommitSetEntity
import me.fru1t.gitgood.core.database.entity.DerivedDailySnapshotEntity
import me.fru1t.gitgood.core.database.entity.RecoveryWindowEntity
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus

private const val SQLITE_IN_CHUNK_SIZE = 500
private const val RECOVERY_MASK_DELOAD = 1 shl 0
private const val RECOVERY_MASK_INJURY = 1 shl 1
private const val RECOVERY_MASK_VACATION = 1 shl 2
private const val RECOVERY_MASK_LAYOFF_REENTRY = 1 shl 3

internal suspend fun <T> chunkedInQuery(
  ids: List<String>,
  fetch: suspend (List<String>) -> List<T>,
): List<T> {
  if (ids.isEmpty()) return emptyList()
  if (ids.size <= SQLITE_IN_CHUNK_SIZE) return fetch(ids)
  return ids.chunked(SQLITE_IN_CHUNK_SIZE).flatMap { fetch(it) }
}

internal suspend fun loadCommitAggregates(
  commits: List<CommitEntity>,
  commitDao: CommitDao,
): List<CommitAggregate> {
  if (commits.isEmpty()) return emptyList()
  val segments = chunkedInQuery(commits.map { it.id }, commitDao::getSegmentsForCommitIds)
  val sections = chunkedInQuery(segments.map { it.id }, commitDao::getSectionsForSegmentIds)
  val exercises = chunkedInQuery(sections.map { it.id }, commitDao::getExercisesForSectionIds)
  val sets = chunkedInQuery(exercises.map { it.id }, commitDao::getSetsForExerciseIds)

  val segmentsByCommit = segments.groupBy { it.commitId }
  val sectionsBySegment = sections.groupBy { it.segmentId }
  val exercisesBySection = exercises.groupBy { it.sectionId }
  val setsByExercise = sets.groupBy { it.commitExerciseId }

  return commits.map { commit ->
    val commitSegments = segmentsByCommit[commit.id].orEmpty()
    val commitSections = commitSegments.flatMap { sectionsBySegment[it.id].orEmpty() }
    val commitExercises = commitSections.flatMap { exercisesBySection[it.id].orEmpty() }
    val commitSets = commitExercises.flatMap { setsByExercise[it.id].orEmpty() }
    assembleCommitAggregate(
      commit = commit,
      segments = commitSegments,
      sections = commitSections,
      exercises = commitExercises,
      sets = commitSets,
    )
  }
}

internal fun assembleCommitAggregate(
  commit: CommitEntity,
  segments: List<CommitSegmentEntity>,
  sections: List<CommitSectionEntity>,
  exercises: List<CommitExerciseEntity>,
  sets: List<CommitSetEntity>,
): CommitAggregate {
  val setsByExercise = sets.groupBy { it.commitExerciseId }
  val exercisesBySection = exercises.groupBy { it.sectionId }
  val sectionsBySegment = sections.groupBy { it.segmentId }

  val segmentAggregates = segments
    .sortedBy { it.segmentIndex }
    .map { segment ->
      val sectionAggregates = sectionsBySegment[segment.id]
        .orEmpty()
        .sortedBy { it.sortOrder }
        .map { section ->
          val exerciseAggregates = exercisesBySection[section.id]
            .orEmpty()
            .sortedBy { it.sortOrder }
            .map { exercise ->
              val orderedSets = setsByExercise[exercise.id]
                .orEmpty()
                .sortedBy { it.sequenceIndex }
                .map { it.toDomain() }
              CommitExerciseAggregate(
                exercise = exercise.toDomain(),
                sets = orderedSets,
              )
            }
          CommitSectionAggregate(
            section = section.toDomain(),
            exercises = exerciseAggregates,
          )
        }
      CommitSegmentAggregate(
        segment = segment.toDomain(),
        sections = sectionAggregates,
      )
    }

  return CommitAggregate(
    commit = commit.toDomain(),
    segments = segmentAggregates,
  )
}

internal fun resolveRecoveryModesForDate(
  date: LocalDate,
  windows: List<RecoveryWindowEntity>,
  snapshotsOnDate: List<DerivedDailySnapshotEntity>,
): List<EffectiveRecoveryMode> {
  val modes = LinkedHashSet<EffectiveRecoveryMode>()
  val mask = snapshotsOnDate.fold(0) { acc, snap -> acc or snap.activeRecoveryMask }
  if ((mask and RECOVERY_MASK_LAYOFF_REENTRY) != 0) modes.add(EffectiveRecoveryMode.LAYOFF_REENTRY)
  if ((mask and RECOVERY_MASK_VACATION) != 0) modes.add(EffectiveRecoveryMode.VACATION)
  if ((mask and RECOVERY_MASK_INJURY) != 0) modes.add(EffectiveRecoveryMode.INJURY)
  if ((mask and RECOVERY_MASK_DELOAD) != 0) modes.add(EffectiveRecoveryMode.DELOAD)

  for (window in windows) {
    val active = !date.isBefore(window.startLocalDate) &&
      (window.endLocalDate == null || !date.isAfter(window.endLocalDate))
    if (active) {
      modes.add(EffectiveRecoveryMode.fromWindowType(window.type))
    }
  }
  return modes.sortedByDescending { it.precedence }
}

internal fun matchesPostSqlCommitFilters(
  segments: List<CommitSegmentEntity>,
  recoveryModes: List<EffectiveRecoveryMode>,
  filter: CommitFilter,
): Boolean {
  if (filter.muscleId != null) {
    val hitsMuscle = segments.any { seg ->
      seg.frozenLoads?.muscleLoads?.any {
        it.muscleId == filter.muscleId && it.sessionLoad > 0.0
      } == true
    }
    if (!hitsMuscle) return false
  }
  if (filter.recoveryMode != null && filter.recoveryMode !in recoveryModes) {
    return false
  }
  return true
}

internal fun buildCommitSummaryRow(
  commit: CommitEntity,
  segments: List<CommitSegmentEntity>,
  sets: List<CommitSetEntity>,
  totalXpAwarded: Int,
  branchName: String?,
  recoveryModes: List<EffectiveRecoveryMode>,
): CommitSummaryRow {
  val orderedSegments = segments.sortedBy { it.segmentIndex }
  val targetedMuscles = orderedSegments
    .flatMap { it.frozenLoads?.muscleLoads.orEmpty() }
    .filter { it.sessionLoad > 0.0 }
    .map { it.muscleId }
    .distinct()
  val capacityHighCount = orderedSegments.sumOf { seg ->
    seg.frozenLoads?.muscleLoads?.count { it.isCapacityHigh } ?: 0
  }
  return CommitSummaryRow(
    commitId = commit.id,
    localDate = commit.localDate,
    createdAtUtc = commit.createdAtUtc,
    utcOffsetMinutes = commit.utcOffsetMinutes,
    ianaZoneId = commit.ianaZoneId,
    segmentCount = orderedSegments.size,
    originSummary = orderedSegments.joinToString(" + ") { it.originType.name },
    originTypes = orderedSegments.mapTo(LinkedHashSet()) { it.originType },
    branchName = branchName,
    targetedMuscleIds = targetedMuscles,
    completedSetsCount = sets.size,
    totalXpAwarded = totalXpAwarded,
    prCount = sets.count { it.prFlags.hasAnyPr },
    capacityHighCount = capacityHighCount,
    overallSentiment = orderedSegments.lastOrNull()?.overallSentiment,
    recoveryModeTags = recoveryModes,
    hasPendingLootbox = orderedSegments.any {
      it.finalizationStatus == FinalizationStatus.FINALIZED && !it.lootboxOpened
    },
  )
}
