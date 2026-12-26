package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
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
import me.fru1t.gitgood.core.contracts.history.AmendCommitUseCase
import me.fru1t.gitgood.core.contracts.history.AmendPatch
import me.fru1t.gitgood.core.contracts.history.AmendReceipt
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.domain.analytics.AnalyticsSharedHelpers
import me.fru1t.gitgood.core.domain.finalization.FinalizationEvaluators
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentHelpers
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Rewrites a finalized [Commit] via `git commit --amend` (`View 22`), appends `AMEND_DELTA`
 * ledger entries respecting Closed-Season Lifetime-only rules, updates eligible Branch Cycles,
 * replays calibration, and triggers forward derived-cache recomputation.
 */
class AmendCommitUseCaseImpl @Inject constructor(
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
) : AmendCommitUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override suspend fun amend(
    commitId: String,
    patch: AmendPatch,
  ): AppResult<AmendReceipt> {
    val totalPatchedSets = patch.segments
      .flatMap { it.sections }
      .flatMap { it.exercises }
      .sumOf { it.sets.size }
    if (patch.segments.isEmpty() || totalPatchedSets == 0) {
      return AppResult.Err(
        AppError.ValidationError(
          field = "segments",
          reason = "A Commit must contain at least 1 set — use Delete Commit instead.",
        ),
      )
    }

    return transactionRunner.inTransaction {
      val existingCommit = commitStore.observeCommitDetail(commitId).first()
        ?: return@inTransaction AppResult.Err(AppError.NotFound("Commit", commitId))

      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val allCommitsBefore = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
      val versionsById = AnalyticsSharedHelpers.resolveVersionsById(
        exerciseStore = exerciseStore,
        allExercises = allExercises,
        commits = allCommitsBefore,
      ).toMutableMap()

      for (segPatch in patch.segments) {
        if (existingCommit.segments.none { it.segment.id == segPatch.segmentId }) {
          return@inTransaction AppResult.Err(AppError.NotFound("CommitSegment", segPatch.segmentId))
        }
        val err = AmendCommitPatchHelper.validateSegmentPatch(
          segPatch = segPatch,
          exercisesById = exercisesById,
          versionsById = versionsById,
          exerciseStore = exerciseStore,
        )
        if (err != null) return@inTransaction AppResult.Err(err)
      }

      val localDate = existingCommit.commit.localDate
      val nowUtc = clockProvider.nowUtcMillis()
      val currentSeason = SeasonId.fromLocalDate(clockProvider.currentLocalDate())
      val isClosedSeason = existingCommit.commit.seasonId != currentSeason
      val countsTowardSeasonal = !isClosedSeason

      val bwRecords = bodyweightStore.getRecordsInWindow(LocalDate.of(1970, 1, 1), localDate)
      val bwEffKg = BodyweightEff.compute(localDate, bwRecords)?.bwEffKg
      val recovery = FinalizationEvaluators.resolveActiveRecovery(
        localDate = localDate,
        windows = recoveryStore.getWindowsOverlapping(localDate.minusDays(60), localDate),
      )
      val prefs = preferencesStore.getPreferences()
      val preCalib = calibrationStore.getAllCalibrationState()
      val patchBySegId = patch.segments.associateBy { it.segmentId }

      val recomputedSegments = existingCommit.segments.map { existingSegAgg ->
        val segPatch = patchBySegId[existingSegAgg.segment.id]
          ?: return@map existingSegAgg
        val rebuiltSegAgg = AmendCommitPatchHelper.rebuildSegmentFromPatch(
          existingSegAgg = existingSegAgg,
          patch = segPatch,
          exercisesById = exercisesById,
          versionsById = versionsById,
          bwEffKg = bwEffKg,
          fallbackUtc = nowUtc,
        )
        HistoryMutationHelpers.recomputeSegmentStimulusAndLoads(
          segAgg = rebuiltSegAgg,
          localDate = localDate,
          allCommits = allCommitsBefore,
          exercisesById = exercisesById,
          versionsById = versionsById,
          preFinalizationCalib = preCalib,
          recovery = recovery,
          branchTemplateStore = branchTemplateStore,
          capacityEngine = capacityEngine,
          calibrationEngine = calibrationEngine,
          config = config,
        ).updatedSegment
      }

      val updatedCommitNote = patch.commitNote
        ?: recomputedSegments.singleOrNull()?.segment?.debriefNote
        ?: existingCommit.commit.note
      val amendedCommit = existingCommit.copy(
        commit = existingCommit.commit.copy(note = updatedCommitNote),
        segments = recomputedSegments,
      )
      val updatedAllCommits = allCommitsBefore.map {
        if (it.commit.id == commitId) amendedCommit else it
      }

      val totalsBefore = ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
      val touchedBranchIds = amendedCommit.segments.mapNotNull { it.segment.branchId }.distinct()
      var cycleChanged = false
      val combinedBonusFlags = LinkedHashMap<String, SegmentCycleBonusFlags>()
      for (bId in touchedBranchIds) {
        val recalc = CycleAndCalibrationReplayHelper.recalculateOpenCycleForBranch(
          branchId = bId,
          mutationDate = localDate,
          allCommits = updatedAllCommits,
          branchTemplateStore = branchTemplateStore,
          prefs = prefs,
          injuredMuscles = recovery.injuredMuscles,
          nowUtc = nowUtc,
        )
        if (recalc.cycleChanged) cycleChanged = true
        combinedBonusFlags += recalc.bonusFlagsBySegmentId
      }

      val priorDayLedger = FinalizeSegmentHelpers.loadAllLedgerEntriesForDate(ledgerStore, localDate)
      val dayInputs = HistoryMutationHelpers.buildDaySegmentInputs(
        localDate = localDate,
        commits = updatedAllCommits,
        versionsById = versionsById,
        branchTemplateStore = branchTemplateStore,
        bonusFlagsBySegmentId = combinedBonusFlags,
        prefs = prefs,
      )
      val (streakState, multipliers) = FinalizeSegmentHelpers.buildStreakAndMultipliers(
        localDate = localDate,
        prefs = prefs,
        allCommits = updatedAllCommits,
        derivedCacheStore = derivedCacheStore,
        injuredMuscles = recovery.injuredMuscles,
        config = config,
      )
      val xpResult = xpLedgerEngine.computeAmendOrDeleteDelta(
        localDate = localDate,
        seasonId = existingCommit.commit.seasonId,
        countsTowardSeasonal = countsTowardSeasonal,
        remainingDayFinalizedSegments = dayInputs,
        priorDayLedger = priorDayLedger,
        streakState = streakState,
        multipliers = multipliers,
        nowUtcMillis = nowUtc,
        attributedCommitId = commitId,
        config = config,
      )
      val amendEntries = xpResult.newLedgerEntries.map { entry ->
        entry.copy(
          sourceType = LedgerSourceType.AMEND_DELTA,
          commitId = commitId,
          description = entry.description.replaceFirst("Workout", "Amend"),
        )
      }
      ledgerStore.appendEntries(amendEntries)
      commitStore.upsertCommitAggregate(amendedCommit)

      CycleAndCalibrationReplayHelper.replayCalibrationAcrossHistory(
        allCommits = updatedAllCommits,
        exercisesById = exercisesById,
        versionsById = versionsById,
        existingCalibration = preCalib,
        calibrationEngine = calibrationEngine,
        calibrationStore = calibrationStore,
        nowUtc = nowUtc,
        config = config,
      )
      recomputeDerivedCacheUseCase.recomputeFrom(localDate)

      val totalsAfter = ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
      val levelUps = HistoryMutationHelpers.computeLevelUps(
        before = totalsBefore,
        after = totalsAfter,
        isClosedSeason = isClosedSeason,
        xpLedgerEngine = xpLedgerEngine,
      )
      val lifetimeLvl = xpLedgerEngine.computeLevelFromXp(
        totalXp = totalsAfter.athleteLifetimeXp.coerceAtLeast(0),
        track = LevelTrack.LIFETIME_ATHLETE,
        config = config,
      ).level
      val seasonalLvl = if (isClosedSeason) {
        null
      } else {
        xpLedgerEngine.computeLevelFromXp(
          totalXp = totalsAfter.athleteSeasonalXp.coerceAtLeast(0),
          track = LevelTrack.SEASONAL_ATHLETE,
          config = config,
        ).level
      }

      AppResult.Ok(
        AmendReceipt(
          commitId = commitId,
          localDate = localDate,
          seasonId = existingCommit.commit.seasonId,
          isClosedSeason = isClosedSeason,
          xpDeltaTotal = xpResult.totalDeltaXp,
          cycleStateRecalculated = cycleChanged,
          levelUps = levelUps,
          updatedLifetimeAthleteLevel = lifetimeLvl,
          updatedSeasonalAthleteLevel = seasonalLvl,
        ),
      )
    }
  }
}
