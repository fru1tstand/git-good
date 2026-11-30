package me.fru1t.gitgood.feature.workout.scrim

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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.CompleteSetUseCase
import me.fru1t.gitgood.core.contracts.workout.ExerciseScrimContext
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.ObserveExerciseScrimUseCase
import me.fru1t.gitgood.core.contracts.workout.TimerServiceController
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class ExerciseScrimViewModel @Inject constructor(
  private val observeExerciseScrimUseCase: ObserveExerciseScrimUseCase,
  private val mutateDraftUseCase: MutateDraftUseCase,
  completeSetUseCase: CompleteSetUseCase,
  exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  timerServiceController: TimerServiceController,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val _uiState = MutableStateFlow(ExerciseScrimUiState())
  val uiState: StateFlow<ExerciseScrimUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<ExerciseScrimUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<ExerciseScrimUiEffect> = _effects.asSharedFlow()

  private var activeDraftExerciseId: String? = savedStateHandle.get<String>("draftExerciseId")
  private var requestedTupleKey: String? = null
  private var latestContext: ExerciseScrimContext? = null
  private var latestGhostPreview: GhostOverloadPreview? = null
  private var observeJob: Job? = null

  private val setActions = ScrimSetActionsHandler(
    mutateDraftUseCase = mutateDraftUseCase,
    completeSetUseCase = completeSetUseCase,
    timerServiceController = timerServiceController,
    dispatchers = dispatchers,
    scope = viewModelScope,
    currentContent = ::currentSuccess,
    updateContent = ::updateSuccess,
  )

  private val builderActions = ScrimBuilderActionsHandler(
    observeExerciseScrimUseCase = observeExerciseScrimUseCase,
    mutateDraftUseCase = mutateDraftUseCase,
    exerciseStore = exerciseStore,
    dispatchers = dispatchers,
    scope = viewModelScope,
    latestContext = { latestContext },
    currentContent = ::currentSuccess,
    updateContent = ::updateSuccess,
    emitEffect = { _effects.tryEmit(it) },
    onGhostPreviewUpdated = { latestGhostPreview = it },
  )

  init {
    activeDraftExerciseId?.let { startObserving(it, requestedTupleKey) }
  }

  fun onEvent(event: ExerciseScrimUiEvent) {
    when (event) {
      is ExerciseScrimUiEvent.LoadExercise -> {
        if (activeDraftExerciseId != event.draftExerciseId || observeJob == null) {
          activeDraftExerciseId = event.draftExerciseId
          requestedTupleKey = null
          latestGhostPreview = null
          builderActions.cancelGhost()
          startObserving(event.draftExerciseId, null)
        }
      }

      ExerciseScrimUiEvent.RetryLoad -> activeDraftExerciseId?.let { startObserving(it, requestedTupleKey) }
      ExerciseScrimUiEvent.DismissScrimClicked -> _effects.tryEmit(ExerciseScrimUiEffect.Dismissed)
      ExerciseScrimUiEvent.OpenRestPicker -> updateSuccess { it.copy(showRestPicker = true) }
      ExerciseScrimUiEvent.DismissRestPicker -> updateSuccess { it.copy(showRestPicker = false) }
      is ExerciseScrimUiEvent.ConfirmDraftRestOverride -> builderActions.confirmDraftRestOverride(event.restSeconds)
      ExerciseScrimUiEvent.OpenStationSheet -> currentSuccess()?.draftExerciseId?.let {
        _effects.tryEmit(ExerciseScrimUiEffect.OpenStationPresetSheet(StationSheetMode.DRAFT_APPLY, it))
      }

      is ExerciseScrimUiEvent.SetupNotesChanged -> updateSuccess {
        it.copy(setupNotesInput = event.text, setupNotesStatus = null)
      }

      ExerciseScrimUiEvent.SaveSetupNotes -> builderActions.saveSetupNotes()
      ExerciseScrimUiEvent.ToggleCutShort -> currentSuccess()?.let { content ->
        builderActions.runMutation {
          mutateDraftUseCase.setExerciseCutShort(content.draftExerciseId, !content.isCutShort)
        }
      }

      ExerciseScrimUiEvent.OpenEditExercise -> currentSuccess()?.exerciseId?.let {
        _effects.tryEmit(ExerciseScrimUiEffect.OpenExerciseEditor(it, isMidWorkout = true))
      }

      ExerciseScrimUiEvent.OpenQuickBodyweight -> {
        _effects.tryEmit(ExerciseScrimUiEffect.OpenBodyweightModal(BodyweightCallerContext.ACTIVE_WORKOUT))
      }

      is ExerciseScrimUiEvent.ToggleSetComplete -> setActions.toggleSetComplete(event.setId)
      is ExerciseScrimUiEvent.OpenEditSetMetrics -> setActions.openEditSetDialog(event.setId)
      is ExerciseScrimUiEvent.EditSetDialogAnchorChanged -> updateSuccess {
        it.copy(editingSetMetrics = it.editingSetMetrics?.copy(anchorInput = event.text, error = null))
      }

      is ExerciseScrimUiEvent.EditSetDialogReactiveChanged -> updateSuccess {
        it.copy(editingSetMetrics = it.editingSetMetrics?.copy(reactiveInput = event.text, error = null))
      }

      ExerciseScrimUiEvent.ConfirmEditSetMetrics -> setActions.confirmEditSetMetrics()
      ExerciseScrimUiEvent.DismissEditSetMetrics -> updateSuccess { it.copy(editingSetMetrics = null) }
      is ExerciseScrimUiEvent.ToggleSetAttribute -> setActions.toggleSetAttribute(event.setId, event.attribute)
      is ExerciseScrimUiEvent.OpenSetNoteDialog -> setActions.openSetNoteDialog(event.setId)
      is ExerciseScrimUiEvent.SetNoteDialogChanged -> updateSuccess {
        it.copy(editingSetNote = it.editingSetNote?.copy(noteInput = event.text))
      }

      ExerciseScrimUiEvent.ConfirmSetNote -> setActions.confirmSetNote()
      ExerciseScrimUiEvent.DismissSetNoteDialog -> updateSuccess { it.copy(editingSetNote = null) }
      is ExerciseScrimUiEvent.OpenSetSplitDialog -> setActions.openSetSplitDialog(event.setId)
      is ExerciseScrimUiEvent.SetSplitDialogEnabledChanged -> updateSuccess {
        it.copy(editingSetSplit = it.editingSetSplit?.copy(enabled = event.enabled, error = null))
      }

      is ExerciseScrimUiEvent.SetSplitDialogLeftChanged -> updateSuccess {
        it.copy(editingSetSplit = it.editingSetSplit?.copy(leftInput = event.text, error = null))
      }

      is ExerciseScrimUiEvent.SetSplitDialogRightChanged -> updateSuccess {
        it.copy(editingSetSplit = it.editingSetSplit?.copy(rightInput = event.text, error = null))
      }

      ExerciseScrimUiEvent.ConfirmSetSplit -> setActions.confirmSetSplit()
      ExerciseScrimUiEvent.DismissSetSplitDialog -> updateSuccess { it.copy(editingSetSplit = null) }
      is ExerciseScrimUiEvent.DeleteSet -> setActions.deleteSet(event.setId)
      ExerciseScrimUiEvent.UndoDeleteSet -> setActions.undoDeleteSet()
      is ExerciseScrimUiEvent.ApplyLiveAdjustment -> builderActions.runMutation {
        mutateDraftUseCase.applyLiveAdjustmentChip(event.setId)
      }

      is ExerciseScrimUiEvent.DismissLiveAdjustment -> builderActions.runMutation {
        mutateDraftUseCase.dismissLiveAdjustmentChip(event.setId)
      }

      is ExerciseScrimUiEvent.OpenSmartSwap -> _effects.tryEmit(ExerciseScrimUiEffect.OpenSmartSwap(event.setId))
      is ExerciseScrimUiEvent.QuickAddClicked -> builderActions.addQuickSets(event.pillType)
      is ExerciseScrimUiEvent.ManualAnchorChanged -> builderActions.onManualInputChanged(anchor = event.text)
      is ExerciseScrimUiEvent.ManualReactiveChanged -> builderActions.onManualInputChanged(reactive = event.text)
      is ExerciseScrimUiEvent.ManualWarmupToggled -> updateSuccess { it.copy(manualWarmupChecked = event.warmup) }
      ExerciseScrimUiEvent.AddManualSetClicked -> builderActions.addManualSet()
      is ExerciseScrimUiEvent.PinnedTupleSelected -> {
        val id = activeDraftExerciseId ?: return
        requestedTupleKey = event.pinnedTupleKey
        latestGhostPreview = null
        builderActions.cancelGhost()
        startObserving(id, event.pinnedTupleKey)
      }

      ExerciseScrimUiEvent.ToggleProjectionExpanded -> updateSuccess {
        it.copy(showAllProjectionPoints = !it.showAllProjectionPoints)
      }

      is ExerciseScrimUiEvent.CopyHistorySet -> builderActions.copyHistory(event.commitId, event.indexInDay)
      is ExerciseScrimUiEvent.CopyHistoryDay -> builderActions.copyHistory(event.commitId, indexInDay = null)
      ExerciseScrimUiEvent.ToggleVersionHistory -> updateSuccess {
        it.copy(versionHistoryExpanded = !it.versionHistoryExpanded)
      }

      ExerciseScrimUiEvent.ClearBanner -> updateSuccess { it.copy(bannerMessage = null, pendingUndoToken = null) }
    }
  }

  private fun startObserving(draftExerciseId: String, pinnedTupleKey: String?) {
    observeJob?.cancel()
    if (latestContext?.draftExerciseId != draftExerciseId) {
      _uiState.value = ExerciseScrimUiState(loadState = UiLoadState.Loading)
    }
    observeJob = viewModelScope.launch(dispatchers.io) {
      combine(
        observeExerciseScrimUseCase.observe(draftExerciseId, pinnedTupleKey),
        preferencesStore.observePreferences(),
      ) { ctx, prefs -> ctx to prefs.unitSystem }
        .flowOn(dispatchers.io)
        .catch { err ->
          _uiState.value = ExerciseScrimUiState(
            loadState = UiLoadState.Error(err.message ?: "Unable to load exercise scrim.", retryLabel = "Retry"),
          )
        }
        .collect { (ctx, unitSystem) ->
          latestContext = ctx
          if (ctx == null) {
            _uiState.value = ExerciseScrimUiState(loadState = UiLoadState.Empty("Exercise not found in active draft."))
          } else {
            val mapped = ExerciseScrimUiMapper.mapToContent(ctx, unitSystem, currentSuccess(), latestGhostPreview)
            _uiState.value = ExerciseScrimUiState(loadState = UiLoadState.Success(mapped))
          }
        }
    }
  }

  private fun currentSuccess(): ExerciseScrimContent? = (_uiState.value.loadState as? UiLoadState.Success)?.data

  private inline fun updateSuccess(transform: (ExerciseScrimContent) -> ExerciseScrimContent) {
    _uiState.update { state ->
      val current = state.loadState
      if (current is UiLoadState.Success) state.copy(loadState = UiLoadState.Success(transform(current.data))) else state
    }
  }

  companion object {
    const val GHOST_DEBOUNCE_MS: Long = 250L
  }
}
