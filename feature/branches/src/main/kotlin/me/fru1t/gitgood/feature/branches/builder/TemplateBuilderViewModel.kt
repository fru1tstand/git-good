package me.fru1t.gitgood.feature.branches.builder

import androidx.lifecycle.SavedStateHandle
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.fru1t.gitgood.core.contracts.branches.BalancePreview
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
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.StationPreset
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

  private val routeArgs = TemplateBuilderRotationHelper.parseRouteArgs(savedStateHandle)
  private val templateId: String? = routeArgs.templateId

  private val _uiState = MutableStateFlow(
    TemplateBuilderUiState(
      templateId = templateId,
      isEditMode = templateId != null,
      isSettingsDrawerOpen = templateId == null,
      focusNameOnDrawerOpen = templateId == null,
    ),
  )
  val uiState: StateFlow<TemplateBuilderUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<TemplateBuilderUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<TemplateBuilderUiEffect> = _effects.asSharedFlow()

  private var loadJob: Job? = null
  private var previewJob: Job? = null
  private var exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap()
  private var familiesById: Map<String, ExerciseFamily> = emptyMap()
  private var stationPresetsById: Map<String, StationPreset> = emptyMap()
  private var stationLabelsFallback: Map<String, String> = emptyMap()
  private var defaultRestSeconds: Int = 120
  private var currentName: String = ""
  private var currentItems: List<EditableTemplateItem> = emptyList()
  private var initialName: String = ""
  private var initialItems: List<EditableTemplateItem> = emptyList()
  private var rotationContext: TemplateBuilderRotationHelper.RotationContext? = null
  private var latestWorkoutPreview: BalancePreview? = null
  private var latestRotationPreview: BalancePreview? = null
  private var isComputingPreview: Boolean = false
  private var pendingReplaceSlotLocalId: String? = null
  private var pendingStationItemLocalId: String? = null
  private var nextLocalIdSeq: Int = 1

  init {
    loadInitial()
    observeNavResult(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, ::handleExercisePicked)
    observeNavResult(NavResultKeys.RESULT_SELECTED_MUSCLE_SLOT) { rawJson ->
      pendingReplaceSlotLocalId = null
      TemplateBuilderItemMutator.decodeMuscleSlot(rawJson)?.let(::appendMuscleSlotItem)
    }
    observeNavResult(NavResultKeys.RESULT_SELECTED_FAMILY_SLOT) { familyId ->
      pendingReplaceSlotLocalId = null; appendFamilySlotItem(familyId)
    }
    observeNavResult(NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT) { rawJson ->
      val targetId = pendingStationItemLocalId ?: return@observeNavResult
      pendingStationItemLocalId = null; handleStationSnapshotPicked(targetId, rawJson)
    }
  }

  fun onEvent(event: TemplateBuilderUiEvent) {
    TemplateBuilderLoadHelper.applyItemMutation(event, currentItems, exercisesById)
      ?.let { (items, recompute) ->
        applyMutatedItems(items, recompute, closeSheet = event is TemplateBuilderUiEvent.MuscleSlotMuscleChanged)
        return
      }
    when (event) {
      TemplateBuilderUiEvent.RetryLoad -> loadInitial()
      TemplateBuilderUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }
      is TemplateBuilderUiEvent.NameChanged -> { currentName = event.name; republishContent() }
      TemplateBuilderUiEvent.OpenSettingsDrawer -> _uiState.update { it.copy(isSettingsDrawerOpen = true, focusNameOnDrawerOpen = false) }
      TemplateBuilderUiEvent.OpenSettingsDrawerFocusName -> _uiState.update { it.copy(isSettingsDrawerOpen = true, focusNameOnDrawerOpen = true) }
      TemplateBuilderUiEvent.CloseSettingsDrawer -> _uiState.update { it.copy(isSettingsDrawerOpen = false, focusNameOnDrawerOpen = false) }
      is TemplateBuilderUiEvent.SelectBalanceTab -> _uiState.update { it.copy(activeBalanceTab = event.tab) }
      is TemplateBuilderUiEvent.OpenItemConfigSheet -> _uiState.update { it.copy(editingItemLocalId = event.localId) }
      TemplateBuilderUiEvent.CloseItemConfigSheet -> _uiState.update { it.copy(editingItemLocalId = null) }
      TemplateBuilderUiEvent.AddExerciseOrSlotClicked -> openSelector(ExerciseSelectorMode.TEMPLATE_BUILDER, null)
      is TemplateBuilderUiEvent.QuickAddMuscleSlot -> appendMuscleSlotItem(SelectedMuscleSlotResult(event.muscle))
      is TemplateBuilderUiEvent.ReplaceMuscleSlotClicked -> {
        pendingReplaceSlotLocalId = event.localId
        openSelector(ExerciseSelectorMode.RETRO_LOGGER, currentItems.firstOrNull { it.localId == event.localId }?.slotMajorMuscle)
      }
      is TemplateBuilderUiEvent.ExercisePicked -> handleExercisePicked(event.exerciseId)
      is TemplateBuilderUiEvent.MuscleSlotPicked -> { pendingReplaceSlotLocalId = null; appendMuscleSlotItem(event.slot) }
      is TemplateBuilderUiEvent.FamilySlotPicked -> { pendingReplaceSlotLocalId = null; appendFamilySlotItem(event.familyId) }
      is TemplateBuilderUiEvent.ItemPickStationClicked -> {
        pendingStationItemLocalId = event.localId
        val item = currentItems.firstOrNull { it.localId == event.localId }
        val ex = item?.exerciseId?.let { exercisesById[it]?.exercise }
        _effects.tryEmit(
          TemplateBuilderUiEffect.Navigate(
            NavRoute.StationPresetSheet(
              mode = StationSheetMode.DEFAULT_PICK,
              exerciseId = item?.exerciseId,
              equipmentType = ex?.equipmentType,
              initialPresetId = item?.stationPresetOverrideId ?: ex?.defaultStationPresetId,
              exerciseName = ex?.canonicalName,
              loadMode = ex?.defaultLoadMode,
              implementCount = ex?.defaultImplementCount,
            ),
          ),
        )
      }
      is TemplateBuilderUiEvent.ItemStationSnapshotPicked -> { pendingStationItemLocalId = null; handleStationSnapshotPicked(event.localId, event.snapshotJson) }
      TemplateBuilderUiEvent.SaveClicked -> saveTemplate()
      TemplateBuilderUiEvent.BackClicked -> handleBack()
      TemplateBuilderUiEvent.ConfirmDiscard -> { _uiState.update { it.copy(showDiscardConfirmation = false) }; _effects.tryEmit(TemplateBuilderUiEffect.NavigateBack) }
      TemplateBuilderUiEvent.DismissDiscard -> _uiState.update { it.copy(showDiscardConfirmation = false) }
      else -> Unit
    }
  }

  private fun openSelector(mode: ExerciseSelectorMode, muscle: MajorMuscleGroup?) {
    if (mode == ExerciseSelectorMode.TEMPLATE_BUILDER) pendingReplaceSlotLocalId = null
    _effects.tryEmit(
      TemplateBuilderUiEffect.Navigate(
        NavRoute.ExerciseSelector(mode = mode, initialMuscleFilter = muscle, lockMuscleFilter = muscle != null),
      ),
    )
  }

  private fun loadInitial() {
    loadJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading, actionError = null) }
    loadJob = viewModelScope.launch(dispatchers.io) {
      val seed = runCatching {
        TemplateBuilderLoadHelper.loadSeed(routeArgs, branchTemplateStore, exerciseStore, preferencesStore)
      }.getOrElse { error ->
        _uiState.update { it.copy(loadState = UiLoadState.Error(error.message ?: "Unable to load workout.", "Retry")) }
        return@launch
      }
      if (templateId != null && seed.existing == null) {
        _uiState.update { it.copy(loadState = UiLoadState.Error("Workout not found.", "Retry")) }; return@launch
      }
      withContext(dispatchers.main) {
        exercisesById = seed.exercisesById; familiesById = seed.familiesById; stationPresetsById = seed.stationPresetsById
        defaultRestSeconds = seed.defaultRestSeconds; rotationContext = seed.rotationContext
        currentName = seed.existing?.template?.name.orEmpty()
        currentItems = seed.existing?.items.orEmpty().map {
          TemplateBuilderUiMapper.fromStoredItem(it, "item_${nextLocalIdSeq++}", exercisesById, familiesById)
        }
        initialName = currentName; initialItems = currentItems
        republishAndComputePreview()
      }
    }
  }

  private fun observeNavResult(key: String, onValue: (String) -> Unit) {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle.getStateFlow<String?>(key, null).collect { raw ->
        if (!raw.isNullOrBlank()) { savedStateHandle[key] = null; onValue(raw) }
      }
    }
  }

  private fun handleExercisePicked(exerciseId: String) {
    val replaceId = pendingReplaceSlotLocalId; pendingReplaceSlotLocalId = null
    exercisesById[exerciseId]?.let { cached -> applyExercisePicked(replaceId, exerciseId, cached); return }
    viewModelScope.launch(dispatchers.io) {
      val fetched = TemplateBuilderLoadHelper.fetchExerciseEntry(exerciseStore, exerciseId)
      withContext(dispatchers.main) {
        if (fetched != null) {
          exercisesById = exercisesById + (exerciseId to fetched.first)
          familiesById = familiesById + (fetched.second.id to fetched.second)
        }
        applyExercisePicked(replaceId, exerciseId, fetched?.first)
      }
    }
  }

  private fun applyExercisePicked(replaceSlotId: String?, exerciseId: String, exercise: ExerciseWithActiveVersion?) {
    val updated = if (replaceSlotId != null) {
      TemplateBuilderItemMutator.replaceSlotWithExercise(currentItems, replaceSlotId, exerciseId, exercise)
    } else {
      currentItems + TemplateBuilderItemMutator.newExerciseItem("item_${nextLocalIdSeq++}", exerciseId, exercise)
    }
    applyMutatedItems(updated, recomputeBalance = true)
  }

  private fun appendMuscleSlotItem(slot: SelectedMuscleSlotResult) =
    applyMutatedItems(currentItems + TemplateBuilderItemMutator.newMuscleSlotItem("item_${nextLocalIdSeq++}", slot), true)

  private fun appendFamilySlotItem(familyId: String) {
    if (familiesById.containsKey(familyId) || familiesById.isNotEmpty()) {
      applyMutatedItems(currentItems + TemplateBuilderItemMutator.newFamilySlotItem("item_${nextLocalIdSeq++}", familyId, familiesById[familyId]), true)
      return
    }
    viewModelScope.launch(dispatchers.io) {
      val fams = exerciseStore.observeFamilies().first().associateBy { it.id }
      withContext(dispatchers.main) {
        familiesById = fams
        applyMutatedItems(currentItems + TemplateBuilderItemMutator.newFamilySlotItem("item_${nextLocalIdSeq++}", familyId, fams[familyId]), true)
      }
    }
  }

  private fun handleBack() {
    val hasChanges = (_uiState.value.loadState as? UiLoadState.Success)?.data?.hasUnsavedChanges == true
    if (hasChanges) _uiState.update { it.copy(showDiscardConfirmation = true) } else _effects.tryEmit(TemplateBuilderUiEffect.NavigateBack)
  }

  private fun applyMutatedItems(updated: List<EditableTemplateItem>, recomputeBalance: Boolean, closeSheet: Boolean = false) {
    currentItems = updated
    val remaining = updated.map { it.localId }.toSet()
    _uiState.update { it.copy(editingItemLocalId = if (closeSheet) null else it.editingItemLocalId?.takeIf { id -> id in remaining }) }
    if (recomputeBalance) republishAndComputePreview() else republishContent()
  }

  private fun saveTemplate() {
    if (_uiState.value.isSubmitting) return
    if (currentName.isBlank() && currentItems.isNotEmpty()) {
      _uiState.update { it.copy(isSettingsDrawerOpen = true, focusNameOnDrawerOpen = true, actionError = null) }; return
    }
    val (draft, err) = TemplateBuilderLoadHelper.validateDraftOrError(
      templateId, currentName, currentItems, exercisesById, familiesById, _uiState.value.loadState,
    )
    if (draft == null) { _uiState.update { it.copy(actionError = err) }; return }
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    republishContent()
    viewModelScope.launch(dispatchers.io) {
      when (val result = TemplateBuilderLoadHelper.saveTemplateSafely(manageBranchCycleUseCase, draft)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false, isSettingsDrawerOpen = false, focusNameOnDrawerOpen = false) }
          _effects.tryEmit(TemplateBuilderUiEffect.TemplateSaved(result.value))
        }
        is AppResult.Err -> {
          _uiState.update { it.copy(isSubmitting = false, actionError = TemplateBuilderUiMapper.formatError(result.error)) }
          withContext(dispatchers.main) { republishContent() }
        }
      }
    }
  }

  private fun republishAndComputePreview() {
    isComputingPreview = true
    republishContent()
    previewJob?.cancel()
    val (itemsSnap, nameSnap, exSnap) = Triple(currentItems, currentName, exercisesById)
    val (famSnap, rotSnap) = familiesById to rotationContext
    previewJob = viewModelScope.launch(dispatchers.default) {
      val (workoutPreview, rotationPreview) = TemplateBuilderRotationHelper.computePreviews(
        templateId, nameSnap, itemsSnap, exSnap, famSnap, rotSnap, manageBranchCycleUseCase,
      )
      withContext(dispatchers.main) {
        latestWorkoutPreview = workoutPreview; latestRotationPreview = rotationPreview
        isComputingPreview = false; republishContent()
      }
    }
  }

  private fun handleStationSnapshotPicked(localId: String, rawJson: String) {
    val snapshot = TemplateBuilderLoadHelper.decodeStationSnapshot(rawJson) ?: return
    val presetId = snapshot.presetId
    if (presetId != null && !snapshot.presetName.isNullOrBlank()) {
      stationLabelsFallback = stationLabelsFallback + (presetId to snapshot.presetName!!)
    }
    applyMutatedItems(TemplateBuilderLoadHelper.applyStationSnapshot(currentItems, localId, snapshot), false)
    if (presetId != null && !stationPresetsById.containsKey(presetId) && snapshot.presetName.isNullOrBlank()) {
      viewModelScope.launch(dispatchers.io) {
        val refreshed = exerciseStore.observeStationPresets().first().associateBy { it.id }
        withContext(dispatchers.main) { stationPresetsById = refreshed; republishContent() }
      }
    }
  }

  private fun republishContent() {
    val content = TemplateBuilderLoadHelper.buildContent(
      currentName, currentItems, initialName, initialItems, exercisesById, familiesById,
      defaultRestSeconds, _uiState.value.isSubmitting, latestWorkoutPreview, latestRotationPreview,
      rotationContext, isComputingPreview, stationPresetsById, stationLabelsFallback,
    )
    _uiState.update { it.copy(loadState = UiLoadState.Success(content)) }
  }
}
