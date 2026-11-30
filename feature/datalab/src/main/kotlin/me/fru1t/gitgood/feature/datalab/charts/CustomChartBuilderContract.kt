package me.fru1t.gitgood.feature.datalab.charts

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class ExerciseOptionUi(
  val exerciseId: String,
  val name: String,
)

@Immutable
data class ChartSeriesDraftUi(
  val metric: ChartMetric = ChartMetric.CAPACITY,
  val scopeType: ChartScopeType = ChartScopeType.ATHLETE,
  val scopeId: String? = null,
  val pinnedTupleKey: String = "",
  val validationError: String? = null,
)

@Immutable
data class ChartPreviewUi(
  val isLoading: Boolean = false,
  val isEmpty: Boolean = true,
  val errorMessage: String? = null,
  val primaryPointsCount: Int = 0,
  val primarySummary: String? = null,
  val secondaryPointsCount: Int = 0,
  val secondarySummary: String? = null,
)

@Immutable
data class CustomChartBuilderContentUi(
  val chartId: String? = null,
  val isEditMode: Boolean = false,
  val title: String = "",
  val titleError: String? = null,
  val axisMode: ChartAxisMode = ChartAxisMode.SINGLE,
  val primarySeries: ChartSeriesDraftUi = ChartSeriesDraftUi(),
  val secondarySeries: ChartSeriesDraftUi? = null,
  val timeframe: ChartTimeframe = ChartTimeframe.DAYS_90,
  val useViewTimeNormalized: Boolean = false,
  val pinnedToToday: Boolean = false,
  val existingPinnedCount: Int = 0,
  val wasOriginallyPinned: Boolean = false,
  val pinLimitError: String? = null,
  val unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  val availableExercises: List<ExerciseOptionUi> = emptyList(),
  val preview: ChartPreviewUi = ChartPreviewUi(),
  val canSave: Boolean = false,
) {
  val canPinAnother: Boolean
    get() = wasOriginallyPinned || existingPinnedCount < MAX_PINNED_CHARTS

  companion object {
    const val MAX_PINNED_CHARTS = 5
    const val MAX_SERIES_PER_CHART = 2
  }
}

@Immutable
data class CustomChartBuilderUiState(
  val loadState: UiLoadState<CustomChartBuilderContentUi> = UiLoadState.Loading,
  val actionErrorMessage: String? = null,
  val isSaving: Boolean = false,
  val showDeleteConfirm: Boolean = false,
)

enum class SeriesSlot {
  PRIMARY,
  SECONDARY,
}

sealed interface CustomChartBuilderUiEvent {
  data object RetryLoad : CustomChartBuilderUiEvent
  data object DismissActionError : CustomChartBuilderUiEvent
  data object CancelClicked : CustomChartBuilderUiEvent
  data object SaveClicked : CustomChartBuilderUiEvent
  data object RequestDeleteClicked : CustomChartBuilderUiEvent
  data object ConfirmDeleteClicked : CustomChartBuilderUiEvent
  data object DismissDeleteClicked : CustomChartBuilderUiEvent

  data class TitleChanged(val title: String) : CustomChartBuilderUiEvent
  data class AxisModeChanged(val axisMode: ChartAxisMode) : CustomChartBuilderUiEvent
  data class MetricSelected(val slot: SeriesSlot, val metric: ChartMetric) : CustomChartBuilderUiEvent
  data class ScopeTypeSelected(val slot: SeriesSlot, val scopeType: ChartScopeType) : CustomChartBuilderUiEvent
  data class ScopeIdSelected(val slot: SeriesSlot, val scopeId: String?) : CustomChartBuilderUiEvent
  data class PinnedTupleChanged(val slot: SeriesSlot, val tupleKey: String) : CustomChartBuilderUiEvent
  data class TimeframeSelected(val timeframe: ChartTimeframe) : CustomChartBuilderUiEvent
  data class NormalizedToggled(val normalized: Boolean) : CustomChartBuilderUiEvent
  data class PinToTodayToggled(val pinned: Boolean) : CustomChartBuilderUiEvent
}

sealed interface CustomChartBuilderUiEffect {
  data object NavigateBack : CustomChartBuilderUiEffect
}
