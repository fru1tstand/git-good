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
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.defaultDirection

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
  private var initializedDeckMode: Boolean = false
  private var filters: PickerUiFilterState = PickerUiFilterState()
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

      is TemplatePickerUiEvent.DeckModeSelected -> {
        filters = filters.copy(selectedMode = event.mode)
        republishContent()
      }

      is TemplatePickerUiEvent.SearchQueryChanged -> {
        filters = filters.copy(searchQuery = event.query)
        republishContent()
      }

      is TemplatePickerUiEvent.FilterMuscleToggled -> {
        val nextMuscles = if (event.muscle == null) {
          emptySet()
        } else if (event.muscle in filters.selectedFilterMuscles) {
          filters.selectedFilterMuscles - event.muscle
        } else {
          filters.selectedFilterMuscles + event.muscle
        }
        filters = filters.copy(selectedFilterMuscles = nextMuscles)
        republishContent()
      }

      is TemplatePickerUiEvent.SortBySelected -> {
        val nextDirection = if (event.sortBy == filters.sortBy) {
          if (filters.sortDirection == WorkoutSortDirection.ASC) {
            WorkoutSortDirection.DESC
          } else {
            WorkoutSortDirection.ASC
          }
        } else {
          event.sortBy.defaultDirection()
        }
        filters = filters.copy(sortBy = event.sortBy, sortDirection = nextDirection)
        republishContent()
      }

      is TemplatePickerUiEvent.SetRangeSelected -> {
        filters = filters.copy(setRangeFilter = event.range)
        republishContent()
      }

      is TemplatePickerUiEvent.VibeMuscleToggled -> {
        val current = filters.selectedVibeMuscles
        val next = if (event.muscle in current) {
          current - event.muscle
        } else {
          current + event.muscle
        }
        filters = filters.copy(selectedVibeMuscles = next)
        republishContent()
      }

      TemplatePickerUiEvent.ClearVibeMuscles -> {
        filters = filters.copy(selectedVibeMuscles = emptyList())
        republishContent()
      }

      TemplatePickerUiEvent.StageMuscleSlotsClicked -> {
        val picked = filters.selectedVibeMuscles
        if (picked.isEmpty()) {
          startDraft(LaunchSource.BlankSlate)
        } else {
          startDraft(LaunchSource.FromMuscles(muscleIds = picked.flatMap { it.stageSlots }))
        }
      }

      is TemplatePickerUiEvent.TemplateSelected -> {
        val branchId = event.explicitBranchId
          ?: if (event.isBranchTemplate) latestPickerState?.activeBranchId else null
        startDraft(LaunchSource.FromTemplate(templateId = event.templateId, branchId = branchId))
      }

      TemplatePickerUiEvent.BlankSlateClicked -> {
        startDraft(LaunchSource.BlankSlate)
      }

      TemplatePickerUiEvent.PlanWithAiLocalClicked -> {
        _effects.tryEmit(
          TemplatePickerUiEffect.Navigate(
            NavRoute.CompetingPlanner(initialEffortSlider = defaultEffortSlider()),
          ),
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

      TemplatePickerUiEvent.CreateRotationClicked -> {
        _effects.tryEmit(
          TemplatePickerUiEffect.Navigate(NavRoute.ManualBranchBuilder()),
        )
      }

      is TemplatePickerUiEvent.EditRotationClicked -> {
        _effects.tryEmit(
          TemplatePickerUiEffect.Navigate(NavRoute.ManualBranchBuilder(branchId = event.branchId)),
        )
      }

      is TemplatePickerUiEvent.EditTemplateClicked -> {
        _effects.tryEmit(
          TemplatePickerUiEffect.Navigate(NavRoute.ManualTemplateBuilder(templateId = event.templateId)),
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
          if (!initializedDeckMode) {
            initializedDeckMode = true
            filters = filters.copy(selectedMode = TemplatePickerUiMapper.defaultInitialMode(pickerState))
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

    val effort = defaultEffortSlider()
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
      filters = filters,
      preselectedTemplateId = preselectedTemplateId,
      isLaunching = isLaunching,
      launchError = launchError,
    )
    if (TemplatePickerUiMapper.isEmptyTemplates(state)) {
      _uiState.value = TemplatePickerUiState(
        loadState = UiLoadState.Empty(
          message = "No templates yet — pick muscles, start Blank Slate, or create a rotation.",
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

  private fun defaultEffortSlider(): Int =
    EffortLevelSpec.clamp(latestPickerState?.defaultEffortSlider ?: EffortLevelSpec.DEFAULT)

  private fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Failed to start workout draft."
  }
}
