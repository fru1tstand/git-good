package me.fru1t.gitgood.feature.history.importwizard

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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.history.FitNotesSourceFormat
import me.fru1t.gitgood.core.contracts.history.ImportFitNotesUseCase
import me.fru1t.gitgood.core.contracts.history.ImportProgress
import me.fru1t.gitgood.core.contracts.history.ImportStage
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.ExerciseSelectorMode
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class FitNotesImportWizardViewModel @Inject constructor(
  private val importFitNotesUseCase: ImportFitNotesUseCase,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val clockProvider: ClockProvider,
  private val dispatchers: DispatcherProvider,
  private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val contentFlow = MutableStateFlow(FitNotesImportWizardContent())
  private val _uiState = MutableStateFlow(
    FitNotesImportWizardUiState(loadState = UiLoadState.Success(contentFlow.value)),
  )
  val uiState: StateFlow<FitNotesImportWizardUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<FitNotesImportWizardUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<FitNotesImportWizardUiEffect> = _effects.asSharedFlow()

  private var pendingMappingImportedName: String? = savedStateHandle[KEY_PENDING_IMPORTED_NAME]
  private var inspectJob: Job? = null
  private var importJob: Job? = null

  init {
    observePreferences()
    observeNavigationResults()
  }

  fun onEvent(event: FitNotesImportWizardUiEvent) {
    when (event) {
      is FitNotesImportWizardUiEvent.SelectFormat -> handleSelectFormat(event.format)
      is FitNotesImportWizardUiEvent.PickFileClicked ->
        _effects.tryEmit(FitNotesImportWizardUiEffect.LaunchFilePicker(event.target))
      is FitNotesImportWizardUiEvent.OnFileUriSelected -> handleFileUriSelected(event.target, event.uri)
      is FitNotesImportWizardUiEvent.ClearSelectedFile -> handleClearSelectedFile(event.target)
      FitNotesImportWizardUiEvent.ReInspectClicked -> inspectCurrentSource()
      FitNotesImportWizardUiEvent.DismissInspectError -> updateContent { it.copy(inspectError = null) }

      FitNotesImportWizardUiEvent.NextStepClicked ->
        updateContent { FitNotesImportWizardMutator.advanceNextStep(it) }
      FitNotesImportWizardUiEvent.PreviousStepClicked -> handlePreviousStep()
      FitNotesImportWizardUiEvent.CloseWizardClicked ->
        if (!contentFlow.value.isImporting) _effects.tryEmit(FitNotesImportWizardUiEffect.NavigateBack)

      is FitNotesImportWizardUiEvent.MapToExistingClicked -> {
        setPendingMappingName(event.importedName)
        _effects.tryEmit(FitNotesImportWizardUiEffect.Navigate(NavRoute.ExerciseSelector(ExerciseSelectorMode.FITNOTES_MAP)))
      }
      is FitNotesImportWizardUiEvent.CreateNewExerciseClicked -> handleCreateNewExercise(event.importedName)
      is FitNotesImportWizardUiEvent.OnExerciseSelected -> resolvePendingMapping(event.exerciseId)
      is FitNotesImportWizardUiEvent.OnExerciseCreated -> resolvePendingMapping(event.exerciseId)
      is FitNotesImportWizardUiEvent.ToggleSkipExercise ->
        updateContent { FitNotesImportWizardMutator.toggleSkipExercise(it, event.importedName) }
      is FitNotesImportWizardUiEvent.ToggleInvertWeightSign ->
        updateContent { FitNotesImportWizardMutator.toggleInvertWeightSign(it, event.importedName) }
      is FitNotesImportWizardUiEvent.ResetToAutoMatch ->
        updateContent { FitNotesImportWizardMutator.resetToAutoMatch(it, event.importedName) }
      is FitNotesImportWizardUiEvent.AcceptConsolidation -> acceptConsolidations(setOf(event.importedName))
      is FitNotesImportWizardUiEvent.DismissConsolidation ->
        updateContent { FitNotesImportWizardMutator.dismissConsolidation(it, event.importedName) }
      FitNotesImportWizardUiEvent.AcceptAllConsolidations -> acceptAllConsolidations()

      FitNotesImportWizardUiEvent.ToggleDedupDetails ->
        updateContent { it.copy(dedupDetailsExpanded = !it.dedupDetailsExpanded) }
      is FitNotesImportWizardUiEvent.SetAllWarmups ->
        updateContent { FitNotesImportWizardMutator.setAllWarmups(it, event.enabled) }
      is FitNotesImportWizardUiEvent.SetExerciseWarmups ->
        updateContent { FitNotesImportWizardMutator.setExerciseWarmups(it, event.importedExerciseName, event.enabled) }
      is FitNotesImportWizardUiEvent.ToggleWarmupRow ->
        updateContent { FitNotesImportWizardMutator.toggleWarmupRow(it, event.rowKey) }

      FitNotesImportWizardUiEvent.StartImportClicked -> startImport()
      FitNotesImportWizardUiEvent.CancelActiveImportClicked -> cancelActiveImport()
      FitNotesImportWizardUiEvent.RetryImportClicked -> startImport()
      FitNotesImportWizardUiEvent.BackToReviewClicked -> if (!contentFlow.value.isImporting) {
        updateContent { it.copy(step = WizardStep.STEP_3_REVIEW, importError = null, importProgress = null) }
      }
      FitNotesImportWizardUiEvent.DoneClicked ->
        _effects.tryEmit(FitNotesImportWizardUiEffect.Navigate(NavRoute.WorkoutHistory()))
    }
  }

  private fun observePreferences() {
    viewModelScope.launch(dispatchers.io) {
      preferencesStore.observePreferences().catch { }.flowOn(dispatchers.io).collect { prefs ->
        updateContent { it.copy(unitSystem = prefs.unitSystem) }
      }
    }
  }

  private fun observeNavigationResults() {
    listOf(NavResultKeys.RESULT_SELECTED_EXERCISE_ID, NavResultKeys.RESULT_CREATED_EXERCISE_ID).forEach { key ->
      viewModelScope.launch(dispatchers.main) {
        savedStateHandle.getStateFlow<String?>(key, null).collect { id ->
          if (!id.isNullOrBlank()) {
            savedStateHandle[key] = null
            resolvePendingMapping(id)
          }
        }
      }
    }
  }

  private fun handleSelectFormat(format: FitNotesSourceFormat) {
    if (contentFlow.value.selectedFormat == format) return
    inspectJob?.cancel()
    updateContent { FitNotesImportWizardMutator.selectFormat(it, format) }
    if (FitNotesImportWizardUiMapper.buildSource(contentFlow.value) != null) inspectCurrentSource()
  }

  private fun handleFileUriSelected(target: FilePickerTarget, uri: String) {
    if (uri.isBlank()) return
    updateContent { FitNotesImportWizardMutator.setFileUri(it, target, uri) }
    inspectCurrentSource()
  }

  private fun handleClearSelectedFile(target: FilePickerTarget) {
    inspectJob?.cancel()
    updateContent { FitNotesImportWizardMutator.clearFileUri(it, target) }
    if (FitNotesImportWizardUiMapper.buildSource(contentFlow.value) != null) inspectCurrentSource()
  }

  private fun inspectCurrentSource() {
    val source = FitNotesImportWizardUiMapper.buildSource(contentFlow.value) ?: return
    inspectJob?.cancel()
    updateContent {
      it.copy(
        isInspecting = true, inspectError = null, preview = null,
        mappingRows = emptyList(), warmupRows = emptyList(),
        dedupSummary = Step3DedupSummary(), cancelledRollbackMessage = null,
      )
    }
    inspectJob = viewModelScope.launch(dispatchers.io) {
      when (val result = importFitNotesUseCase.inspect(source)) {
        is AppResult.Ok -> updateContent { FitNotesImportWizardMutator.applyInspectSuccess(it, result.value) }
        is AppResult.Err -> updateContent {
          it.copy(
            isInspecting = false, preview = null, mappingRows = emptyList(), warmupRows = emptyList(),
            dedupSummary = Step3DedupSummary(),
            inspectError = FitNotesImportWizardUiMapper.formatInspectError(result.error),
          )
        }
      }
    }
  }

  private fun handlePreviousStep() {
    val current = contentFlow.value
    if (current.step == WizardStep.STEP_1_SOURCE) {
      _effects.tryEmit(FitNotesImportWizardUiEffect.NavigateBack)
    } else {
      updateContent { FitNotesImportWizardMutator.stepBack(it) }
    }
  }

  private fun setPendingMappingName(importedName: String) {
    pendingMappingImportedName = importedName
    savedStateHandle[KEY_PENDING_IMPORTED_NAME] = importedName
  }

  private fun handleCreateNewExercise(importedName: String) {
    setPendingMappingName(importedName)
    val row = contentFlow.value.mappingRows.firstOrNull { it.importedName == importedName }
    val seedName = row?.consolidationSuggestedName?.takeIf { !row.consolidationDismissed } ?: importedName
    val seedMuscle = FitNotesImportWizardUiMapper.mapCategoryHintToMuscle(row?.importedCategory)
    _effects.tryEmit(
      FitNotesImportWizardUiEffect.Navigate(
        NavRoute.ExerciseEditor(exerciseId = null, seedName = seedName, seedMuscleId = seedMuscle, isMidWorkout = false),
      ),
    )
  }

  private fun resolvePendingMapping(exerciseId: String) {
    val target = pendingMappingImportedName ?: return
    pendingMappingImportedName = null
    savedStateHandle[KEY_PENDING_IMPORTED_NAME] = null
    viewModelScope.launch(dispatchers.io) {
      val pair = exerciseStore.getExerciseWithVersions(exerciseId)?.let { it.exercise to it.activeVersion }
        ?: exerciseStore.getAllExercises().firstOrNull { it.exercise.uuid == exerciseId }?.let { it.exercise to it.activeVersion }
        ?: return@launch
      val (kind, invert) = FitNotesImportWizardUiMapper.detectDisambiguation(target, pair.first, pair.second)
      updateContent {
        FitNotesImportWizardMutator.applyResolvedExercise(it, target, exerciseId, pair.first.canonicalName, kind, invert)
      }
    }
  }

  private fun acceptAllConsolidations() {
    val names = contentFlow.value.mappingRows
      .filter { it.consolidationSuggestedName != null && !it.consolidationDismissed && !it.consolidationAccepted }
      .mapTo(HashSet()) { it.importedName }
    if (names.isNotEmpty()) acceptConsolidations(names)
  }

  private fun acceptConsolidations(importedNames: Set<String>) {
    viewModelScope.launch(dispatchers.io) {
      val catalog = exerciseStore.getAllExercises()
      updateContent { FitNotesImportWizardMutator.applyConsolidations(it, importedNames, catalog) }
    }
  }

  private fun startImport() {
    val current = contentFlow.value
    if (!current.canStartImport) return
    val plan = FitNotesImportWizardUiMapper.buildImportPlan(current) ?: return
    importJob?.cancel()
    val startedAt = clockProvider.nowUtcMillis()
    updateContent {
      it.copy(
        step = WizardStep.STEP_4_EXECUTION,
        isImporting = true,
        importProgress = ImportProgress(ImportStage.PARSING, message = "Starting atomic replay ($startedAt)..."),
        importError = null,
        summaryCard = null,
        cancelledRollbackMessage = null,
      )
    }
    importJob = viewModelScope.launch(dispatchers.io) {
      try {
        importFitNotesUseCase.runAtomicImport(plan).collect { progress ->
          updateContent { state ->
            val completed = progress.stage == ImportStage.COMPLETED && progress.summaryCard != null
            state.copy(
              importProgress = progress,
              isImporting = !completed,
              summaryCard = progress.summaryCard ?: state.summaryCard,
            )
          }
        }
        updateContent { state -> if (state.isImporting) state.copy(isImporting = false) else state }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Throwable) {
        updateContent {
          it.copy(isImporting = false, importError = e.message ?: "Import failed and rolled back cleanly.")
        }
      }
    }
  }

  private fun cancelActiveImport() {
    importJob?.cancel()
    importJob = null
    updateContent {
      it.copy(
        step = WizardStep.STEP_3_REVIEW, isImporting = false, importProgress = null,
        importError = null, summaryCard = null,
        cancelledRollbackMessage = "Import cancelled — no changes were saved (atomic rollback).",
      )
    }
  }

  private fun updateContent(transform: (FitNotesImportWizardContent) -> FitNotesImportWizardContent) {
    val next = transform(contentFlow.value)
    contentFlow.value = next
    _uiState.value = FitNotesImportWizardUiState(loadState = UiLoadState.Success(next))
  }

  private companion object {
    const val KEY_PENDING_IMPORTED_NAME = "fitnotes_pending_mapping_imported_name"
  }
}
