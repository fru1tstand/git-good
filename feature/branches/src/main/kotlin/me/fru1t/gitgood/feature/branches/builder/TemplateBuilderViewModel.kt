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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.branches.ManageBranchCycleUseCase
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SelectedMuscleSlotResult
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class TemplateBuilderViewModel @Inject constructor(
  private val branchTemplateStore: BranchTemplateStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val manageBranchCycleUseCase: ManageBranchCycleUseCase,
  private val savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val templateId: String? =
    savedStateHandle.get<String>("templateId")
      ?: runCatching {
        savedStateHandle.toRoute<NavRoute.ManualTemplateBuilder>().templateId
      }.getOrNull()

  private val _uiState = MutableStateFlow(
    TemplateBuilderUiState(templateId = templateId, isEditMode = templateId != null),
  )
  val uiState: StateFlow<TemplateBuilderUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<TemplateBuilderUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<TemplateBuilderUiEffect> = _effects.asSharedFlow()

  private var loadJob: Job? = null
  private var exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap()
  private var familiesById: Map<String, ExerciseFamily> = emptyMap()
  private var defaultRestSeconds: Int = 120
  private var currentName: String = ""
  private var currentItems: List<EditableTemplateItem> = emptyList()
  private var initialName: String = ""
  private var initialItems: List<EditableTemplateItem> = emptyList()
  private var nextLocalIdSeq: Int = 1
  private var nextSupersetSeq: Int = 1

  init {
    loadInitial()
    observeSelectedResults()
  }

  fun onEvent(event: TemplateBuilderUiEvent) {
    when (event) {
      TemplateBuilderUiEvent.RetryLoad -> loadInitial()
      TemplateBuilderUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }
      is TemplateBuilderUiEvent.NameChanged -> {
        currentName = event.name
        republishContent()
      }
      TemplateBuilderUiEvent.AddExerciseOrSlotClicked -> _effects.tryEmit(
        TemplateBuilderUiEffect.Navigate(NavRoute.ExerciseSelector(mode = ExerciseSelectorMode.TEMPLATE_BUILDER)),
      )
      is TemplateBuilderUiEvent.ExercisePicked -> appendExerciseItem(event.exerciseId)
      is TemplateBuilderUiEvent.MuscleSlotPicked -> appendMuscleSlotItem(event.slot)
      is TemplateBuilderUiEvent.FamilySlotPicked -> appendFamilySlotItem(event.familyId)
      is TemplateBuilderUiEvent.ItemCustomTitleChanged ->
        updateItem(event.localId) { it.copy(customSectionTitle = event.title) }
      is TemplateBuilderUiEvent.ItemSetCountChanged ->
        updateItem(event.localId) { TemplateBuilderItemMutator.adjustSetCount(it, event.delta) }
      is TemplateBuilderUiEvent.ItemWarmupCountChanged ->
        updateItem(event.localId) { TemplateBuilderItemMutator.adjustWarmupCount(it, event.delta) }
      is TemplateBuilderUiEvent.ItemSetWarmupToggled ->
        updateItem(event.localId) { TemplateBuilderItemMutator.toggleWarmupFlag(it, event.rowIndex) }
      is TemplateBuilderUiEvent.ItemReactiveMinChanged ->
        updateItem(event.localId) { it.copy(reactiveGoalMinText = event.text) }
      is TemplateBuilderUiEvent.ItemReactiveMaxChanged ->
        updateItem(event.localId) { it.copy(reactiveGoalMaxText = event.text) }
      is TemplateBuilderUiEvent.ItemTargetZoneChanged ->
        updateItem(event.localId) { it.copy(targetZone = event.zone) }
      is TemplateBuilderUiEvent.ItemRestPickerOpened -> openRestPicker(event.localId)
      is TemplateBuilderUiEvent.ItemRestOverrideConfirmed -> confirmRestOverride(event.seconds)
      is TemplateBuilderUiEvent.ItemRestOverrideCleared ->
        updateItem(event.localId) { it.copy(restSecondsOverride = null) }
      TemplateBuilderUiEvent.ItemRestPickerDismissed ->
        _uiState.update { it.copy(restPickerItemLocalId = null) }
      is TemplateBuilderUiEvent.ItemToggleSupersetWithNext -> mutateItems {
        TemplateBuilderItemMutator.toggleSupersetWithNext(it, event.localId) { "ss_${nextSupersetSeq++}" }
      }
      is TemplateBuilderUiEvent.ItemUngroupSuperset ->
        mutateItems { TemplateBuilderItemMutator.ungroupSuperset(it, event.localId) }
      is TemplateBuilderUiEvent.ItemMoveUp ->
        mutateItems { TemplateBuilderItemMutator.moveItem(it, event.localId, -1) }
      is TemplateBuilderUiEvent.ItemMoveDown ->
        mutateItems { TemplateBuilderItemMutator.moveItem(it, event.localId, 1) }
      is TemplateBuilderUiEvent.ItemRemoved ->
        mutateItems { TemplateBuilderItemMutator.removeItem(it, event.localId) }
      is TemplateBuilderUiEvent.MuscleSlotMuscleChanged ->
        updateItem(event.localId) { TemplateBuilderItemMutator.updateSlotMuscle(it, event.muscle) }
      TemplateBuilderUiEvent.SaveClicked -> saveTemplate()
      TemplateBuilderUiEvent.BackClicked -> handleBack()
      TemplateBuilderUiEvent.ConfirmDiscard -> {
        _uiState.update { it.copy(showDiscardConfirmation = false) }
        _effects.tryEmit(TemplateBuilderUiEffect.NavigateBack)
      }
      TemplateBuilderUiEvent.DismissDiscard ->
        _uiState.update { it.copy(showDiscardConfirmation = false) }
    }
  }

  private fun loadInitial() {
    loadJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading, actionError = null) }
    loadJob = viewModelScope.launch(dispatchers.io) {
      val result = runCatching {
        exercisesById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
        familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }
        defaultRestSeconds = preferencesStore.getPreferences().defaultRestSeconds
        templateId?.let { branchTemplateStore.getTemplate(it) }
      }
      val existing = result.getOrElse { error ->
        _uiState.update {
          it.copy(loadState = UiLoadState.Error(error.message ?: "Unable to load workout template.", "Retry"))
        }
        return@launch
      }
      if (templateId != null && existing == null) {
        _uiState.update { it.copy(loadState = UiLoadState.Error("Workout template not found.", "Retry")) }
        return@launch
      }
      currentName = existing?.template?.name.orEmpty()
      currentItems = existing?.items.orEmpty().map {
        TemplateBuilderUiMapper.fromStoredItem(it, "item_${nextLocalIdSeq++}", exercisesById, familiesById)
      }
      initialName = currentName
      initialItems = currentItems
      republishContent()
    }
  }

  private fun observeSelectedResults() {
    observeNavResult(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, ::appendExerciseItem)
    observeNavResult(NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT) { rawJson ->
      TemplateBuilderItemMutator.decodeMuscleSlot(rawJson)?.let(::appendMuscleSlotItem)
    }
    observeNavResult(NavResultKeys.RESULT_SELECTED_FAMILY_SLOT, ::appendFamilySlotItem)
  }

  private fun observeNavResult(key: String, onValue: (String) -> Unit) {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle.getStateFlow<String?>(key, null).collect { raw ->
        if (!raw.isNullOrBlank()) {
          savedStateHandle.remove<String>(key)
          onValue(raw)
        }
      }
    }
  }

  private fun appendExerciseItem(exerciseId: String) {
    val cached = exercisesById[exerciseId]
    if (cached != null) {
      addEditableItem(TemplateBuilderItemMutator.newExerciseItem("item_${nextLocalIdSeq++}", exerciseId, cached))
      return
    }
    viewModelScope.launch(dispatchers.io) {
      val fetched = exerciseStore.getExerciseWithVersions(exerciseId)?.let { d ->
        ExerciseWithActiveVersion(d.exercise, d.activeVersion, d.family).also {
          exercisesById = exercisesById + (exerciseId to it)
          familiesById = familiesById + (d.family.id to d.family)
        }
      }
      addEditableItem(TemplateBuilderItemMutator.newExerciseItem("item_${nextLocalIdSeq++}", exerciseId, fetched))
    }
  }

  private fun appendMuscleSlotItem(slot: SelectedMuscleSlotResult) {
    addEditableItem(TemplateBuilderItemMutator.newMuscleSlotItem("item_${nextLocalIdSeq++}", slot))
  }

  private fun appendFamilySlotItem(familyId: String) {
    val cached = familiesById[familyId]
    if (cached != null || familiesById.isNotEmpty()) {
      addEditableItem(TemplateBuilderItemMutator.newFamilySlotItem("item_${nextLocalIdSeq++}", familyId, cached))
      return
    }
    viewModelScope.launch(dispatchers.io) {
      familiesById = exerciseStore.observeFamilies().first().associateBy { it.id }
      addEditableItem(
        TemplateBuilderItemMutator.newFamilySlotItem("item_${nextLocalIdSeq++}", familyId, familiesById[familyId]),
      )
    }
  }

  private fun addEditableItem(item: EditableTemplateItem) {
    currentItems = currentItems + item
    republishContent()
  }

  private fun openRestPicker(localId: String) {
    val item = currentItems.firstOrNull { it.localId == localId } ?: return
    val exRest = item.exerciseId?.let { exercisesById[it]?.exercise?.defaultRestSeconds }
    val initial = item.restSecondsOverride ?: exRest ?: defaultRestSeconds
    _uiState.update { it.copy(restPickerItemLocalId = localId, restPickerInitialSeconds = initial) }
  }

  private fun confirmRestOverride(seconds: Int) {
    val targetId = _uiState.value.restPickerItemLocalId ?: return
    _uiState.update { it.copy(restPickerItemLocalId = null) }
    updateItem(targetId) { it.copy(restSecondsOverride = seconds) }
  }

  private fun handleBack() {
    val hasChanges = (_uiState.value.loadState as? UiLoadState.Success)?.data?.hasUnsavedChanges == true
    if (hasChanges) {
      _uiState.update { it.copy(showDiscardConfirmation = true) }
    } else {
      _effects.tryEmit(TemplateBuilderUiEffect.NavigateBack)
    }
  }

  private fun updateItem(localId: String, transform: (EditableTemplateItem) -> EditableTemplateItem) {
    currentItems = currentItems.map { if (it.localId == localId) transform(it) else it }
    republishContent()
  }

  private fun mutateItems(transform: (List<EditableTemplateItem>) -> List<EditableTemplateItem>) {
    currentItems = transform(currentItems)
    republishContent()
  }

  private fun saveTemplate() {
    if (_uiState.value.isSubmitting) return
    val draft = TemplateBuilderUiMapper.toDraft(
      templateId = templateId,
      name = currentName,
      items = currentItems,
      exercisesById = exercisesById,
      familiesById = familiesById,
    )
    if (draft == null) {
      val summary = (_uiState.value.loadState as? UiLoadState.Success)?.data?.validationErrorSummary
        ?: "Fix template validation errors before saving."
      _uiState.update { it.copy(actionError = summary) }
      return
    }
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    republishContent()
    viewModelScope.launch(dispatchers.io) {
      when (val result = manageBranchCycleUseCase.saveTemplate(draft)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false) }
          _effects.tryEmit(TemplateBuilderUiEffect.TemplateSaved(result.value))
        }

        is AppResult.Err -> {
          _uiState.update {
            it.copy(isSubmitting = false, actionError = TemplateBuilderUiMapper.formatError(result.error))
          }
          republishContent()
        }
      }
    }
  }

  private fun republishContent() {
    val hasChanges = currentName != initialName || currentItems != initialItems
    val content = TemplateBuilderUiMapper.mapContent(
      name = currentName,
      items = currentItems,
      exercisesById = exercisesById,
      familiesById = familiesById,
      defaultRestSeconds = defaultRestSeconds,
      hasUnsavedChanges = hasChanges,
      isSubmitting = _uiState.value.isSubmitting,
    )
    _uiState.update { it.copy(loadState = UiLoadState.Success(content)) }
  }
}
