package me.fru1t.gitgood.feature.library.hub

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
import me.fru1t.gitgood.core.contracts.branches.BranchesHubState
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.WorkoutSortDirection
import me.fru1t.gitgood.core.ui.components.defaultDirection

/** ViewModel for the unified Library hub (`View 13`: Rotations, Workouts, and shell tab state). */
@HiltViewModel
class LibraryHubViewModel @Inject constructor(
  private val observeBranchesHubUseCase: ObserveBranchesHubUseCase,
  private val manageBranchCycleUseCase: ManageBranchCycleUseCase,
  private val startDraftUseCase: StartDraftUseCase,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val initialTab: LibraryTab =
    savedStateHandle.get<LibraryTab>("initialTab")
      ?: savedStateHandle.get<String>("initialTab")?.let { runCatching { LibraryTab.valueOf(it) }.getOrNull() }
      ?: runCatching { savedStateHandle.toRoute<NavRoute.Library>().initialTab }.getOrNull()
      ?: LibraryTab.ROTATIONS

  private val _uiState = MutableStateFlow(LibraryHubUiState(selectedTab = initialTab))
  val uiState: StateFlow<LibraryHubUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<LibraryHubUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<LibraryHubUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var latestHubState: BranchesHubState? = null
  private var filters: LibraryWorkoutsFilterState = LibraryWorkoutsFilterState()

  init {
    observeHub()
  }

  fun onEvent(event: LibraryHubUiEvent) {
    when (event) {
      LibraryHubUiEvent.RetryLoad -> observeHub()
      LibraryHubUiEvent.BackClicked -> _effects.tryEmit(LibraryHubUiEffect.NavigateBack)
      LibraryHubUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }
      is LibraryHubUiEvent.TabSelected -> _uiState.update { it.copy(selectedTab = event.tab) }

      LibraryHubUiEvent.CreateRotationClicked -> emitNavigate(NavRoute.ManualBranchBuilder())
      LibraryHubUiEvent.AiArchitectClicked -> emitNavigate(NavRoute.AiBranchArchitect)
      LibraryHubUiEvent.CreateWorkoutClicked -> emitNavigate(NavRoute.ManualTemplateBuilder())
      LibraryHubUiEvent.AiWorkoutPlannerClicked -> emitNavigate(NavRoute.CompetingPlanner())

      is LibraryHubUiEvent.EditRotationClicked ->
        emitNavigate(NavRoute.ManualBranchBuilder(branchId = event.branchId))

      is LibraryHubUiEvent.DuplicateRotationClicked ->
        runMutation { manageBranchCycleUseCase.duplicateBranch(event.branchId) }

      is LibraryHubUiEvent.RequestDeleteRotation -> _uiState.update {
        it.copy(pendingConfirmation = LibraryHubConfirmation.DeleteRotation(event.branchId, event.rotationName))
      }

      is LibraryHubUiEvent.ActivateRotationClicked -> handleActivateRotationClicked(event.branchId)

      LibraryHubUiEvent.DeactivateActiveRotationClicked -> handleDeactivateActiveRotationClicked()

      LibraryHubUiEvent.SkipCurrentWorkoutClicked -> skipCurrentExpectedWorkout()

      is LibraryHubUiEvent.SkipTemplateClicked ->
        runMutation { manageBranchCycleUseCase.markTemplateSkipped(event.cycleId, event.templateId) }

      is LibraryHubUiEvent.RequestResetCycle -> _uiState.update {
        it.copy(pendingConfirmation = LibraryHubConfirmation.ResetCycle(event.cycleId, event.rotationName))
      }

      is LibraryHubUiEvent.EditWorkoutClicked ->
        emitNavigate(NavRoute.ManualTemplateBuilder(templateId = event.templateId))

      is LibraryHubUiEvent.DuplicateWorkoutClicked ->
        runMutation { manageBranchCycleUseCase.duplicateTemplate(event.templateId) }

      is LibraryHubUiEvent.RequestDeleteWorkout -> _uiState.update {
        it.copy(pendingConfirmation = LibraryHubConfirmation.DeleteWorkout(event.templateId, event.workoutName))
      }

      is LibraryHubUiEvent.StartWorkoutDirect -> startWorkout(event.templateId, event.branchId)

      is LibraryHubUiEvent.RequestStartFromWorkoutsTab -> handleStartFromWorkoutsTab(event)

      LibraryHubUiEvent.LaunchPendingInRotation -> launchPending(inRotation = true)
      LibraryHubUiEvent.LaunchPendingStandalone -> launchPending(inRotation = false)
      LibraryHubUiEvent.DismissRotationLaunchChoice -> _uiState.update { it.copy(pendingRotationLaunch = null) }

      is LibraryHubUiEvent.SearchQueryChanged -> updateFilters { copy(searchQuery = event.query) }

      is LibraryHubUiEvent.FilterMuscleToggled -> updateFilters {
        val next = when {
          event.muscle == null -> emptySet()
          event.muscle in selectedFilterMuscles -> selectedFilterMuscles - event.muscle
          else -> selectedFilterMuscles + event.muscle
        }
        copy(selectedFilterMuscles = next)
      }

      is LibraryHubUiEvent.SortBySelected -> updateFilters {
        val nextDir = if (event.sortBy == sortBy) {
          if (sortDirection == WorkoutSortDirection.ASC) WorkoutSortDirection.DESC else WorkoutSortDirection.ASC
        } else {
          event.sortBy.defaultDirection()
        }
        copy(sortBy = event.sortBy, sortDirection = nextDir)
      }

      is LibraryHubUiEvent.SetRangeSelected -> updateFilters { copy(setRangeFilter = event.range) }

      LibraryHubUiEvent.ConfirmPendingAction -> executePendingConfirmation()
      LibraryHubUiEvent.DismissConfirmation -> _uiState.update { it.copy(pendingConfirmation = null) }
    }
  }

  private fun observeHub() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.io) {
      observeBranchesHubUseCase.observe()
        .catch { error ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = error.message ?: "Unable to load rotations and workouts.",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { hubState ->
          latestHubState = hubState
          _uiState.update {
            it.copy(loadState = UiLoadState.Success(LibraryHubUiMapper.map(hubState, filters)))
          }
        }
    }
  }

  private fun updateFilters(transform: LibraryWorkoutsFilterState.() -> LibraryWorkoutsFilterState) {
    filters = filters.transform()
    val hubState = latestHubState ?: return
    _uiState.update {
      it.copy(loadState = UiLoadState.Success(LibraryHubUiMapper.map(hubState, filters)))
    }
  }

  private fun handleStartFromWorkoutsTab(event: LibraryHubUiEvent.RequestStartFromWorkoutsTab) {
    val content = (_uiState.value.loadState as? UiLoadState.Success)?.data
    if (content?.hasActiveDraft == true || _uiState.value.isSubmitting) return
    if (event.card.branchId != null) {
      _uiState.update { it.copy(pendingRotationLaunch = event.card) }
    } else {
      startWorkout(event.card.templateId, branchId = null)
    }
  }

  private fun launchPending(inRotation: Boolean) {
    val card = _uiState.value.pendingRotationLaunch ?: return
    _uiState.update { it.copy(pendingRotationLaunch = null) }
    startWorkout(card.templateId, if (inRotation) card.branchId else null)
  }

  private fun startWorkout(templateId: String, branchId: String?) {
    val content = (_uiState.value.loadState as? UiLoadState.Success)?.data
    if (content?.hasActiveDraft == true || _uiState.value.isSubmitting) return
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = startDraftUseCase.start(LaunchSource.FromTemplate(templateId, branchId), EffortLevelSpec.DEFAULT)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false) }
          _effects.tryEmit(LibraryHubUiEffect.NavigateToActiveWorkout)
        }
        is AppResult.Err -> _uiState.update {
          it.copy(isSubmitting = false, actionError = LibraryHubUiMapper.formatError(result.error))
        }
      }
    }
  }

  private fun skipCurrentExpectedWorkout() {
    val active = (_uiState.value.loadState as? UiLoadState.Success)?.data?.activeRotation ?: return
    val nextId = active.nextExpectedTemplateId ?: return
    runMutation { manageBranchCycleUseCase.markTemplateSkipped(active.cycleId, nextId) }
  }

  private fun handleActivateRotationClicked(targetBranchId: String) {
    val content = (_uiState.value.loadState as? UiLoadState.Success)?.data
    val active = content?.activeRotation
    if (active != null && active.branchId != targetBranchId && active.completedCount >= 1) {
      val targetName = content.inactiveRotations
        .firstOrNull { it.branchId == targetBranchId }?.branchName
        ?: "selected rotation"
      _uiState.update {
        it.copy(
          pendingConfirmation = LibraryHubConfirmation.SwitchActiveRotation(
            targetBranchId = targetBranchId,
            targetBranchName = targetName,
            activeBranchName = active.branchName,
            completedCount = active.completedCount,
          ),
        )
      }
    } else {
      runMutation { manageBranchCycleUseCase.setActiveBranch(targetBranchId) }
    }
  }

  private fun handleDeactivateActiveRotationClicked() {
    val active = (_uiState.value.loadState as? UiLoadState.Success)?.data?.activeRotation
    if (active != null && active.completedCount >= 1) {
      _uiState.update {
        it.copy(
          pendingConfirmation = LibraryHubConfirmation.DeactivateActiveRotation(
            activeBranchName = active.branchName,
            completedCount = active.completedCount,
          ),
        )
      }
    } else {
      runMutation { manageBranchCycleUseCase.setActiveBranch(null) }
    }
  }

  private fun executePendingConfirmation() {
    val confirmation = _uiState.value.pendingConfirmation ?: return
    _uiState.update { it.copy(pendingConfirmation = null) }
    when (confirmation) {
      is LibraryHubConfirmation.ResetCycle ->
        runMutation { manageBranchCycleUseCase.resetCycle(confirmation.cycleId) }
      is LibraryHubConfirmation.SwitchActiveRotation ->
        runMutation { manageBranchCycleUseCase.setActiveBranch(confirmation.targetBranchId) }
      is LibraryHubConfirmation.DeactivateActiveRotation ->
        runMutation { manageBranchCycleUseCase.setActiveBranch(null) }
      is LibraryHubConfirmation.DeleteRotation ->
        runMutation { manageBranchCycleUseCase.deleteBranch(confirmation.branchId) }
      is LibraryHubConfirmation.DeleteWorkout ->
        runMutation { manageBranchCycleUseCase.deleteTemplate(confirmation.templateId) }
    }
  }

  private fun <T> runMutation(action: suspend () -> AppResult<T>) {
    if (_uiState.value.isSubmitting) return
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = action()) {
        is AppResult.Ok -> _uiState.update { it.copy(isSubmitting = false) }
        is AppResult.Err -> _uiState.update {
          it.copy(isSubmitting = false, actionError = LibraryHubUiMapper.formatError(result.error))
        }
      }
    }
  }

  private fun emitNavigate(route: NavRoute) {
    _effects.tryEmit(LibraryHubUiEffect.Navigate(route))
  }
}
