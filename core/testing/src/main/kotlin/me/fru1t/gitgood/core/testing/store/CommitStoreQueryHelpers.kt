package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.contracts.history.DailyProjection
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup

internal fun applyDebriefPatchToSegment(
  segAgg: CommitSegmentAggregate,
  patch: DebriefInputPatch,
): CommitSegmentAggregate {
  val seg = segAgg.segment
  val newSentiment = when {
    patch.clearOverallSentiment -> null
    patch.overallSentiment != null -> patch.overallSentiment
    else -> seg.overallSentiment
  }
  val newNote = if (patch.updateDebriefNote) patch.debriefNote else seg.debriefNote
  val newUpdateTemplate = patch.updateTemplateRequested ?: seg.updateTemplateRequested
  val rirUpdates = patch.exerciseRirUpdates
  val newSections = if (rirUpdates == null) {
    segAgg.sections
  } else {
    segAgg.sections.map { secAgg ->
      secAgg.copy(
        exercises = secAgg.exercises.map { exAgg ->
          if (rirUpdates.containsKey(exAgg.exercise.id)) {
            exAgg.copy(exercise = exAgg.exercise.copy(rirFeedback = rirUpdates[exAgg.exercise.id]))
          } else {
            exAgg
          }
        },
      )
    }
  }
  return segAgg.copy(
    segment = seg.copy(
      overallSentiment = newSentiment,
      debriefNote = newNote,
      updateTemplateRequested = newUpdateTemplate,
    ),
    sections = newSections,
  )
}

