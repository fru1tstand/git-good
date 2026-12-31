package me.fru1t.gitgood.feature.history.retro

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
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
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.history.LogRetroWorkoutUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.XpEconomyConfig
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.history.retro.RetroactiveLoggerUiMapper.BuildDraftResult

@HiltViewModel
class RetroactiveLoggerViewModel @Inject constructor(
  private val logRetroWorkoutUseCase: LogRetroWorkoutUseCase,
  private val exerciseStore: ExerciseStore,
  private val branchTemplateStore: BranchTemplateStore,
  private val preferencesStore: PreferencesStore,
  clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val today: LocalDate = clockProvider.currentLocalDate()
  private val currentSeason: SeasonId = SeasonId.fromLocalDate(today)
  private val initialDateArg: String? = extractRetroInitialLocalDate(savedStateHandle)

  private val contentFlow = MutableStateFlow(buildInitialContent())

  private val _uiState = MutableStateFlow(
    RetroactiveLoggerUiState(loadState = UiLoadState.Success(contentFlow.value)),
  )
  val uiState: StateFlow<RetroactiveLoggerUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<RetroactiveLoggerUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<RetroactiveLoggerUiEffect> = _effects.asSharedFlow()

  private var defaultRestSeconds: Int = XpEconomyConfig.Default.fallbackRestSeconds

  init {
    observePreferencesAndTemplates()
    observeSelectedExerciseResult()
  }

  fun onEvent(event: RetroactiveLoggerUiEvent) {
    when (event) {
      is RetroactiveLoggerUiEvent.DateTextChanged -> applyDateText(event.text)
      is RetroactiveLoggerUiEvent.StepDateDays -> {
        val base = contentFlow.value.selectedDate ?: today.minusDays(1)
        applyDateText(base.plusDays(event.deltaDays).toString())
      }
      RetroactiveLoggerUiEvent.SelectYesterday -> applyDateText(today.minusDays(1).toString())
      RetroactiveLoggerUiEvent.SelectToday -> applyDateText(today.toString())
      is RetroactiveLoggerUiEvent.TemplateSelected -> loadTemplate(event.templateId, event.branchId)
      RetroactiveLoggerUiEvent.AddExerciseClicked -> _effects.tryEmit(
        RetroactiveLoggerUiEffect.Navigate(NavRoute.ExerciseSelector(ExerciseSelectorMode.RETRO_LOGGER)),
      )
      is RetroactiveLoggerUiEvent.OnExerciseSelected -> appendExercise(event.exerciseId)
      RetroactiveLoggerUiEvent.SaveClicked -> saveRetroWorkout()
      RetroactiveLoggerUiEvent.CancelClicked -> {
        if (contentFlow.value.hasUnsavedChanges) {
          updateContent { it.copy(showDiscardDialog = true) }
        } else {
          _effects.tryEmit(RetroactiveLoggerUiEffect.NavigateBack)
        }
      }
      RetroactiveLoggerUiEvent.ConfirmDiscard -> {
        updateContent { it.copy(showDiscardDialog = false) }
        _effects.tryEmit(RetroactiveLoggerUiEffect.NavigateBack)
      }
      else -> applyRetroBuilderEvent(event, contentFlow.value)?.let { updated ->
        setContent(updated)
      }
    }
  }

  private fun buildInitialContent(): RetroactiveLoggerContent {
    val parsedInitial = initialDateArg?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    val initialText = initialDateArg?.takeIf { it.isNotBlank() } ?: today.minusDays(1).toString()
    val (date, err) = RetroactiveLoggerUiMapper.validateDateInput(initialText, today)
    val resolvedDate = date ?: parsedInitial
    val targetSeason = resolvedDate?.let { SeasonId.fromLocalDate(it) }
    return RetroactiveLoggerContent(
      selectedDate = resolvedDate,
      dateInputText = initialText,
      todayLocalDate = today,
      dateValidationError = err,
      targetSeasonId = targetSeason,
      isClosedSeason = targetSeason != null && targetSeason != currentSeason,
    )
  }

  private fun observePreferencesAndTemplates() {
    viewModelScope.launch(dispatchers.io) {
      combine(
        preferencesStore.observePreferences(),
        branchTemplateStore.observeBranches(),
        branchTemplateStore.observeStandaloneTemplates(),
      ) { prefs, branches, standalone ->
        val branchOpts = branches.flatMap { b ->
          b.templates.map { tpl ->
            RetroTemplateOptionUi(
              templateId = tpl.template.id,
              templateName = tpl.template.name,
              branchId = b.branch.id,
              branchName = b.branch.name,
              itemCount = tpl.items.size,
            )
          }
        }
        val standaloneOpts = standalone.map { tpl ->
          RetroTemplateOptionUi(tpl.template.id, tpl.template.name, itemCount = tpl.items.size)
        }
        Triple(prefs, branchOpts + standaloneOpts, XpEconomyConfig.Default.fallbackRestSeconds)
      }
        .catch { }
        .flowOn(dispatchers.io)
        .collect { (prefs, templates, restSec) ->
          defaultRestSeconds = restSec
          updateContent { it.copy(unitSystem = prefs.unitSystem, availableTemplates = templates) }
        }
    }
  }

  private fun observeSelectedExerciseResult() {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle.getStateFlow<String?>(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, null)
        .collect { selectedId ->
          if (!selectedId.isNullOrBlank()) {
            savedStateHandle[NavResultKeys.RESULT_SELECTED_EXERCISE_ID] = null
            appendExercise(selectedId)
          }
        }
    }
  }

  private fun applyDateText(text: String) {
    val (parsed, error) = RetroactiveLoggerUiMapper.validateDateInput(text, today)
    val targetSeason = parsed?.let { SeasonId.fromLocalDate(it) }
    updateContent {
      it.copy(
        dateInputText = text,
        selectedDate = parsed,
        dateValidationError = error,
        targetSeasonId = targetSeason,
        isClosedSeason = targetSeason != null && targetSeason != currentSeason,
        saveError = null,
      )
    }
  }

  private fun appendExercise(exerciseId: String) {
    viewModelScope.launch(dispatchers.io) {
      val match = exerciseStore.getAllExercises().firstOrNull { it.exercise.uuid == exerciseId }
        ?: return@launch
      val presets = exerciseStore.observeStationPresets().first()
      val preset = match.exercise.defaultStationPresetId?.let { pid -> presets.firstOrNull { it.id == pid } }
      val built = RetroactiveLoggerUiMapper.buildExerciseFromCatalog(
        match, preset, contentFlow.value.unitSystem, defaultRestSeconds,
      )
      updateContent { it.copy(exercises = it.exercises + built, saveError = null) }
    }
  }

  private fun loadTemplate(templateId: String, branchId: String?) {
    viewModelScope.launch(dispatchers.io) {
      val template = branchTemplateStore.getTemplate(templateId) ?: return@launch
      val exercisesById = exerciseStore.getAllExercises().associateBy { it.exercise.uuid }
      val presetsById = exerciseStore.observeStationPresets().first().associateBy { it.id }
      val built = RetroactiveLoggerUiMapper.buildExercisesFromTemplate(
        template, exercisesById, presetsById, contentFlow.value.unitSystem, defaultRestSeconds,
      )
      updateContent {
        it.copy(
          showTemplatePicker = false,
          workoutTemplateId = template.template.id,
          branchId = branchId,
          selectedTemplateName = template.template.name,
          exercises = built,
          saveError = null,
        )
      }
    }
  }

  private fun saveRetroWorkout() {
    val current = contentFlow.value
    if (current.isSaving) return
    when (val built = RetroactiveLoggerUiMapper.buildRetroDraft(current)) {
      is BuildDraftResult.Invalid -> updateContent { it.copy(saveError = built.message) }
      is BuildDraftResult.Valid -> {
        updateContent { it.copy(isSaving = true, saveError = null) }
        viewModelScope.launch(dispatchers.io) {
          when (val result = logRetroWorkoutUseCase.save(built.draft)) {
            is AppResult.Ok -> {
              val receipt = result.value
              updateContent { it.copy(isSaving = false) }
              val targetRoute = if (receipt.isClosedSeason) {
                NavRoute.CommitDetail(commitId = receipt.commitId, startInAmendMode = false)
              } else {
                NavRoute.Debrief(receipt.commitId, receipt.segmentId, DebriefLaunchMode.LIVE)
              }
              _effects.tryEmit(RetroactiveLoggerUiEffect.Navigate(targetRoute))
            }
            is AppResult.Err -> {
              val msg = when (val err = result.error) {
                is AppError.ValidationError -> err.reason
                is AppError.InvariantBlocked -> err.reason
                is AppError.NotFound -> "${err.entity} not found (${err.id})."
                else -> "Failed to save retroactive workout."
              }
              updateContent { it.copy(isSaving = false, saveError = msg) }
            }
          }
        }
      }
    }
  }

  private fun updateContent(transform: (RetroactiveLoggerContent) -> RetroactiveLoggerContent) {
    setContent(transform(contentFlow.value))
  }

  private fun setContent(next: RetroactiveLoggerContent) {
    contentFlow.value = next
    _uiState.value = RetroactiveLoggerUiState(loadState = UiLoadState.Success(next))
  }
}
