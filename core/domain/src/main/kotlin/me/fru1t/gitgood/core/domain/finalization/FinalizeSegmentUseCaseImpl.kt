package me.fru1t.gitgood.core.domain.finalization

import java.time.LocalDate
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
import me.fru1t.gitgood.core.contracts.datalab.SessionExerciseLoadInput
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.FrozenLoads
import me.fru1t.gitgood.core.model.FrozenMuscleLoad
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Single-pass atomic finalization for a `PENDING_DEBRIEF` [CommitSegment] (`ADR-003`, `ADR-004`).
 * Computes Set Stimulus strictly against the pre-finalization calibration snapshot before updating
 * Calibration, evaluates PRs/Capacity Highs/Branch Cycle state, appends per-day delta-XP ledger
 * entries, optionally writes back template structure (never weights), freezes `FINALIZED`, and
 * triggers forward derived-cache recomputation.
 */
class FinalizeSegmentUseCaseImpl @Inject constructor(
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
) : FinalizeSegmentUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override suspend fun finalize(segmentId: String): AppResult<FinalizedReceipt> =
    transactionRunner.inTransaction {
      val (commitAgg, segAgg) = FinalizeSegmentStimulusHelper.findCommitAndSegment(commitStore, segmentId)
        ?: return@inTransaction AppResult.Err(AppError.NotFound("CommitSegment", segmentId))

      val currentSeason = SeasonId.fromLocalDate(clockProvider.currentLocalDate())
      val isClosedSeason = commitAgg.commit.seasonId != currentSeason
      if (segAgg.segment.finalizationStatus == FinalizationStatus.FINALIZED) {
        return@inTransaction AppResult.Ok(
          FinalizeSegmentStimulusHelper.buildIdempotentReceipt(commitAgg, segAgg, isClosedSeason),
        )
      }

      AppResult.Ok(executeFinalization(commitAgg, segAgg, currentSeason, isClosedSeason))
    }

  private suspend fun executeFinalization(
    commitAgg: CommitAggregate,
    segAgg: CommitSegmentAggregate,
    currentSeason: SeasonId,
    isClosedSeason: Boolean,
  ): FinalizedReceipt {
    val seg = segAgg.segment
    val localDate = commitAgg.commit.localDate
    val nowUtc = clockProvider.nowUtcMillis()
    val countsTowardSeasonal = !isClosedSeason

    val allExercises = exerciseStore.getAllExercises()
    val exercisesById = allExercises.associateBy { it.exercise.uuid }
    val versionsById = allExercises.associate { it.activeVersion.id to it.activeVersion }
    val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val recovery = FinalizationEvaluators.resolveActiveRecovery(
      localDate = localDate,
      windows = recoveryStore.getWindowsOverlapping(localDate.minusDays(60), localDate),
    )
    val prefs = preferencesStore.getPreferences()

    // 1. Resolve per-set effective RIRs (`2.0` fallback; `0.0` for [F] / 0-rep).
    val effectiveRirBySetId = FinalizeSegmentStimulusHelper.resolveEffectiveRirs(
      segAgg = segAgg,
      calibrationEngine = calibrationEngine,
      config = config,
    )

    val allWorkingSets = segAgg.sections
      .flatMap { it.exercises }
      .flatMap { it.sets }
      .filter { it.attributes.isWorkingSet }
    val isSoleZeroRep = allWorkingSets.isNotEmpty() &&
      allWorkingSets.all { FinalizationEvaluators.effectiveReactiveForPr(it) <= 0 }

    // 2. Pre-finalization calibration snapshot -> Stimulus, Session Loads, PRs, Capacity Highs.
    val preFinalizationCalib = calibrationStore.getAllCalibrationState()
    val updatedSections = FinalizeSegmentStimulusHelper.computeStimulusAndPrs(
      segAgg = segAgg,
      isSoleZeroRep = isSoleZeroRep,
      versionsById = versionsById,
      exercisesById = exercisesById,
      allCommits = allCommits,
      localDate = localDate,
      preFinalizationCalib = preFinalizationCalib,
      effectiveRirBySetId = effectiveRirBySetId,
      capacityEngine = capacityEngine,
      config = config,
    )

    val sessionExerciseInputs = updatedSections.flatMap { it.exercises }.mapNotNull { exAgg ->
      val version = versionsById[exAgg.exercise.exerciseVersionId]
        ?: exercisesById[exAgg.exercise.exerciseId]?.activeVersion
        ?: return@mapNotNull null
      SessionExerciseLoadInput(exAgg.exercise, version, exAgg.sets)
    }
    val sessionLoads = capacityEngine.computeSessionLoads(
      segment = seg,
      exercises = sessionExerciseInputs,
      preFinalizationCalib = preFinalizationCalib,
      effectiveRirBySetId = effectiveRirBySetId,
      config = config,
    )
    val capacityHighMuscles = if (!isSoleZeroRep) {
      FinalizationEvaluators.evaluateCapacityHighMuscles(
        sessionMuscleLoads = sessionLoads.muscleLoads,
        allCommits = allCommits,
        targetSegmentId = seg.id,
        localDate = localDate,
        config = config,
      )
    } else {
      emptySet()
    }

    // 3. Template completion & BranchCycleStateMachine.
    val cycleOutcome = FinalizeSegmentCycleCoordinator.evaluateAndAdvance(
      segAgg = segAgg,
      localDate = localDate,
      sessionMuscleLoads = sessionLoads.muscleLoads,
      isSoleZeroRep = isSoleZeroRep,
      recovery = recovery,
      exercisesById = exercisesById,
      allCommits = allCommits,
      prefs = prefs,
      branchTemplateStore = branchTemplateStore,
      nowUtc = nowUtc,
      config = config,
    )

    val frozenLoads = FrozenLoads(
      muscleLoads = sessionLoads.muscleLoads.entries.map { (muscle, load) ->
        FrozenMuscleLoad(
          muscleId = muscle,
          sessionLoad = load,
          expectedLoad = cycleOutcome.expectedMuscleLoads[muscle],
          isCapacityHigh = muscle in capacityHighMuscles,
        )
      },
      systemicLoad = sessionLoads.systemicLoad,
      expectedSystemicLoad = cycleOutcome.expectedSystemicLoad,
    )

    // 4. Calibration Engine Update (strictly AFTER Stimulus was computed).
    val calibInputs = FinalizeSegmentStimulusHelper.buildCalibrationInputs(
      updatedSections = updatedSections,
      exercisesById = exercisesById,
      versionsById = versionsById,
      effectiveRirBySetId = effectiveRirBySetId,
    )
    val preliminarySegAgg = segAgg.copy(
      segment = seg.copy(
        cycleId = cycleOutcome.resolvedCycleId,
        templateCompletionStatus = cycleOutcome.templateCompletionStatus,
        finalizationStatus = FinalizationStatus.FINALIZED,
        frozenLoads = frozenLoads,
      ),
      sections = updatedSections,
    )
    val contenders = FinalizationEvaluators.buildReferenceContenders13w(
      allCommits = allCommits,
      currentSegment = preliminarySegAgg,
      localDate = localDate,
      exercisesById = exercisesById,
      priorCalib = preFinalizationCalib,
      config = config,
    )
    val calibResult = calibrationEngine.updateCalibration(
      workingSets = calibInputs,
      sentiment = seg.overallSentiment,
      priorState = preFinalizationCalib,
      refContenders13w = contenders,
      nowUtcMillis = nowUtc,
      config = config,
    )
    calibrationStore.upsertCalibrationState(calibResult.updatedSnapshot)

    val finalizedSegAgg = preliminarySegAgg.copy(
      segment = preliminarySegAgg.segment.copy(frozenCalibrationDiff = calibResult.diff),
    )

    // 5. XP & Ledger Per-Day Aggregation Delta + Achievements.
    val xpOutcome = FinalizeSegmentXpCoordinator.evaluateAndPersistXp(
      commitAgg = commitAgg,
      finalizedSegAgg = finalizedSegAgg,
      cycleOutcome = cycleOutcome,
      isSoleZeroRep = isSoleZeroRep,
      currentSeason = currentSeason,
      countsTowardSeasonal = countsTowardSeasonal,
      allCommits = allCommits,
      versionsById = versionsById,
      prefs = prefs,
      injuredMuscles = recovery.injuredMuscles,
      branchTemplateStore = branchTemplateStore,
      ledgerStore = ledgerStore,
      bodyweightStore = bodyweightStore,
      derivedCacheStore = derivedCacheStore,
      xpLedgerEngine = xpLedgerEngine,
      nowUtc = nowUtc,
      config = config,
    )

    // 6. "Update Workout Template" Write-Back (structure only, NEVER weights).
    if (seg.updateTemplateRequested && seg.workoutTemplateId != null) {
      FinalizeSegmentHelpers.writeBackTemplateStructure(
        templateId = seg.workoutTemplateId!!,
        segAgg = finalizedSegAgg,
        exercisesById = exercisesById,
        branchTemplateStore = branchTemplateStore,
        nowUtcMillis = nowUtc,
      )
    }

    // 7. Freeze segment & persist, update prefs, recompute derived cache forward.
    commitStore.upsertCommitAggregate(
      commitAgg.copy(
        segments = commitAgg.segments.map {
          if (it.segment.id == seg.id) finalizedSegAgg else it
        },
      ),
    )
    preferencesStore.updatePreferences { currentPrefs ->
      currentPrefs.copy(
        activeBranchId = cycleOutcome.newActiveBranchId,
        effectiveStreakRaw = xpOutcome.xpResult.updatedStreakState.effectiveStreak,
        consecutiveMissedDays = xpOutcome.xpResult.updatedStreakState.consecutiveMissedDays,
      )
    }
    recomputeDerivedCacheUseCase.recomputeFrom(localDate)

    return FinalizedReceipt(
      commitId = commitAgg.commit.id,
      segmentId = seg.id,
      localDate = localDate,
      seasonId = commitAgg.commit.seasonId,
      isClosedSeason = isClosedSeason,
      xpDeltaTotal = xpOutcome.xpResult.totalDeltaXp + xpOutcome.achievementXpDelta,
      lootboxOpened = seg.lootboxOpened,
      templateCompletionStatus = cycleOutcome.templateCompletionStatus,
      levelUps = xpOutcome.levelUps,
      prCount = updatedSections.flatMap { it.exercises }.flatMap { it.sets }
        .count { it.prFlags.hasAnyPr },
      capacityHighMuscles = capacityHighMuscles.toList(),
    )
  }
}
