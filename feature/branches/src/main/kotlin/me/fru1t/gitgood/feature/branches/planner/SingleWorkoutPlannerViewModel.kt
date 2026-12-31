package me.fru1t.gitgood.feature.branches.planner

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.PlanWorkoutUseCase
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.contracts.settings.CredentialStore
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.LaunchSource
import me.fru1t.gitgood.core.contracts.workout.StartDraftUseCase
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class SingleWorkoutPlannerViewModel @Inject constructor(
  private val planWorkoutUseCase: PlanWorkoutUseCase,
  private val manageBranchCycleUseCase: ManageBranchCycleUseCase,
  private val startDraftUseCase: StartDraftUseCase,
  private val credentialStore: CredentialStore,
  private val preferencesStore: PreferencesStore,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val initialEffort: Int = EffortLevelSpec.clamp(
    savedStateHandle.get<Int>("initialEffortSlider")
      ?: runCatching {
        savedStateHandle.toRoute<NavRoute.CompetingPlanner>().initialEffortSlider
      }.getOrNull()
      ?: EffortLevelSpec.DEFAULT,
  )

  private val _uiState = MutableStateFlow(SingleWorkoutPlannerUiState())
  val uiState: StateFlow<SingleWorkoutPlannerUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<SingleWorkoutPlannerUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<SingleWorkoutPlannerUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var localJob: Job? = null
  private var geminiJob: Job? = null
  private val holder = SingleWorkoutPlannerStateHolder(initialEffort)

  init {
    observeAndGenerateInitial()
  }

  fun onEvent(event: SingleWorkoutPlannerUiEvent) {
    if (holder.applyConstraintOrDisplayEvent(event)) {
      republishContent()
      return
    }
    when (event) {
      SingleWorkoutPlannerUiEvent.RetryInitialLoad -> observeAndGenerateInitial()
      SingleWorkoutPlannerUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }
      SingleWorkoutPlannerUiEvent.DismissStatusMessage -> _uiState.update { it.copy(statusMessage = null) }

      SingleWorkoutPlannerUiEvent.GenerateBothPlans -> {
        runLocalGeneration(excludedIds = emptySet())
        runGeminiGeneration()
      }

      SingleWorkoutPlannerUiEvent.GenerateGeminiPlan,
      SingleWorkoutPlannerUiEvent.RetryGeminiGeneration -> runGeminiGeneration()

      SingleWorkoutPlannerUiEvent.CancelGeminiGeneration -> {
        geminiJob?.cancel()
        geminiJob = null
        holder.cancelGeminiOrRestorePrior()
        republishContent()
      }

      is SingleWorkoutPlannerUiEvent.RerollUnlocked -> when (event.source) {
        PlanSource.LOCAL -> runLocalGeneration(excludedIds = holder.currentUnlockedLocalIds())
        PlanSource.AI -> runGeminiGeneration()
      }

      is SingleWorkoutPlannerUiEvent.StartWorkoutNow -> startWorkoutFromPlan(event.source)
      is SingleWorkoutPlannerUiEvent.RequestSaveAsTemplate -> openSaveTemplateDialog(event.source)

      is SingleWorkoutPlannerUiEvent.SaveTemplateNameChanged -> {
        _uiState.update { current ->
          current.copy(
            saveTemplateDialog = current.saveTemplateDialog?.copy(templateName = event.name),
          )
        }
      }

      SingleWorkoutPlannerUiEvent.ConfirmSaveAsTemplate -> confirmSaveAsTemplate()
      SingleWorkoutPlannerUiEvent.DismissSaveAsTemplate ->
        _uiState.update { it.copy(saveTemplateDialog = null) }

      SingleWorkoutPlannerUiEvent.ConfigureGeminiClicked -> _effects.tryEmit(
        SingleWorkoutPlannerUiEffect.Navigate(
          NavRoute.Settings(focusSection = SettingsSection.GEMINI_API_KEY),
        ),
      )

      SingleWorkoutPlannerUiEvent.BackClicked ->
        _effects.tryEmit(SingleWorkoutPlannerUiEffect.NavigateBack)

      else -> Unit
    }
  }

  private fun observeAndGenerateInitial() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading, actionError = null) }
    observeJob = viewModelScope.launch(dispatchers.io) {
      combine(
        preferencesStore.observePreferences(),
        credentialStore.isGeminiKeyConfigured(),
      ) { prefs, configured ->
        prefs.unitSystem to configured
      }.catch { error ->
        _uiState.update {
          it.copy(
            loadState = UiLoadState.Error(
              message = error.message ?: "Unable to initialize planner.",
              retryLabel = "Retry",
            ),
          )
        }
      }.collect { (units, configured) ->
        val wasConfigured = holder.isGeminiConfigured
        holder.unitSystem = units
        holder.isGeminiConfigured = configured

        if (!holder.hasTriggeredInitialGemini) {
          holder.hasTriggeredInitialGemini = true
          runLocalGeneration(excludedIds = emptySet())
          if (configured) {
            runGeminiGeneration()
          } else {
            holder.applyGeminiError(AppError.AuthUnconfigured)
            republishContent()
          }
        } else {
          if (!wasConfigured && configured &&
            (holder.geminiPanelState as? GeminiPlanPanelState.Error)?.error == AppError.AuthUnconfigured
          ) {
            holder.geminiPanelState = GeminiPlanPanelState.Idle
          }
          republishContent()
        }
      }
    }
  }

  private fun runLocalGeneration(excludedIds: Set<String>) {
    localJob?.cancel()
    holder.isLocalLoading = true
    republishContent()
    val previousProposal = holder.latestLocalProposal
    val constraints = holder.buildConstraints(excludedIds)
    localJob = viewModelScope.launch(dispatchers.default) {
      val generated = planWorkoutUseCase.generateLocal(constraints)
      holder.applyLocalSuccess(previousProposal, generated, constraints.lockedExerciseIds)
      republishContent()
    }
  }

  private fun runGeminiGeneration() {
    geminiJob?.cancel()
    holder.geminiPanelState = GeminiPlanPanelState.Loading
    republishContent()
    val previousProposal = holder.latestGeminiProposal
    val constraints = holder.buildConstraints()
    val refinement = holder.refinementPrompt.trim().ifBlank { null }
    geminiJob = viewModelScope.launch(dispatchers.io) {
      try {
        when (val result = planWorkoutUseCase.generateGemini(constraints, refinement)) {
          is AppResult.Ok -> holder.applyGeminiSuccess(
            previousProposal = previousProposal,
            generated = result.value,
            lockedIds = constraints.lockedExerciseIds,
          )
          is AppResult.Err -> holder.applyGeminiError(result.error)
        }
        republishContent()
      } catch (cancelled: CancellationException) {
        throw cancelled
      }
    }
  }

  private fun startWorkoutFromPlan(source: PlanSource) {
    if (_uiState.value.isSubmitting) return
    val proposal = holder.proposalFor(source) ?: return
    val originType = if (source == PlanSource.LOCAL) OriginType.LOCAL_PLAN else OriginType.AI
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    viewModelScope.launch(dispatchers.io) {
      when (
        val result = startDraftUseCase.start(
          source = LaunchSource.FromPlan(planProposal = proposal, originType = originType),
          effortSlider = holder.effortSlider,
        )
      ) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false) }
          _effects.tryEmit(SingleWorkoutPlannerUiEffect.Navigate(NavRoute.ActiveWorkout))
        }
        is AppResult.Err -> _uiState.update {
          it.copy(
            isSubmitting = false,
            actionError = SingleWorkoutPlannerUiMapper.formatActionError(result.error),
          )
        }
      }
    }
  }

  private fun openSaveTemplateDialog(source: PlanSource) {
    val proposal = holder.proposalFor(source) ?: return
    if (proposal.exercises.isEmpty()) {
      _uiState.update { it.copy(actionError = "Cannot save an empty plan as a template.") }
      return
    }
    _uiState.update {
      it.copy(
        saveTemplateDialog = SavePlanAsTemplateDialogState(
          source = source,
          templateName = proposal.title,
        ),
      )
    }
  }

  private fun confirmSaveAsTemplate() {
    val dialog = _uiState.value.saveTemplateDialog ?: return
    if (_uiState.value.isSubmitting) return
    val proposal = holder.proposalFor(dialog.source) ?: return
    val draft = SingleWorkoutPlannerUiMapper.toTemplateDraft(dialog.templateName, proposal)
    _uiState.update { it.copy(isSubmitting = true, actionError = null, saveTemplateDialog = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = manageBranchCycleUseCase.saveTemplate(draft)) {
        is AppResult.Ok -> {
          _uiState.update {
            it.copy(isSubmitting = false, statusMessage = "Saved template '${draft.name}'.")
          }
          _effects.tryEmit(SingleWorkoutPlannerUiEffect.TemplateSaved(result.value))
        }
        is AppResult.Err -> _uiState.update {
          it.copy(
            isSubmitting = false,
            actionError = SingleWorkoutPlannerUiMapper.formatActionError(result.error),
          )
        }
      }
    }
  }

  private fun republishContent() {
    _uiState.update { it.copy(loadState = UiLoadState.Success(holder.toContent())) }
  }
}
