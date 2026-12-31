package me.fru1t.gitgood.feature.branches.builder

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
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.BranchWithTemplates
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.branches.WorkoutTemplateWithItems
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class BranchBuilderViewModel @Inject constructor(
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val manageBranchCycleUseCase: ManageBranchCycleUseCase,
  private val savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val branchId: String? =
    savedStateHandle.get<String>("branchId")
      ?: runCatching {
        savedStateHandle.toRoute<NavRoute.ManualBranchBuilder>().branchId
      }.getOrNull()

  private val _uiState = MutableStateFlow(
    BranchBuilderUiState(branchId = branchId, isEditMode = branchId != null),
  )
  val uiState: StateFlow<BranchBuilderUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<BranchBuilderUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<BranchBuilderUiEffect> = _effects.asSharedFlow()

  private var loadJob: Job? = null
  private var previewJob: Job? = null
  private var initializedFromBranch: Boolean = branchId == null
  private var templatesById: Map<String, WorkoutTemplateWithItems> = emptyMap()
  private var exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap()
  private var familiesById: Map<String, ExerciseFamily> = emptyMap()
  private var defaultRestSeconds: Int = XpEconomyConfig.Default.fallbackRestSeconds
  private var isEditingActiveBranch: Boolean = false

  private var currentName: String = ""
  private var orderedTemplateIds: List<String> = emptyList()
  private var initialName: String = ""
  private var initialTemplateIds: List<String> = emptyList()
  private var latestPreview: BalancePreview? = null
  private var isComputingPreview: Boolean = false
  private val pendingAutoAttachTemplateId = MutableStateFlow<String?>(null)

  init {
    observeSavedTemplateResult()
    loadAndObserve()
  }

  fun onEvent(event: BranchBuilderUiEvent) {
    when (event) {
      BranchBuilderUiEvent.RetryLoad -> loadAndObserve()
      BranchBuilderUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }
      is BranchBuilderUiEvent.NameChanged -> {
        currentName = event.name
        republishContent()
      }

      BranchBuilderUiEvent.OpenAttachTemplateDialog ->
        _uiState.update { it.copy(isAttachTemplateDialogOpen = true) }

      BranchBuilderUiEvent.DismissAttachTemplateDialog ->
        _uiState.update { it.copy(isAttachTemplateDialogOpen = false) }

      is BranchBuilderUiEvent.AttachTemplateSelected -> {
        _uiState.update { it.copy(isAttachTemplateDialogOpen = false) }
        val updated = BranchBuilderSequenceHelper.attachTemplate(orderedTemplateIds, event.templateId)
        if (updated != orderedTemplateIds) {
          orderedTemplateIds = updated
          republishAndComputePreview()
        }
      }

      BranchBuilderUiEvent.CreateNewTemplateClicked ->
        _effects.tryEmit(BranchBuilderUiEffect.Navigate(buildTemplateBuilderRoute()))

      is BranchBuilderUiEvent.EditTemplateClicked -> _effects.tryEmit(
        BranchBuilderUiEffect.Navigate(buildTemplateBuilderRoute(event.templateId)),
      )

      is BranchBuilderUiEvent.MoveTemplateUp -> {
        orderedTemplateIds = BranchBuilderSequenceHelper.moveTemplate(orderedTemplateIds, event.templateId, -1)
        republishContent()
      }

      is BranchBuilderUiEvent.MoveTemplateDown -> {
        orderedTemplateIds = BranchBuilderSequenceHelper.moveTemplate(orderedTemplateIds, event.templateId, 1)
        republishContent()
      }

      is BranchBuilderUiEvent.RemoveTemplate -> {
        orderedTemplateIds = orderedTemplateIds.filterNot { it == event.templateId }
        republishAndComputePreview()
      }

      is BranchBuilderUiEvent.SavedTemplateReturned -> {
        pendingAutoAttachTemplateId.value = event.templateId
      }

      is BranchBuilderUiEvent.SuggestionClicked -> handleSuggestionClick()
      is BranchBuilderUiEvent.SaveClicked -> saveBranch(setActive = event.setActive)
      BranchBuilderUiEvent.BackClicked -> handleBack()
      BranchBuilderUiEvent.ConfirmDiscard -> {
        _uiState.update { it.copy(showDiscardConfirmation = false) }
        _effects.tryEmit(BranchBuilderUiEffect.NavigateBack)
      }

      BranchBuilderUiEvent.DismissDiscard ->
        _uiState.update { it.copy(showDiscardConfirmation = false) }
    }
  }

  private fun observeSavedTemplateResult() {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle.getStateFlow<String?>(NavResultKeys.RESULT_SAVED_TEMPLATE_ID, null).collect { raw ->
        if (!raw.isNullOrBlank()) {
          savedStateHandle.remove<String>(NavResultKeys.RESULT_SAVED_TEMPLATE_ID)
          pendingAutoAttachTemplateId.value = raw
        }
      }
    }
  }

  private fun buildTemplateBuilderRoute(templateId: String? = null): NavRoute.ManualTemplateBuilder =
    NavRoute.ManualTemplateBuilder(
      templateId = templateId,
      branchId = branchId,
      contextTemplateIdsCsv = orderedTemplateIds.joinToString(",").takeIf { it.isNotEmpty() },
      fromRotationBuilder = true,
      contextRotationName = currentName.trim().takeIf { it.isNotEmpty() },
    )

  private fun loadAndObserve() {
    loadJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading, actionError = null) }
    loadJob = viewModelScope.launch(dispatchers.io) {
      combine(
        branchTemplateStore.observeBranches(),
        branchTemplateStore.observeStandaloneTemplates(),
        preferencesStore.observePreferences(),
        exerciseStore.observeFamilies(),
        pendingAutoAttachTemplateId,
      ) { branches, standalone, prefs, families, pendingId ->
        ObservedData(branches, standalone, prefs, families, pendingId)
      }.catch { error ->
        _uiState.update {
          it.copy(loadState = UiLoadState.Error(error.message ?: "Unable to load rotation builder.", "Retry"))
        }
      }.collect { (branches, standalone, prefs, families, pendingId) ->
        exercisesById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
        familiesById = families.associateBy { it.id }
        defaultRestSeconds = XpEconomyConfig.Default.fallbackRestSeconds
        isEditingActiveBranch = branchId != null && prefs.activeBranchId == branchId

        val map = LinkedHashMap<String, WorkoutTemplateWithItems>()
        branches.flatMap { it.templates }.forEach { map[it.template.id] = it }
        standalone.forEach { map[it.template.id] = it }
        templatesById = map

        if (!initializedFromBranch && branchId != null) {
          val existing = branches.firstOrNull { it.branch.id == branchId }
            ?: branchTemplateStore.getBranch(branchId)
          if (existing == null) {
            _uiState.update {
              it.copy(loadState = UiLoadState.Error("Rotation not found.", retryLabel = "Retry"))
            }
            return@collect
          }
          initializedFromBranch = true
          currentName = existing.branch.name
          orderedTemplateIds = existing.templates.map { it.template.id }
          initialName = currentName
          initialTemplateIds = orderedTemplateIds
        } else {
          orderedTemplateIds = orderedTemplateIds.filter { templatesById.containsKey(it) }
        }

        if (pendingId != null && templatesById.containsKey(pendingId)) {
          orderedTemplateIds = BranchBuilderSequenceHelper.attachTemplate(orderedTemplateIds, pendingId)
          pendingAutoAttachTemplateId.value = null
        }

        republishAndComputePreview()
      }
    }
  }

  private fun handleSuggestionClick() {
    if (orderedTemplateIds.size < BranchBuilderUiMapper.MAX_TEMPLATES) {
      _uiState.update { it.copy(isAttachTemplateDialogOpen = true) }
    } else {
      val firstId = orderedTemplateIds.firstOrNull() ?: return
      _effects.tryEmit(BranchBuilderUiEffect.Navigate(buildTemplateBuilderRoute(firstId)))
    }
  }

  private fun handleBack() {
    val hasChanges = (_uiState.value.loadState as? UiLoadState.Success)?.data?.hasUnsavedChanges == true
    if (hasChanges) _uiState.update { it.copy(showDiscardConfirmation = true) } else _effects.tryEmit(BranchBuilderUiEffect.NavigateBack)
  }

  private fun saveBranch(setActive: Boolean) {
    if (_uiState.value.isSubmitting) return
    val (draft, errorMsg) = BranchBuilderSequenceHelper.validateDraftOrError(branchId, currentName, orderedTemplateIds)
    if (draft == null) {
      _uiState.update { it.copy(actionError = errorMsg) }
      return
    }
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    republishContent()
    viewModelScope.launch(dispatchers.io) {
      when (val result = manageBranchCycleUseCase.saveBranch(draft, setActive = setActive)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false) }
          _effects.tryEmit(BranchBuilderUiEffect.BranchSaved(result.value, setActive = setActive))
        }
        is AppResult.Err -> {
          _uiState.update { it.copy(isSubmitting = false, actionError = BranchBuilderUiMapper.formatError(result.error)) }
          republishContent()
        }
      }
    }
  }

  private fun republishAndComputePreview() {
    isComputingPreview = true
    republishContent()
    previewJob?.cancel()
    val drafts = BranchBuilderUiMapper.toTemplateDrafts(orderedTemplateIds, templatesById)
    previewJob = viewModelScope.launch(dispatchers.default) {
      latestPreview = manageBranchCycleUseCase.computeBalancePreview(templates = drafts, focusOverrides = emptyMap())
      isComputingPreview = false
      republishContent()
    }
  }

  private fun republishContent() {
    val hasChanges = currentName != initialName || orderedTemplateIds != initialTemplateIds
    val content = BranchBuilderUiMapper.mapContent(
      name = currentName,
      orderedTemplateIds = orderedTemplateIds,
      templatesById = templatesById,
      exercisesById = exercisesById,
      familiesById = familiesById,
      defaultRestSeconds = defaultRestSeconds,
      isEditingActiveBranch = isEditingActiveBranch,
      balancePreview = latestPreview,
      isComputingPreview = isComputingPreview,
      hasUnsavedChanges = hasChanges,
      isSubmitting = _uiState.value.isSubmitting,
    )
    _uiState.update { it.copy(loadState = UiLoadState.Success(content)) }
  }

  private data class ObservedData(
    val branches: List<BranchWithTemplates>,
    val standalone: List<WorkoutTemplateWithItems>,
    val prefs: UserPreferences,
    val families: List<ExerciseFamily>,
    val pendingAutoAttachId: String?,
  )
}
