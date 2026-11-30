package me.fru1t.gitgood.core.domain.analytics

import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.datalab.CapacityEngine
import me.fru1t.gitgood.core.contracts.datalab.DataLabOverview
import me.fru1t.gitgood.core.contracts.datalab.DerivedCacheStore
import me.fru1t.gitgood.core.contracts.datalab.HeatmapMuscleItem
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.DerivedDailySnapshot
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RecoveryWindow
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Pure builder for [DataLabOverview] (`View 18`). */
internal object DataLabOverviewBuilder {

  suspend fun buildOverview(
    today: LocalDate,
    prefs: UserPreferences,
    snapshots: List<DerivedDailySnapshot>,
    insights: List<CachedInsight>,
    windows: List<RecoveryWindow>,
    allCharts: List<CustomChartConfig>,
    pinnedCharts: List<CustomChartConfig>,
    archivedRewindsCount: Int,
    commitStore: CommitStore,
    exerciseStore: ExerciseStore,
    calibrationStore: CalibrationStore,
    derivedCacheStore: DerivedCacheStore,
    bodyweightStore: BodyweightStore,
    ledgerStore: LedgerStore,
    capacityEngine: CapacityEngine,
    config: XpEconomyConfig,
  ): DataLabOverview {
    val finalized = commitStore.getCommitsFromDate(LocalDate.of(1970, 1, 1)).filter { agg ->
      agg.segments.any { it.segment.finalizationStatus == FinalizationStatus.FINALIZED }
    }
    val allExercises = exerciseStore.getAllExercises()
    val exercisesById = allExercises.associateBy { it.exercise.uuid }
    val versionsById = AnalyticsSharedHelpers.resolveVersionsById(exerciseStore, allExercises, finalized)
    val snapByMuscle = derivedCacheStore.getLatestSnapshots().associateBy { it.muscleId }
    val coldStartByMuscle = AnalyticsSharedHelpers.buildColdStartSessionsByMuscle(
      finalized, versionsById, exercisesById, today,
    )
    val injuredMuscles = AnalyticsSharedHelpers.activeWindowsOn(windows, today)
      .filter { it.type == RecoveryWindowType.INJURY }
      .flatMapTo(LinkedHashSet()) { it.targetMuscleIds }

    val capacities = MajorMuscleGroup.entries.associateWith { snapByMuscle[it]?.capacity42d ?: 0.0 }
    val coldStartFlags = MajorMuscleGroup.entries.associateWith {
      (coldStartByMuscle[it] ?: 0) < config.coldStartSessionThreshold
    }
    val floors = if (prefs.age != null || prefs.sex != null) {
      MajorMuscleGroup.entries.associateWith {
        capacityEngine.computePopulationFloor(it, prefs.age, prefs.sex, config)
      }
    } else {
      emptyMap()
    }
    val nonagon = capacityEngine.computeNonagon(
      capacities, prefs.nonagonTargetSharesMap, floors, coldStartFlags, config,
    )
    val heatmap = MajorMuscleGroup.entries.map { m ->
      val snap = snapByMuscle[m]
      val cap = snap?.capacity42d ?: 0.0
      val acute = snap?.acute7d ?: 0.0
      val csCount = coldStartByMuscle[m] ?: 0
      val injured = m in injuredMuscles
      HeatmapMuscleItem(
        m, cap, acute, snap?.freshness ?: 0.0, snap?.neglectRatio ?: 0.0,
        AnalyticsSharedHelpers.evaluateNeglectState(cap, acute, csCount, injured, config),
        csCount < config.coldStartSessionThreshold, injured,
      )
    }
    val calib = calibrationStore.getAllCalibrationState()
    val bwAll = AnalyticsSharedHelpers.loadAllBodyweightRecords(bodyweightStore)
    val ledgerAll = AnalyticsSharedHelpers.loadAllLedgerEntries(ledgerStore)
    val pinned = pinnedCharts.take(CustomChartValidator.MAX_PINNED_CHARTS).map { cfg ->
      val series = CustomChartSeriesCalculator.computeChartSeries(
        cfg, today, snapshots, finalized, versionsById, exercisesById, calib, bwAll, ledgerAll,
      )
      CustomChartValidator.toPinnedChartData(series)
    }
    val gatedInsights = insights.filter {
      !it.dismissed && it.bucketAN >= InsightsMiner.MIN_BUCKET_N && it.bucketBN >= InsightsMiner.MIN_BUCKET_N
    }
    return DataLabOverview(
      nonagonVertices = nonagon.vertices,
      pushPullRatio = nonagon.pushPullRatio,
      posteriorQuadsRatio = nonagon.posteriorQuadsRatio,
      heatmapMuscles = heatmap,
      stickFigureMode = prefs.stickFigureMode,
      contributionDays = AnalyticsSharedHelpers.buildContributionDays(snapshots),
      archivedRewindsCount = archivedRewindsCount,
      pinnedCharts = pinned,
      savedCharts = allCharts,
      insights = gatedInsights,
      totalCommitsCount = finalized.size,
    )
  }
}
