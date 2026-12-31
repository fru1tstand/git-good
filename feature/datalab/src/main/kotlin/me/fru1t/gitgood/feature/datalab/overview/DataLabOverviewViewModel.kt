package me.fru1t.gitgood.feature.datalab.overview

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.datalab.RunLazyCatchUpUseCase
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class DataLabOverviewViewModel @Inject constructor(
  private val observeDataLabUseCase: ObserveDataLabUseCase,
  private val preferencesStore: PreferencesStore,
  private val runLazyCatchUpUseCase: RunLazyCatchUpUseCase,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val selectedLayerFlow = MutableStateFlow(HeatmapLayer.CAPACITY_GROWTH)

  private val _uiState = MutableStateFlow(DataLabOverviewUiState())
  val uiState: StateFlow<DataLabOverviewUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<DataLabOverviewUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<DataLabOverviewUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null

  init {
    triggerLazyCatchUp()
    startObservingOverview()
  }

  fun onEvent(event: DataLabOverviewUiEvent) {
    when (event) {
      DataLabOverviewUiEvent.OnForeground,
      DataLabOverviewUiEvent.RetryCatchUp,
      -> triggerLazyCatchUp()

      DataLabOverviewUiEvent.RetryObserve -> startObservingOverview()
      DataLabOverviewUiEvent.DismissActionError -> {
        _uiState.update { it.copy(actionErrorMessage = null) }
      }

      DataLabOverviewUiEvent.BackClicked -> _effects.tryEmit(DataLabOverviewUiEffect.NavigateBack)

      DataLabOverviewUiEvent.WorkoutHistoryClicked -> {
        emitNavigate(NavRoute.WorkoutHistory())
      }

      DataLabOverviewUiEvent.ManageRecoveryClicked -> {
        emitNavigate(NavRoute.RecoveryWindowManager())
      }

      DataLabOverviewUiEvent.PastRewindsClicked -> {
        emitNavigate(NavRoute.QuarterlyRewind())
      }

      DataLabOverviewUiEvent.NewCustomChartClicked -> {
        emitNavigate(NavRoute.CustomChartBuilder(chartId = null))
      }

      DataLabOverviewUiEvent.CyclePlayerVisualMode -> cyclePlayerVisualMode()

      is DataLabOverviewUiEvent.HeatmapLayerSelected -> {
        selectedLayerFlow.value = event.layer
      }

      is DataLabOverviewUiEvent.MuscleClicked -> {
        emitNavigate(NavRoute.MuscleDeepDive(muscleId = event.muscleId))
      }

      is DataLabOverviewUiEvent.ContributionDayClicked -> {
        emitNavigate(NavRoute.WorkoutHistory(filterLocalDate = event.localDate.toString()))
      }

      is DataLabOverviewUiEvent.EditChartClicked -> {
        emitNavigate(NavRoute.CustomChartBuilder(chartId = event.chartId))
      }

      is DataLabOverviewUiEvent.ToggleChartPinned -> {
        runAction { observeDataLabUseCase.setChartPinned(event.chartId, event.pinned) }
      }

      is DataLabOverviewUiEvent.MovePinnedChart -> movePinnedChart(event.chartId, event.delta)

      is DataLabOverviewUiEvent.RequestDeleteChart -> {
        _uiState.update {
          it.copy(
            pendingDeleteChartId = event.chartId,
            pendingDeleteChartTitle = event.title,
          )
        }
      }

      DataLabOverviewUiEvent.CancelDeleteChart -> {
        _uiState.update {
          it.copy(pendingDeleteChartId = null, pendingDeleteChartTitle = null)
        }
      }

      DataLabOverviewUiEvent.ConfirmDeleteChart -> confirmDeleteChart()

      is DataLabOverviewUiEvent.DismissInsightClicked -> {
        runAction { observeDataLabUseCase.dismissInsight(event.insightId) }
      }
    }
  }

  private fun triggerLazyCatchUp() {
    viewModelScope.launch(dispatchers.io) {
      when (val result = runLazyCatchUpUseCase.runIfNeeded()) {
        is AppResult.Ok -> _uiState.update { it.copy(catchUpErrorMessage = null) }
        is AppResult.Err -> _uiState.update { it.copy(catchUpErrorMessage = formatError(result.error)) }
      }
    }
  }

  private fun startObservingOverview() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.main) {
      combine(
        observeDataLabUseCase.observeOverview(),
        preferencesStore.observePreferences(),
        selectedLayerFlow,
      ) { overview, prefs, layer ->
        DataLabOverviewUiMapper.map(overview, layer, prefs.unitSystem)
      }
        .flowOn(dispatchers.default)
        .catch { throwable ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = throwable.message ?: "Unable to load Data Lab overview.",
                retryLabel = "Retry",
              ),
              emptyContent = null,
            )
          }
        }
        .collect { mapped ->
          if (mapped.isEmptyHistory) {
            _uiState.update {
              it.copy(
                loadState = UiLoadState.Empty(
                  message = "No workouts logged yet. Complete a workout to populate Data Lab analytics.",
                  actionLabel = "Workout History",
                ),
                emptyContent = mapped,
              )
            }
          } else {
            _uiState.update {
              it.copy(
                loadState = UiLoadState.Success(mapped),
                emptyContent = null,
              )
            }
          }
        }
    }
  }

  private fun cyclePlayerVisualMode() {
    viewModelScope.launch(dispatchers.io) {
      preferencesStore.updatePreferences { prefs ->
        val next = when (prefs.playerVisualMode) {
          PlayerVisualMode.MALE -> PlayerVisualMode.FEMALE
          PlayerVisualMode.FEMALE -> PlayerVisualMode.STICK
          PlayerVisualMode.STICK -> PlayerVisualMode.MALE
        }
        prefs.copy(playerVisualMode = next)
      }
    }
  }

  private fun movePinnedChart(chartId: String, delta: Int) {
    val content = currentContent() ?: return
    val currentIds = content.pinnedChartIdsInOrder.toMutableList()
    val index = currentIds.indexOf(chartId)
    val targetIndex = index + delta
    if (index < 0 || targetIndex !in currentIds.indices) return
    currentIds.removeAt(index)
    currentIds.add(targetIndex, chartId)
    runAction { observeDataLabUseCase.reorderPinnedCharts(currentIds) }
  }

  private fun confirmDeleteChart() {
    val chartId = _uiState.value.pendingDeleteChartId ?: return
    _uiState.update { it.copy(pendingDeleteChartId = null, pendingDeleteChartTitle = null) }
    runAction { observeDataLabUseCase.deleteCustomChart(chartId) }
  }

  private fun runAction(block: suspend () -> AppResult<Unit>) {
    viewModelScope.launch(dispatchers.io) {
      when (val result = block()) {
        is AppResult.Ok -> _uiState.update { it.copy(actionErrorMessage = null) }
        is AppResult.Err -> _uiState.update { it.copy(actionErrorMessage = formatError(result.error)) }
      }
    }
  }

  private fun currentContent(): DataLabOverviewContentUi? = when (val load = _uiState.value.loadState) {
    is UiLoadState.Success -> load.data
    is UiLoadState.Empty -> _uiState.value.emptyContent
    else -> null
  }

  private fun emitNavigate(route: NavRoute) {
    _effects.tryEmit(DataLabOverviewUiEffect.Navigate(route))
  }

  private fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} (${error.id}) was not found."
    is AppError.StorageCorrupt -> error.details
    else -> "Action failed. Please try again."
  }
}