internal fun commitMatchesFilter(
  agg: CommitAggregate,
  filter: CommitFilter,
  recoveryModesResolver: (LocalDate) -> List<EffectiveRecoveryMode>,
): Boolean {
  if (!filter.includePendingDebrief &&
    agg.segments.none { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
  ) {
    return false
  }
  if (filter.fromLocalDate != null && agg.commit.localDate.isBefore(filter.fromLocalDate)) {
    return false
  }
  if (filter.toLocalDate != null && agg.commit.localDate.isAfter(filter.toLocalDate)) {
    return false
  }
  if (filter.branchId != null && agg.segments.none { it.segment.branchId == filter.branchId }) {
    return false
  }
  if (filter.templateId != null &&
    agg.segments.none { it.segment.workoutTemplateId == filter.templateId }
  ) {
    return false
  }
  if (filter.originType != null && agg.segments.none { it.segment.originType == filter.originType }) {
    return false
  }
  if (filter.muscleId != null && agg.segments.none { seg ->
      seg.segment.frozenLoads?.muscleLoads?.any {
        it.muscleId == filter.muscleId && it.sessionLoad > 0.0
      } == true
    }
  ) {
    return false
  }
  if (filter.exerciseId != null && agg.segments.none { seg ->
      seg.sections.any { sec -> sec.exercises.any { it.exercise.exerciseId == filter.exerciseId } }
    }
  ) {
    return false
  }
  if (filter.recoveryMode != null &&
    filter.recoveryMode !in recoveryModesResolver(agg.commit.localDate)
  ) {
    return false
  }
  return true
}

internal fun commitToSummaryRow(
  agg: CommitAggregate,
  xpByCommitResolver: (String) -> Int,
  branchNameResolver: (String) -> String?,
  recoveryModesResolver: (LocalDate) -> List<EffectiveRecoveryMode>,
  templateNameResolver: (String) -> String? = { null },
  exercisePrimaryMuscleResolver: (String) -> MajorMuscleGroup? = { null },
): CommitSummaryRow {
  val orderedSegments = agg.segments.sortedBy { it.segment.segmentIndex }
  val allExercises = orderedSegments.flatMap { it.sections }.flatMap { it.exercises }
  val allSets = allExercises.flatMap { it.sets }
  val branchName = orderedSegments.firstNotNullOfOrNull { it.segment.branchId }?.let(branchNameResolver)
  val templateName = orderedSegments.firstNotNullOfOrNull { it.segment.workoutTemplateId }
    ?.let(templateNameResolver)
  val targetedMuscles = orderedSegments
    .flatMap { it.segment.frozenLoads?.muscleLoads.orEmpty() }
    .filter { it.sessionLoad > 0.0 }
    .map { it.muscleId }
    .distinct()
  val capacityHighCount = orderedSegments.sumOf { seg ->
    seg.segment.frozenLoads?.muscleLoads?.count { it.isCapacityHigh } ?: 0
  }
  val workingSetsByMuscle = LinkedHashMap<MajorMuscleGroup, Int>()
  val prMuscles = LinkedHashSet<MajorMuscleGroup>()
  for (exAgg in allExercises) {
    for (set in exAgg.sets) {
      val muscle = exercisePrimaryMuscleResolver(set.exerciseVersionId)
        ?: exercisePrimaryMuscleResolver(exAgg.exercise.exerciseId)
        ?: continue
      if (set.attributes.isWorkingSet) {
        workingSetsByMuscle[muscle] = (workingSetsByMuscle[muscle] ?: 0) + 1
      }
      if (set.prFlags.hasAnyPr) {
        prMuscles.add(muscle)
      }
    }
  }
  if (workingSetsByMuscle.isEmpty()) {
    val fallbackMuscle = orderedSegments
      .flatMap { it.segment.frozenLoads?.muscleLoads.orEmpty() }
      .filter { it.sessionLoad > 0.0 }
      .maxByOrNull { it.sessionLoad }
      ?.muscleId
    val workingCount = allSets.count { it.attributes.isWorkingSet }
    if (fallbackMuscle != null && workingCount > 0) {
      workingSetsByMuscle[fallbackMuscle] = workingCount
    }
    if (prMuscles.isEmpty() && fallbackMuscle != null && allSets.any { it.prFlags.hasAnyPr }) {
      prMuscles.add(fallbackMuscle)
    }
  }
  return CommitSummaryRow(
    commitId = agg.commit.id,
    localDate = agg.commit.localDate,
    createdAtUtc = agg.commit.createdAtUtc,
    utcOffsetMinutes = agg.commit.utcOffsetMinutes,
    ianaZoneId = agg.commit.ianaZoneId,
    segmentCount = orderedSegments.size,
    originSummary = orderedSegments.joinToString(" + ") { it.segment.originType.name },
    originTypes = orderedSegments.mapTo(LinkedHashSet()) { it.segment.originType },
    branchName = branchName,
    targetedMuscleIds = targetedMuscles,
    completedSetsCount = allSets.size,
    totalXpAwarded = xpByCommitResolver(agg.commit.id),
    prCount = allSets.count { it.prFlags.hasAnyPr },
    capacityHighCount = capacityHighCount,
    overallSentiment = orderedSegments.lastOrNull()?.segment?.overallSentiment,
    recoveryModeTags = recoveryModesResolver(agg.commit.localDate),
    hasPendingLootbox = orderedSegments.any {
      it.segment.finalizationStatus == FinalizationStatus.FINALIZED && !it.segment.lootboxOpened
    },
    templateName = templateName,
    aiPrompt = null,
    elapsedDurationMs = orderedSegments.sumOf { it.segment.elapsedDurationMs },
    workingSetsByMuscle = workingSetsByMuscle,
    prMuscles = prMuscles,
  )
}

internal fun buildDailyProjectionsInRange(
  commits: Collection<CommitAggregate>,
  fromDate: LocalDate,
  toDate: LocalDate,
  xpByCommitResolver: (String) -> Int,
  recoveryModesResolver: (LocalDate) -> List<EffectiveRecoveryMode>,
): List<DailyProjection> {
  val commitsByDate = commits
    .filter { !it.commit.localDate.isBefore(fromDate) && !it.commit.localDate.isAfter(toDate) }
    .groupBy { it.commit.localDate }
  val activeDates = sortedSetOf<LocalDate>()
  activeDates.addAll(commitsByDate.keys)
  var cursor = fromDate
  while (!cursor.isAfter(toDate)) {
    if (recoveryModesResolver(cursor).isNotEmpty()) {
      activeDates.add(cursor)
    }
    cursor = cursor.plusDays(1)
  }
  return activeDates.map { date ->
    val dayCommits = commitsByDate[date].orEmpty()
      .sortedWith(compareBy<CommitAggregate> { it.commit.createdAtUtc }.thenBy { it.commit.id })
    val allSets = dayCommits
      .flatMap { it.segments }
      .flatMap { it.sections }
      .flatMap { it.exercises }
      .flatMap { it.sets }
    DailyProjection(
      localDate = date,
      commitCount = dayCommits.size,
      commitIds = dayCommits.map { it.commit.id },
      totalXpAwarded = dayCommits.sumOf { xpByCommitResolver(it.commit.id) },
      totalSystemicLoad = dayCommits.sumOf { agg ->
        agg.segments
          .filter { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
          .sumOf { it.segment.frozenLoads?.systemicLoad ?: 0.0 }
      },
      activeRecoveryModes = recoveryModesResolver(date),
      completedSetsCount = allSets.size,
      workingSetsCount = allSets.count { it.attributes.isWorkingSet },
    )
  }
}
