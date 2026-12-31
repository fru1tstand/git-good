package me.fru1t.gitgood.feature.today.bodyweight

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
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
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.common.PageCursor
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.BodyweightSummary
import me.fru1t.gitgood.core.contracts.workout.LogBodyweightUseCase
import me.fru1t.gitgood.core.model.BodyweightRecord
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class QuickBodyweightViewModel @Inject constructor(
  private val logBodyweightUseCase: LogBodyweightUseCase,
  private val bodyweightStore: BodyweightStore,
  private val clockProvider: ClockProvider,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val navArgs: NavRoute.QuickBodyweightModal? =
    runCatching { savedStateHandle.toRoute<NavRoute.QuickBodyweightModal>() }.getOrNull()

  private val editRecordId: String? =
    savedStateHandle.get<String>("editRecordId") ?: navArgs?.editRecordId

  private val callerContext: BodyweightCallerContext =
    when (val raw = savedStateHandle.get<Any?>("callerContext")) {
      is BodyweightCallerContext -> raw
      is String -> runCatching { BodyweightCallerContext.valueOf(raw) }.getOrNull()
      else -> null
    } ?: navArgs?.callerContext ?: BodyweightCallerContext.TODAY_HUB

  private val _uiState = MutableStateFlow(QuickBodyweightUiState())
  val uiState: StateFlow<QuickBodyweightUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<QuickBodyweightUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<QuickBodyweightUiEffect> = _effects.asSharedFlow()

  private var loadJob: Job? = null
  private var initializedForm: Boolean = false
  @Volatile private var recentRecords: List<BodyweightRecord> = emptyList()
  @Volatile private var latestSummary: BodyweightSummary? = null

  init {
    loadInitialState()
  }

  fun onEvent(event: QuickBodyweightUiEvent) {
    when (event) {
      QuickBodyweightUiEvent.RetryLoad -> {
        initializedForm = false
        loadInitialState()
      }

      is QuickBodyweightUiEvent.WeightInputChanged -> {
        updateSuccess { it.copy(weightInput = event.input, weightError = null, saveError = null) }
      }

      is QuickBodyweightUiEvent.StepWeight -> {
        updateSuccess { current ->
          val next = QuickBodyweightUiMapper.stepWeightInput(
            currentInput = current.weightInput,
            unit = current.selectedUnit,
            delta = event.delta,
          )
          current.copy(weightInput = next, weightError = null, saveError = null)
        }
      }

      is QuickBodyweightUiEvent.UnitChanged -> {
        updateSuccess {
          QuickBodyweightUiMapper.withUnit(it, event.unit, latestSummary, recentRecords)
        }
      }

      is QuickBodyweightUiEvent.DateInputChanged -> {
        val parsed = runCatching { LocalDate.parse(event.isoDateText.trim()) }.getOrNull()
        updateSuccess { current ->
          val nextDate = parsed ?: current.selectedDate
          val dateErr = when {
            parsed == null -> "Enter date as YYYY-MM-DD"
            parsed.isAfter(current.today) -> "Date cannot be in the future"
            else -> null
          }
          QuickBodyweightUiMapper.withSelectedDate(current, nextDate, event.isoDateText, dateErr)
        }
      }

      is QuickBodyweightUiEvent.DateSelected -> applySelectedDate(event.date)

      QuickBodyweightUiEvent.StepDateBack -> {
        val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
        applySelectedDate(current.selectedDate.minusDays(1))
      }

      QuickBodyweightUiEvent.StepDateForward -> {
        val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
        if (!current.selectedDate.isBefore(current.today)) return
        applySelectedDate(current.selectedDate.plusDays(1))
      }

      QuickBodyweightUiEvent.SaveClicked -> submitSave()

      QuickBodyweightUiEvent.DismissClicked -> {
        _effects.tryEmit(QuickBodyweightUiEffect.Dismissed(callerContext))
      }
    }
  }

  private fun applySelectedDate(date: LocalDate) {
    updateSuccess { current ->
      QuickBodyweightUiMapper.withSelectedDate(current, date)
    }
  }

  private fun loadInitialState() {
    loadJob?.cancel()
    _uiState.value = QuickBodyweightUiState(loadState = UiLoadState.Loading)
    loadJob = viewModelScope.launch(dispatchers.io) {
      val editRecord = if (editRecordId != null) {
        findRecordById(editRecordId) ?: run {
          _uiState.value = QuickBodyweightUiState(
            loadState = UiLoadState.Error(
              message = "Bodyweight record not found.",
              retryLabel = "Retry",
            ),
          )
          return@launch
        }
      } else {
        null
      }

      logBodyweightUseCase.observeSummary()
        .catch { error ->
          _uiState.value = QuickBodyweightUiState(
            loadState = UiLoadState.Error(
              message = error.message ?: "Unable to load bodyweight summary.",
              retryLabel = "Retry",
            ),
          )
        }
        .collect { summary ->
          val today = clockProvider.currentLocalDate()
          val windowStart = today.minusDays(89)
          val records = bodyweightStore.getRecordsInWindow(windowStart.minusDays(6), today)
          latestSummary = summary
          recentRecords = records
          val currentSuccess = (_uiState.value.loadState as? UiLoadState.Success)?.data
          if (!initializedForm || currentSuccess == null) {
            initializedForm = true
            _uiState.value = QuickBodyweightUiState(
              loadState = UiLoadState.Success(
                QuickBodyweightUiMapper.buildInitialContent(
                  summary = summary,
                  editRecord = editRecord,
                  callerContext = callerContext,
                  today = today,
                  recentRecords = records,
                ),
              ),
            )
          } else {
            _uiState.value = QuickBodyweightUiState(
              loadState = UiLoadState.Success(
                QuickBodyweightUiMapper.withSummaryUpdate(
                  current = currentSuccess,
                  summary = summary,
                  recentRecords = records,
                  today = today,
                ),
              ),
            )
          }
        }
    }
  }

  private suspend fun findRecordById(recordId: String): BodyweightRecord? {
    var cursor: PageCursor? = null
    while (true) {
      val page = bodyweightStore.getBodyweightPage(cursor = cursor, limit = 50)
      page.items.firstOrNull { it.id == recordId }?.let { return it }
      if (!page.hasMore) return null
      cursor = page.nextCursor
    }
  }

  private fun submitSave() {
    val current = (_uiState.value.loadState as? UiLoadState.Success)?.data ?: return
    if (current.isSaving) return

    val parsedWeight = current.weightInput.trim().toDoubleOrNull()
    val weightErr = if (parsedWeight == null || !parsedWeight.isFinite() || parsedWeight <= 0.0) {
      "Enter a weight greater than 0"
    } else {
      null
    }
    val parsedDate = runCatching { LocalDate.parse(current.dateInputText.trim()) }.getOrNull()
    val dateErr = when {
      parsedDate == null -> "Enter date as YYYY-MM-DD"
      parsedDate.isAfter(current.today) -> "Date cannot be in the future"
      else -> null
    }
    if (weightErr != null || dateErr != null) {
      updateSuccess { it.copy(weightError = weightErr, dateError = dateErr, saveError = null) }
      return
    }

    val validWeight = parsedWeight!!
    val validDate = parsedDate!!
    updateSuccess { it.copy(isSaving = true, weightError = null, dateError = null, saveError = null) }

    viewModelScope.launch(dispatchers.io) {
      when (
        val result = logBodyweightUseCase.save(
          recordId = current.editRecordId,
          rawValue = validWeight,
          unit = current.selectedUnit,
          localDate = validDate,
        )
      ) {
        is AppResult.Ok -> {
          val receipt = result.value
          updateSuccess { it.copy(isSaving = false) }
          if (receipt.awardedCheckinXp > 0 && current.callerContext != BodyweightCallerContext.TODAY_HUB) {
            _effects.tryEmit(QuickBodyweightUiEffect.ShowCheckinXpToast(receipt.awardedCheckinXp))
          }
          _effects.tryEmit(
            QuickBodyweightUiEffect.SaveCompleted(
              resultKey = NavResultKeys.RESULT_BODYWEIGHT_SAVED,
              recordId = receipt.record.id,
              awardedCheckinXp = receipt.awardedCheckinXp,
            ),
          )
        }

        is AppResult.Err -> {
          updateSuccess {
            it.copy(
              isSaving = false,
              saveError = QuickBodyweightUiMapper.formatAppError(result.error),
            )
          }
        }
      }
    }
  }

  private inline fun updateSuccess(transform: (QuickBodyweightContent) -> QuickBodyweightContent) {
    _uiState.update { state ->
      val current = state.loadState
      if (current is UiLoadState.Success) {
        state.copy(loadState = UiLoadState.Success(transform(current.data)))
      } else {
        state
      }
    }
  }
}
