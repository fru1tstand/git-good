package me.fru1t.gitgood.feature.datalab.charts

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.AnalyticsChartStore
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class CustomChartBuilderViewModel @Inject constructor(
  private val observeDataLabUseCase: ObserveDataLabUseCase,
  private val analyticsChartStore: AnalyticsChartStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val dispatchers: DispatcherProvider,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val navArgs: NavRoute.CustomChartBuilder? =
    runCatching { savedStateHandle.toRoute<NavRoute.CustomChartBuilder>() }.getOrNull()

  private val chartId: String? =
    savedStateHandle.get<String>("chartId") ?: navArgs?.chartId

  private val _uiState = MutableStateFlow(CustomChartBuilderUiState())
  val uiState: StateFlow<CustomChartBuilderUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<CustomChartBuilderUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<CustomChartBuilderUiEffect> = _effects.asSharedFlow()

  private var previewJob: Job? = null

  init {
    loadInitial()
  }

  fun onEvent(event: CustomChartBuilderUiEvent) {
    when (event) {
      CustomChartBuilderUiEvent.RetryLoad -> loadInitial()
      CustomChartBuilderUiEvent.DismissActionError -> {
        _uiState.update { it.copy(actionErrorMessage = null) }
      }
      CustomChartBuilderUiEvent.CancelClicked -> {
        _effects.tryEmit(CustomChartBuilderUiEffect.NavigateBack)
      }
      CustomChartBuilderUiEvent.RequestDeleteClicked -> {
        _uiState.update { it.copy(showDeleteConfirm = true) }
      }
      CustomChartBuilderUiEvent.DismissDeleteClicked -> {
        _uiState.update { it.copy(showDeleteConfirm = false) }
      }
      CustomChartBuilderUiEvent.ConfirmDeleteClicked -> deleteChart()
      CustomChartBuilderUiEvent.SaveClicked -> saveChart()

      is CustomChartBuilderUiEvent.TitleChanged -> updateDraft(recomputePreview = false) {
        it.copy(title = event.title)
      }

      is CustomChartBuilderUiEvent.AxisModeChanged -> updateDraft(recomputePreview = true) {
        val secondary = when (event.axisMode) {
          ChartAxisMode.SINGLE -> null
          ChartAxisMode.DUAL -> it.secondarySeries ?: ChartSeriesDraftUi(
            metric = ChartMetric.VOLUME,
            scopeType = ChartScopeType.ATHLETE,
          )
        }
        it.copy(axisMode = event.axisMode, secondarySeries = secondary)
      }

      is CustomChartBuilderUiEvent.MetricSelected -> updateSeries(event.slot) { series ->
        series.copy(metric = event.metric)
      }

      is CustomChartBuilderUiEvent.ScopeTypeSelected -> updateSeries(event.slot) { series ->
        val nextScopeId = when (event.scopeType) {
          ChartScopeType.ATHLETE -> null
          ChartScopeType.MUSCLE -> if (series.scopeType == ChartScopeType.MUSCLE) series.scopeId else null
          ChartScopeType.EXERCISE -> if (series.scopeType == ChartScopeType.EXERCISE) series.scopeId else null
        }
        series.copy(scopeType = event.scopeType, scopeId = nextScopeId)
      }

      is CustomChartBuilderUiEvent.ScopeIdSelected -> updateSeries(event.slot) { series ->
        series.copy(scopeId = event.scopeId)
      }

      is CustomChartBuilderUiEvent.PinnedTupleChanged -> updateSeries(event.slot) { series ->
        series.copy(pinnedTupleKey = event.tupleKey)
      }

      is CustomChartBuilderUiEvent.TimeframeSelected -> updateDraft(recomputePreview = true) {
        it.copy(timeframe = event.timeframe)
      }

      is CustomChartBuilderUiEvent.NormalizedToggled -> updateDraft(recomputePreview = true) {
        it.copy(useViewTimeNormalized = event.normalized)
      }

      is CustomChartBuilderUiEvent.PinToTodayToggled -> handlePinToggle(event.pinned)
    }
  }

  private fun loadInitial() {
    _uiState.update { it.copy(loadState = UiLoadState.Loading, actionErrorMessage = null) }
    viewModelScope.launch(dispatchers.main) {
      runCatching {
        withContext(dispatchers.io) {
          val exercises = exerciseStore.getAllExercises().map {
            ExerciseOptionUi(exerciseId = it.exercise.uuid, name = it.exercise.canonicalName)
          }
          val pinned = analyticsChartStore.observePinnedCharts().first()
          val prefs = preferencesStore.getPreferences()
          val existing: CustomChartConfig? = chartId?.let { analyticsChartStore.getChart(it) }
          if (chartId != null && existing == null) {
            return@withContext null
          }
          CustomChartBuilderValidator.buildInitialContent(
            existing = existing,
            pinnedCharts = pinned,
            unitSystem = prefs.unitSystem,
            exercises = exercises,
          )
        }
      }.onSuccess { content ->
        if (content == null) {
          _uiState.update {
            it.copy(loadState = UiLoadState.Error("Chart ($chartId) was not found.", retryLabel = "Retry"))
          }
        } else {
          _uiState.update { it.copy(loadState = UiLoadState.Success(content)) }
          schedulePreview(content)
        }
      }.onFailure { throwable ->
        _uiState.update {
          it.copy(
            loadState = UiLoadState.Error(
              message = throwable.message ?: "Unable to load chart builder.",
              retryLabel = "Retry",
            ),
          )
        }
      }
    }
  }

  private fun handlePinToggle(pinned: Boolean) {
    val current = currentContent() ?: return
    if (pinned && !current.canPinAnother) {
      val updated = CustomChartBuilderValidator.validateAndAnnotate(
        current.copy(pinnedToToday = false),
        requireTitle = current.title.isNotBlank(),
      ).copy(
        pinLimitError = "Maximum ${CustomChartBuilderContentUi.MAX_PINNED_CHARTS} charts can be pinned to Today Hub.",
      )
      _uiState.update { it.copy(loadState = UiLoadState.Success(updated)) }
      return
    }
    updateDraft(recomputePreview = false) {
      it.copy(pinnedToToday = pinned)
    }
  }

  private fun updateSeries(
    slot: SeriesSlot,
    transform: (ChartSeriesDraftUi) -> ChartSeriesDraftUi,
  ) {
    updateDraft(recomputePreview = true) { content ->
      when (slot) {
        SeriesSlot.PRIMARY -> content.copy(primarySeries = transform(content.primarySeries))
        SeriesSlot.SECONDARY -> {
          val sec = content.secondarySeries ?: ChartSeriesDraftUi(
            metric = ChartMetric.VOLUME,
            scopeType = ChartScopeType.ATHLETE,
          )
          content.copy(secondarySeries = transform(sec))
        }
      }
    }
  }

  private fun updateDraft(
    recomputePreview: Boolean,
    transform: (CustomChartBuilderContentUi) -> CustomChartBuilderContentUi,
  ) {
    val current = currentContent() ?: return
    val modified = transform(current)
    val validated = CustomChartBuilderValidator.validateAndAnnotate(modified, requireTitle = true)
    _uiState.update { it.copy(loadState = UiLoadState.Success(validated), actionErrorMessage = null) }
    if (recomputePreview) {
      schedulePreview(validated)
    }
  }

  private fun schedulePreview(content: CustomChartBuilderContentUi) {
    previewJob?.cancel()
    if (!CustomChartBuilderValidator.isPreviewStructurallyValid(content)) {
      val errorMsg = content.primarySeries.validationError
        ?: content.secondarySeries?.validationError
        ?: "Invalid series configuration."
      setPreview(ChartPreviewUi(isLoading = false, isEmpty = true, errorMessage = errorMsg))
      return
    }
    setPreview(content.preview.copy(isLoading = true, errorMessage = null))
    val config = CustomChartBuilderValidator.toConfig(content)
    previewJob = viewModelScope.launch(dispatchers.default) {
      delay(PREVIEW_DEBOUNCE_MS)
      val result = observeDataLabUseCase.previewCustomChart(config)
      val latestUnitSystem = currentContent()?.unitSystem ?: content.unitSystem
      val nextPreview = when (result) {
        is AppResult.Ok -> CustomChartBuilderValidator.formatPreview(result.value, latestUnitSystem)
        is AppResult.Err -> ChartPreviewUi(
          isLoading = false,
          isEmpty = true,
          errorMessage = CustomChartBuilderValidator.formatError(result.error),
        )
      }
      setPreview(nextPreview)
    }
  }

  private fun setPreview(preview: ChartPreviewUi) {
    val current = currentContent() ?: return
    _uiState.update { it.copy(loadState = UiLoadState.Success(current.copy(preview = preview))) }
  }

  private fun saveChart() {
    val current = currentContent() ?: return
    val validated = CustomChartBuilderValidator.validateAndAnnotate(current, requireTitle = true)
    _uiState.update { it.copy(loadState = UiLoadState.Success(validated)) }
    if (!validated.canSave) return

    val config = CustomChartBuilderValidator.toConfig(validated)
    _uiState.update { it.copy(isSaving = true, actionErrorMessage = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = observeDataLabUseCase.saveCustomChart(config)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSaving = false) }
          _effects.tryEmit(CustomChartBuilderUiEffect.NavigateBack)
        }
        is AppResult.Err -> {
          _uiState.update {
            it.copy(isSaving = false, actionErrorMessage = CustomChartBuilderValidator.formatError(result.error))
          }
        }
      }
    }
  }

  private fun deleteChart() {
    val id = chartId ?: return
    _uiState.update { it.copy(showDeleteConfirm = false, isSaving = true, actionErrorMessage = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = observeDataLabUseCase.deleteCustomChart(id)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSaving = false) }
          _effects.tryEmit(CustomChartBuilderUiEffect.NavigateBack)
        }
        is AppResult.Err -> {
          _uiState.update {
            it.copy(isSaving = false, actionErrorMessage = CustomChartBuilderValidator.formatError(result.error))
          }
        }
      }
    }
  }

  private fun currentContent(): CustomChartBuilderContentUi? =
    (_uiState.value.loadState as? UiLoadState.Success)?.data

  private companion object {
    const val PREVIEW_DEBOUNCE_MS = 150L
  }
}
