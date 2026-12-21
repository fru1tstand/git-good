package me.fru1t.gitgood.feature.today.stale

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.branches.BranchTemplateStore
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.DraftAggregate
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.ResolveStaleDraftUseCase
import me.fru1t.gitgood.core.contracts.workout.StaleAction
import me.fru1t.gitgood.core.contracts.workout.StaleResolution
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class StaleDraftViewModel @Inject constructor(
  private val draftStore: DraftStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val resolveStaleDraftUseCase: ResolveStaleDraftUseCase,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val targetDraftId: String =
    savedStateHandle.get<String>("draftId")
      ?: runCatching { savedStateHandle.toRoute<NavRoute.StaleDraftModal>().draftId }.getOrNull()
      ?: ""

  private val _uiState = MutableStateFlow(StaleDraftUiState())
  val uiState: StateFlow<StaleDraftUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<StaleDraftUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<StaleDraftUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null
  private var hasResolved: Boolean = false

  init {
    loadDraft()
  }

  fun onEvent(event: StaleDraftUiEvent) {
    when (event) {
      StaleDraftUiEvent.RetryLoad -> loadDraft()

      StaleDraftUiEvent.DismissModal -> {
        _effects.tryEmit(StaleDraftUiEffect.DismissToTodayHub)
      }

      StaleDraftUiEvent.CommitLoggedAndCopyRemainingClicked -> {
        resolveWith(StaleAction.COMMIT_LOGGED_AND_COPY_REMAINING)
      }

      StaleDraftUiEvent.CommitLoggedOnlyClicked -> {
        resolveWith(StaleAction.COMMIT_LOGGED_ONLY)
      }

      StaleDraftUiEvent.CarryForwardPlanClicked -> {
        resolveWith(StaleAction.CARRY_FORWARD_PLAN)
      }

      StaleDraftUiEvent.DiscardClicked -> {
        updateSuccess { it.copy(showDiscardConfirmation = true, inlineError = null) }
      }

      StaleDraftUiEvent.DismissDiscardConfirmation -> {
        updateSuccess { it.copy(showDiscardConfirmation = false) }
      }

      StaleDraftUiEvent.ConfirmDiscardClicked -> {
        updateSuccess { it.copy(showDiscardConfirmation = false) }
        resolveWith(StaleAction.DISCARD)
      }
    }
  }

  private fun loadDraft() {
    observeJob?.cancel()
    _uiState.value = StaleDraftUiState(loadState = UiLoadState.Loading)
    observeJob = viewModelScope.launch(dispatchers.io) {
      draftStore.observeActiveDraft()
        .catch { error ->
          _uiState.value = StaleDraftUiState(
            loadState = UiLoadState.Error(
              message = error.message ?: "Unable to load stale draft.",
              retryLabel = "Retry",
            ),
          )
        }
        .collect { aggregate ->
          if (hasResolved) return@collect
          if (aggregate == null || (targetDraftId.isNotEmpty() && aggregate.draft.id != targetDraftId)) {
            _uiState.value = StaleDraftUiState(
              loadState = UiLoadState.Empty(
                message = "No stale draft found.",
                actionLabel = "Back to Today",
              ),
            )
            return@collect
          }
          val content = mapContent(aggregate)
          _uiState.value = StaleDraftUiState(loadState = UiLoadState.Success(content))
        }
    }
  }

  private suspend fun mapContent(aggregate: DraftAggregate): StaleDraftContent {
    val allExercises = aggregate.sections.flatMap { it.exercises }
    val allSets = allExercises.flatMap { it.sets }
    val loggedSetsCount = allSets.count { it.isCompleted }
    val unloggedSetsCount = allSets.count { !it.isCompleted }
    val loggedExerciseCount = allExercises.count { ex -> ex.sets.any { it.isCompleted } }
    val unloggedExerciseCount = allExercises.count { ex -> ex.sets.any { !it.isCompleted } }
    val templateName = aggregate.draft.workoutTemplateId?.let { templateId ->
      branchTemplateStore.getTemplate(templateId)?.template?.name
    } ?: aggregate.draft.copiedFromTemplateName

    val formattedDate = DATE_FORMATTER.format(aggregate.draft.originLocalDate)
    val shortDate = SHORT_DATE_FORMATTER.format(aggregate.draft.originLocalDate)
    return StaleDraftContent(
      draftId = aggregate.draft.id,
      originLocalDateLabel = "Draft from $formattedDate",
      originShortLabel = shortDate,
      templateName = templateName,
      loggedSetsCount = loggedSetsCount,
      unloggedSetsCount = unloggedSetsCount,
      loggedExerciseCount = loggedExerciseCount,
      unloggedExerciseCount = unloggedExerciseCount,
      showCommitAndCopyRemaining = loggedSetsCount > 0 && unloggedSetsCount > 0,
      showCommitLoggedOnly = loggedSetsCount > 0,
      showCarryForwardPlan = loggedSetsCount == 0,
    )
  }

  private fun resolveWith(action: StaleAction) {
    val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    if (current.isResolving) return
    updateSuccess { it.copy(isResolving = true, inlineError = null) }

    viewModelScope.launch(dispatchers.io) {
      when (val result = resolveStaleDraftUseCase.resolve(current.draftId, action)) {
        is AppResult.Ok -> {
          hasResolved = true
          updateSuccess { it.copy(isResolving = false) }
          when (val resolution = result.value) {
            is StaleResolution.CommittedWithDebrief -> {
              _effects.tryEmit(
                StaleDraftUiEffect.NavigateToDebrief(
                  commitId = resolution.pendingDebrief.commitId,
                  segmentId = resolution.pendingDebrief.segmentId,
                  mode = DebriefLaunchMode.LIVE,
                ),
              )
            }

            is StaleResolution.CarriedForward -> {
              _effects.tryEmit(StaleDraftUiEffect.NavigateToActiveWorkout)
            }

            StaleResolution.Discarded -> {
              _effects.tryEmit(StaleDraftUiEffect.DismissToTodayHub)
            }
          }
        }

        is AppResult.Err -> {
          updateSuccess {
            it.copy(
              isResolving = false,
              inlineError = formatError(result.error),
            )
          }
        }
      }
    }
  }

  private inline fun updateSuccess(transform: (StaleDraftContent) -> StaleDraftContent) {
    _uiState.update { state ->
      val current = state.loadState
      if (current is UiLoadState.Success) {
        state.copy(loadState = UiLoadState.Success(transform(current.data)))
      } else {
        state
      }
    }
  }

  private fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> "${error.field}: ${error.reason}"
    is AppError.InvariantBlocked -> error.reason
    is AppError.Conflict -> error.details
    is AppError.NotFound -> "${error.entity} not found"
    else -> "Failed to resolve stale draft. Please retry."
  }

  private companion object {
    val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
    val SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
  }
}
