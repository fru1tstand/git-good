package me.fru1t.gitgood.core.domain.finalization

import java.time.DayOfWeek
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.DayAggregationDeltaResult
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.character.XpTotalsSnapshot
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitSegmentAggregate
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

internal data class XpAndLevelOutcome(
  val xpResult: DayAggregationDeltaResult,
  val achievementXpDelta: Int,
  val levelUps: List<LevelUpEvent>,
)

/** Computes per-day delta-XP, evaluates achievements, appends ledger rows, and detects level-ups. */
internal object FinalizeSegmentXpCoordinator {

  suspend fun evaluateAndPersistXp(
    commitAgg: CommitAggregate,
    finalizedSegAgg: CommitSegmentAggregate,
    cycleOutcome: CycleEvaluationOutcome,
    isSoleZeroRep: Boolean,
    currentSeason: SeasonId,
    countsTowardSeasonal: Boolean,
    allCommits: List<CommitAggregate>,
    versionsById: Map<String, ExerciseVersion>,
    prefs: UserPreferences,
    injuredMuscles: Set<MajorMuscleGroup>,
    branchTemplateStore: BranchTemplateStore,
    ledgerStore: LedgerStore,
    bodyweightStore: BodyweightStore,
    derivedCacheStore: DerivedCacheStore,
    xpLedgerEngine: XpLedgerEngine,
    nowUtc: Long,
    config: XpEconomyConfig,
  ): XpAndLevelOutcome {
    val localDate = commitAgg.commit.localDate
    val totalsBefore = ledgerStore.getTotalsByMuscleAndSeason(commitAgg.commit.seasonId)
    val priorDayLedger = FinalizeSegmentHelpers.loadAllLedgerEntriesForDate(ledgerStore, localDate)

    val dayFinalizedInputs = collectDayFinalizedInputs(
      localDate = localDate,
      allCommits = allCommits,
      finalizedSegAgg = finalizedSegAgg,
      versionsById = versionsById,
      cycleOutcome = cycleOutcome,
      isFirstCommitOfWeek = FinalizeSegmentHelpers.isFirstCommitOfWeek(
        commitDate = localDate,
        weekStartDay = prefs.weekStartDay,
        allCommits = allCommits,
        targetSegmentId = finalizedSegAgg.segment.id,
        hasQualifyingWorkingSet = !isSoleZeroRep && StreakCalculator.isQualifyingStreakDay(
          finalizedSegAgg.sections.flatMap { it.exercises }.flatMap { it.sets },
        ),
      ),
      weekStartDay = prefs.weekStartDay,
      branchTemplateStore = branchTemplateStore,
    )

    val (streakState, multipliers) = FinalizeSegmentHelpers.buildStreakAndMultipliers(
      localDate = localDate,
      prefs = prefs,
      allCommits = allCommits,
      derivedCacheStore = derivedCacheStore,
      injuredMuscles = injuredMuscles,
      config = config,
    )
    val xpResult = xpLedgerEngine.computeDayAggregationDelta(
      localDate = localDate,
      seasonId = commitAgg.commit.seasonId,
      countsTowardSeasonal = countsTowardSeasonal,
      dayFinalizedSegments = dayFinalizedInputs,
      priorDayLedger = priorDayLedger,
      streakState = streakState,
      multipliers = multipliers,
      nowUtcMillis = nowUtc,
      config = config,
    )
    ledgerStore.appendEntries(xpResult.newLedgerEntries)

    val updatedCommitsForStats = replaceSegmentInCommits(allCommits, commitAgg, finalizedSegAgg)
    val completedCyclesCount = branchTemplateStore.observeBranches().first()
      .sumOf { it.completedCyclesCount }
    val bwTotalCount = bodyweightStore.getRecordsInWindow(LocalDate.of(1970, 1, 1), localDate).size
    val priorAchievements = ledgerStore.observeAchievements().first()
    val achResult = xpLedgerEngine.evaluateAchievements(
      localDate = localDate,
      seasonId = commitAgg.commit.seasonId,
      countsTowardSeasonal = countsTowardSeasonal,
      priorProgress = priorAchievements,
      context = FinalizationEvaluators.buildAchievementEvalContext(
        allCommits = updatedCommitsForStats,
        currentSeasonId = currentSeason,
        completedCyclesCount = completedCyclesCount,
        totalBodyweightLogs = bwTotalCount,
        nowUtcMillis = nowUtc,
        versionsById = versionsById,
      ),
      config = config,
    )
    ledgerStore.upsertAchievements(achResult.updatedProgress)
    ledgerStore.appendEntries(achResult.ledgerEntries)

    val totalsAfter = ledgerStore.getTotalsByMuscleAndSeason(commitAgg.commit.seasonId)
    val levelUps = computeLevelUps(totalsBefore, totalsAfter, xpLedgerEngine)
    return XpAndLevelOutcome(
      xpResult = xpResult,
      achievementXpDelta = achResult.ledgerEntries.sumOf { it.xpDelta },
      levelUps = levelUps,
    )
  }

