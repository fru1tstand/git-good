package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.abs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationEngine
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.ChartSeriesData
import me.fru1t.gitgood.core.contracts.datalab.DataLabOverview
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.PerExerciseAnalytics
import me.fru1t.gitgood.core.contracts.datalab.RecomputeDerivedCacheUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

/**
 * Implements all 11 Data Lab, Muscle Deep-Dive, Per-Exercise Detail, Sub-Region target,
 * Reference Override, Custom Chart Builder, and Insight operations on [DispatcherProvider.default]
 * (`Views 18–20`).
 */
class ObserveDataLabUseCaseImpl @Inject constructor(
  private val commitStore: CommitStore,
  private val exerciseStore: ExerciseStore,
  private val recoveryStore: RecoveryStore,
  private val calibrationStore: CalibrationStore,
  private val derivedCacheStore: DerivedCacheStore,
  private val analyticsChartStore: AnalyticsChartStore,
  private val bodyweightStore: BodyweightStore,
  private val ledgerStore: LedgerStore,
  private val preferencesStore: PreferencesStore,
  private val capacityEngine: CapacityEngine,
  private val calibrationEngine: CalibrationEngine,
  private val recomputeDerivedCacheUseCase: RecomputeDerivedCacheUseCase,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
) : ObserveDataLabUseCase {

  private val config: XpEconomyConfig = XpEconomyConfig.Default

  override fun observeOverview(): Flow<DataLabOverview> {
    val today = clockProvider.currentLocalDate()
    val part1 = combine(
      preferencesStore.observePreferences(),
      derivedCacheStore.observeDailySnapshots(today.minusDays(364), today),
      derivedCacheStore.observeInsights(),
      recoveryStore.observeAllWindows(),
    ) { prefs, snapshots, insights, windows ->
      OverviewInputs1(prefs, snapshots, insights, windows)
    }
    val part2 = combine(
      analyticsChartStore.observeAllCharts(),
      analyticsChartStore.observePinnedCharts(),
      ledgerStore.observeArchivedRewinds(),
    ) { allCharts, pinnedCharts, rewinds ->
      OverviewInputs2(allCharts, pinnedCharts, rewinds.size)
    }
    return combine(part1, part2) { p1, p2 ->
      DataLabOverviewBuilder.buildOverview(
        today = today,
        prefs = p1.prefs,
        snapshots = p1.snapshots,
        insights = p1.insights,
        windows = p1.windows,
        allCharts = p2.allCharts,
        pinnedCharts = p2.pinnedCharts,
        archivedRewindsCount = p2.archivedRewindsCount,
        commitStore = commitStore,
        exerciseStore = exerciseStore,
        calibrationStore = calibrationStore,
        derivedCacheStore = derivedCacheStore,
        bodyweightStore = bodyweightStore,
        ledgerStore = ledgerStore,
        capacityEngine = capacityEngine,
        config = config,
      )
    }.flowOn(dispatchers.default)
  }

  override fun observeMuscleDeepDive(
    muscleId: MajorMuscleGroup,
    window: SubRegionWindow,
    normalized: Boolean,
    timeframe: ChartTimeframe,
  ): Flow<MuscleDeepDiveState> {
    val today = clockProvider.currentLocalDate()
    return combine(
      preferencesStore.observePreferences(),
      derivedCacheStore.observeDailySnapshots(LocalDate.of(1970, 1, 1), today),
      recoveryStore.observeAllWindows(),
      bodyweightStore.observeLatest(),
    ) { prefs, snapshots, windows, _ ->
      val finalized = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).filter { agg ->
        agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      }
      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = AnalyticsSharedHelpers.resolveVersionsById(exerciseStore, allExercises, finalized)
      val calib = calibrationStore.getAllCalibrationState()
      val bwRecords = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
      MuscleDeepDiveBuilder.buildMuscleDeepDive(
        muscleId, window, normalized, timeframe, today, snapshots, finalized,
        versionsById, exercisesById, calib, windows, bwRecords, prefs, capacityEngine, config,
      )
    }.flowOn(dispatchers.default)
  }

  override fun observePerExerciseDetail(
    exerciseId: String,
    pinnedTupleKey: String?,
  ): Flow<PerExerciseAnalytics?> {
    val today = clockProvider.currentLocalDate()
    return combine(
      derivedCacheStore.observeDailySnapshots(today.minusDays(7), today),
      preferencesStore.observePreferences(),
    ) { _, _ ->
      val detail = exerciseStore.getExerciseWithVersions(exerciseId) ?: return@combine null
      val finalized = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).filter { agg ->
        agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      }
      val calib = calibrationStore.getAllCalibrationState()
      MuscleDeepDiveBuilder.buildPerExerciseAnalytics(detail, pinnedTupleKey, finalized, calib)
    }.flowOn(dispatchers.default)
  }

  override suspend fun updateSubRegionTargets(
    muscleId: MajorMuscleGroup,
    sharesMap: Map<MuscleSubRegion, Double>,
  ): AppResult<Unit> {
    val expectedRegions = MuscleSubRegion.forGroup(muscleId).toSet()
    if (sharesMap.isEmpty() || !sharesMap.keys.all { it in expectedRegions }) {
      return AppResult.Err(AppError.ValidationError("sharesMap", "All sub-regions must belong to $muscleId."))
    }
    if (sharesMap.values.any { !it.isFinite() || it < 0.0 }) {
      return AppResult.Err(AppError.ValidationError("sharesMap", "Sub-region target shares must be non-negative."))
    }
    if (abs(sharesMap.values.sum() - 1.0) > SHARE_SUM_EPSILON) {
      return AppResult.Err(AppError.ValidationError("sharesMap", "Sub-region target shares must sum to 100% (1.0)."))
    }
    preferencesStore.updatePreferences { prefs ->
      prefs.copy(subRegionTargetSharesMap = prefs.subRegionTargetSharesMap + sharesMap)
    }
    return AppResult.Ok(Unit)
  }

  override suspend fun setManualReferenceOverride(
    muscleId: MajorMuscleGroup,
    unitClass: AnchorUnitClass,
    exerciseId: String?,
  ): AppResult<Unit> {
    val nowUtc = clockProvider.nowUtcMillis()
    val today = clockProvider.currentLocalDate()
    val priorState = calibrationStore.getAllCalibrationState()

    val updatedSnapshot = if (exerciseId != null) {
      if (exerciseStore.getExerciseWithVersions(exerciseId) == null) {
        return AppResult.Err(AppError.NotFound("Exercise", exerciseId))
      }
      val rescaled = calibrationEngine.rescaleForReferenceChange(muscleId, unitClass, exerciseId, priorState, nowUtc)
      DataLabReferenceHelper.ensureManualMsiEntry(rescaled, muscleId, unitClass, exerciseId, true, nowUtc)
    } else {
      val cleared = DataLabReferenceHelper.ensureManualMsiEntry(priorState, muscleId, unitClass, null, false, nowUtc)
      DataLabReferenceHelper.autoReselectReference(
        cleared, muscleId, unitClass, today, nowUtc, commitStore, exerciseStore, calibrationEngine, config,
      )
    }

    calibrationStore.upsertCalibrationState(updatedSnapshot)
    val allCommits = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1))
    recomputeDerivedCacheUseCase.recomputeFrom(allCommits.minOfOrNull { it.commit.localDate } ?: today)
    return AppResult.Ok(Unit)
  }

  override suspend fun previewCustomChart(config: CustomChartConfig): AppResult<ChartSeriesData> =
    withContext(dispatchers.default) {
      CustomChartValidator.validateConfig(config, requireTitle = false)?.let { return@withContext AppResult.Err(it) }
      val today = clockProvider.currentLocalDate()
      val snapshots = derivedCacheStore.observeDailySnapshots(LocalDate.of(1970, 1, 1), today).first()
      val finalized = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).filter { agg ->
        agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
      }
      val allExercises = exerciseStore.getAllExercises()
      val exercisesById = allExercises.associateBy { it.exercise.uuid }
      val versionsById = AnalyticsSharedHelpers.resolveVersionsById(exerciseStore, allExercises, finalized)
      val calib = calibrationStore.getAllCalibrationState()
      val bwAll = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
      val ledgerAll = AnalyticsSharedHelpers.loadAllLedgerEntries(ledgerStore)

      AppResult.Ok(
        CustomChartSeriesCalculator.computeChartSeries(
          config, today, snapshots, finalized, versionsById, exercisesById, calib, bwAll, ledgerAll,
        ),
      )
    }

  override suspend fun saveCustomChart(config: CustomChartConfig): AppResult<String> {
    CustomChartValidator.validateConfig(config, requireTitle = true)?.let { return AppResult.Err(it) }
    val pinnedCharts = analyticsChartStore.observePinnedCharts().first()
    if (config.pinnedToToday &&
      pinnedCharts.none { it.id == config.id } &&
      pinnedCharts.size >= CustomChartValidator.MAX_PINNED_CHARTS
    ) {
      return AppResult.Err(
        AppError.ValidationError("pinnedToToday", "At most ${CustomChartValidator.MAX_PINNED_CHARTS} charts may be pinned."),
      )
    }
    val chartId = config.id.ifBlank { "chart_${clockProvider.nowUtcMillis()}" }
    val pinOrder = if (config.pinnedToToday) {
      config.pinOrder ?: pinnedCharts.indexOfFirst { it.id == chartId }.takeIf { it >= 0 } ?: pinnedCharts.size
    } else {
      null
    }
    analyticsChartStore.upsertChart(config.copy(id = chartId, pinOrder = pinOrder))
    return AppResult.Ok(chartId)
  }

  override suspend fun deleteCustomChart(chartId: String): AppResult<Unit> {
    analyticsChartStore.deleteChart(chartId)
    return AppResult.Ok(Unit)
  }

  override suspend fun setChartPinned(chartId: String, pinned: Boolean): AppResult<Unit> {
    val existing = analyticsChartStore.getChart(chartId)
      ?: return AppResult.Err(AppError.NotFound("CustomChartConfig", chartId))
    if (pinned == existing.pinnedToToday) return AppResult.Ok(Unit)
    if (pinned) {
      val pinnedCharts = analyticsChartStore.observePinnedCharts().first()
      if (pinnedCharts.size >= CustomChartValidator.MAX_PINNED_CHARTS) {
        return AppResult.Err(
          AppError.ValidationError("pinnedToToday", "At most ${CustomChartValidator.MAX_PINNED_CHARTS} charts may be pinned."),
        )
      }
      analyticsChartStore.upsertChart(existing.copy(pinnedToToday = true, pinOrder = pinnedCharts.size))
    } else {
      analyticsChartStore.upsertChart(existing.copy(pinnedToToday = false, pinOrder = null))
    }
    return AppResult.Ok(Unit)
  }

  override suspend fun reorderPinnedCharts(orderedChartIds: List<String>): AppResult<Unit> {
    if (orderedChartIds.size > CustomChartValidator.MAX_PINNED_CHARTS) {
      return AppResult.Err(
        AppError.ValidationError("orderedChartIds", "At most ${CustomChartValidator.MAX_PINNED_CHARTS} charts may be pinned."),
      )
    }
    analyticsChartStore.updatePinOrder(orderedChartIds)
    return AppResult.Ok(Unit)
  }

  override suspend fun dismissInsight(insightId: String): AppResult<Unit> {
    derivedCacheStore.dismissInsight(insightId)
    return AppResult.Ok(Unit)
  }

  private data class OverviewInputs1(
    val prefs: UserPreferences,
    val snapshots: List<DerivedDailySnapshot>,
    val insights: List<CachedInsight>,
    val windows: List<RecoveryWindow>,
  )

  private data class OverviewInputs2(
    val allCharts: List<CustomChartConfig>,
    val pinnedCharts: List<CustomChartConfig>,
    val archivedRewindsCount: Int,
  )

  private companion object {
    const val SHARE_SUM_EPSILON = 1e-4
  }
}
