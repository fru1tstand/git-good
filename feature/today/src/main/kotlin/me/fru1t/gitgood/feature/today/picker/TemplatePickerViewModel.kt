package me.fru1t.gitgood.feature.today.picker

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.ObserveTemplatePickerUseCase
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.TemplatePickerState
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class TemplatePickerViewModel @Inject constructor(
  private val observeTemplatePickerUseCase: ObserveTemplatePickerUseCase,
  private val startDraftUseCase: StartDraftUseCase,
  private val savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val preselectedTemplateId: String? =
    savedStateHandle.get<String>("preselectedTemplateId")
      ?: runCatching {
        savedStateHandle.toRoute<NavRoute.TemplatePicker>().preselectedTemplateId
      }.getOrNull()

  private val _uiState = MutableStateFlow(TemplatePickerUiState())
  val uiState: StateFlow<TemplatePickerUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<TemplatePickerUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<TemplatePickerUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var latestPickerState: TemplatePickerState? = null
  private var currentEffortSlider: Int? = null
  private var isLaunching: Boolean = false
  private var launchError: String? = null

  init {
    observeTemplates()
    observePickedCommitResult()
  }

  fun onEvent(event: TemplatePickerUiEvent) {
    when (event) {
      TemplatePickerUiEvent.RetryLoad -> observeTemplates()

      TemplatePickerUiEvent.CloseClicked -> {
        _effects.tryEmit(TemplatePickerUiEffect.NavigateBack)
      }

      TemplatePickerUiEvent.DismissLaunchError -> {
        launchError = null
        republishContent()
      }

      is TemplatePickerUiEvent.EffortSliderChanged -> {
        currentEffortSlider = event.value.coerceIn(0, 10)
        republishContent()
      }

      is TemplatePickerUiEvent.TemplateSelected -> {
        val branchId = if (event.isBranchTemplate) latestPickerState?.activeBranchId else null
        startDraft(LaunchSource.FromTemplate(templateId = event.templateId, branchId = branchId))
      }

      TemplatePickerUiEvent.BlankSlateClicked -> {
        startDraft(LaunchSource.BlankSlate)
      }

      TemplatePickerUiEvent.PlanWithAiLocalClicked -> {
        val effort = effectiveEffortSlider()
        _effects.tryEmit(
          TemplatePickerUiEffect.Navigate(NavRoute.CompetingPlanner(initialEffortSlider = effort)),
        )
      }

      TemplatePickerUiEvent.CopyCommitClicked -> {
        _effects.tryEmit(
          TemplatePickerUiEffect.Navigate(NavRoute.WorkoutHistory(pickerMode = true)),
        )
      }

      is TemplatePickerUiEvent.CommitPicked -> {
        startDraft(LaunchSource.FromCopyCommit(commitId = event.commitId))
      }

      TemplatePickerUiEvent.CreateTemplateClicked -> {
        _effects.tryEmit(
          TemplatePickerUiEffect.Navigate(NavRoute.ManualTemplateBuilder()),
        )
      }
    }
  }

  private fun observeTemplates() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.io) {
      observeTemplatePickerUseCase.observe()
        .catch { error ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = error.message ?: "Unable to load workout templates.",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { pickerState ->
          latestPickerState = pickerState
          if (currentEffortSlider == null) {
            currentEffortSlider = pickerState.defaultEffortSlider.coerceIn(0, 10)
          }
          republishContent()
        }
    }
  }

  private fun observePickedCommitResult() {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle
        .getStateFlow<String?>(NavResultKeys.RESULT_PICKED_COMMIT_ID, null)
        .collect { commitId ->
          if (!commitId.isNullOrBlank()) {
            savedStateHandle.remove<String>(NavResultKeys.RESULT_PICKED_COMMIT_ID)
            startDraft(LaunchSource.FromCopyCommit(commitId = commitId))
          }
        }
    }
  }

  private fun startDraft(source: LaunchSource) {
    if (isLaunching) return
    isLaunching = true
    launchError = null
    republishContent()

    val effort = effectiveEffortSlider()
    viewModelScope.launch(dispatchers.io) {
      when (val result = startDraftUseCase.start(source = source, effortSlider = effort)) {
        is AppResult.Ok -> {
          isLaunching = false
          republishContent()
          _effects.tryEmit(TemplatePickerUiEffect.NavigateToActiveWorkout)
        }

        is AppResult.Err -> {
          isLaunching = false
          launchError = formatError(result.error)
          republishContent()
        }
      }
    }
  }

  private fun republishContent() {
    val state = latestPickerState ?: return
    val content = TemplatePickerUiMapper.map(
      state = state,
      effortSlider = effectiveEffortSlider(),
      preselectedTemplateId = preselectedTemplateId,
      isLaunching = isLaunching,
      launchError = launchError,
    )
    if (TemplatePickerUiMapper.isEmptyTemplates(state)) {
      _uiState.value = TemplatePickerUiState(
        loadState = UiLoadState.Empty(
          message = "No templates yet — start Blank Slate, plan a workout, or create a template.",
          actionLabel = "Blank Slate",
        ),
        emptyContent = content,
      )
    } else {
      _uiState.value = TemplatePickerUiState(
        loadState = UiLoadState.Success(content),
        emptyContent = null,
      )
    }
  }

  private fun effectiveEffortSlider(): Int =
    (currentEffortSlider ?: latestPickerState?.defaultEffortSlider ?: 5).coerceIn(0, 10)

  private fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Failed to start workout draft."
  }
}