  private suspend fun collectDayFinalizedInputs(
    localDate: LocalDate,
    allCommits: List<CommitAggregate>,
    finalizedSegAgg: CommitSegmentAggregate,
    versionsById: Map<String, ExerciseVersion>,
    cycleOutcome: CycleEvaluationOutcome,
    isFirstCommitOfWeek: Boolean,
    weekStartDay: DayOfWeek,
    branchTemplateStore: BranchTemplateStore,
  ) = buildList {
    for (commitAgg in allCommits) {
      if (commitAgg.commit.localDate != localDate) continue
      for (seg in commitAgg.segments) {
        if (seg.segment.id == finalizedSegAgg.segment.id) continue
        if (seg.segment.finalizationStatus != FinalizationStatus.FINALIZED) continue
        val tplExpected = seg.segment.workoutTemplateId?.let { tplId ->
          branchTemplateStore.getTemplateMuscleBaselines(tplId).associate { it.muscleId to it.expectedLoad }
        }.orEmpty()
        val segQualifying = StreakCalculator.isQualifyingStreakDay(
          seg.sections.flatMap { it.exercises }.flatMap { it.sets },
        )
        add(
          FinalizeSegmentHelpers.toDaySegmentXpInput(
            segAgg = seg,
            versionsById = versionsById,
            expectedMuscleLoads = tplExpected,
            expectedSystemicLoad = tplExpected.values.sum().takeIf { it > 0.0 },
            isFirstCommitOfWeek = FinalizeSegmentHelpers.isFirstCommitOfWeek(
              commitDate = localDate,
              weekStartDay = weekStartDay,
              allCommits = allCommits,
              targetSegmentId = seg.segment.id,
              hasQualifyingWorkingSet = segQualifying,
            ),
          ),
        )
      }
    }
    add(
      FinalizeSegmentHelpers.toDaySegmentXpInput(
        segAgg = finalizedSegAgg,
        versionsById = versionsById,
        expectedMuscleLoads = cycleOutcome.expectedMuscleLoads,
        expectedSystemicLoad = cycleOutcome.expectedSystemicLoad,
        sequentialTemplateEarned = cycleOutcome.sequentialTemplateEarned,
        branchCompletionBalanceScore = cycleOutcome.branchCompletionBalanceScore,
        sequentialBranchEarned = cycleOutcome.sequentialBranchEarned,
        isFirstCommitOfWeek = isFirstCommitOfWeek,
      ),
    )
  }

  private fun replaceSegmentInCommits(
    allCommits: List<CommitAggregate>,
    targetCommit: CommitAggregate,
    finalizedSegAgg: CommitSegmentAggregate,
  ): List<CommitAggregate> {
    var replaced = false
    val mapped = allCommits.map { agg ->
      if (agg.commit.id != targetCommit.commit.id) {
        agg
      } else {
        replaced = true
        agg.copy(
          segments = agg.segments.map {
            if (it.segment.id == finalizedSegAgg.segment.id) finalizedSegAgg else it
          },
        )
      }
    }
    return if (replaced) mapped else mapped + targetCommit.copy(segments = listOf(finalizedSegAgg))
  }

  private fun computeLevelUps(
    before: XpTotalsSnapshot,
    after: XpTotalsSnapshot,
    xpLedgerEngine: XpLedgerEngine,
  ): List<LevelUpEvent> {
    val events = mutableListOf<LevelUpEvent>()
    addLevelUpIfIncreased(LevelTrack.SEASONAL_ATHLETE, null, before.athleteSeasonalXp, after.athleteSeasonalXp, xpLedgerEngine, events)
    addLevelUpIfIncreased(LevelTrack.LIFETIME_ATHLETE, null, before.athleteLifetimeXp, after.athleteLifetimeXp, xpLedgerEngine, events)
    for (muscle in MajorMuscleGroup.entries) {
      addLevelUpIfIncreased(
        LevelTrack.SEASONAL_MUSCLE,
        muscle,
        before.muscleSeasonalXp[muscle] ?: 0,
        after.muscleSeasonalXp[muscle] ?: 0,
        xpLedgerEngine,
        events,
      )
      addLevelUpIfIncreased(
        LevelTrack.LIFETIME_MUSCLE,
        muscle,
        before.muscleLifetimeXp[muscle] ?: 0,
        after.muscleLifetimeXp[muscle] ?: 0,
        xpLedgerEngine,
        events,
      )
    }
    return events
  }

  private fun addLevelUpIfIncreased(
    track: LevelTrack,
    muscleId: MajorMuscleGroup?,
    xpBefore: Int,
    xpAfter: Int,
    xpLedgerEngine: XpLedgerEngine,
    out: MutableList<LevelUpEvent>,
  ) {
    val lvlBefore = xpLedgerEngine.computeLevelFromXp(xpBefore.coerceAtLeast(0), track).level
    val lvlAfter = xpLedgerEngine.computeLevelFromXp(xpAfter.coerceAtLeast(0), track).level
    if (lvlAfter > lvlBefore) {
      out += LevelUpEvent(track = track, muscleId = muscleId, previousLevel = lvlBefore, newLevel = lvlAfter)
    }
  }
}
