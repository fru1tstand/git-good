package me.fru1t.gitgood.feature.history.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.character.LedgerStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.history.AmendCommitUseCase
import me.fru1t.gitgood.core.contracts.history.CommitAggregate
import me.fru1t.gitgood.core.contracts.history.CommitStore
import me.fru1t.gitgood.core.contracts.history.CopyCommitToDraftUseCase
import me.fru1t.gitgood.core.contracts.history.DeleteCommitUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ExerciseWithActiveVersion
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.LedgerEntry
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.history.detail.CommitDetailAmendMutator.PatchBuildResult

@HiltViewModel
class CommitDetailViewModel @Inject constructor(
  private val commitStore: CommitStore,
  private val ledgerStore: LedgerStore,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val preferencesStore: PreferencesStore,
  private val amendCommitUseCase: AmendCommitUseCase,
  private val deleteCommitUseCase: DeleteCommitUseCase,
  private val copyCommitToDraftUseCase: CopyCommitToDraftUseCase,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val routeArgs = extractCommitDetailArgs(savedStateHandle)
  private val commitId: String = routeArgs.commitId

  private val _uiState = MutableStateFlow(CommitDetailUiState(loadState = UiLoadState.Loading))
  val uiState: StateFlow<CommitDetailUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<CommitDetailUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<CommitDetailUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var latestAggregate: CommitAggregate? = null
  private var latestLedger: List<LedgerEntry> = emptyList()
  private var exercisesById: Map<String, ExerciseWithActiveVersion> = emptyMap()
  private var branchNames: Map<String, String> = emptyMap()
  private var templateNames: Map<String, String> = emptyMap()
  private var currentUnitSystem: UnitSystem = UnitSystem.IMPERIAL

  private var isAmendMode: Boolean = routeArgs.startInAmendMode
  private var amendDraft: AmendDraftState? = null
  private var isSavingAmend: Boolean = false
  private var isDeleting: Boolean = false
  private var isCopying: Boolean = false
  private var amendValidationError: String? = null
  private var actionError: String? = null
  private var statusNotice: String? = null
  private var showDeleteConfirmDialog: Boolean = false
  private var showCopyConflictDialog: Boolean = false
  private var pendingAddExerciseSegmentId: String? = null

  init {
    observeCommit()
    observeSelectedExerciseResult()
  }

  fun onEvent(event: CommitDetailUiEvent) {
    when (event) {
      CommitDetailUiEvent.RetryLoad -> observeCommit()
      CommitDetailUiEvent.NavigateBackClicked -> _effects.tryEmit(CommitDetailUiEffect.NavigateBack)
      is CommitDetailUiEvent.ReplayDebriefClicked -> replayDebrief(event.segmentId)
      CommitDetailUiEvent.CopyToTodayClicked -> attemptCopyToToday(discardExistingDraft = false)
      CommitDetailUiEvent.ConfirmDiscardAndCopy -> {
        showCopyConflictDialog = false; attemptCopyToToday(discardExistingDraft = true)
      }
      CommitDetailUiEvent.ResumeExistingDraftClicked -> {
        showCopyConflictDialog = false; publishCurrent()
        _effects.tryEmit(CommitDetailUiEffect.Navigate(NavRoute.ActiveWorkout))
      }
      CommitDetailUiEvent.DismissCopyConflictDialog -> { showCopyConflictDialog = false; publishCurrent() }
      CommitDetailUiEvent.EnterAmendMode -> enterAmendMode()
      CommitDetailUiEvent.CancelAmendMode -> {
        isAmendMode = false; amendDraft = null; amendValidationError = null; publishCurrent()
      }
      CommitDetailUiEvent.SaveAmendClicked -> saveAmend()
      CommitDetailUiEvent.RequestDeleteCommit -> { showDeleteConfirmDialog = true; publishCurrent() }
      CommitDetailUiEvent.DismissDeleteDialog -> { showDeleteConfirmDialog = false; publishCurrent() }
      CommitDetailUiEvent.ConfirmDeleteCommit -> executeHardDelete()
      CommitDetailUiEvent.DismissError -> { amendValidationError = null; actionError = null; publishCurrent() }
      CommitDetailUiEvent.DismissNotice -> { statusNotice = null; publishCurrent() }
      is CommitDetailUiEvent.AmendRequestAddExercise -> {
        pendingAddExerciseSegmentId = event.segmentId
        _effects.tryEmit(CommitDetailUiEffect.Navigate(NavRoute.ExerciseSelector(ExerciseSelectorMode.AMEND_COMMIT)))
      }
      is CommitDetailUiEvent.OnExerciseSelected -> handleExerciseSelected(event.exerciseId)
      else -> {
        val current = amendDraft ?: return
        val updated = applyAmendMutationEvent(event, current, currentUnitSystem) ?: return
        amendDraft = updated
        amendValidationError = null
        publishCurrent()
      }
    }
  }

  private fun observeCommit() {
    observeJob?.cancel()
    if (commitId.isBlank()) {
      _uiState.value = CommitDetailUiState(loadState = UiLoadState.Empty("Commit not found.", "Back"))
      return
    }
    _uiState.value = CommitDetailUiState(loadState = UiLoadState.Loading)
    observeJob = viewModelScope.launch(dispatchers.io) {
      combine(commitStore.observeCommitDetail(commitId), preferencesStore.observePreferences()) { agg, prefs ->
        agg to prefs.unitSystem
      }.catch { e ->
        if (e is CancellationException) throw e
        _uiState.value = CommitDetailUiState(
          loadState = UiLoadState.Error(e.message ?: "Failed to load commit.", "Retry"),
        )
      }.flowOn(dispatchers.io).collect { (agg, unitSystem) ->
        if (agg == null) {
          latestAggregate = null
          _uiState.value = CommitDetailUiState(loadState = UiLoadState.Empty("Commit not found.", "Back"))
          return@collect
        }
        currentUnitSystem = unitSystem
        latestLedger = ledgerStore.getEntriesForCommit(commitId)
        exercisesById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
        val resolvedNames = resolveCommitBranchAndTemplateNames(agg, branchTemplateStore)
        branchNames = resolvedNames.first
        templateNames = resolvedNames.second
        latestAggregate = agg
        if (isAmendMode && amendDraft == null) {
          amendDraft = CommitDetailUiMapper.buildAmendDraft(agg, exercisesById)
        }
        publishCurrent()
      }
    }
  }

  private fun observeSelectedExerciseResult() {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle.getStateFlow<String?>(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, null)
        .collect { selectedId ->
          if (!selectedId.isNullOrBlank()) {
            savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = null
            handleExerciseSelected(selectedId)
          }
        }
    }
  }

  private fun handleExerciseSelected(exerciseId: String) {
    val targetSegmentId = pendingAddExerciseSegmentId ?: amendDraft?.segments?.firstOrNull()?.segmentId ?: return
    pendingAddExerciseSegmentId = null
    viewModelScope.launch(dispatchers.io) {
      val detail = exerciseStore.getExerciseWithVersions(exerciseId) ?: return@launch
      val presets = exerciseStore.observeStationPresets().first()
      val defaultPreset = detail.exercise.defaultStationPresetId?.let { pid -> presets.firstOrNull { it.id == pid } }
      val current = amendDraft ?: return@launch
      amendDraft = CommitDetailAmendMutator.appendExerciseToSegment(
        current, targetSegmentId, detail, defaultPreset, currentUnitSystem,
      )
      amendValidationError = null
      publishCurrent()
    }
  }

  private fun enterAmendMode() {
    val agg = latestAggregate ?: return
    isAmendMode = true
    amendDraft = CommitDetailUiMapper.buildAmendDraft(agg, exercisesById)
    amendValidationError = null
    publishCurrent()
  }

  private fun saveAmend() {
    val draft = amendDraft ?: return
    if (isSavingAmend) return
    when (val built = CommitDetailAmendMutator.buildAmendPatch(draft)) {
      is PatchBuildResult.Invalid -> { amendValidationError = built.message; publishCurrent() }
      is PatchBuildResult.Valid -> {
        isSavingAmend = true; amendValidationError = null; actionError = null; publishCurrent()
        viewModelScope.launch(dispatchers.io) {
          when (val result = amendCommitUseCase.amend(commitId, built.patch)) {
            is AppResult.Ok -> {
              val receipt = result.value
              isSavingAmend = false; isAmendMode = false; amendDraft = null
              latestLedger = ledgerStore.getEntriesForCommit(commitId)
              val xpStr = CommitDetailUiMapper.formatSignedXp(receipt.xpDeltaTotal)
              statusNotice = if (receipt.isClosedSeason) {
                "Historical Season (${receipt.seasonId.value}) — Lifetime XP updated ($xpStr)"
              } else {
                "Commit amended ($xpStr)"
              }
              publishCurrent()
            }
            is AppResult.Err -> {
              isSavingAmend = false
              val msg = formatCommitDetailError(result.error)
              if (result.error is AppError.ValidationError) amendValidationError = msg else actionError = msg
              publishCurrent()
            }
          }
        }
      }
    }
  }

  private fun replayDebrief(requestedSegmentId: String?) {
    val agg = latestAggregate ?: return
    val segmentId = requestedSegmentId ?: agg.segments.firstOrNull()?.segment?.id ?: return
    _effects.tryEmit(
      CommitDetailUiEffect.Navigate(
        NavRoute.Debrief(agg.commit.id, segmentId, DebriefLaunchMode.HISTORY_REPLAY),
      ),
    )
  }

  private fun attemptCopyToToday(discardExistingDraft: Boolean) {
    if (isCopying) return
    isCopying = true; actionError = null; publishCurrent()
    viewModelScope.launch(dispatchers.io) {
      when (val result = copyCommitToDraftUseCase.copy(commitId, discardExistingDraft)) {
        is AppResult.Ok -> {
          isCopying = false; publishCurrent()
          _effects.tryEmit(CommitDetailUiEffect.Navigate(NavRoute.ActiveWorkout))
        }
        is AppResult.Err -> {
          isCopying = false
          if (result.error is AppError.Conflict) showCopyConflictDialog = true else actionError = formatCommitDetailError(result.error)
          publishCurrent()
        }
      }
    }
  }

  private fun executeHardDelete() {
    if (isDeleting) return
    showDeleteConfirmDialog = false; isDeleting = true; actionError = null; publishCurrent()
    viewModelScope.launch(dispatchers.io) {
      when (val result = deleteCommitUseCase.deleteHard(commitId)) {
        is AppResult.Ok -> { isDeleting = false; _effects.tryEmit(CommitDetailUiEffect.NavigateBack) }
        is AppResult.Err -> { isDeleting = false; actionError = formatCommitDetailError(result.error); publishCurrent() }
      }
    }
  }

  private fun publishCurrent() {
    val agg = latestAggregate ?: return
    val currentSeason = SeasonId.fromLocalDate(clockProvider.currentLocalDate())
    val base = CommitDetailUiMapper.mapToReadContent(
      agg, latestLedger, branchNames, templateNames, currentUnitSystem, currentSeason,
    )
    _uiState.value = CommitDetailUiState(
      loadState = UiLoadState.Success(
        base.copy(
          isAmendMode = isAmendMode, amendDraft = amendDraft, isSavingAmend = isSavingAmend,
          isDeleting = isDeleting, isCopying = isCopying, amendValidationError = amendValidationError,
          actionError = actionError, statusNotice = statusNotice,
          showDeleteConfirmDialog = showDeleteConfirmDialog, showCopyConflictDialog = showCopyConflictDialog,
        ),
      ),
    )
  }
}
