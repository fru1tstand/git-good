package me.fru1t.gitgood.core.testing.fixture

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitExerciseAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSectionAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftExerciseAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSectionAggregate
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitExercise
import me.fru1t.gitgood.core.model.CommitSection
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.CommitSet
import me.fru1t.gitgood.core.model.Draft
import me.fru1t.gitgood.core.model.DraftExercise
import me.fru1t.gitgood.core.model.DraftSection
import me.fru1t.gitgood.core.model.DraftSet
import me.fru1t.gitgood.core.model.DraftState
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateCompletionStatus

internal fun buildDraftAggregate(
  draftId: String,
  state: DraftState,
  originType: OriginType,
  originLocalDate: LocalDate,
  workoutTemplateId: String?,
  branchId: String?,
  exerciseId: String,
  exerciseVersionId: String,
  completedSetCount: Int,
  plannedSetCount: Int,
  startedAtUtc: Long,
  lastActivityAtUtc: Long,
): DraftAggregate {
  val sectionId = "${draftId}_sec_0"
  val draftExerciseId = "${draftId}_ex_0"
  val snapshot = SyntheticFixtures.stationSnapshot()
  val totalSets = completedSetCount + plannedSetCount
  val sets = (0 until totalSets).map { idx ->
    val completed = idx < completedSetCount
    DraftSet(
      id = "${draftId}_set_$idx",
      draftExerciseId = draftExerciseId,
      sequenceIndex = idx,
      exerciseVersionId = exerciseVersionId,
      plannedAnchor = 60.0,
      plannedReactive = 10,
      actualAnchor = if (completed) 60.0 else null,
      actualReactive = if (completed) 10 else null,
      isCompleted = completed,
      completedAtUtc = if (completed) startedAtUtc + (idx + 1) * 60_000L else null,
      stationSnapshot = snapshot,
    )
  }
  return DraftAggregate(
    draft = Draft(
      id = draftId,
      state = state,
      originType = originType,
      originLocalDate = originLocalDate,
      workoutTemplateId = workoutTemplateId,
      branchId = branchId,
      startedAtUtc = startedAtUtc,
      lastActivityAtUtc = lastActivityAtUtc,
      firstSetTimestampUtc = if (completedSetCount > 0) startedAtUtc + 60_000L else null,
    ),
    sections = listOf(
      DraftSectionAggregate(
        section = DraftSection(id = sectionId, draftId = draftId, sortOrder = 0),
        exercises = listOf(
          DraftExerciseAggregate(
            exercise = DraftExercise(
              id = draftExerciseId,
              sectionId = sectionId,
              exerciseId = exerciseId,
              exerciseVersionId = exerciseVersionId,
              sortOrder = 0,
              stationSnapshot = snapshot,
            ),
            sets = sets,
          ),
        ),
      ),
    ),
  )
}

internal fun buildCommitAggregate(
  commitId: String,
  localDate: LocalDate,
  createdAtUtc: Long,
  utcOffsetMinutes: Int,
  ianaZoneId: String,
  originType: OriginType,
  finalizationStatus: FinalizationStatus,
  lootboxOpened: Boolean,
  exerciseId: String,
  exerciseName: String,
  workoutTemplateId: String?,
  branchId: String?,
  setCount: Int,
): CommitAggregate {
  val segmentId = "${commitId}_seg_0"
  val sectionId = "${commitId}_sec_0"
  val commitExId = "${commitId}_ex_0"
  val snapshot = SyntheticFixtures.stationSnapshot()
  val sets = (0 until setCount).map { idx ->
    CommitSet(
      id = "${commitId}_set_$idx",
      commitExerciseId = commitExId,
      sequenceIndex = idx,
      exerciseVersionId = "${exerciseId}_v1",
      rawAnchor = 60.0,
      rawReactive = 10,
      stationSnapshot = snapshot,
      effectiveLoadSi = 60.0,
      completedAtUtc = createdAtUtc + (idx + 1) * 60_000L,
      setStimulus = if (finalizationStatus == FinalizationStatus.FINALIZED) 1.5 else 0.0,
    )
  }
  val frozenLoads = if (finalizationStatus == FinalizationStatus.FINALIZED) {
    FrozenLoads(
      muscleLoads = listOf(
        FrozenMuscleLoad(muscleId = MajorMuscleGroup.CHEST, sessionLoad = 4.5),
      ),
      systemicLoad = 4.5,
    )
  } else {
    null
  }
  return CommitAggregate(
    commit = Commit(
      id = commitId,
      localDate = localDate,
      timestampUtc = createdAtUtc,
      createdAtUtc = createdAtUtc,
      utcOffsetMinutes = utcOffsetMinutes,
      ianaZoneId = ianaZoneId,
      seasonId = SeasonId.fromLocalDate(localDate),
    ),
    segments = listOf(
      CommitSegmentAggregate(
        segment = CommitSegment(
          id = segmentId,
          commitId = commitId,
          segmentIndex = 0,
          originType = originType,
          workoutTemplateId = workoutTemplateId,
          branchId = branchId,
          effortSlider = 5,
          startedAtUtc = createdAtUtc,
          finishedAtUtc = createdAtUtc + 1_800_000L,
          elapsedDurationMs = 1_800_000L,
          templateCompletionStatus = if (workoutTemplateId != null) {
            TemplateCompletionStatus.COMPLETE
          } else {
            TemplateCompletionStatus.NOT_APPLICABLE
          },
          finalizationStatus = finalizationStatus,
          lootboxOpened = lootboxOpened,
          frozenLoads = frozenLoads,
        ),
        sections = listOf(
          CommitSectionAggregate(
            section = CommitSection(id = sectionId, segmentId = segmentId, sortOrder = 0),
            exercises = listOf(
              CommitExerciseAggregate(
                exercise = CommitExercise(
                  id = commitExId,
                  sectionId = sectionId,
                  exerciseId = exerciseId,
                  exerciseVersionId = "${exerciseId}_v1",
                  canonicalNameSnapshot = exerciseName,
                  sortOrder = 0,
                  restSecondsUsed = 120,
                ),
                sets = sets,
              ),
            ),
          ),
        ),
      ),
    ),
  )
}
