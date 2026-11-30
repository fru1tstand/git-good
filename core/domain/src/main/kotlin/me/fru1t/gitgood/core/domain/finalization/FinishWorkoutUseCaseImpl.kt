package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.FinishWorkoutUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingDebriefRef
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateCompletionStatus

/**
 * Persists the active workout draft as a raw `PENDING_DEBRIEF` [CommitSegment]
 * (`0` XP, `0` Stimulus, `0` Calibration writes), appends to an existing same-day same-timezone
 * [Commit] when present (`ADR-004`), finalizes any prior lingering `PENDING_DEBRIEF` segments
 * first, stops timers, and deletes the draft.
 */
class FinishWorkoutUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val commitStore: CommitStore,
  private val exerciseStore: ExerciseStore,
  private val bodyweightStore: BodyweightStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val preferencesStore: PreferencesStore,
  private val finalizeSegmentUseCase: FinalizeSegmentUseCase,
  private val timerServiceController: TimerServiceController,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : FinishWorkoutUseCase {

  override suspend fun finish(): AppResult<PendingDebriefRef> {
    val draftAggregate = draftStore.getActiveDraft()
      ?: return AppResult.Err(AppError.NotFound("Draft", "active"))

    val completedSets = draftAggregate.sections
      .flatMap { it.exercises }
      .flatMap { it.sets }
      .filter { it.isCompleted }
    if (completedSets.isEmpty()) {
      return AppResult.Err(
        AppError.ValidationError(
          field = "completedSets",
          reason = "At least 1 completed set is required to finish a workout.",
        ),
      )
    }

    // Pre-commit guard: finalize any earlier PENDING_DEBRIEF segments chronologically first.
    val pendingRefs = commitStore.getPendingDebriefSegments()
      .sortedWith(compareBy({ it.localDate }, { it.finishedAtUtc }, { it.segmentIndex }))
    for (pending in pendingRefs) {
      val result = finalizeSegmentUseCase.finalize(pending.segmentId)
      if (result is AppResult.Err) return result
    }

    val targetLocalDate = draftAggregate.draft.originLocalDate
    val nowUtc = clockProvider.nowUtcMillis()
    val utcOffsetMinutes = clockProvider.currentUtcOffsetMinutes()
    val zoneId = clockProvider.currentZoneId()
    val firstCompletedUtc = completedSets.mapNotNull { it.completedAtUtc }.minOrNull()
    val sessionTimestampUtc = draftAggregate.draft.firstSetTimestampUtc
      ?: firstCompletedUtc
      ?: draftAggregate.draft.startedAtUtc
    val elapsedMs = maxOf(
      draftAggregate.draft.elapsedMs,
      timerServiceController.timerState.value.elapsedWorkoutMs,
    )

    val exercisesById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
    val prefs = preferencesStore.getPreferences()
    val bwRecords = bodyweightStore.getRecordsInWindow(
      fromDate = LocalDate.of(1970, 1, 1),
      toDate = targetLocalDate,
    )
    val bwEffKg = BodyweightEff.compute(targetLocalDate, bwRecords)?.bwEffKg
    val openCycleId = draftAggregate.draft.branchId?.let {
      branchTemplateStore.getOpenCycle(it)?.cycle?.id
    }

    val ref = transactionRunner.inTransaction {
      val existingCommit = commitStore.getCommitByDateAndZone(
        localDate = targetLocalDate,
        utcOffsetMinutes = utcOffsetMinutes,
        ianaZoneId = zoneId,
      )

      val commitId = existingCommit?.commit?.id
        ?: "commit_${targetLocalDate}_${nowUtc}_${UUID.randomUUID().toString().take(8)}"
      val segmentIndex = existingCommit?.segments?.size ?: 0
      val segmentId = "${commitId}_seg_${segmentIndex}_${UUID.randomUUID().toString().take(8)}"

      val builtSections = CommitSegmentBuilder.buildCommitSections(
        draftAggregate = draftAggregate,
        segmentId = segmentId,
        exercisesById = exercisesById,
        defaultRestSeconds = prefs.defaultRestSeconds,
        bwEffKg = bwEffKg,
        fallbackCompletedAtUtc = nowUtc,
      )

      val newSegment = CommitSegmentAggregate(
        segment = CommitSegment(
          id = segmentId,
          commitId = commitId,
          segmentIndex = segmentIndex,
          originType = draftAggregate.draft.originType,
          workoutTemplateId = draftAggregate.draft.workoutTemplateId,
          branchId = draftAggregate.draft.branchId,
          cycleId = openCycleId,
          effortSlider = draftAggregate.draft.effortSlider,
          overallSentiment = null,
          debriefNote = null,
          updateTemplateRequested = false,
          startedAtUtc = draftAggregate.draft.startedAtUtc,
          finishedAtUtc = nowUtc,
          elapsedDurationMs = elapsedMs,
          templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
          finalizationStatus = FinalizationStatus.PENDING_DEBRIEF,
          lootboxOpened = false,
          frozenLoads = null,
          frozenCalibrationDiff = null,
        ),
        sections = builtSections,
      )

      val updatedAggregate = if (existingCommit != null) {
        existingCommit.copy(segments = existingCommit.segments + newSegment)
      } else {
        CommitAggregate(
          commit = Commit(
            id = commitId,
            localDate = targetLocalDate,
            timestampUtc = sessionTimestampUtc,
            createdAtUtc = nowUtc,
            utcOffsetMinutes = utcOffsetMinutes,
            ianaZoneId = zoneId,
            seasonId = SeasonId.fromLocalDate(targetLocalDate),
            note = null,
          ),
          segments = listOf(newSegment),
        )
      }

      commitStore.upsertCommitAggregate(updatedAggregate)
      draftStore.deleteDraft(draftAggregate.draft.id)

      PendingDebriefRef(
        commitId = commitId,
        segmentId = segmentId,
        localDate = targetLocalDate,
        originType = draftAggregate.draft.originType,
      )
    }

    timerServiceController.stopAll()
    return AppResult.Ok(ref)
  }
}
