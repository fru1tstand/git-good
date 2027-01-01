package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import me.fru1t.gitgood.core.contracts.branches.BranchCycleWithStates
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.character.QuarterlyRewindSummary
import me.fru1t.gitgood.core.contracts.character.XpLedgerEngine
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.ActiveBranchSummary
import me.fru1t.gitgood.core.contracts.workout.BranchCycleTemplateItem
import me.fru1t.gitgood.core.contracts.workout.CharacterHubSummary
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftSummary
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.ObserveTodayHubUseCase
import me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef
import me.fru1t.gitgood.core.contracts.workout.TodayHubSnapshot
import me.fru1t.gitgood.core.domain.finalization.BranchBalanceCalculator
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.model.deriveDraftState
import me.fru1t.gitgood.engine.xp.bucketb.StreakCalculator

/** Streams the reactive Today Hub snapshot from local materialized cache and stores (`View 1`). */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveTodayHubUseCaseImpl @Inject constructor(
  private val draftStore: DraftStore,
  private val commitStore: CommitStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val recoveryStore: RecoveryStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val analyticsChartStore: AnalyticsChartStore,
  private val bodyweightStore: BodyweightStore,
  private val ledgerStore: LedgerStore,
  private val calibrationStore: CalibrationStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val xpLedgerEngine: XpLedgerEngine,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
) : ObserveTodayHubUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override fun observe(): Flow<TodayHubSnapshot> {
    val today = clockProvider.currentLocalDate()
    val branchCycleFlow: Flow<Pair<List<BranchWithTemplates>, BranchCycleWithStates?>> =
      preferencesStore.observePreferences().flatMapLatest { prefs ->
        val cycleFlow = prefs.activeBranchId?.let(branchTemplateStore::observeOpenCycle) ?: flowOf(null)
        combine(branchTemplateStore.observeBranches(), cycleFlow) { branches, cycle -> branches to cycle }
      }

    val coreFlow = combine(
      draftStore.observeActiveDraft(),
      commitStore.observePendingLootboxes(),
      branchCycleFlow,
      recoveryStore.observeAllWindows(),
      preferencesStore.observePreferences(),
    ) { draftAgg, lootboxes, branchPair, windows, prefs ->
      CoreHubInputs(draftAgg, lootboxes, branchPair.first, branchPair.second, windows, prefs)
    }

    val analyticsFlow = combine(
      derivedCacheStore.observeDailySnapshots(today.minusDays(364), today),
      analyticsChartStore.observePinnedCharts(),
      bodyweightStore.observeLatest(),
      ledgerStore.observeArchivedRewinds(),
    ) { snapshots, pinnedCharts, latestBw, archivedRewinds ->
      AnalyticsHubInputs(snapshots, pinnedCharts, latestBw, archivedRewinds)
    }

    return combine(coreFlow, analyticsFlow) { core, analytics ->
      buildSnapshot(today, core, analytics)
    }.flowOn(dispatchers.default)
  }

  private suspend fun buildSnapshot(today: LocalDate, core: CoreHubInputs, analytics: AnalyticsHubInputs): TodayHubSnapshot {
    val prefs = core.prefs
    val nowUtc = clockProvider.nowUtcMillis()

    val draftSummary = core.draftAgg?.let { agg ->
      val tplName = agg.draft.workoutTemplateId?.let { branchTemplateStore.getTemplate(it)?.template?.name }
        ?: agg.draft.copiedFromTemplateName
      val allSets = agg.sections.flatMap { it.exercises }.flatMap { it.sets }
      DraftSummary(
        draftId = agg.draft.id,
        derivedState = deriveDraftState(agg.draft, nowUtc),
        templateName = tplName,
        originLocalDate = agg.draft.originLocalDate,
        completedSets = allSets.count { it.isCompleted },
        totalSets = allSets.size,
      )
    }

    val enrichedLootboxes = core.lootboxes.map { ref ->
      if (ref.xpDeltaTotal != 0) ref else {
        val segXp = ledgerStore.getEntriesForCommit(ref.commitId).filter { it.segmentId == ref.segmentId }.sumOf { it.xpDelta }
        ref.copy(xpDeltaTotal = segXp)
      }
    }

    val allExercises = exerciseStore.getAllExercises()
    val exercisesById = allExercises.associateBy { it.exercise.uuid }
    val familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }

    val activeBranchSummary = prefs.activeBranchId?.let { activeId ->
      core.branches.firstOrNull { it.branch.id == activeId }?.let { bwt ->
        val stateMap = core.openCycle?.templateStates?.associateBy { it.templateId }.orEmpty()
        val items = bwt.templates.map { tpl ->
          BranchCycleTemplateItem(
            templateId = tpl.template.id,
            name = tpl.template.name,
            status = stateMap[tpl.template.id]?.status ?: CycleTemplateStatus.PENDING,
            exerciseCount = tpl.items.size,
            estimatedDurationMinutes = BranchBalanceCalculator.estimateTemplateDurationMinutes(
              tpl.items, exercisesById, config.fallbackRestSeconds, familiesById,
            ),
            hasMuscleSlots = tpl.items.any {
              it.itemType == TemplateItemType.MUSCLE_SLOT || it.itemType == TemplateItemType.FAMILY_SLOT
            },
            muscleSetCounts = BranchBalanceCalculator.deriveMuscleSetCounts(
              tpl.items, exercisesById, familiesById,
            ),
          )
        }
        ActiveBranchSummary(
          branchId = bwt.branch.id,
          name = bwt.branch.name,
          cycleId = core.openCycle?.cycle?.id.orEmpty(),
          sequenceIntact = core.openCycle?.cycle?.sequenceIntact ?: true,
          templates = items,
          nextExpected = items.firstOrNull { it.status == CycleTemplateStatus.PENDING },
        )
      }
    }

    val activeWindows = AnalyticsSharedHelpers.activeWindowsOn(core.windows, today)
    val injuredMuscles = activeWindows
      .filter { it.type == RecoveryWindowType.INJURY }
      .flatMapTo(LinkedHashSet()) { it.targetMuscleIds }
    val pendingCheckins = activeWindows.filter {
      it.type == RecoveryWindowType.INJURY && it.id in prefs.pendingInjuryCheckinIds
    }

    val latestSnaps = derivedCacheStore.getLatestSnapshots()
    val snapByMuscle = latestSnaps.associateBy { it.muscleId }
    val layoffActive = AnalyticsSharedHelpers.isLayoffReentryActive(
      prefs.layoffReentryStartLocalDate, prefs.consecutiveMissedDays, latestSnaps, today, config,
    )

    val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    val finalizedCommits = allCommits.filter { agg ->
      agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
    }
    val versionsById = AnalyticsSharedHelpers.resolveVersionsById(exerciseStore, allExercises, finalizedCommits)
    val coldStartByMuscle = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(finalizedCommits, versionsById, exercisesById, today)
    val capacities = MajorMuscleGroup.entries.associateWith { snapByMuscle[it]?.capacity42d ?: 0.0 }
    val acutes = MajorMuscleGroup.entries.associateWith { snapByMuscle[it]?.acute7d ?: 0.0 }
    val coldStartFlags = MajorMuscleGroup.entries.associateWith { (coldStartByMuscle[it] ?: 0) < config.coldStartSessionThreshold }
    val nonagon = capacityEngine.computeNonagon(capacities, prefs.nonagonTargetSharesMap, coldStartFlags, config)
    val currentSeason = SeasonId.fromLocalDate(today)
    val totals = ledgerStore.getTotalsByMuscleAndSeason(currentSeason)
    val muscleSummaries = TodayHubMuscleSummaryBuilder.build(
      nonagon.vertices, snapByMuscle, coldStartByMuscle, injuredMuscles, totals, xpLedgerEngine, config,
    )
    val seasonalLevel = xpLedgerEngine.computeLevelFromXp(
      totals.athleteSeasonalXp.coerceAtLeast(0), LevelTrack.SEASONAL_ATHLETE, config,
    )
    val lifetimeLevel = xpLedgerEngine.computeLevelFromXp(
      totals.athleteLifetimeXp.coerceAtLeast(0), LevelTrack.LIFETIME_ATHLETE, config,
    )
    val qualifyingDates = AnalyticsSharedHelpers.qualifyingCommitDates(finalizedCommits)
    val recent42dCount = qualifyingDates.count { !it.isBefore(today.minusDays(42)) && !it.isAfter(today) }
    val freeRestAllowed = StreakCalculator.deriveFreeRestAllowed(recent42dCount, config)
    val freeRestRemaining = (freeRestAllowed - prefs.consecutiveMissedDays).coerceIn(0, freeRestAllowed)
    val commitDates = allCommits.asSequence()
      .filter { it.segments.isNotEmpty() && !it.commit.localDate.isAfter(today) }
      .mapTo(HashSet()) { it.commit.localDate }
    val consecutiveWorkoutDays = computeConsecutiveWorkoutDays(commitDates, today)

    val characterSummary = CharacterHubSummary(
      seasonalLevel = seasonalLevel.level,
      seasonalXp = seasonalLevel.xpIntoCurrentLevel,
      seasonalXpToNext = seasonalLevel.xpToNextLevel,
      lifetimeLevel = lifetimeLevel.level,
      effectiveStreakDisplay = StreakCalculator.displayStreakDays(prefs.effectiveStreakRaw).toDouble(),
      freeRestAllowed = freeRestAllowed,
      freeRestRemaining = freeRestRemaining,
      muscleSummaries = muscleSummaries,
      cardioStaminaRatio = AnalyticsSharedHelpers.computeCardioStaminaRatio(
        capacities, acutes, capacityEngine, config,
      ),
      playerVisualMode = prefs.playerVisualMode,
      lifetimeXp = lifetimeLevel.xpIntoCurrentLevel,
      lifetimeXpToNext = lifetimeLevel.xpToNextLevel,
      consecutiveWorkoutDays = consecutiveWorkoutDays,
    )

    val bodyweightSummary = AnalyticsSharedHelpers.loadBodyweightSummary(bodyweightStore, today, prefs.unitSystem)

    val pinnedCharts = if (analytics.pinnedCharts.isEmpty()) {
      emptyList()
    } else {
      val calib = calibrationStore.getAllCalibrationState()
      val bwAll = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
      val ledgerAll = AnalyticsSharedHelpers.loadAllLedgerEntries(ledgerStore)
      analytics.pinnedCharts.take(CustomChartValidator.MAX_PINNED_CHARTS).map { cfg ->
        val series = CustomChartSeriesCalculator.computeChartSeries(
          cfg, today, analytics.snapshots, finalizedCommits, versionsById, exercisesById, calib, bwAll, ledgerAll,
        )
        CustomChartValidator.toPinnedChartData(series)
      }
    }

    return TodayHubSnapshot(
      draftSummary = draftSummary,
      pendingLootboxes = enrichedLootboxes,
      activeBranchSummary = activeBranchSummary,
      activeRecoveryWindows = activeWindows,
      pendingInjuryCheckins = pendingCheckins,
      layoffReentryActive = layoffActive,
      characterSummary = characterSummary,
      bodyweightSummary = bodyweightSummary,
      pinnedCharts = pinnedCharts,
      contributionDays = AnalyticsSharedHelpers.buildContributionDays(analytics.snapshots),
      unviewedRewindSeasonId = prefs.unviewedRewindSeasonId,
      hasArchivedRewinds = analytics.archivedRewinds.isNotEmpty(),
    )
  }

  private fun computeConsecutiveWorkoutDays(commitDates: Set<LocalDate>, today: LocalDate): Int {
    var cursor = when {
      today in commitDates -> today
      today.minusDays(1) in commitDates -> today.minusDays(1)
      else -> return 0
    }
    var days = 0
    while (cursor in commitDates) {
      days += 1
      cursor = cursor.minusDays(1)
    }
    return days
  }

  private data class CoreHubInputs(
    val draftAgg: DraftAggregate?, val lootboxes: List<PendingLootboxRef>,
    val branches: List<BranchWithTemplates>, val openCycle: BranchCycleWithStates?,
    val windows: List<RecoveryWindow>, val prefs: UserPreferences,
  )

  private data class AnalyticsHubInputs(
    val snapshots: List<DerivedDailySnapshot>, val pinnedCharts: List<CustomChartConfig>,
    val latestBw: BodyweightRecord?, val archivedRewinds: List<QuarterlyRewindSummary>,
  )
}
