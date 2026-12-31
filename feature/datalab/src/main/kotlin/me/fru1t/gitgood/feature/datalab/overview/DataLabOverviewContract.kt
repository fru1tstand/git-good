package me.fru1t.gitgood.feature.datalab.overview

import androidx.compose.runtime.Immutable
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.UiLoadState

/** Dual-layer overlay modes for the Data Lab anatomical muscle heatmap. */
enum class HeatmapLayer {
  CAPACITY_GROWTH,
  FATIGUE_READINESS,
}

@Immutable
data class NonagonVertexUi(
  val muscleId: MajorMuscleGroup,
  val label: String,
  val scoreLabel: String,
  val capacityLabel: String,
  val shareSummaryLabel: String,
  val activeThresholdMet: Boolean,
)

@Immutable
data class HeatmapMuscleUi(
  val muscleId: MajorMuscleGroup,
  val label: String,
  val primaryValueLabel: String,
  val secondaryValueLabel: String,
  val neglectState: NeglectState,
  val isColdStart: Boolean,
  val isInjuryFlagged: Boolean,
)

@Immutable
data class ContributionDayUi(
  val localDate: LocalDate,
  val dateLabel: String,
  val commitCount: Int,
  val summaryLabel: String,
  val recoveryModes: List<EffectiveRecoveryMode>,
)

@Immutable
data class SavedChartRowUi(
  val chartId: String,
  val title: String,
  val subtitle: String,
  val axisMode: ChartAxisMode,
  val pinnedToToday: Boolean,
  val pinOrder: Int?,
  val latestPointSummary: String?,
)

@Immutable
data class InsightCardUi(
  val insightId: String,
  val title: String,
  val summary: String,
  val sampleBadge: String,
  val metricDeltaLabel: String,
)

@Immutable
data class DataLabOverviewContentUi(
  val nonagonVertices: List<NonagonVertexUi> = emptyList(),
  val pushPullRatioLabel: String? = null,
  val posteriorQuadsRatioLabel: String? = null,
  val heatmapLayer: HeatmapLayer = HeatmapLayer.CAPACITY_GROWTH,
  val heatmapMuscles: List<HeatmapMuscleUi> = emptyList(),
  val playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
  val contributionDays: List<ContributionDayUi> = emptyList(),
  val archivedRewindsCount: Int = 0,
  val savedCharts: List<SavedChartRowUi> = emptyList(),
  val pinnedChartIdsInOrder: List<String> = emptyList(),
  val insights: List<InsightCardUi> = emptyList(),
  val totalCommitsCount: Int = 0,
  val isEmptyHistory: Boolean = true,
)

@Immutable
data class DataLabOverviewUiState(
  val loadState: UiLoadState<DataLabOverviewContentUi> = UiLoadState.Loading,
  val emptyContent: DataLabOverviewContentUi? = null,
  val catchUpErrorMessage: String? = null,
  val actionErrorMessage: String? = null,
  val pendingDeleteChartId: String? = null,
  val pendingDeleteChartTitle: String? = null,
)

sealed interface DataLabOverviewUiEvent {
  data object OnForeground : DataLabOverviewUiEvent
  data object RetryCatchUp : DataLabOverviewUiEvent
  data object RetryObserve : DataLabOverviewUiEvent
  data object DismissActionError : DataLabOverviewUiEvent
  data object BackClicked : DataLabOverviewUiEvent
  data object WorkoutHistoryClicked : DataLabOverviewUiEvent
  data object ManageRecoveryClicked : DataLabOverviewUiEvent
  data object PastRewindsClicked : DataLabOverviewUiEvent
  data object NewCustomChartClicked : DataLabOverviewUiEvent
  data object CyclePlayerVisualMode : DataLabOverviewUiEvent

  data class HeatmapLayerSelected(val layer: HeatmapLayer) : DataLabOverviewUiEvent
  data class MuscleClicked(val muscleId: MajorMuscleGroup) : DataLabOverviewUiEvent
  data class ContributionDayClicked(val localDate: LocalDate) : DataLabOverviewUiEvent
  data class EditChartClicked(val chartId: String) : DataLabOverviewUiEvent
  data class ToggleChartPinned(val chartId: String, val pinned: Boolean) : DataLabOverviewUiEvent
  data class MovePinnedChart(val chartId: String, val delta: Int) : DataLabOverviewUiEvent
  data class RequestDeleteChart(val chartId: String, val title: String) : DataLabOverviewUiEvent
  data object ConfirmDeleteChart : DataLabOverviewUiEvent
  data object CancelDeleteChart : DataLabOverviewUiEvent
  data class DismissInsightClicked(val insightId: String) : DataLabOverviewUiEvent
}

sealed interface DataLabOverviewUiEffect {
  data class Navigate(val route: NavRoute) : DataLabOverviewUiEffect
  data object NavigateBack : DataLabOverviewUiEffect
}
