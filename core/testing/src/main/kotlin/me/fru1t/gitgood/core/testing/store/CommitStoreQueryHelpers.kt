package me.fru1t.gitgood.core.testing.store

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitFilter
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSummaryRow
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.FinalizationStatus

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
): CommitSummaryRow {
  val allExercises = agg.segments.flatMap { it.sections }.flatMap { it.exercises }
  val allSets = allExercises.flatMap { it.sets }
  val branchName = agg.segments.firstNotNullOfOrNull { it.segment.branchId }?.let(branchNameResolver)
  val targetedMuscles = agg.segments
    .flatMap { it.segment.frozenLoads?.muscleLoads.orEmpty() }
    .filter { it.sessionLoad > 0.0 }
    .map { it.muscleId }
    .distinct()
  val capacityHighCount = agg.segments.sumOf { seg ->
    seg.segment.frozenLoads?.muscleLoads?.count { it.isCapacityHigh } ?: 0
  }
  return CommitSummaryRow(
    commitId = agg.commit.id,
    localDate = agg.commit.localDate,
    createdAtUtc = agg.commit.createdAtUtc,
    utcOffsetMinutes = agg.commit.utcOffsetMinutes,
    ianaZoneId = agg.commit.ianaZoneId,
    segmentCount = agg.segments.size,
    originSummary = agg.segments.joinToString(" + ") { it.segment.originType.name },
    originTypes = agg.segments.mapTo(LinkedHashSet()) { it.segment.originType },
    branchName = branchName,
    targetedMuscleIds = targetedMuscles,
    completedSetsCount = allSets.size,
    totalXpAwarded = xpByCommitResolver(agg.commit.id),
    prCount = allSets.count { it.prFlags.hasAnyPr },
    capacityHighCount = capacityHighCount,
    overallSentiment = agg.segments.lastOrNull()?.segment?.overallSentiment,
    recoveryModeTags = recoveryModesResolver(agg.commit.localDate),
    hasPendingLootbox = agg.segments.any {
      it.segment.finalizationStatus == FinalizationStatus.FINALIZED && !it.segment.lootboxOpened
    },
  )
}
