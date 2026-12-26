package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.TransactionRunner
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.history.DeleteReceipt
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.domain.analytics.AnalyticsSharedHelpers
import me.fru1t.gitgood.core.domain.finalization.FinalizationEvaluators
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentHelpers
import me.fru1t.gitgood.core.model.LedgerSourceType
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Hard-deletes a [Commit] and its child segments/sections/exercises/sets while appending
 * reversing `AMEND_DELTA` ledger rows (`ADR-012`), syncing levels downward, updating eligible
 * Branch Cycles, replaying calibration, and triggering forward derived-cache recomputation.
 */
class DeleteCommitUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val calibrationStore: CalibrationStore,
  private val ledgerStore: LedgerStore,
  private val recoveryStore: RecoveryStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val preferencesStore: PreferencesStore,
  private val calibrationEngine: CalibrationEngine,
  private val xpLedgerEngine: XpLedgerEngine,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val transactionRunner: TransactionRunner,
  private val clockProvider: ClockProvider,
) : DeleteCommitUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override suspend fun deleteHard(commitId: String): AppResult<DeleteReceipt> =
    transactionRunner.inTransaction {
      val target = commitStore.observeCommitDetail(commitId).first()
        ?: return@inTransaction AppResult.Err(AppError.NotFound("Commit", commitId))

      val localDate = target.commit.localDate
      val seasonId = target.commit.seasonId
      val currentSeason = SeasonId.fromLocalDate(clockProvider.currentLocalDate())
      val isClosedSeason = seasonId != currentSeason
      val countsTowardSeasonal = !isClosedSeason
      val nowUtc = clockProvider.nowUtcMillis()

      val prefs = preferencesStore.getPreferences()
      val preCalib = calibrationStore.getAllCalibrationState()
      val recovery = FinalizationEvaluators.resolveActiveRecovery(
        localDate = localDate,
        windows = recoveryStore.getWindowsOverlapping(localDate.minusDays(60), localDate),
      )

      commitStore.hardDeleteCommit(commitId)

      val remainingCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = AnalyticsSharedHelpers.resolveVersionsById(
        exerciseStore = exerciseStore,
        allExercises = allExercises,
        commits = remainingCommits,
      )

      val touchedBranchIds = target.segments.mapNotNull { it.segment.branchId }.distinct()
      var cycleChanged = false
      val combinedBonusFlags = LinkedHashMap<String, SegmentCycleBonusFlags>()
      for (bId in touchedBranchIds) {
        val recalc = CycleAndCalibrationReplayHelper.recalculateOpenCycleForBranch(
          branchId = bId,
          mutationDate = localDate,
          allCommits = remainingCommits,
          branchTemplateStore = branchTemplateStore,
          prefs = prefs,
          injuredMuscles = recovery.injuredMuscles,
          nowUtc = nowUtc,
        )
        if (recalc.cycleChanged) cycleChanged = true
        combinedBonusFlags += recalc.bonusFlagsBySegmentId
      }

      val priorDayLedger = FinalizeSegmentHelpers.loadAllLedgerEntriesForDate(ledgerStore, localDate)
      val remainingDayInputs = HistoryMutationHelpers.buildDaySegmentInputs(
        localDate = localDate,
        commits = remainingCommits,
        versionsById = versionsById,
        branchTemplateStore = branchTemplateStore,
        bonusFlagsBySegmentId = combinedBonusFlags,
        prefs = prefs,
      )
      val (streakState, multipliers) = FinalizeSegmentHelpers.buildStreakAndMultipliers(
        localDate = localDate,
        prefs = prefs,
        allCommits = remainingCommits,
        derivedCacheStore = derivedCacheStore,
        injuredMuscles = recovery.injuredMuscles,
        config = config,
      )
      val xpResult = xpLedgerEngine.computeAmendOrDeleteDelta(
        localDate = localDate,
        seasonId = seasonId,
        countsTowardSeasonal = countsTowardSeasonal,
        remainingDayFinalizedSegments = remainingDayInputs,
        priorDayLedger = priorDayLedger,
        streakState = streakState,
        multipliers = multipliers,
        nowUtcMillis = nowUtc,
        attributedCommitId = commitId,
        attributedSegmentId = null,
        config = config,
      )
      val reversingEntries = xpResult.newLedgerEntries.map { entry ->
        entry.copy(
          sourceType = LedgerSourceType.AMEND_DELTA,
          commitId = commitId,
          description = entry.description.replaceFirst("Workout", "Delete"),
        )
      }
      ledgerStore.appendEntries(reversingEntries)

      CycleAndCalibrationReplayHelper.replayCalibrationAcrossHistory(
        allCommits = remainingCommits,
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
        DeleteReceipt(
          commitId = commitId,
          localDate = localDate,
          seasonId = seasonId,
          isClosedSeason = isClosedSeason,
          xpDeltaTotal = xpResult.totalDeltaXp,
          cycleStateRecalculated = cycleChanged,
          updatedLifetimeAthleteLevel = lifetimeLvl,
          updatedSeasonalAthleteLevel = seasonalLvl,
        ),
      )
    }
}
