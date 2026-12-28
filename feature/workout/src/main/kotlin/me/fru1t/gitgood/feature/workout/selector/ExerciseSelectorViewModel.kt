package me.fru1t.gitgood.feature.workout.selector

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.RecoveryStore
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SelectedMuscleSlotResult
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.ui.UiLoadState

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ExerciseSelectorViewModel @Inject constructor(
  private val exerciseStore: ExerciseStore,
  private val mutateDraftUseCase: MutateDraftUseCase,
  private val recoveryStore: RecoveryStore,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val routeArgs = ExerciseSelectorUiMapper.parseRouteArgs(savedStateHandle)
  private val mode: ExerciseSelectorMode = routeArgs.mode
  private val lockedMuscle: MajorMuscleGroup? = routeArgs.lockedMuscle

  private val activeFilterFlow = MutableStateFlow(CatalogFilter(muscleId = routeArgs.initialMuscleFilter))

  private val _uiState = MutableStateFlow(
    ExerciseSelectorUiState(
      mode = mode,
      selectedMuscle = routeArgs.initialMuscleFilter,
      lockedMuscle = lockedMuscle,
      slotMajorMuscle = routeArgs.initialMuscleFilter ?: MajorMuscleGroup.CHEST,
      showMuscleSlotOption = mode == ExerciseSelectorMode.TEMPLATE_BUILDER,
    ),
  )
  val uiState: StateFlow<ExerciseSelectorUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<ExerciseSelectorUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<ExerciseSelectorUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var searchDebounceJob: Job? = null
  private var allFamilies: List<ExerciseFamily> = emptyList()

  init {
    observeCatalog()
    observeFamiliesForSlot()
    observeCreatedExerciseResult()
  }

  fun onEvent(event: ExerciseSelectorUiEvent) {
    when (event) {
      ExerciseSelectorUiEvent.RetryLoad -> observeCatalog()
      ExerciseSelectorUiEvent.CloseClicked -> _effects.tryEmit(ExerciseSelectorUiEffect.NavigateBack)
      ExerciseSelectorUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }
      is ExerciseSelectorUiEvent.SearchQueryChanged -> onSearchQueryChanged(event.query)
      is ExerciseSelectorUiEvent.MuscleFilterToggled -> toggleMuscleFilter(event.muscle)
      is ExerciseSelectorUiEvent.MovementVerbFilterToggled -> toggleVerbFilter(event.verb)
      is ExerciseSelectorUiEvent.EquipmentFilterToggled -> toggleEquipmentFilter(event.equipment)
      ExerciseSelectorUiEvent.ShowHiddenToggled -> toggleShowHidden()
      ExerciseSelectorUiEvent.ToggleFiltersExpanded -> {
        _uiState.update { it.copy(isFiltersExpanded = !it.isFiltersExpanded) }
      }
      ExerciseSelectorUiEvent.ClearFiltersClicked -> clearFilters()
      is ExerciseSelectorUiEvent.MuscleSectionToggled -> _uiState.update { s ->
        val next = if (event.muscle in s.collapsedMuscleGroups) s.collapsedMuscleGroups - event.muscle else s.collapsedMuscleGroups + event.muscle
        s.copy(collapsedMuscleGroups = next)
      }
      is ExerciseSelectorUiEvent.FamilyToggled -> _uiState.update { s ->
        val next = if (event.familyId in s.expandedFamilyIds) s.expandedFamilyIds - event.familyId else s.expandedFamilyIds + event.familyId
        s.copy(expandedFamilyIds = next)
      }
      is ExerciseSelectorUiEvent.FamilyHiddenRevealedToggled -> _uiState.update { s ->
        val next = if (event.familyId in s.revealedHiddenFamilyIds) s.revealedHiddenFamilyIds - event.familyId else s.revealedHiddenFamilyIds + event.familyId
        s.copy(revealedHiddenFamilyIds = next)
      }
      is ExerciseSelectorUiEvent.ExerciseClicked -> handleExerciseSelection(event.exerciseId)
      is ExerciseSelectorUiEvent.ToggleHiddenClicked -> viewModelScope.launch(dispatchers.io) {
        exerciseStore.bulkSetHidden(setOf(event.exerciseId), hidden = !event.currentlyHidden)
      }
      is ExerciseSelectorUiEvent.EditExerciseClicked -> _effects.tryEmit(
        ExerciseSelectorUiEffect.Navigate(
          NavRoute.ExerciseEditor(exerciseId = event.exerciseId, isMidWorkout = mode == ExerciseSelectorMode.ACTIVE_WORKOUT),
        ),
      )
      is ExerciseSelectorUiEvent.CreatedExerciseReturned -> handleExerciseSelection(event.exerciseId)
      ExerciseSelectorUiEvent.AddNewExerciseClicked -> navigateToNewEditor()
      ExerciseSelectorUiEvent.ToggleMuscleSlotPanel -> if (mode == ExerciseSelectorMode.TEMPLATE_BUILDER) {
        _uiState.update { it.copy(isMuscleSlotPanelExpanded = !it.isMuscleSlotPanelExpanded) }
      }
      is ExerciseSelectorUiEvent.SlotTabSelected -> _uiState.update { it.copy(activeSlotTab = event.tab) }
      is ExerciseSelectorUiEvent.SlotMajorMuscleSelected -> _uiState.update { state ->
        state.copy(
          slotMajorMuscle = event.muscle,
          slotSubRegion = state.slotSubRegion?.takeIf { it.parentGroup == event.muscle },
          availableFamiliesForSlot = allFamilies.filter { it.primaryMuscle == event.muscle },
        )
      }
      is ExerciseSelectorUiEvent.SlotSubRegionSelected -> _uiState.update { it.copy(slotSubRegion = event.subRegion) }
      is ExerciseSelectorUiEvent.SlotMovementVerbSelected -> _uiState.update { it.copy(slotMovementVerb = event.verb) }
      ExerciseSelectorUiEvent.ConfirmMuscleSlotClicked -> confirmMuscleSlot()
      is ExerciseSelectorUiEvent.ConfirmFamilySlotClicked -> confirmFamilySlot(event.familyId)
    }
  }

  private fun observeFamiliesForSlot() {
    if (mode != ExerciseSelectorMode.TEMPLATE_BUILDER) return
    viewModelScope.launch(dispatchers.io) {
      exerciseStore.observeFamilies().collect { families ->
        allFamilies = families
        _uiState.update { state ->
          state.copy(
            availableFamiliesForSlot = families.filter { it.primaryMuscle == state.slotMajorMuscle },
          )
        }
      }
    }
  }

  private fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    searchDebounceJob?.cancel()
    searchDebounceJob = viewModelScope.launch(dispatchers.default) {
      delay(SEARCH_DEBOUNCE_MS)
      activeFilterFlow.update { it.copy(query = query) }
    }
  }

  private fun toggleMuscleFilter(muscle: MajorMuscleGroup) {
    if (lockedMuscle != null) return
    val next = if (_uiState.value.selectedMuscle == muscle) null else muscle
    _uiState.update { state ->
      val nextSlotMuscle = if (!state.isMuscleSlotPanelExpanded && next != null) next else state.slotMajorMuscle
      state.copy(
        selectedMuscle = next,
        slotMajorMuscle = nextSlotMuscle,
        slotSubRegion = state.slotSubRegion?.takeIf { it.parentGroup == nextSlotMuscle },
        availableFamiliesForSlot = allFamilies.filter { it.primaryMuscle == nextSlotMuscle },
      )
    }
    activeFilterFlow.update { it.copy(muscleId = next) }
  }

  private fun toggleVerbFilter(verb: MovementVerb) {
    val next = if (_uiState.value.selectedVerb == verb) null else verb
    _uiState.update { it.copy(selectedVerb = next) }
    activeFilterFlow.update { it.copy(movementVerb = next) }
  }

  private fun toggleEquipmentFilter(equipment: EquipmentType) {
    val next = if (_uiState.value.selectedEquipment == equipment) null else equipment
    _uiState.update { it.copy(selectedEquipment = next) }
    activeFilterFlow.update { it.copy(equipmentType = next) }
  }

  private fun toggleShowHidden() {
    val next = !_uiState.value.showHidden
    _uiState.update { it.copy(showHidden = next) }
    activeFilterFlow.update { it.copy(showHidden = next) }
  }

  private fun clearFilters() {
    searchDebounceJob?.cancel()
    _uiState.update {
      it.copy(searchQuery = "", selectedMuscle = lockedMuscle, selectedVerb = null, selectedEquipment = null)
    }
    activeFilterFlow.update {
      it.copy(query = "", muscleId = lockedMuscle, movementVerb = null, equipmentType = null)
    }
  }

  private fun navigateToNewEditor() {
    val state = _uiState.value
    _effects.tryEmit(
      ExerciseSelectorUiEffect.Navigate(
        NavRoute.ExerciseEditor(
          exerciseId = null,
          seedName = state.searchQuery.trim().takeIf { it.isNotEmpty() },
          seedMuscleId = state.selectedMuscle,
          isMidWorkout = mode == ExerciseSelectorMode.ACTIVE_WORKOUT,
        ),
      ),
    )
  }

  private fun observeCatalog() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.io) {
      activeFilterFlow
        .flatMapLatest { filter ->
          val visibleFlow = exerciseStore.observeCatalog(filter)
          val allMatchesFlow = if (filter.showHidden) flowOf(emptyList()) else exerciseStore.observeCatalog(filter.copy(showHidden = true))
          combine(visibleFlow, allMatchesFlow, recoveryStore.observeAllWindows()) { visible, all, windows ->
            ExerciseSelectorUiMapper.buildCatalogLoadState(
              visibleItems = visible,
              allMatches = all,
              windows = windows,
              today = clockProvider.currentLocalDate(),
              query = filter.query,
              showHidden = filter.showHidden,
              selectedMuscle = filter.muscleId,
            )
          }
        }
        .catch { error ->
          _uiState.update {
            it.copy(loadState = UiLoadState.Error(error.message ?: "Unable to load exercise catalog.", retryLabel = "Retry"))
          }
        }
        .collect { (hiddenMatchCount, loadState) ->
          _uiState.update { it.copy(hiddenMatchCount = hiddenMatchCount, loadState = loadState) }
        }
    }
  }

  private fun observeCreatedExerciseResult() {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle
        .getStateFlow<String?>(NavResultKeys.RESULT_CREATED_EXERCISE_ID, null)
        .collect { createdId ->
          if (!createdId.isNullOrBlank()) {
            savedStateHandle.remove<String>(NavResultKeys.RESULT_CREATED_EXERCISE_ID)
            handleExerciseSelection(createdId)
          }
        }
    }
  }

  private fun handleExerciseSelection(exerciseId: String) {
    if (mode != ExerciseSelectorMode.ACTIVE_WORKOUT) {
      _effects.tryEmit(ExerciseSelectorUiEffect.ReturnSelectedExerciseId(exerciseId))
      return
    }
    if (_uiState.value.isSubmitting) return
    _uiState.update { it.copy(isSubmitting = true, actionError = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = mutateDraftUseCase.addExerciseSection(exerciseId)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isSubmitting = false) }
          _effects.tryEmit(ExerciseSelectorUiEffect.AddedToActiveWorkout(exerciseId, result.value))
        }
        is AppResult.Err -> {
          _uiState.update { it.copy(isSubmitting = false, actionError = ExerciseSelectorUiMapper.formatError(result.error)) }
        }
      }
    }
  }

  private fun confirmMuscleSlot() {
    if (mode != ExerciseSelectorMode.TEMPLATE_BUILDER) return
    val state = _uiState.value
    val slot = SelectedMuscleSlotResult(state.slotMajorMuscle, state.slotSubRegion, state.slotMovementVerb)
    val serialized = Json.encodeToString(SelectedMuscleSlotResult.serializer(), slot)
    _effects.tryEmit(ExerciseSelectorUiEffect.ReturnMuscleSlot(slot, serialized))
  }

  private fun confirmFamilySlot(familyId: String) {
    if (mode != ExerciseSelectorMode.TEMPLATE_BUILDER) return
    _effects.tryEmit(ExerciseSelectorUiEffect.ReturnFamilySlot(familyId))
  }

  companion object {
    const val SEARCH_DEBOUNCE_MS = 100L
  }
}
