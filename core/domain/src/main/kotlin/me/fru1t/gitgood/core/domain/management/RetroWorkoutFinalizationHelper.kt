package me.fru1t.gitgood.core.domain.management

import java.time.LocalDate
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationSnapshot
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.debrief.FinalizedReceipt
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.domain.finalization.ActiveRecoveryContext
import me.fru1t.gitgood.core.domain.finalization.FinalizationEvaluators
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentHelpers
import me.fru1t.gitgood.core.domain.finalization.FinalizeSegmentStimulusHelper
import me.fru1t.gitgood.core.model.Commit
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Calibration, XP, achievement, and persistence tail for [LogRetroWorkoutUseCaseImpl]. */
internal object RetroWorkoutFinalizationHelper {

  suspend fun finalizeAndPersist(
    existingCommit: CommitAggregate?,
    commitId: String,
    finalizedSegAgg: CommitSegmentAggregate,
    recomputed: SegmentRecomputeOutcome,
    bonusFlags: SegmentCycleBonusFlags,
    localDate: LocalDate,
    today: LocalDate,
    startedAtUtc: Long,
    nowUtc: Long,
    offsetMin: Int,
    zoneId: String,
    targetSeason: SeasonId,
    currentSeason: SeasonId,
    isClosedSeason: Boolean,
    note: String?,
    allCommits: List<CommitAggregate>,
    exercisesById: Map<String, ExerciseWithActiveVersion>,
    versionsById: Map<String, ExerciseVersion>,
    preCalib: CalibrationSnapshot,
    recovery: ActiveRecoveryContext,
    prefs: UserPreferences,
    commitStore: CommitStore,
    branchTemplateStore: BranchTemplateStore,
    calibrationStore: CalibrationStore,
    ledgerStore: LedgerStore,
    bodyweightStore: BodyweightStore,
    derivedCacheStore: DerivedCacheStore,
    calibrationEngine: CalibrationEngine,
    xpLedgerEngine: XpLedgerEngine,
    recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
    config: XpEconomyConfig,
  ): FinalizedReceipt {
    val effectiveRirs = FinalizeSegmentStimulusHelper.resolveEffectiveRirs(
      finalizedSegAgg, calibrationEngine, config,
    )
    val calibInputs = FinalizeSegmentStimulusHelper.buildCalibrationInputs(
      updatedSections = finalizedSegAgg.sections,
      exercisesById = exercisesById,
      versionsById = versionsById,
      effectiveRirBySetId = effectiveRirs,
    )
    val contenders = FinalizationEvaluators.buildReferenceContenders13w(
      allCommits = allCommits,
      currentSegment = finalizedSegAgg,
      localDate = localDate,
      exercisesById = exercisesById,
      priorCalib = preCalib,
      config = config,
    )
    val calibResult = calibrationEngine.updateCalibration(
      workingSets = calibInputs,
      sentiment = finalizedSegAgg.segment.overallSentiment,
      priorState = preCalib,
      refContenders13w = contenders,
      nowUtcMillis = nowUtc,
      config = config,
    )
    calibrationStore.upsertCalibrationState(calibResult.updatedSnapshot)

    val persistedSegAgg = finalizedSegAgg.copy(
      segment = finalizedSegAgg.segment.copy(frozenCalibrationDiff = calibResult.diff),
    )
    val updatedCommitAgg = if (existingCommit != null) {
      existingCommit.copy(segments = existingCommit.segments + persistedSegAgg)
    } else {
      CommitAggregate(
        commit = Commit(
          id = commitId,
          localDate = localDate,
          timestampUtc = startedAtUtc,
          createdAtUtc = nowUtc,
          utcOffsetMinutes = offsetMin,
          ianaZoneId = zoneId,
          seasonId = targetSeason,
          note = note,
        ),
        segments = listOf(persistedSegAgg),
      )
    }
    val updatedAllCommits = allCommits.filterNot { it.commit.id == commitId } + updatedCommitAgg

    val countsTowardSeasonal = !isClosedSeason
    val totalsBefore = ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
    val priorDayLedger = FinalizeSegmentHelpers.loadAllLedgerEntriesForDate(ledgerStore, localDate)
    val dayInputs = HistoryMutationHelpers.buildDaySegmentInputs(
      localDate = localDate,
      commits = updatedAllCommits,
      versionsById = versionsById,
      branchTemplateStore = branchTemplateStore,
      bonusFlagsBySegmentId = mapOf(finalizedSegAgg.segment.id to bonusFlags),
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
    val xpResult = xpLedgerEngine.computeDayAggregationDelta(
      localDate = localDate,
      seasonId = targetSeason,
      countsTowardSeasonal = countsTowardSeasonal,
      dayFinalizedSegments = dayInputs,
      priorDayLedger = priorDayLedger,
      streakState = streakState,
      multipliers = multipliers,
      nowUtcMillis = nowUtc,
      config = config,
    )
    ledgerStore.appendEntries(xpResult.newLedgerEntries)

    val completedCyclesCount = branchTemplateStore.observeBranches().first().sumOf { it.completedCyclesCount }
    val bwCount = bodyweightStore.getRecordsInWindow(LocalDate.of(1970, 1, 1), today).size
    val achResult = xpLedgerEngine.evaluateAchievements(
      localDate = localDate,
      seasonId = targetSeason,
      countsTowardSeasonal = countsTowardSeasonal,
      priorProgress = ledgerStore.observeAchievements().first(),
      context = FinalizationEvaluators.buildAchievementEvalContext(
        allCommits = updatedAllCommits,
        currentSeasonId = currentSeason,
        completedCyclesCount = completedCyclesCount,
        totalBodyweightLogs = bwCount,
        nowUtcMillis = nowUtc,
      ),
      config = config,
    )
    ledgerStore.upsertAchievements(achResult.updatedProgress)
    ledgerStore.appendEntries(achResult.ledgerEntries)

    commitStore.upsertCommitAggregate(updatedCommitAgg)
    recomputeDerivedCacheUseCase.recomputeFrom(localDate)

    val totalsAfter = ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
    val levelUps = HistoryMutationHelpers.computeLevelUps(totalsBefore, totalsAfter, isClosedSeason, xpLedgerEngine)

    return FinalizedReceipt(
      commitId = commitId,
      segmentId = persistedSegAgg.segment.id,
      localDate = localDate,
      seasonId = targetSeason,
      isClosedSeason = isClosedSeason,
      xpDeltaTotal = xpResult.totalDeltaXp + achResult.ledgerEntries.sumOf { it.xpDelta },
      lootboxOpened = persistedSegAgg.segment.lootboxOpened,
      templateCompletionStatus = persistedSegAgg.segment.templateCompletionStatus,
      levelUps = levelUps,
      prCount = persistedSegAgg.sections.flatMap { it.exercises }.flatMap { it.sets }
        .count { it.prFlags.hasAnyPr },
      capacityHighMuscles = recomputed.capacityHighMuscles.toList(),
    )
  }
}
