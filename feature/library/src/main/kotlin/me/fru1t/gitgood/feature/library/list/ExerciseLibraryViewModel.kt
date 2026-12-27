package me.fru1t.gitgood.feature.library.list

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
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.CatalogFilter
import me.fru1t.gitgood.core.contracts.library.ConsolidationAction
import me.fru1t.gitgood.core.contracts.library.ConsolidationSuggestion
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.ui.UiLoadState

/** ViewModel for View 28: Exercise Library (`Muscle -> ExerciseFamily -> Variant` discovery, bulk visibility, merge, delete). */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ExerciseLibraryViewModel @Inject constructor(
  private val exerciseStore: ExerciseStore,
  private val manageExerciseUseCase: ManageExerciseUseCase,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val activeFilterFlow = MutableStateFlow(CatalogFilter())
  private val _uiState = MutableStateFlow(ExerciseLibraryUiState())
  val uiState: StateFlow<ExerciseLibraryUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<ExerciseLibraryUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<ExerciseLibraryUiEffect> = _effects.asSharedFlow()

  private var latestAllRows: List<ExerciseLibraryRowUi> = emptyList()
  private var observeJob: Job? = null
  private var searchDebounceJob: Job? = null

  private val actions = ExerciseLibraryActionsHandler(
    exerciseStore = exerciseStore,
    manageExerciseUseCase = manageExerciseUseCase,
    dispatchers = dispatchers,
    scope = viewModelScope,
    uiState = _uiState,
    allRowsProvider = { latestAllRows },
    emitEffect = { _effects.tryEmit(it) },
  )

  init {
    observeLibrary()
  }

  fun onEvent(event: ExerciseLibraryUiEvent) {
    when (event) {
      ExerciseLibraryUiEvent.RetryLoad -> observeLibrary()
      ExerciseLibraryUiEvent.BackClicked -> _effects.tryEmit(ExerciseLibraryUiEffect.NavigateBack)
      ExerciseLibraryUiEvent.CreateExerciseClicked -> emitCreateExercise()
      ExerciseLibraryUiEvent.ManageStationPresetsClicked -> _effects.tryEmit(
        ExerciseLibraryUiEffect.Navigate(NavRoute.StationPresetSheet(mode = StationSheetMode.LIBRARY_MANAGE)),
      )

      is ExerciseLibraryUiEvent.SearchQueryChanged -> onSearchQueryChanged(event.query)
      is ExerciseLibraryUiEvent.MuscleFilterToggled -> toggleMuscle(event.muscle)
      is ExerciseLibraryUiEvent.VerbFilterToggled -> toggleVerb(event.verb)
      is ExerciseLibraryUiEvent.EquipmentFilterToggled -> toggleEquipment(event.equipment)
      is ExerciseLibraryUiEvent.FamilyFilterToggled -> toggleFamily(event.familyId)
      is ExerciseLibraryUiEvent.ToggleMuscleExpanded -> toggleMuscleExpanded(event.muscle)
      is ExerciseLibraryUiEvent.ToggleFamilyExpanded -> toggleFamilyExpanded(event.familyId)
      ExerciseLibraryUiEvent.ShowHiddenToggled -> toggleShowHidden()
      ExerciseLibraryUiEvent.ClearFiltersClicked -> clearFilters()

      ExerciseLibraryUiEvent.ToggleBulkMode -> _uiState.update {
        it.copy(isBulkMode = !it.isBulkMode, selectedExerciseIds = emptySet())
      }

      is ExerciseLibraryUiEvent.ToggleSelectExercise -> toggleSelectExercise(event.exerciseId)
      ExerciseLibraryUiEvent.BulkHideSelectedClicked -> actions.applyBulkHidden(hidden = true)
      ExerciseLibraryUiEvent.BulkUnhideSelectedClicked -> actions.applyBulkHidden(hidden = false)
      ExerciseLibraryUiEvent.ClearBulkSelectionClicked -> _uiState.update {
        it.copy(selectedExerciseIds = emptySet())
      }

      is ExerciseLibraryUiEvent.ConsolidationIgnoreClicked -> actions.applyConsolidation(
        ConsolidationAction.Ignore(event.exerciseId, event.suggestedCanonicalName),
        "Consolidation suggestion dismissed.",
      )

      is ExerciseLibraryUiEvent.ConsolidationRenameMineClicked -> actions.applyConsolidation(
        ConsolidationAction.RenameMine(event.exerciseId, event.newCanonicalName),
        "Renamed exercise to ${event.newCanonicalName}.",
      )

      is ExerciseLibraryUiEvent.ConsolidationBatchRenameFamilyClicked -> actions.batchRenameFamily(event.familyId)
      is ExerciseLibraryUiEvent.ExerciseRowClicked -> handleRowClick(event.exerciseId)
      is ExerciseLibraryUiEvent.ToggleExerciseHiddenClicked -> actions.toggleSingleHidden(
        event.exerciseId,
        event.currentlyHidden,
      )

      is ExerciseLibraryUiEvent.OpenMergeModal -> actions.openMergeModal(event.sourceExerciseId)
      is ExerciseLibraryUiEvent.MergeTargetQueryChanged -> actions.updateMergeTargetQuery(event.query)
      is ExerciseLibraryUiEvent.MergeTargetSelected -> actions.selectMergeTarget(event.targetExerciseId)
      ExerciseLibraryUiEvent.ConfirmMergeClicked -> actions.confirmMerge()
      ExerciseLibraryUiEvent.DismissMergeModal -> actions.dismissMergeModal()

      is ExerciseLibraryUiEvent.RequestDeleteExercise -> actions.openDeleteModal(event.exerciseId)
      is ExerciseLibraryUiEvent.DeleteBlockedHideClicked -> actions.hideFromDeleteBlock(event.exerciseId)
      is ExerciseLibraryUiEvent.DeleteBlockedMergeClicked -> {
        _uiState.update { it.copy(deleteModal = null) }
        actions.openMergeModal(event.exerciseId)
      }

      is ExerciseLibraryUiEvent.DeleteReplacementSelected -> _uiState.update { state ->
        val modal = state.deleteModal as? DeleteModalState.NeedsTemplateReplacement ?: return@update state
        state.copy(deleteModal = modal.copy(selectedReplacementId = event.replacementId, errorMessage = null))
      }

      ExerciseLibraryUiEvent.ConfirmDeleteClicked -> actions.confirmDelete()
      ExerciseLibraryUiEvent.DismissDeleteModal -> _uiState.update { it.copy(deleteModal = null) }
      ExerciseLibraryUiEvent.DismissActionError -> _uiState.update { it.copy(actionError = null) }
    }
  }

  private fun observeLibrary() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    observeJob = viewModelScope.launch(dispatchers.io) {
      val catalogFlow = activeFilterFlow.flatMapLatest { filter ->
        val visibleFlow = exerciseStore.observeCatalog(filter)
        val allMatchFlow = if (filter.showHidden) flowOf(emptyList())
        else exerciseStore.observeCatalog(filter.copy(showHidden = true))
        combine(visibleFlow, allMatchFlow, exerciseStore.observeFamilies()) { visible, allMatches, families ->
          ExerciseLibraryUiMapper.buildCatalogResult(visible, allMatches, families, filter)
        }
      }
      combine(
        catalogFlow,
        exerciseStore.observeCatalog(CatalogFilter(showHidden = true)),
        exerciseStore.observeFamilies(),
        exerciseStore.observeStationPresets(),
        manageExerciseUseCase.observeConsolidationSuggestions(),
      ) { buildResult, allCatalog, families, presets, suggestions ->
        val familiesById = families.associateBy { it.id }
        latestAllRows = allCatalog.map { ExerciseLibraryUiMapper.mapRow(it, familiesById[it.activeVersion.familyId]) }
        val totalHidden = allCatalog.count { it.exercise.isHidden }
        LibrarySnapshot(buildResult, totalHidden, families, presets.size, suggestions)
      }
        .catch { err ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = err.message ?: "Unable to load exercise library.",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { snap ->
          _uiState.update {
            it.copy(
              hiddenMatchCount = snap.buildResult.hiddenCount,
              totalHiddenCount = snap.totalHidden,
              loadState = snap.buildResult.loadState,
              muscleGroups = snap.buildResult.muscleGroups,
              families = snap.families,
              stationPresetsCount = snap.stationPresetsCount,
              consolidationSuggestions = snap.suggestions,
            )
          }
        }
    }
  }

  private fun emitCreateExercise() {
    val state = _uiState.value
    _effects.tryEmit(
      ExerciseLibraryUiEffect.Navigate(
        NavRoute.ExerciseEditor(
          exerciseId = null,
          seedName = state.searchQuery.trim().takeIf { it.isNotEmpty() },
          seedMuscleId = state.selectedMuscle,
          isMidWorkout = false,
        ),
      ),
    )
  }

  private fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    searchDebounceJob?.cancel()
    searchDebounceJob = viewModelScope.launch(dispatchers.default) {
      delay(SEARCH_DEBOUNCE_MS)
      activeFilterFlow.update { it.copy(query = query) }
    }
  }

  private fun toggleMuscle(muscle: MajorMuscleGroup) {
    val next = if (_uiState.value.selectedMuscle == muscle) null else muscle
    _uiState.update { it.copy(selectedMuscle = next) }
    activeFilterFlow.update { it.copy(muscleId = next) }
  }

  private fun toggleVerb(verb: MovementVerb) {
    val next = if (_uiState.value.selectedVerb == verb) null else verb
    _uiState.update { it.copy(selectedVerb = next) }
    activeFilterFlow.update { it.copy(movementVerb = next) }
  }

  private fun toggleEquipment(equipment: EquipmentType) {
    val next = if (_uiState.value.selectedEquipment == equipment) null else equipment
    _uiState.update { it.copy(selectedEquipment = next) }
    activeFilterFlow.update { it.copy(equipmentType = next) }
  }

  private fun toggleFamily(familyId: String) {
    val next = if (_uiState.value.selectedFamilyId == familyId) null else familyId
    _uiState.update { it.copy(selectedFamilyId = next) }
    activeFilterFlow.update { it.copy(familyId = next) }
  }

  private fun toggleMuscleExpanded(muscle: MajorMuscleGroup) {
    _uiState.update { state ->
      val next = if (muscle in state.expandedMuscles) state.expandedMuscles - muscle else state.expandedMuscles + muscle
      state.copy(expandedMuscles = next)
    }
  }

  private fun toggleFamilyExpanded(familyId: String) {
    _uiState.update { state ->
      val next = if (familyId in state.expandedFamilyIds) state.expandedFamilyIds - familyId else state.expandedFamilyIds + familyId
      state.copy(expandedFamilyIds = next)
    }
  }

  private fun toggleShowHidden() {
    val next = !_uiState.value.showHidden
    _uiState.update { it.copy(showHidden = next) }
    activeFilterFlow.update { it.copy(showHidden = next) }
  }

  private fun clearFilters() {
    searchDebounceJob?.cancel()
    _uiState.update {
      it.copy(searchQuery = "", selectedMuscle = null, selectedVerb = null, selectedEquipment = null, selectedFamilyId = null)
    }
    activeFilterFlow.update {
      it.copy(query = "", muscleId = null, movementVerb = null, equipmentType = null, familyId = null)
    }
  }

  private fun toggleSelectExercise(exerciseId: String) {
    _uiState.update { state ->
      val next = if (exerciseId in state.selectedExerciseIds) {
        state.selectedExerciseIds - exerciseId
      } else {
        state.selectedExerciseIds + exerciseId
      }
      state.copy(selectedExerciseIds = next)
    }
  }

  private fun handleRowClick(exerciseId: String) {
    if (_uiState.value.isBulkMode) {
      toggleSelectExercise(exerciseId)
    } else {
      _effects.tryEmit(
        ExerciseLibraryUiEffect.Navigate(NavRoute.ExerciseEditor(exerciseId = exerciseId, isMidWorkout = false)),
      )
    }
  }

  private data class LibrarySnapshot(
    val buildResult: ExerciseLibraryUiMapper.CatalogBuildResult,
    val totalHidden: Int,
    val families: List<ExerciseFamily>,
    val stationPresetsCount: Int,
    val suggestions: List<ConsolidationSuggestion>,
  )

  companion object {
    const val SEARCH_DEBOUNCE_MS = 100L
  }
}
