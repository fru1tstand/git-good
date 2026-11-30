package me.fru1t.gitgood.feature.datalab.recovery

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
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.ManageRecoveryUseCase
import me.fru1t.gitgood.core.contracts.datalab.RecoveryManagerState
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class RecoveryWindowManagerViewModel @Inject constructor(
  private val manageRecoveryUseCase: ManageRecoveryUseCase,
  private val exerciseStore: ExerciseStore,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val navArgs: NavRoute.RecoveryWindowManager? =
    runCatching { savedStateHandle.toRoute<NavRoute.RecoveryWindowManager>() }.getOrNull()

  private val focusCheckinWindowId: String? =
    savedStateHandle.get<String>("focusCheckinWindowId") ?: navArgs?.focusCheckinWindowId

  private val editorFormFlow = MutableStateFlow<RecoveryWindowFormUi?>(null)
  private var latestDomainState: RecoveryManagerState = RecoveryManagerState()

  private val _uiState = MutableStateFlow(RecoveryWindowManagerUiState())
  val uiState: StateFlow<RecoveryWindowManagerUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<RecoveryWindowManagerUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<RecoveryWindowManagerUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null

  init {
    startObserving()
  }

  fun onEvent(event: RecoveryWindowManagerUiEvent) {
    when (event) {
      RecoveryWindowManagerUiEvent.RetryObserve -> startObserving()
      RecoveryWindowManagerUiEvent.BackClicked -> {
        _effects.tryEmit(RecoveryWindowManagerUiEffect.NavigateBack)
      }
      RecoveryWindowManagerUiEvent.DismissActionError -> {
        _uiState.update { it.copy(actionErrorMessage = null) }
      }

      is RecoveryWindowManagerUiEvent.OpenCreateForm -> {
        val today = clockProvider.currentLocalDate()
        editorFormFlow.value = RecoveryWindowUiMapper.newFormForType(event.type, today)
      }

      is RecoveryWindowManagerUiEvent.OpenEditForm -> {
        val today = clockProvider.currentLocalDate()
        val window = (latestDomainState.activeWindows + latestDomainState.pastWindows)
          .firstOrNull { it.id == event.windowId } ?: return
        editorFormFlow.value = RecoveryWindowUiMapper.formFromExisting(window, today)
      }

      RecoveryWindowManagerUiEvent.CloseForm -> {
        editorFormFlow.value = null
      }

      is RecoveryWindowManagerUiEvent.FormStartDateChanged -> updateForm { form ->
        form.copy(startDateText = event.text)
      }

      is RecoveryWindowManagerUiEvent.FormEndDateChanged -> updateForm { form ->
        form.copy(endDateText = event.text)
      }

      is RecoveryWindowManagerUiEvent.FormStepStartDate -> updateForm { form ->
        val base = RecoveryWindowUiMapper.parseIsoDate(form.startDateText)
          ?: clockProvider.currentLocalDate()
        form.copy(startDateText = base.plusDays(event.deltaDays).toString())
      }

      is RecoveryWindowManagerUiEvent.FormStepEndDate -> updateForm { form ->
        val base = RecoveryWindowUiMapper.parseIsoDate(form.endDateText)
          ?: RecoveryWindowUiMapper.parseIsoDate(form.startDateText)
          ?: clockProvider.currentLocalDate()
        form.copy(endDateText = base.plusDays(event.deltaDays).toString())
      }

      is RecoveryWindowManagerUiEvent.FormToggleMuscle -> updateForm { form ->
        val updated = if (event.muscleId in form.selectedMuscleIds) {
          form.selectedMuscleIds - event.muscleId
        } else {
          form.selectedMuscleIds + event.muscleId
        }
        form.copy(selectedMuscleIds = updated)
      }

      is RecoveryWindowManagerUiEvent.FormToggleExercise -> updateForm { form ->
        val updated = if (event.exerciseId in form.selectedExerciseIds) {
          form.selectedExerciseIds - event.exerciseId
        } else {
          form.selectedExerciseIds + event.exerciseId
        }
        form.copy(selectedExerciseIds = updated)
      }

      is RecoveryWindowManagerUiEvent.FormToggleCheckin14d -> updateForm { form ->
        form.copy(checkin14dEnabled = event.enabled)
      }

      is RecoveryWindowManagerUiEvent.FormNoteChanged -> updateForm { form ->
        form.copy(note = event.note)
      }

      RecoveryWindowManagerUiEvent.FormClampVacationStartToEarliest -> updateForm { form ->
        val minStart = clockProvider.currentLocalDate()
          .minusDays(RecoveryWindowUiMapper.MAX_RETROACTIVE_VACATION_DAYS)
        form.copy(startDateText = minStart.toString())
      }

      RecoveryWindowManagerUiEvent.FormSaveClicked -> saveForm()

      is RecoveryWindowManagerUiEvent.EndWindowNowClicked -> {
        runAction { manageRecoveryUseCase.endWindowNow(event.windowId) }
      }

      is RecoveryWindowManagerUiEvent.RequestDeleteWindow -> {
        _uiState.update { it.copy(pendingDeleteWindowId = event.windowId) }
      }

      RecoveryWindowManagerUiEvent.CancelDeleteWindow -> {
        _uiState.update { it.copy(pendingDeleteWindowId = null) }
      }

      RecoveryWindowManagerUiEvent.ConfirmDeleteWindow -> {
        val windowId = _uiState.value.pendingDeleteWindowId ?: return
        _uiState.update { it.copy(pendingDeleteWindowId = null) }
        runAction { manageRecoveryUseCase.deleteWindow(windowId) }
      }

      is RecoveryWindowManagerUiEvent.SnoozeInjuryCheckin14d -> {
        runAction { manageRecoveryUseCase.acknowledgeInjuryCheckin(event.windowId) }
      }

      is RecoveryWindowManagerUiEvent.ResolveInjuryCheckin -> {
        runAction { manageRecoveryUseCase.endWindowNow(event.windowId) }
      }
    }
  }

  private fun startObserving() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }
    val exercisesFlow = flow {
      emit(
        exerciseStore.getAllExercises().map {
          RecoveryExerciseOptionUi(exerciseId = it.exercise.uuid, name = it.exercise.canonicalName)
        },
      )
    }

    observeJob = viewModelScope.launch(dispatchers.main) {
      combine(
        manageRecoveryUseCase.observeState(),
        editorFormFlow,
        exercisesFlow,
      ) { state, form, exercises ->
        latestDomainState = state
        val today = clockProvider.currentLocalDate()
        RecoveryWindowUiMapper.map(
          state = state,
          today = today,
          focusCheckinWindowId = focusCheckinWindowId,
          editorForm = form,
          exercises = exercises,
        )
      }
        .flowOn(dispatchers.default)
        .catch { throwable ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = throwable.message ?: "Unable to load recovery windows.",
                retryLabel = "Retry",
              ),
              emptyContent = null,
            )
          }
        }
        .collect { content ->
          val isCompletelyEmpty = content.activeWindows.isEmpty() &&
            content.pastWindows.isEmpty() &&
            !content.layoffReentry.isActive &&
            content.editorForm == null
          if (isCompletelyEmpty) {
            _uiState.update {
              it.copy(
                loadState = UiLoadState.Empty(message = "No active Recovery Windows"),
                emptyContent = content,
              )
            }
          } else {
            _uiState.update {
              it.copy(
                loadState = UiLoadState.Success(content),
                emptyContent = null,
              )
            }
          }
        }
    }
  }

  private fun updateForm(transform: (RecoveryWindowFormUi) -> RecoveryWindowFormUi) {
    val current = editorFormFlow.value ?: return
    val today = clockProvider.currentLocalDate()
    editorFormFlow.value = RecoveryWindowUiMapper.validateForm(transform(current), today)
  }

  private fun saveForm() {
    val form = editorFormFlow.value ?: return
    val today = clockProvider.currentLocalDate()
    val validated = RecoveryWindowUiMapper.validateForm(form, today)
    editorFormFlow.value = validated
    if (!validated.canSave) return
    val draft = RecoveryWindowUiMapper.toDraft(validated) ?: return

    _uiState.update { it.copy(isSubmitting = true, actionErrorMessage = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = manageRecoveryUseCase.saveWindow(draft)) {
        is AppResult.Ok -> {
          editorFormFlow.value = null
          _uiState.update { it.copy(isSubmitting = false) }
        }
        is AppResult.Err -> {
          _uiState.update {
            it.copy(isSubmitting = false, actionErrorMessage = formatError(result.error))
          }
        }
      }
    }
  }

  private fun runAction(block: suspend () -> AppResult<Unit>) {
    _uiState.update { it.copy(isSubmitting = true, actionErrorMessage = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = block()) {
        is AppResult.Ok -> _uiState.update { it.copy(isSubmitting = false) }
        is AppResult.Err -> _uiState.update {
          it.copy(isSubmitting = false, actionErrorMessage = formatError(result.error))
        }
      }
    }
  }

  private fun formatError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} (${error.id}) was not found."
    else -> "Recovery update failed. Please try again."
  }
}
