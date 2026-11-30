package me.fru1t.gitgood.feature.datalab.deepdive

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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.datalab.MuscleDeepDiveState
import me.fru1t.gitgood.core.contracts.datalab.ObserveDataLabUseCase
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ChartTimeframe
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.model.UserPreferences
import me.fru1t.gitgood.core.ui.UiLoadState

@HiltViewModel
class MuscleDeepDiveViewModel @Inject constructor(
  private val observeDataLabUseCase: ObserveDataLabUseCase,
  private val bodyweightStore: BodyweightStore,
  private val exerciseStore: ExerciseStore,
  private val preferencesStore: PreferencesStore,
  private val dispatchers: DispatcherProvider,
  private val savedStateHandle: SavedStateHandle,
) : ViewModel() {

  private val navArgs: NavRoute.MuscleDeepDive? =
    runCatching { savedStateHandle.toRoute<NavRoute.MuscleDeepDive>() }.getOrNull()

  private val initialMuscleId: MajorMuscleGroup =
    when (val raw = savedStateHandle.get<Any>("muscleId")) {
      is MajorMuscleGroup -> raw
      is String -> runCatching { MajorMuscleGroup.valueOf(raw) }.getOrNull()
      else -> null
    }
      ?: navArgs?.muscleId
      ?: MajorMuscleGroup.CHEST

  private val initialExerciseId: String? =
    savedStateHandle.get<Any>("initialExerciseId") as? String ?: navArgs?.initialExerciseId

  private val selectedMuscleFlow = MutableStateFlow(initialMuscleId)
  private val subRegionWindowFlow = MutableStateFlow(SubRegionWindow.DAYS_42)
  private val normalizedFlow = MutableStateFlow(true)
  private val timeframeFlow = MutableStateFlow(ChartTimeframe.DAYS_90)
  private val activeTabFlow = MutableStateFlow(
    if (initialExerciseId != null) DeepDiveTab.PER_EXERCISE else DeepDiveTab.MUSCLE_OVERVIEW,
  )
  private val activeHeroMetricsFlow = MutableStateFlow(HeroMetricToggle.entries.toSet())
  private val overlayBodyweightFlow = MutableStateFlow(false)
  private val subRegionEditorFlow = MutableStateFlow<SubRegionEditorUi?>(null)
  private val searchQueryFlow = MutableStateFlow("")
  private val selectedExerciseIdFlow = MutableStateFlow(initialExerciseId)
  private val selectedPinnedTupleFlow = MutableStateFlow<String?>(null)
  private val calibrationInspectorOpenFlow = MutableStateFlow(false)
  private val isSubmittingFlow = MutableStateFlow(false)

  private var latestDeepDive: MuscleDeepDiveState? = null
  private var latestPreferences: UserPreferences = UserPreferences()
  private var latestHasBodyweight: Boolean = false

  private val _uiState = MutableStateFlow(MuscleDeepDiveUiState())
  val uiState: StateFlow<MuscleDeepDiveUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<MuscleDeepDiveUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<MuscleDeepDiveUiEffect> = _effects.asSharedFlow()

  private var observeJob: Job? = null

  init {
    observeBodyweightSavedResult()
    startObserving()
  }

  fun onEvent(event: MuscleDeepDiveUiEvent) {
    when (event) {
      MuscleDeepDiveUiEvent.BackClicked -> _effects.tryEmit(MuscleDeepDiveUiEffect.NavigateBack)
      MuscleDeepDiveUiEvent.RetryObserve -> startObserving()
      MuscleDeepDiveUiEvent.DismissActionError -> _uiState.update { it.copy(actionErrorMessage = null) }

      is MuscleDeepDiveUiEvent.SelectMuscle -> {
        if (selectedMuscleFlow.value != event.muscleId) {
          selectedMuscleFlow.value = event.muscleId
          subRegionEditorFlow.value = null
          selectedExerciseIdFlow.value = null
          selectedPinnedTupleFlow.value = null
        }
      }

      is MuscleDeepDiveUiEvent.SelectTab -> activeTabFlow.value = event.tab

      is MuscleDeepDiveUiEvent.ToggleHeroMetric -> {
        activeHeroMetricsFlow.update { current ->
          if (event.metric in current) current - event.metric else current + event.metric
        }
      }

      MuscleDeepDiveUiEvent.ToggleNormalized -> normalizedFlow.update { !it }
      is MuscleDeepDiveUiEvent.SelectTimeframe -> timeframeFlow.value = event.timeframe
      MuscleDeepDiveUiEvent.ToggleOverlayBodyweight -> handleToggleOverlayBodyweight()
      is MuscleDeepDiveUiEvent.BodyweightSavedResult -> {
        if (event.saved) overlayBodyweightFlow.value = true
      }

      is MuscleDeepDiveUiEvent.SelectSubRegionWindow -> subRegionWindowFlow.value = event.window
      MuscleDeepDiveUiEvent.OpenSubRegionEditor -> {
        val dd = latestDeepDive ?: return
        subRegionEditorFlow.value = MuscleDeepDiveSubRegionHelper.openEditor(
          dd.muscleId, dd.subRegionBalance, latestPreferences.subRegionTargetSharesMap,
        )
      }
      MuscleDeepDiveUiEvent.CloseSubRegionEditor -> subRegionEditorFlow.value = null
      is MuscleDeepDiveUiEvent.UpdateSubRegionPct -> {
        subRegionEditorFlow.update { ed ->
          ed?.let { MuscleDeepDiveSubRegionHelper.updateInput(it, event.subRegion, event.pctText) }
        }
      }
      MuscleDeepDiveUiEvent.SaveSubRegionTargets -> saveSubRegionTargets()
      MuscleDeepDiveUiEvent.ResetSubRegionTargetsToDefaults -> resetSubRegionTargets()

      is MuscleDeepDiveUiEvent.SetManualReferenceOverride -> setManualOverride(event.exerciseId)
      MuscleDeepDiveUiEvent.ClearManualReferenceOverride -> setManualOverride(null)
      is MuscleDeepDiveUiEvent.OpenCalibrationInspector -> calibrationInspectorOpenFlow.value = event.open

      is MuscleDeepDiveUiEvent.ExerciseSearchQueryChanged -> searchQueryFlow.value = event.query
      is MuscleDeepDiveUiEvent.SelectExercise -> {
        selectedExerciseIdFlow.value = event.exerciseId
        selectedPinnedTupleFlow.value = null
        if (event.switchToTab) activeTabFlow.value = DeepDiveTab.PER_EXERCISE
      }
      is MuscleDeepDiveUiEvent.SelectPinnedTuple -> selectedPinnedTupleFlow.value = event.tupleKey
    }
  }

  private fun observeBodyweightSavedResult() {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle.getStateFlow<Boolean?>(NavResultKeys.RESULT_BODYWEIGHT_SAVED, null)
        .collect { saved ->
          if (saved == true) {
            savedStateHandle[NavResultKeys.RESULT_BODYWEIGHT_SAVED] = null
            overlayBodyweightFlow.value = true
          }
        }
    }
  }

  private fun startObserving() {
    observeJob?.cancel()
    _uiState.update { it.copy(loadState = UiLoadState.Loading) }

    observeJob = viewModelScope.launch(dispatchers.main) {
      MuscleDeepDiveStreamBuilder.buildStream(
        observeDataLabUseCase = observeDataLabUseCase,
        bodyweightStore = bodyweightStore,
        exerciseStore = exerciseStore,
        preferencesStore = preferencesStore,
        selectedMuscleFlow = selectedMuscleFlow,
        subRegionWindowFlow = subRegionWindowFlow,
        normalizedFlow = normalizedFlow,
        timeframeFlow = timeframeFlow,
        activeTabFlow = activeTabFlow,
        activeHeroMetricsFlow = activeHeroMetricsFlow,
        overlayBodyweightFlow = overlayBodyweightFlow,
        subRegionEditorFlow = subRegionEditorFlow,
        searchQueryFlow = searchQueryFlow,
        selectedExerciseIdFlow = selectedExerciseIdFlow,
        selectedPinnedTupleFlow = selectedPinnedTupleFlow,
        calibrationInspectorOpenFlow = calibrationInspectorOpenFlow,
        isSubmittingFlow = isSubmittingFlow,
      )
        .flowOn(dispatchers.default)
        .catch { throwable ->
          _uiState.update {
            it.copy(
              loadState = UiLoadState.Error(
                message = throwable.message ?: "Unable to load muscle deep-dive.",
                retryLabel = "Retry",
              ),
            )
          }
        }
        .collect { emission ->
          latestDeepDive = emission.deepDive
          latestPreferences = emission.prefs
          latestHasBodyweight = emission.hasBodyweight
          _uiState.update { it.copy(loadState = UiLoadState.Success(emission.content)) }
        }
    }
  }

  private fun handleToggleOverlayBodyweight() {
    if (overlayBodyweightFlow.value) {
      overlayBodyweightFlow.value = false
    } else if (latestHasBodyweight) {
      overlayBodyweightFlow.value = true
    } else {
      _effects.tryEmit(
        MuscleDeepDiveUiEffect.Navigate(
          NavRoute.QuickBodyweightModal(callerContext = BodyweightCallerContext.DATA_LAB),
        ),
      )
    }
  }

  private fun saveSubRegionTargets() {
    val editor = subRegionEditorFlow.value ?: return
    val validated = MuscleDeepDiveSubRegionHelper.validate(editor.inputs)
    subRegionEditorFlow.value = validated
    val shares = MuscleDeepDiveSubRegionHelper.toSharesMapOrNull(validated) ?: return
    val muscle = selectedMuscleFlow.value
    runSubmittingAction(onSuccess = { subRegionEditorFlow.value = null }) {
      observeDataLabUseCase.updateSubRegionTargets(muscle, shares)
    }
  }

  private fun resetSubRegionTargets() {
    val muscle = selectedMuscleFlow.value
    val resetEditor = MuscleDeepDiveSubRegionHelper.resetToDefaults(muscle)
    subRegionEditorFlow.value = resetEditor
    val shares = MuscleDeepDiveSubRegionHelper.toSharesMapOrNull(resetEditor) ?: return
    runSubmittingAction {
      observeDataLabUseCase.updateSubRegionTargets(muscle, shares)
    }
  }

  private fun setManualOverride(exerciseId: String?) {
    val dd = latestDeepDive ?: return
    val unitClass = dd.calibrationInspector.anchorUnitClass
    runSubmittingAction {
      observeDataLabUseCase.setManualReferenceOverride(dd.muscleId, unitClass, exerciseId)
    }
  }

  private fun runSubmittingAction(
    onSuccess: () -> Unit = {},
    block: suspend () -> AppResult<Unit>,
  ) {
    isSubmittingFlow.value = true
    _uiState.update { it.copy(actionErrorMessage = null) }
    viewModelScope.launch(dispatchers.io) {
      when (val result = block()) {
        is AppResult.Ok -> {
          isSubmittingFlow.value = false
          onSuccess()
        }
        is AppResult.Err -> {
          isSubmittingFlow.value = false
          _uiState.update { it.copy(actionErrorMessage = MuscleDeepDiveUiMapper.formatError(result.error)) }
        }
      }
    }
  }
}
