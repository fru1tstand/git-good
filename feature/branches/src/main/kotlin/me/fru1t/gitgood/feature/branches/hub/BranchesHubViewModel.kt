package me.fru1t.gitgood.feature.branches.hub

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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.ObserveBranchesHubUseCase
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class BranchesHubViewModel @Inject constructor(
  private val observeBranchesHubUseCase: ObserveBranchesHubUseCase,
  private val manageBranchCycleUseCase: ManageBranchCycleUseCase,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val _uiState = MutableStateFlow(BranchesHubUiState())
  val uiState: StateFlow<BranchesHubUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<BranchesHubUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<BranchesHubUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null

  init {
    observeHub()
  }

  fun onEvent(event: BranchesHubUiEvent) {
    when (event) {
      BranchesHubUiEvent.RetryLoad -> observeHub()

      BranchesHubUiEvent.DismissActionError -> {
        _uiState.update { it.copy(actionError = null) }
      }

      BranchesHubUiEvent.CreateBranchClicked -> {
        _effects.tryEmit(BranchesHubUiEffect.Navigate(NavRoute.ManualBranchBuilder()))
      }

      BranchesHubUiEvent.CreateTemplateClicked -> {
        _effects.tryEmit(BranchesHubUiEffect.Navigate(NavRoute.ManualTemplateBuilder()))
      }

      BranchesHubUiEvent.AiBranchArchitectClicked -> {
        _effects.tryEmit(BranchesHubUiEffect.Navigate(NavRoute.AiBranchArchitect))
      }

      BranchesHubUiEvent.SingleWorkoutPlannerClicked -> {
        _effects.tryEmit(BranchesHubUiEffect.Navigate(NavRoute.CompetingPlanner()))
      }

      is BranchesHubUiEvent.StartTemplateClicked -> {
        _effects.tryEmit(
          BranchesHubUiEffect.Navigate(NavRoute.TemplatePicker(preselectedTemplateId = event.templateId)),
        )
      }

      is BranchesHubUiEvent.EditTemplateClicked -> {
        _effects.tryEmit(
          BranchesHubUiEffect.Navigate(NavRoute.ManualTemplateBuilder(templateId = event.templateId)),
        )
      }

      is BranchesHubUiEvent.DuplicateTemplateClicked -> {
        runMutation { manageBranchCycleUseCase.duplicateTemplate(event.templateId) }
      }

      is BranchesHubUiEvent.RequestDeleteTemplate -> {
        _uiState.update {
          it.copy(
            pendingConfirmation = BranchesHubConfirmation.DeleteTemplate(
              templateId = event.templateId,
              templateName = event.templateName,
            ),
          )
        }
      }

      is BranchesHubUiEvent.SkipTemplateClicked -> {
        runMutation {
          manageBranchCycleUseCase.markTemplateSkipped(
            cycleId = event.cycleId,
            templateId = event.templateId,
          )
        }
      }

      BranchesHubUiEvent.SkipCurrentWorkoutClicked -> {
        val active = (_uiState.value.loadState as? UiLoadState.Success)?.data?.activeBranch ?: return
        val nextId = active.nextExpectedTemplateId ?: return
        runMutation {
          manageBranchCycleUseCase.markTemplateSkipped(
            cycleId = active.cycleId,
            templateId = nextId,
          )
        }
      }

      is BranchesHubUiEvent.RequestResetCycle -> {
        _uiState.update {
          it.copy(
            pendingConfirmation = BranchesHubConfirmation.ResetCycle(
              cycleId = event.cycleId,
              branchName = event.branchName,
            ),
          )
        }
      }

      BranchesHubUiEvent.DeactivateActiveBranchClicked -> {
        runMutation { manageBranchCycleUseCase.setActiveBranch(null) }
      }

      is BranchesHubUiEvent.ActivateBranchClicked -> {
        runMutation { manageBranchCycleUseCase.setActiveBranch(event.branchId) }
      }

      is BranchesHubUiEvent.EditBranchClicked -> {
        _effects.tryEmit(
          BranchesHubUiEffect.Navigate(NavRoute.ManualBranchBuilder(branchId = event.branchId)),
        )
      }

      is BranchesHubUiEvent.DuplicateBranchClicked -> {
        runMutation { manageBranchCycleUseCase.duplicateBranch(event.branchId) }
      }

      is BranchesHubUiEvent.RequestDeleteBranch -> {
        _uiState.update {
          it.copy(
            pendingConfirmation = BranchesHubConfirmation.DeleteBranch(
              branchId = event.branchId,
              branchName = event.branchName,
            ),
          )
        }
      }

      BranchesHubUiEvent.ConfirmPendingAction -> executePendingConfirmation()

      BranchesHubUiEvent.DismissConfirmation -> {
        _uiState.update { it.copy(pendingConfirmation = null) }
      }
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
                message = error.message ?: "Unable to load branches and templates.",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { hubState ->
          val nextLoadState = if (BranchesHubUiMapper.isEmpty(hubState)) {
            UiLoadState.Empty(
              message = "No branches or templates yet. Build a branch, create a workout template, or launch AI Branch Architect.",
            )
          } else {
            UiLoadState.Success(BranchesHubUiMapper.map(hubState))
          }
          _uiState.update { it.copy(loadState = nextLoadState) }
        }
    }
  }

  private fun executePendingConfirmation() {
    val confirmation = _uiState.value.pendingConfirmation ?: return
    _uiState.update { it.copy(pendingConfirmation = null) }
    when (confirmation) {
      is BranchesHubConfirmation.ResetCycle -> {
        runMutation { manageBranchCycleUseCase.resetCycle(confirmation.cycleId) }
      }

      is BranchesHubConfirmation.DeleteBranch -> {
        runMutation { manageBranchCycleUseCase.deleteBranch(confirmation.branchId) }
      }

      is BranchesHubConfirmation.DeleteTemplate -> {
        runMutation { manageBranchCycleUseCase.deleteTemplate(confirmation.templateId) }
      }
    }
  }

  private fun <T> runMutation(action: suspend () -> AppResult<T>) {
    if (_uiState.value.isSubmitting) return
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = action()) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false) }
        }

        is AppResult.Err -> {
          _uiState.update {
            it.copy(
              isSubmitting = false,
              actionError = BranchesHubUiMapper.formatError(result.error),
            )
          }
        }
      }
    }
  }
}
