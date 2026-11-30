package me.fru1t.gitgood.feature.debrief.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.CalibrationStore
import me.fru1t.gitgood.core.contracts.debrief.DebriefInputPatch
import me.fru1t.gitgood.core.contracts.debrief.DebriefSnapshot
import me.fru1t.gitgood.core.contracts.debrief.FinalizeSegmentUseCase
import me.fru1t.gitgood.core.contracts.debrief.MarkLootboxOpenedUseCase
import me.fru1t.gitgood.core.contracts.debrief.ObserveDebriefUseCase
import me.fru1t.gitgood.core.contracts.debrief.SaveDebriefInputUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEffect
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DebriefViewModel @Inject constructor(
  private val observeDebriefUseCase: ObserveDebriefUseCase,
  private val saveDebriefInputUseCase: SaveDebriefInputUseCase,
  private val finalizeSegmentUseCase: FinalizeSegmentUseCase,
  private val markLootboxOpenedUseCase: MarkLootboxOpenedUseCase,
  private val preferencesStore: PreferencesStore,
  private val exerciseStore: ExerciseStore,
  private val calibrationStore: CalibrationStore,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val routeArgs = extractDebriefRouteArgs(savedStateHandle)
  private val commitId = routeArgs.commitId
  private val launchMode = routeArgs.launchMode

  private val activeSegmentId = MutableStateFlow(routeArgs.initialSegmentId)
  private val localOverlay = MutableStateFlow(DebriefLocalOverlay(segmentId = routeArgs.initialSegmentId))

  private val _uiState = MutableStateFlow(DebriefUiState(loadState = UiLoadState.Loading))
  val uiState: StateFlow<DebriefUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<DebriefUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<DebriefUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var finalizeInFlightSegmentId: String? = null
  private var lastPersistedNote: String? = null

  init {
    startObserving()
  }

  fun onEvent(event: DebriefUiEvent) {
    when (event) {
      DebriefUiEvent.RetryLoad -> startObserving()
      is DebriefUiEvent.SelectSegment -> handleSelectSegment(event.segmentId)
      is DebriefUiEvent.SelectExerciseRir -> {
        val content = currentPendingEditableContent() ?: return
        val (nextRir, patch) = buildRirToggleAction(content, event.commitExerciseId, event.rir)
        updateOverlay {
          it.copy(rirOverrides = it.rirOverrides + (event.commitExerciseId to nextRir), inputSaveError = null)
        }
        persistPatch(content.segmentId, patch)
      }
      is DebriefUiEvent.SelectSentiment -> {
        val content = currentPendingEditableContent() ?: return
        val (nextSentiment, patch) = buildSentimentToggleAction(content, event.sentiment)
        updateOverlay {
          it.copy(sentimentOverride = nextSentiment, hasSentimentOverride = true, inputSaveError = null)
        }
        persistPatch(content.segmentId, patch)
      }
      is DebriefUiEvent.DebriefNoteChanged -> handleNoteChanged(event.note)
      DebriefUiEvent.SaveDebriefNote -> handleSaveNoteExplicit()
      is DebriefUiEvent.ToggleUpdateTemplate -> {
        val content = currentPendingEditableContent() ?: return
        if (!content.canUpdateTemplate) return
        updateOverlay { it.copy(updateTemplateOverride = event.requested, inputSaveError = null) }
        persistPatch(content.segmentId, DebriefInputPatch(updateTemplateRequested = event.requested))
      }
      DebriefUiEvent.DismissInlineError -> updateOverlay { it.copy(finalizeError = null, inputSaveError = null) }
      DebriefUiEvent.CloseDebriefAndFinalize -> handleCloseDebriefAndFinalize()
      DebriefUiEvent.RevealLootChest -> handleMarkLootbox(expandReveal = true)
      DebriefUiEvent.SkipLootChest -> handleMarkLootbox(expandReveal = false)
      DebriefUiEvent.OpenCalibrationDiffDrawer -> updateOverlay { it.copy(calibrationDiffDrawerOpen = true) }
      DebriefUiEvent.CloseCalibrationDiffDrawer -> updateOverlay { it.copy(calibrationDiffDrawerOpen = false) }
      is DebriefUiEvent.TapMuscleRow -> _effects.tryEmit(DebriefUiEffect.NavigateToMuscleDeepDive(event.muscleId))
      is DebriefUiEvent.TapExerciseRow -> {
        val targetMuscle = event.muscleId ?: return
        _effects.tryEmit(DebriefUiEffect.NavigateToMuscleDeepDive(targetMuscle, event.exerciseId))
      }
      DebriefUiEvent.AmendCommitClicked -> {
        if (launchMode == DebriefLaunchMode.HISTORY_REPLAY && commitId.isNotBlank()) {
          _effects.tryEmit(DebriefUiEffect.NavigateToCommitDetail(commitId, startInAmendMode = true))
        }
      }
      DebriefUiEvent.DoneClicked -> emitDoneNavigation()
    }
  }

  private fun startObserving() {
    observeJob?.cancel()
    if (commitId.isBlank() || activeSegmentId.value.isBlank()) {
      _uiState.value = DebriefUiState(UiLoadState.Empty("Debrief record not found.", actionLabel = "Back"))
      return
    }
    _uiState.value = DebriefUiState(loadState = UiLoadState.Loading)
    observeJob = viewModelScope.launch(dispatchers.main) {
      val unitFlow = preferencesStore.observePreferences().map { it.unitSystem }.distinctUntilChanged()
      val snapshotFlow = activeSegmentId.flatMapLatest { observeDebriefUseCase.observe(commitId, it) }

      combine(snapshotFlow, unitFlow, localOverlay, ::Triple)
        .map { (snapshot, unitSystem, overlay) -> mapSnapshotToState(snapshot, unitSystem, overlay) }
        .flowOn(dispatchers.io)
        .catch { err ->
          _uiState.value = DebriefUiState(
            UiLoadState.Error(err.message ?: "Unable to load workout debrief.", retryLabel = "Retry"),
          )
        }
        .collect { _uiState.value = it }
    }
  }

  private suspend fun mapSnapshotToState(
    snapshot: DebriefSnapshot?,
    unitSystem: UnitSystem,
    overlay: DebriefLocalOverlay,
  ): DebriefUiState {
    if (snapshot == null) {
      return DebriefUiState(UiLoadState.Empty("Debrief record not found.", actionLabel = "Back"))
    }
    val meta = loadDebriefAuxiliaryMetadata(snapshot, exerciseStore, calibrationStore)
    val mapped = DebriefUiMapper.map(
      snapshot = snapshot,
      launchMode = launchMode,
      unitSystem = unitSystem,
      exerciseNamesById = meta.exerciseNamesById,
      primaryMuscleByExerciseId = meta.primaryMuscleByExerciseId,
      calibrationSessionCounts = meta.calibrationSessionCounts,
    )
    return DebriefUiState(loadState = UiLoadState.Success(applyDebriefOverlay(mapped, overlay)))
  }

  private fun handleSelectSegment(segmentId: String) {
    if (segmentId.isBlank() || segmentId == activeSegmentId.value) return
    lastPersistedNote = null
    localOverlay.value = DebriefLocalOverlay(segmentId = segmentId)
    activeSegmentId.value = segmentId
  }

  private fun handleNoteChanged(note: String) {
    val content = currentPendingEditableContent() ?: return
    updateOverlay { it.copy(noteDraft = note, inputSaveError = null) }
    val normalized = note.ifBlank { null }
    lastPersistedNote = normalized
    persistPatch(content.segmentId, DebriefInputPatch(debriefNote = normalized, updateDebriefNote = true))
  }

  private fun handleSaveNoteExplicit() {
    val content = currentPendingEditableContent() ?: return
    val normalized = content.debriefNote.ifBlank { null }
    if (normalized == lastPersistedNote) return
    lastPersistedNote = normalized
    persistPatch(content.segmentId, DebriefInputPatch(debriefNote = normalized, updateDebriefNote = true))
  }

  private fun persistPatch(segmentId: String, patch: DebriefInputPatch) {
    viewModelScope.launch(dispatchers.io) {
      when (val result = saveDebriefInputUseCase.save(segmentId, patch)) {
        is AppResult.Ok -> Unit
        is AppResult.Err -> updateOverlay { it.copy(inputSaveError = formatDebriefAppError(result.error)) }
      }
    }
  }

  private fun handleCloseDebriefAndFinalize() {
    val content = currentPendingEditableContent() ?: return
    if (finalizeInFlightSegmentId != null) return
    val targetSegmentId = content.segmentId
    finalizeInFlightSegmentId = targetSegmentId
    updateOverlay { it.copy(isFinalizing = true, finalizeError = null) }

    viewModelScope.launch(dispatchers.io) {
      try {
        when (val result = finalizeSegmentUseCase.finalize(targetSegmentId)) {
          is AppResult.Ok -> updateOverlay { it.copy(isFinalizing = false, finalizeError = null) }
          is AppResult.Err -> updateOverlay {
            it.copy(isFinalizing = false, finalizeError = formatDebriefAppError(result.error))
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (t: Throwable) {
        updateOverlay {
          it.copy(isFinalizing = false, finalizeError = t.message ?: "Finalization failed. Retry to finish debrief.")
        }
      } finally {
        if (finalizeInFlightSegmentId == targetSegmentId) finalizeInFlightSegmentId = null
      }
    }
  }

  private fun handleMarkLootbox(expandReveal: Boolean) {
    val content = (uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    if (content.finalizationStatus != FinalizationStatus.FINALIZED) return
    updateOverlay { it.copy(lootRevealExpanded = expandReveal) }
    if (content.lootboxOpened || localOverlay.value.isMarkingLootbox) return

    val targetSegmentId = content.segmentId
    updateOverlay { it.copy(isMarkingLootbox = true) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = markLootboxOpenedUseCase.markOpened(targetSegmentId)) {
        is AppResult.Ok -> updateOverlay { it.copy(isMarkingLootbox = false, lootboxOpenedOptimistic = true) }
        is AppResult.Err -> updateOverlay {
          it.copy(isMarkingLootbox = false, inputSaveError = formatDebriefAppError(result.error))
        }
      }
    }
  }

  private fun emitDoneNavigation() {
    when (launchMode) {
      DebriefLaunchMode.HISTORY_REPLAY -> _effects.tryEmit(
        DebriefUiEffect.NavigateToCommitDetail(commitId = commitId, startInAmendMode = false),
      )
      DebriefLaunchMode.LIVE,
      DebriefLaunchMode.PENDING_LOOTBOX,
      -> _effects.tryEmit(DebriefUiEffect.NavigateToTodayHub)
    }
  }

  private fun currentPendingEditableContent(): DebriefContent? {
    if (launchMode == DebriefLaunchMode.HISTORY_REPLAY) return null
    val content = (uiState.value.loadState as? UiLoadState.Success)?.data ?: return null
    return content.takeIf { it.finalizationStatus == FinalizationStatus.PENDING_DEBRIEF }
  }

  private fun updateOverlay(transform: (DebriefLocalOverlay) -> DebriefLocalOverlay) {
    val currentSeg = activeSegmentId.value
    localOverlay.value = transform(
      localOverlay.value.let { if (it.segmentId == currentSeg) it else DebriefLocalOverlay(currentSeg) },
    )
  }
}
