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
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.workout.canvas.PendingTargetPropagation
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState

@HiltViewModel
class ExerciseScrimViewModel @Inject constructor(
  private val observeExerciseScrimUseCase: ObserveExerciseScrimUseCase,
  private val mutateDraftUseCase: MutateDraftUseCase,
  completeSetUseCase: CompleteSetUseCase,
  private val exerciseStore: ExerciseStore,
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
  private var latestUnitSystem: UnitSystem = UnitSystem.IMPERIAL
  private var latestGhostPreview: GhostOverloadPreview? = null
  private var activeOverlayTarget: ScrimOverlayTarget? = null
  private var pendingTargetPropagation: PendingTargetPropagation? = null
  private var observeJob: Job? = null

  private val setActions = ScrimSetActionsHandler(
    mutateDraftUseCase = mutateDraftUseCase,
    completeSetUseCase = completeSetUseCase,
    timerServiceController = timerServiceController,
    dispatchers = dispatchers,
    scope = viewModelScope,
    latestContext = { latestContext },
    currentContent = ::currentSuccess,
    updateContent = ::updateSuccess,
    setOverlayTarget = ::setOverlayTarget,
    updateOverlayTarget = ::updateOverlayTarget,
    onPendingPropagationChanged = ::setPendingPropagation,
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
          activeOverlayTarget = null
          pendingTargetPropagation = null
          builderActions.cancelGhost()
          startObserving(event.draftExerciseId, null)
        }
      }

      ExerciseScrimUiEvent.RetryLoad -> activeDraftExerciseId?.let { startObserving(it, requestedTupleKey) }
      ExerciseScrimUiEvent.DismissScrimClicked ->
        builderActions.flushPendingHeaderEditsAndEmit(ExerciseScrimUiEffect.Dismissed)

      ExerciseScrimUiEvent.ReplaceExerciseClicked -> {
        val targetSetId = currentSuccess()?.firstIncompleteSetId ?: return
        builderActions.flushPendingHeaderEditsAndEmit(
          ExerciseScrimUiEffect.OpenSmartSwap(draftSetId = targetSetId, defaultSameFamilyOnly = true),
        )
      }

      is ExerciseScrimUiEvent.RestInputChanged -> updateSuccess {
        it.copy(restInput = event.text.filter { ch -> ch in '0'..'9' }.take(4), restInputDirty = true)
      }

      ExerciseScrimUiEvent.CommitRestInput -> builderActions.commitRestInput()
      is ExerciseScrimUiEvent.StepRestSeconds -> builderActions.stepRestSeconds(event.deltaSec)
      is ExerciseScrimUiEvent.ConfirmDraftRestOverride -> builderActions.confirmDraftRestOverride(event.restSeconds)
      ExerciseScrimUiEvent.OpenStationSheet,
      ExerciseScrimUiEvent.OpenStationPickerClicked -> currentSuccess()?.draftExerciseId?.let {
        _effects.tryEmit(ExerciseScrimUiEffect.OpenStationPresetSheet(StationSheetMode.DRAFT_APPLY, it))
      }

      is ExerciseScrimUiEvent.SetupNotesChanged -> updateSuccess {
        it.copy(setupNotesInput = event.text, setupNotesDirty = true, setupNotesStatus = null)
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
      is ExerciseScrimUiEvent.CompleteSetAsPlanned -> setActions.completeSetAsPlanned(event.setId)
      is ExerciseScrimUiEvent.UncompleteSet -> setActions.uncompleteSet(event.setId)
      is ExerciseScrimUiEvent.OpenMetricEditor -> setActions.openMetricEditor(
        setId = event.setId,
        focusAnchor = event.focusAnchor,
        isCustomAchievedCompletion = event.isCustomAchievedCompletion,
      )

      is ExerciseScrimUiEvent.OpenAttributesPopover -> setActions.openAttributesPopover(event.setId)
      is ExerciseScrimUiEvent.ToggleUnilateralSplit -> setActions.toggleUnilateralSplit(event.setId)
      is ExerciseScrimUiEvent.SetEntry -> setActions.handleSetEntryEvent(event.event)
      is ExerciseScrimUiEvent.ToggleSetAttribute -> setActions.toggleSetAttribute(event.setId, event.attribute)
      is ExerciseScrimUiEvent.DeleteSet -> setActions.deleteSet(event.setId)
      ExerciseScrimUiEvent.UndoDeleteSet -> setActions.undoDeleteSet()
      ExerciseScrimUiEvent.ApplyTargetPropagation -> setActions.applyTargetPropagation(pendingTargetPropagation)
      ExerciseScrimUiEvent.DismissTargetPropagation -> setActions.dismissTargetPropagation()
      is ExerciseScrimUiEvent.ApplyLiveAdjustment -> builderActions.runMutation {
        mutateDraftUseCase.applyLiveAdjustmentChip(event.setId)
      }

      is ExerciseScrimUiEvent.DismissLiveAdjustment -> builderActions.runMutation {
        mutateDraftUseCase.dismissLiveAdjustmentChip(event.setId)
      }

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
          latestUnitSystem = unitSystem
          if (ctx == null) {
            _uiState.value = ExerciseScrimUiState(loadState = UiLoadState.Empty("Exercise not found in active draft."))
          } else {
            val needsPrompt = exerciseStore.getExerciseWithVersions(ctx.exerciseId)
              ?.exercise?.needsStationDefaultPrompt == true
            val mapped = ExerciseScrimUiMapper.mapToContent(
              context = ctx,
              unitSystem = unitSystem,
              priorContent = currentSuccess(),
              ghostPreview = latestGhostPreview,
              activeOverlayTarget = activeOverlayTarget,
              pendingTargetPropagation = pendingTargetPropagation,
              needsStationDefaultPrompt = needsPrompt,
            )
            _uiState.value = ExerciseScrimUiState(loadState = UiLoadState.Success(mapped))
          }
        }
    }
  }

  private fun setPendingPropagation(pending: PendingTargetPropagation?) {
    pendingTargetPropagation = pending
    val ctx = latestContext
    updateSuccess { content ->
      val prompt = if (ctx != null && pending != null) {
        me.fru1t.gitgood.feature.workout.canvas.ActiveWorkoutTargetPropagationHelper.resolvePropagationPrompt(
          ScrimSetOverlayMapper.toSyntheticDraftState(ctx), pending,
        )
      } else null
      content.copy(targetPropagationPrompt = prompt)
    }
  }

  private fun setOverlayTarget(target: ScrimOverlayTarget?) {
    activeOverlayTarget = target
    val ctx = latestContext
    updateSuccess { content ->
      val resolved = if (ctx != null) {
        ScrimSetOverlayMapper.resolveOverlay(ctx, target, latestUnitSystem)
      } else {
        SetEntryOverlayState.None
      }
      content.copy(activeSetOverlay = resolved)
    }
  }

  private fun updateOverlayTarget(transform: (ScrimOverlayTarget?) -> ScrimOverlayTarget?) {
    setOverlayTarget(transform(activeOverlayTarget))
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
