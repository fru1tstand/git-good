package me.fru1t.gitgood.feature.branches.planner

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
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
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class AiBranchArchitectViewModel @Inject constructor(
  private val planWorkoutUseCase: PlanWorkoutUseCase,
  private val manageBranchCycleUseCase: ManageBranchCycleUseCase,
  private val credentialStore: CredentialStore,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val _uiState = MutableStateFlow(AiBranchArchitectUiState())
  val uiState: StateFlow<AiBranchArchitectUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<AiBranchArchitectUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<AiBranchArchitectUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var generateJob: Job? = null
  private val holder = AiBranchArchitectStateHolder()

  init {
    observeAuthState()
  }

  fun onEvent(event: AiBranchArchitectUiEvent) {
    when (event) {
      AiBranchArchitectUiEvent.RetryLoad -> observeAuthState()
      AiBranchArchitectUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }

      AiBranchArchitectUiEvent.DecrementTemplateCount -> {
        holder.templateCount = AiBranchArchitectUiMapper.clampTemplateCount(holder.templateCount - 1)
        republishContent()
      }

      AiBranchArchitectUiEvent.IncrementTemplateCount -> {
        holder.templateCount = AiBranchArchitectUiMapper.clampTemplateCount(holder.templateCount + 1)
        republishContent()
      }

      is AiBranchArchitectUiEvent.SetTemplateCount -> {
        holder.templateCount = AiBranchArchitectUiMapper.clampTemplateCount(event.count)
        republishContent()
      }

      is AiBranchArchitectUiEvent.OutputModeChanged -> {
        holder.outputMode = event.mode
        republishContent()
      }

      is AiBranchArchitectUiEvent.CatalogScopeChanged -> {
        holder.catalogScope = event.scope
        republishContent()
      }

      is AiBranchArchitectUiEvent.ToggleFocusMuscle -> {
        holder.toggleFocusMuscle(event.muscle)
        republishContent()
      }

      is AiBranchArchitectUiEvent.SetMuscleFocusPriority -> {
        holder.setMusclePriority(event.muscle, event.priority)
        republishContent()
      }

      is AiBranchArchitectUiEvent.ToggleEquipmentFilter -> {
        holder.toggleEquipment(event.equipment)
        republishContent()
      }

      is AiBranchArchitectUiEvent.GoalPromptChanged -> {
        holder.goalPrompt = event.prompt
        republishContent()
      }

      is AiBranchArchitectUiEvent.RefinementPromptChanged -> {
        holder.refinementPrompt = event.prompt
        republishContent()
      }

      AiBranchArchitectUiEvent.GenerateProposal -> runGeneration(useRefinement = false)
      AiBranchArchitectUiEvent.RefineProposal -> runGeneration(useRefinement = true)
      AiBranchArchitectUiEvent.RetryGeneration ->
        runGeneration(useRefinement = holder.refinementPrompt.isNotBlank())

      AiBranchArchitectUiEvent.CancelGeneration -> {
        generateJob?.cancel()
        generateJob = null
        holder.cancelOrRestorePrior()
        republishContent()
      }

      AiBranchArchitectUiEvent.OpenInManualBuilder -> {
        val proposal = holder.latestProposal
        if (proposal != null) {
          val key = "ai_proposal_${proposal.branchName.hashCode()}"
          _effects.tryEmit(
            AiBranchArchitectUiEffect.OpenProposalInManualBuilder(
              proposal = proposal,
              route = NavRoute.ManualBranchBuilder(fromProposalKey = key),
            ),
          )
        } else {
          _effects.tryEmit(AiBranchArchitectUiEffect.Navigate(NavRoute.ManualBranchBuilder()))
        }
      }

      AiBranchArchitectUiEvent.OpenBlankManualBuilder ->
        _effects.tryEmit(AiBranchArchitectUiEffect.Navigate(NavRoute.ManualBranchBuilder()))

      AiBranchArchitectUiEvent.SaveAndActivateBranch -> saveAndActivateProposal()

      AiBranchArchitectUiEvent.DiscardProposal -> {
        holder.discard()
        republishContent()
      }

      AiBranchArchitectUiEvent.ConfigureGeminiClicked -> _effects.tryEmit(
        AiBranchArchitectUiEffect.Navigate(
          NavRoute.Settings(focusSection = SettingsSection.GEMINI_API_KEY),
        ),
      )

      AiBranchArchitectUiEvent.BackClicked ->
        _effects.tryEmit(AiBranchArchitectUiEffect.NavigateBack)
    }
  }

  private fun observeAuthState() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading, actionError = null) }
    observeJob = viewModelScope.launch(dispatchers.io) {
      credentialStore.isGeminiKeyConfigured()
        .catch { error ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = error.message ?: "Unable to check Gemini configuration.",
                retryLabel = "Retry",
              ),
            )
          }
        }.collect { configured ->
          holder.isGeminiConfigured = configured
          republishContent()
        }
    }
  }

  private fun runGeneration(useRefinement: Boolean) {
    generateJob?.cancel()
    holder.markLoading()
    republishContent()

    val prompt = holder.buildPrompt()
    val refinement = if (useRefinement) holder.refinementPrompt.trim().ifBlank { null } else null

    generateJob = viewModelScope.launch(dispatchers.io) {
      try {
        when (val result = planWorkoutUseCase.generateBranchGemini(prompt, refinement)) {
          is AppResult.Ok -> {
            holder.applyProposalSuccess(result.value)
            republishContent()
          }

          is AppResult.Err -> {
            holder.applyProposalError(result.error)
            republishContent()
          }
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      }
    }
  }

  private fun saveAndActivateProposal() {
    if (_uiState.value.isSubmitting) return
    val proposal = holder.latestProposal ?: return
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    viewModelScope.launch(dispatchers.io) {
      when (
        val result = manageBranchCycleUseCase.saveBranchProposalAtomic(
          proposal = proposal,
          setActive = true,
        )
      ) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false) }
          _effects.tryEmit(AiBranchArchitectUiEffect.BranchSavedAndActivated(result.value))
        }

        is AppResult.Err -> {
          _uiState.update {
            it.copy(
              isSubmitting = false,
              actionError = AiBranchArchitectUiMapper.formatActionError(result.error),
            )
          }
        }
      }
    }
  }

  private fun republishContent() {
    _uiState.update { it.copy(loadState = UiLoadState.Success(holder.toContent())) }
  }
}
