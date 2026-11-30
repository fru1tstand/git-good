package me.fru1t.gitgood.feature.datalab.overview

import java.util.Locale
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.datalab.DataLabOverview
import me.fru1t.gitgood.core.contracts.datalab.HeatmapMuscleItem
import me.fru1t.gitgood.core.contracts.datalab.NonagonVertex
import me.fru1t.gitgood.core.contracts.workout.ContributionDaySummary
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.XpEconomyConfig

/** Maps pure-JVM [DataLabOverview] snapshots into structural View 18 display models. */
internal object DataLabOverviewUiMapper {

  fun map(
    overview: DataLabOverview,
    heatmapLayer: HeatmapLayer,
    unitSystem: UnitSystem,
  ): DataLabOverviewContentUi {
    val pinnedById = overview.pinnedCharts.associateBy { it.config.id }
    val pinnedOrderIds = overview.pinnedCharts
      .sortedWith(compareBy<PinnedChartData> { it.config.pinOrder ?: Int.MAX_VALUE }.thenBy { it.config.id })
      .map { it.config.id }

    return DataLabOverviewContentUi(
      nonagonVertices = overview.nonagonVertices.map(::mapNonagonVertex),
      pushPullRatioLabel = overview.pushPullRatio?.let { formatDecimal(it, 2) },
      posteriorQuadsRatioLabel = overview.posteriorQuadsRatio?.let { formatDecimal(it, 2) },
      heatmapLayer = heatmapLayer,
      heatmapMuscles = overview.heatmapMuscles.map { mapHeatmapMuscle(it, heatmapLayer) },
      stickFigureMode = overview.stickFigureMode,
      contributionDays = overview.contributionDays.map(::mapContributionDay),
      archivedRewindsCount = overview.archivedRewindsCount,
      savedCharts = overview.savedCharts.map { cfg -> mapChartRow(cfg, pinnedById[cfg.id], unitSystem) },
      pinnedChartIdsInOrder = pinnedOrderIds,
      insights = overview.insights.filter { !it.dismissed }.map(::mapInsight),
      totalCommitsCount = overview.totalCommitsCount,
      isEmptyHistory = overview.totalCommitsCount == 0,
    )
  }

  fun formatMuscleLabel(muscle: MajorMuscleGroup): String = when (muscle) {
    MajorMuscleGroup.LEGS -> "Legs"
    MajorMuscleGroup.BACK -> "Back"
    MajorMuscleGroup.CHEST -> "Chest"
    MajorMuscleGroup.SHOULDERS -> "Shoulders"
    MajorMuscleGroup.CARDIO -> "Cardio"
    MajorMuscleGroup.CORE -> "Core"
    MajorMuscleGroup.TRICEPS -> "Triceps"
    MajorMuscleGroup.BICEPS -> "Biceps"
    MajorMuscleGroup.FOREARMS -> "Forearms"
  }

  private fun mapNonagonVertex(vertex: NonagonVertex): NonagonVertexUi {
    val actualPct = (vertex.actualCapacityShare * 100.0).roundToInt()
    val targetPct = (vertex.targetCapacityShare * 100.0).roundToInt()
    val floorLabel = vertex.populationFloorRatio?.let { ratio ->
      "Floor ${formatDecimal(ratio * 100.0, 0)}%"
    }
    return NonagonVertexUi(
      muscleId = vertex.muscleId,
      label = formatMuscleLabel(vertex.muscleId),
      scoreLabel = "${formatDecimal(vertex.nonagonNormalizedScore, 2)}x",
      capacityLabel = "Cap ${formatDecimal(vertex.capacity42d, 1)}",
      shareSummaryLabel = "$actualPct% / $targetPct%",
      floorLabel = floorLabel,
      activeThresholdMet = vertex.activeThresholdMet,
    )
  }

  private fun mapHeatmapMuscle(
    item: HeatmapMuscleItem,
    layer: HeatmapLayer,
  ): HeatmapMuscleUi = when (layer) {
    HeatmapLayer.CAPACITY_GROWTH -> HeatmapMuscleUi(
      muscleId = item.muscleId,
      label = formatMuscleLabel(item.muscleId),
      primaryValueLabel = "Cap ${formatDecimal(item.capacity42d, 1)}",
      secondaryValueLabel = if (item.isColdStart) "Cold Start" else "Active",
      neglectState = item.neglectState,
      isColdStart = item.isColdStart,
      isInjuryFlagged = item.isInjuryFlagged,
    )

    HeatmapLayer.FATIGUE_READINESS -> HeatmapMuscleUi(
      muscleId = item.muscleId,
      label = formatMuscleLabel(item.muscleId),
      primaryValueLabel = "Fresh ${(item.freshness * 100.0).roundToInt()}%",
      secondaryValueLabel = "A:C ${formatDecimal(item.neglectRatio, 2)} · Acute ${formatDecimal(item.acute7d, 1)}",
      neglectState = item.neglectState,
      isColdStart = item.isColdStart,
      isInjuryFlagged = item.isInjuryFlagged,
    )
  }

  private fun mapContributionDay(day: ContributionDaySummary): ContributionDayUi = ContributionDayUi(
    localDate = day.localDate,
    dateLabel = day.localDate.toString(),
    commitCount = day.commitCount,
    summaryLabel = "${day.commitCount}c · ${day.dailyXpAwarded} XP · Sys ${formatDecimal(day.dailySystemicLoad, 1)}",
    recoveryModes = day.activeRecoveryModes,
  )

  private fun mapChartRow(
    config: CustomChartConfig,
    pinnedData: PinnedChartData?,
    unitSystem: UnitSystem,
  ): SavedChartRowUi {
    val primaryDesc = describeSeries(config.primarySeries)
    val secondaryDesc = config.secondarySeries?.let { " vs ${describeSeries(it)}" }.orEmpty()
    val axisLabel = if (config.axisMode == ChartAxisMode.DUAL) "Dual" else "Single"
    val latest = pinnedData?.primaryPoints?.lastOrNull()?.let { pt ->
      "Latest (${unitSystem.name.lowercase()}): ${formatDecimal(pt.yValue, 1)}"
    }
    return SavedChartRowUi(
      chartId = config.id,
      title = config.title,
      subtitle = "$axisLabel · ${config.timeframe.name} · $primaryDesc$secondaryDesc",
      axisMode = config.axisMode,
      pinnedToToday = config.pinnedToToday,
      pinOrder = config.pinOrder,
      latestPointSummary = latest,
    )
  }

  private fun describeSeries(spec: ChartSeriesSpec): String {
    val scope = spec.scopeId?.let { "${spec.scopeType.name}($it)" } ?: spec.scopeType.name
    return "${spec.metric.name}[$scope]"
  }

  private fun mapInsight(insight: CachedInsight): InsightCardUi {
    val sign = if (insight.metricDelta >= 0) "+" else ""
    return InsightCardUi(
      insightId = insight.id,
      title = insight.title,
      summary = insight.summary,
      sampleBadge = "N=${insight.bucketAN} vs ${insight.bucketBN} (min ${XpEconomyConfig.Default.coldStartSessionThreshold + 4})",
      metricDeltaLabel = "$sign${formatDecimal(insight.metricDelta, 1)}",
    )
  }

  private fun formatDecimal(value: Double, decimals: Int): String =
    String.format(Locale.US, "%.${decimals}f", value)
}
