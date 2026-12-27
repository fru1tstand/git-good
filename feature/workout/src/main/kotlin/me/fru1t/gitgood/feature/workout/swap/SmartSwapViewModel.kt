package me.fru1t.gitgood.feature.workout.swap

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.ApplySwapUseCase
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.SwapFilters
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class SmartSwapViewModel @Inject constructor(
  private val applySwapUseCase: ApplySwapUseCase,
  private val draftStore: DraftStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val dispatchers: DispatcherProvider,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val navArgs: NavRoute.SmartSwap? =
    runCatching { savedStateHandle.toRoute<NavRoute.SmartSwap>() }.getOrNull()

  private val draftSetId: String =
    savedStateHandle.get<String>("draftSetId") ?: navArgs?.draftSetId ?: ""

  private val defaultSameFamilyOnly: Boolean =
    savedStateHandle.get<Boolean>("defaultSameFamilyOnly") ?: navArgs?.defaultSameFamilyOnly ?: false

  private val _uiState = MutableStateFlow(
    SmartSwapUiState(
      draftSetId = draftSetId,
      sameFamilyOnly = defaultSameFamilyOnly,
    ),
  )
  val uiState: StateFlow<SmartSwapUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<SmartSwapUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<SmartSwapUiEffect> = _effects.asSharedFlow()

  private var loadJob: Job? = null
  private var searchDebounceJob: Job? = null
  private var catalogCache: Map<String, ExerciseWithActiveVersion>? = null
  private var activeQuery: String = ""

  init {
    loadCandidates()
  }

  fun onEvent(event: SmartSwapUiEvent) {
    when (event) {
      SmartSwapUiEvent.RetryLoad -> loadCandidates()
      SmartSwapUiEvent.CloseClicked -> _effects.tryEmit(SmartSwapUiEffect.NavigateBack)
      SmartSwapUiEvent.DismissApplyError -> _uiState.update { it.copy(applyError = null) }
      is SmartSwapUiEvent.SearchQueryChanged -> onSearchQueryChanged(event.query)
      SmartSwapUiEvent.SameFamilyToggled -> toggleSameFamily()
      SmartSwapUiEvent.SameSubRegionToggled -> toggleSameSubRegion()
      is SmartSwapUiEvent.EquipmentFilterToggled -> toggleEquipment(event)
      SmartSwapUiEvent.ShowHiddenToggled -> toggleShowHidden()
      SmartSwapUiEvent.ClearFiltersClicked -> clearFilters()
      is SmartSwapUiEvent.CandidateSelected -> selectCandidate(event.exerciseId)
      is SmartSwapUiEvent.ScopeSelected -> _uiState.update { it.copy(selectedScope = event.scope) }
      SmartSwapUiEvent.ConfirmSwapClicked -> confirmSwap()
      SmartSwapUiEvent.BackToCandidatesClicked -> backToCandidates()
      SmartSwapUiEvent.CreateNewExerciseClicked -> navigateToNewExercise()
    }
  }

  private fun onSearchQueryChanged(query: String) {
    _uiState.update { it.copy(searchQuery = query) }
    searchDebounceJob?.cancel()
    searchDebounceJob = viewModelScope.launch(dispatchers.default) {
      delay(SEARCH_DEBOUNCE_MS)
      activeQuery = query
      loadCandidates()
    }
  }

  private fun toggleSameFamily() {
    _uiState.update { it.copy(sameFamilyOnly = !it.sameFamilyOnly) }
    loadCandidates()
  }

  private fun toggleSameSubRegion() {
    _uiState.update { it.copy(sameSubRegionOnly = !it.sameSubRegionOnly) }
    loadCandidates()
  }

  private fun toggleEquipment(event: SmartSwapUiEvent.EquipmentFilterToggled) {
    val next = if (_uiState.value.equipmentFilter == event.equipment) null else event.equipment
    _uiState.update { it.copy(equipmentFilter = next) }
    loadCandidates()
  }

  private fun toggleShowHidden() {
    _uiState.update { it.copy(showHidden = !it.showHidden) }
    loadCandidates()
  }

  private fun clearFilters() {
    searchDebounceJob?.cancel()
    activeQuery = ""
    _uiState.update {
      it.copy(
        searchQuery = "",
        sameFamilyOnly = false,
        sameSubRegionOnly = false,
        equipmentFilter = null,
      )
    }
    loadCandidates()
  }

  private fun selectCandidate(exerciseId: String) {
    val currentList = (_uiState.value.loadState as? UiLoadState.Success)?.data?.candidates ?: return
    val candidate = currentList.firstOrNull { it.exerciseId == exerciseId } ?: return
    _uiState.update {
      it.copy(
        step = SmartSwapStep.CONFIRMATION,
        selectedCandidate = candidate,
        selectedScope = null,
        applyError = null,
      )
    }
  }

  private fun backToCandidates() {
    _uiState.update {
      it.copy(
        step = SmartSwapStep.CANDIDATE_LIST,
        selectedCandidate = null,
        selectedScope = null,
        applyError = null,
      )
    }
  }

  private fun navigateToNewExercise() {
    val seed = _uiState.value.searchQuery.trim().takeIf { it.isNotEmpty() }
    _effects.tryEmit(
      SmartSwapUiEffect.Navigate(
        NavRoute.ExerciseEditor(seedName = seed, isMidWorkout = true),
      ),
    )
  }

  private fun loadCandidates() {
    loadJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    loadJob = viewModelScope.launch(dispatchers.io) {
      val catalogById = catalogCache ?: exerciseStore.getAllExercises()
        .associateBy { it.exercise.uuid }
        .also { catalogCache = it }
      val draftAgg = draftStore.getActiveDraft()
      val draftContext = SmartSwapUiMapper.resolveDraftContext(
        draftAgg = draftAgg,
        draftSetId = draftSetId,
        catalogById = catalogById,
      )
      val prefs = preferencesStore.getPreferences()

      val stateSnapshot = _uiState.value
      val filters = SwapFilters(
        query = activeQuery,
        sameFamilyOnly = stateSnapshot.sameFamilyOnly,
        sameSubRegionOnly = stateSnapshot.sameSubRegionOnly,
        equipmentFilter = stateSnapshot.equipmentFilter,
        showHidden = stateSnapshot.showHidden,
      )
      val hiddenCount = if (!stateSnapshot.showHidden) {
        val allRes = applySwapUseCase.getRankedCandidates(draftSetId, filters.copy(showHidden = true))
        (allRes as? AppResult.Ok)?.value?.count { it.isHidden } ?: 0
      } else {
        0
      }

      when (val result = applySwapUseCase.getRankedCandidates(draftSetId, filters)) {
        is AppResult.Ok -> {
          val mapped = SmartSwapUiMapper.mapCandidates(
            candidates = result.value,
            catalogById = catalogById,
            unitSystem = prefs.unitSystem,
          )
          val (sameFamily, muscleSections) = SmartSwapUiMapper.groupCandidates(mapped)
          val loadState = if (mapped.isEmpty()) {
            UiLoadState.Empty(
              message = "No matching swap candidates found. Clear filters or show hidden exercises.",
              actionLabel = if (stateSnapshot.hasActiveFilters) "Clear Filters" else "Show Hidden",
            )
          } else {
            UiLoadState.Success(
              SmartSwapCandidatesContent(
                candidates = mapped,
                sameFamilyCandidates = sameFamily,
                muscleSections = muscleSections,
                hiddenMatchCount = hiddenCount,
              ),
            )
          }
          _uiState.update {
            it.copy(
              sourceExerciseName = draftContext.sourceExerciseName,
              remainingUncompletedSetsCount = draftContext.remainingUncompletedSetsCount,
              inheritsSupersetGroup = draftContext.inheritsSupersetGroup,
              hiddenMatchCount = hiddenCount,
              loadState = loadState,
            )
          }
        }

        is AppResult.Err -> {
          _uiState.update {
            it.copy(
              sourceExerciseName = draftContext.sourceExerciseName,
              remainingUncompletedSetsCount = draftContext.remainingUncompletedSetsCount,
              inheritsSupersetGroup = draftContext.inheritsSupersetGroup,
              hiddenMatchCount = hiddenCount,
              loadState = UiLoadState.Error(
                message = SmartSwapUiMapper.formatError(result.error),
                retryLabel = "Retry",
              ),
            )
          }
        }
      }
    }
  }

  private fun confirmSwap() {
    val state = _uiState.value
    val candidate = state.selectedCandidate ?: return
    val scope = state.selectedScope ?: return
    if (state.isApplying) return

    _uiState.update { it.copy(isApplying = true, applyError = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = applySwapUseCase.applySwap(draftSetId, candidate.exerciseId, scope)) {
        is AppResult.Ok -> {
          _uiState.update { it.copy(isApplying = false) }
          _effects.tryEmit(SmartSwapUiEffect.SwapCompleted)
        }

        is AppResult.Err -> {
          _uiState.update {
            it.copy(
              isApplying = false,
              applyError = SmartSwapUiMapper.formatError(result.error),
            )
          }
        }
      }
    }
  }

  companion object {
    const val SEARCH_DEBOUNCE_MS = 100L
  }
}
