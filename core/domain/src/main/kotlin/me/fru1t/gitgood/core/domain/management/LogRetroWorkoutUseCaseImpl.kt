package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import javax.inject.Inject
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.LogRetroWorkoutUseCase
import me.fru1t.gitgood.core.contracts.history.RetroDraft
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.domain.finalization.BranchCycleStateMachine
import me.fru1t.gitgood.core.domain.finalization.FinalizationEvaluators
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.CommitSegment
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Validates, commits, and immediately finalizes a retroactive past workout (`originType = RETRO`,
 * `View 23`), enforcing Closed-Season Lifetime-only rules, Prior-Cycle protection, calibration
 * update, and forward derived-cache recomputation.
 */
class LogRetroWorkoutUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val calibrationStore: CalibrationStore,
  private val ledgerStore: LedgerStore,
  private val bodyweightStore: BodyweightStore,
  private val recoveryStore: RecoveryStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val calibrationEngine: CalibrationEngine,
  private val xpLedgerEngine: XpLedgerEngine,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : LogRetroWorkoutUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override suspend fun save(draft: RetroDraft): AppResult<FinalizedReceipt> {
    val today = clockProvider.currentLocalDate()
    if (draft.localDate.isAfter(today)) {
      return AppResult.Err(
        AppError.ValidationError("localDate", "Retroactive workout date cannot be in the future."),
      )
    }
    if (draft.exercises.isEmpty() || draft.exercises.all { it.sets.isEmpty() }) {
      return AppResult.Err(
        AppError.ValidationError("exercises", "At least 1 set is required to log a past workout."),
      )
    }
    if (draft.effortSlider !in EffortLevelSpec.MIN..EffortLevelSpec.MAX) {
      return AppResult.Err(
        AppError.ValidationError(
          "effortSlider",
          "Effort slider must be between ${EffortLevelSpec.MIN} and ${EffortLevelSpec.MAX}.",
        ),
      )
    }

    return transactionRunner.inTransaction {
      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = allExercises.associate { it.activeVersion.id to it.activeVersion }

      val validationErr = RetroWorkoutHelpers.validateDraftExercises(draft.exercises, exercisesById)
      if (validationErr != null) return@inTransaction AppResult.Err(validationErr)

      val localDate = draft.localDate
      val currentSeason = SeasonId.fromLocalDate(today)
      val targetSeason = SeasonId.fromLocalDate(localDate)
      val isClosedSeason = targetSeason != currentSeason
      val countsTowardSeasonal = !isClosedSeason
      val nowUtc = clockProvider.nowUtcMillis()
      val offsetMin = clockProvider.currentUtcOffsetMinutes()
      val zoneId = clockProvider.currentZoneId()
      val zoneOffset = ZoneOffset.ofTotalSeconds(offsetMin * 60)

      val startMin = (draft.startTimeMinutesOfDay ?: DEFAULT_START_MINUTE).coerceIn(0, 23 * 60 + 59)
      val startedAtUtc = localDate.atTime(startMin / 60, startMin % 60).toInstant(zoneOffset).toEpochMilli()
      val elapsedMs = (draft.elapsedDurationMinutes?.coerceAtLeast(0)?.toLong() ?: DEFAULT_DURATION_MIN) * 60_000L
      val finishedAtUtc = startedAtUtc + elapsedMs

      val existingCommit = commitStore.getCommitByDateAndZone(localDate, offsetMin, zoneId)
      val commitId = existingCommit?.commit?.id
        ?: "commit_retro_${localDate}_${nowUtc}_${UUID.randomUUID().toString().take(8)}"
      val segmentIndex = existingCommit?.segments?.size ?: 0
      val segmentId = "${commitId}_seg_${segmentIndex}_${UUID.randomUUID().toString().take(8)}"

      val prefs = preferencesStore.getPreferences()
      val bwRecords = bodyweightStore.getRecordsInWindow(LocalDate.of(1970, 1, 1), localDate)
      val bwEffKg = BodyweightEff.compute(localDate, bwRecords)?.bwEffKg

      val rawSections = RetroWorkoutHelpers.buildSections(
        exercises = draft.exercises,
        segmentId = segmentId,
        exercisesById = exercisesById,
        bwEffKg = bwEffKg,
        completedAtUtc = finishedAtUtc,
      )
      val rawSegAgg = CommitSegmentAggregate(
        segment = CommitSegment(
          id = segmentId,
          commitId = commitId,
          segmentIndex = segmentIndex,
          originType = OriginType.RETRO,
          workoutTemplateId = draft.workoutTemplateId,
          branchId = draft.branchId,
          cycleId = null,
          effortSlider = draft.effortSlider,
          overallSentiment = draft.overallSentiment,
          debriefNote = draft.note,
          updateTemplateRequested = false,
          startedAtUtc = startedAtUtc,
          finishedAtUtc = finishedAtUtc,
          elapsedDurationMs = elapsedMs,
          templateCompletionStatus = TemplateCompletionStatus.NOT_APPLICABLE,
          finalizationStatus = FinalizationStatus.FINALIZED,
          lootboxOpened = isClosedSeason,
        ),
        sections = rawSections,
      )

      val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
      val recovery = FinalizationEvaluators.resolveActiveRecovery(
        localDate = localDate,
        windows = recoveryStore.getWindowsOverlapping(localDate.minusDays(60), localDate),
      )
      val preCalib = calibrationStore.getAllCalibrationState()

      val recomputed = HistoryMutationHelpers.recomputeSegmentStimulusAndLoads(
        segAgg = rawSegAgg,
        localDate = localDate,
        allCommits = allCommits,
        exercisesById = exercisesById,
        versionsById = versionsById,
        preFinalizationCalib = preCalib,
        recovery = recovery,
        branchTemplateStore = branchTemplateStore,
        capacityEngine = capacityEngine,
        calibrationEngine = calibrationEngine,
        config = config,
      )

      // Prior-Cycle Protection: never alter an active Cycle if localDate < startedLocalDate.
      var resolvedCycleId: String? = null
      var seqTemplateEarned = false
      var branchBalanceScore: Double? = null
      var seqBranchEarned = false
      val branchId = draft.branchId
      val templateId = draft.workoutTemplateId
      if (branchId != null && templateId != null) {
        val openCycle = branchTemplateStore.getOpenCycle(branchId)
        val branch = branchTemplateStore.getBranch(branchId)
        if (openCycle != null && branch != null && !localDate.isBefore(openCycle.cycle.startedLocalDate)) {
          resolvedCycleId = openCycle.cycle.id
          if (recomputed.updatedSegment.segment.templateCompletionStatus == TemplateCompletionStatus.COMPLETE) {
            val cycleStimulus = RetroWorkoutHelpers.collectCycleStimulus(
              openCycleCompletedSegIds = openCycle.templateStates.mapNotNullTo(HashSet()) { it.completedSegmentId },
              currentLoads = recomputed.sessionLoads.muscleLoads,
              allCommits = allCommits,
            )
            val transition = BranchCycleStateMachine.onTemplateCompleted(
              openCycle = openCycle,
              orderedTemplateIds = branch.templates.map { it.template.id },
              templateId = templateId,
              segmentId = segmentId,
              commitLocalDate = localDate,
              cycleStimulusByMuscle = cycleStimulus,
              targetNonagonShares = prefs.nonagonTargetSharesMap,
              injuredMuscles = recovery.injuredMuscles,
              newOpenCycleId = "cycle_${branchId}_${nowUtc}_${UUID.randomUUID().toString().take(6)}",
            )
            transition.updatedOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
            transition.closedCycle?.let { branchTemplateStore.upsertCycle(it) }
            transition.newOpenCycle?.let { branchTemplateStore.upsertCycle(it) }
            seqTemplateEarned = transition.sequentialTemplateEarned
            branchBalanceScore = transition.branchCompletionBalanceScore
            seqBranchEarned = transition.sequentialBranchEarned
          }
        }
      }

      val finalizedSegAgg = recomputed.updatedSegment.copy(
        segment = recomputed.updatedSegment.segment.copy(cycleId = resolvedCycleId),
      )

      AppResult.Ok(
        RetroWorkoutFinalizationHelper.finalizeAndPersist(
          existingCommit = existingCommit,
          commitId = commitId,
          finalizedSegAgg = finalizedSegAgg,
          recomputed = recomputed,
          bonusFlags = SegmentCycleBonusFlags(seqTemplateEarned, branchBalanceScore, seqBranchEarned),
          localDate = localDate,
          today = today,
          startedAtUtc = startedAtUtc,
          nowUtc = nowUtc,
          offsetMin = offsetMin,
          zoneId = zoneId,
          targetSeason = targetSeason,
          currentSeason = currentSeason,
          isClosedSeason = isClosedSeason,
          note = draft.note,
          allCommits = allCommits,
          exercisesById = exercisesById,
          versionsById = versionsById,
          preCalib = preCalib,
          recovery = recovery,
          prefs = prefs,
          commitStore = commitStore,
          branchTemplateStore = branchTemplateStore,
          calibrationStore = calibrationStore,
          ledgerStore = ledgerStore,
          bodyweightStore = bodyweightStore,
          derivedCacheStore = derivedCacheStore,
          calibrationEngine = calibrationEngine,
          xpLedgerEngine = xpLedgerEngine,
          recomputeDerivedCacheUseCase = recomputeDerivedCacheUseCase,
          config = config,
        ),
      )
    }
  }

  private companion object {
    const val DEFAULT_START_MINUTE = 12 * 60
    const val DEFAULT_DURATION_MIN = 45L
  }
}
