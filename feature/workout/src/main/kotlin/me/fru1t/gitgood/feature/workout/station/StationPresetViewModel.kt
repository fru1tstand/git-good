package me.fru1t.gitgood.feature.workout.station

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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.character.BodyweightStore
import me.fru1t.gitgood.core.contracts.common.ClockProvider
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.contracts.workout.DraftStore
import me.fru1t.gitgood.core.contracts.workout.MutateDraftUseCase
import me.fru1t.gitgood.core.model.BodyweightEff
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.UnitFormatters

@HiltViewModel
class StationPresetViewModel @Inject constructor(
  private val exerciseStore: ExerciseStore,
  draftStore: DraftStore,
  private val bodyweightStore: BodyweightStore,
  private val preferencesStore: PreferencesStore,
  mutateDraftUseCase: MutateDraftUseCase,
  private val clockProvider: ClockProvider,
  savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val navArgs: NavRoute.StationPresetSheet? =
    runCatching { savedStateHandle.toRoute<NavRoute.StationPresetSheet>() }.getOrNull()

  private val mode: StationSheetMode =
    when (val raw = savedStateHandle.get<Any?>("mode")) {
      is StationSheetMode -> raw
      is String -> runCatching { StationSheetMode.valueOf(raw) }.getOrNull()
      else -> null
    } ?: navArgs?.mode ?: StationSheetMode.LIBRARY_MANAGE

  private val draftExerciseId: String? =
    savedStateHandle.get<String>("draftExerciseId") ?: navArgs?.draftExerciseId

  private val _uiState = MutableStateFlow(StationPresetUiState())
  val uiState: StateFlow<StationPresetUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<StationPresetUiEffect>(extraBufferCapacity = 8)
  val effects: SharedFlow<StationPresetUiEffect> = _effects.asSharedFlow()

  private var latestPresets: List<StationPreset> = emptyList()
  private var latestUnitSystem: UnitSystem = UnitSystem.IMPERIAL
  private var loadJob: Job? = null
  private var initializedForm = false

  private val actions = StationPresetActionsHandler(
    exerciseStore = exerciseStore,
    draftStore = draftStore,
    mutateDraftUseCase = mutateDraftUseCase,
    dispatchers = dispatchers,
    scope = viewModelScope,
    currentContent = ::currentContent,
    updateContent = ::updateContent,
    emitEffect = { _effects.tryEmit(it) },
  )

  init {
    loadInitial()
  }

  fun onEvent(event: StationPresetUiEvent) {
    when (event) {
      StationPresetUiEvent.RetryLoad -> { initializedForm = false; loadInitial() }
      StationPresetUiEvent.DismissClicked -> _effects.tryEmit(StationPresetUiEffect.Dismissed)
      is StationPresetUiEvent.PresetNameChanged -> updateContent {
        it.copy(presetNameInput = event.text, presetNameError = null, submitError = null)
      }
      is StationPresetUiEvent.ImplementCountSelected -> updateAndRecompute {
        it.copy(implementCount = event.implementCount.coerceIn(1, 2))
      }
      is StationPresetUiEvent.PulleyRatioChanged -> updateAndRecompute { it.copy(pulleyRatioInput = event.text) }
      is StationPresetUiEvent.BaseWeightChanged -> updateAndRecompute {
        val baseVal = event.text.trim().toDoubleOrNull() ?: 0.0
        val nextBar = if (baseVal > 0.0) 0.0 else it.selectedBarWeight
        it.copy(baseWeightInput = event.text, selectedBarWeight = nextBar)
      }
      is StationPresetUiEvent.IncrementStepChanged -> updateAndRecompute {
        val existing = it.stepsByUnit[it.inputUnit] ?: UnitStepInputs()
        it.copy(
          incrementStepInput = event.text,
          stepsByUnit = it.stepsByUnit + (it.inputUnit to existing.copy(fineInput = event.text)),
        )
      }
      is StationPresetUiEvent.LargeIncrementStepChanged -> updateAndRecompute {
        val existing = it.stepsByUnit[it.inputUnit] ?: UnitStepInputs()
        it.copy(
          largeIncrementStepInput = event.text,
          stepsByUnit = it.stepsByUnit + (it.inputUnit to existing.copy(largeInput = event.text)),
        )
      }
      is StationPresetUiEvent.UnitStepsChanged -> updateAndRecompute {
        val updated = it.stepsByUnit + (event.unit to UnitStepInputs(event.fineText, event.largeText))
        if (event.unit == it.inputUnit) {
          it.copy(stepsByUnit = updated, incrementStepInput = event.fineText, largeIncrementStepInput = event.largeText)
        } else {
          it.copy(stepsByUnit = updated)
        }
      }
      is StationPresetUiEvent.InputUnitSelected -> updateAndRecompute {
        val steps = it.stepsByUnit[event.inputUnit]
        val fine = steps?.fineInput ?: if (event.inputUnit == InputUnit.KG) "2.5" else "5"
        it.copy(
          inputUnit = event.inputUnit,
          incrementStepInput = fine,
          largeIncrementStepInput = steps?.largeInput ?: "",
          selectedBarWeight = StationPresetUiMapper.defaultBarWeight(event.inputUnit),
        )
      }
      is StationPresetUiEvent.PreviewRawInputChanged -> updateAndRecompute { it.copy(previewRawInput = event.text) }
      is StationPresetUiEvent.BodyweightRelativePreviewToggled -> updateAndRecompute {
        it.copy(isBodyweightRelative = event.enabled, exerciseBodyweightFraction = if (event.enabled) 1.0 else 0.0)
      }
      is StationPresetUiEvent.BarWeightSelected -> updateAndRecompute {
        it.copy(selectedBarWeight = event.barWeight.coerceAtLeast(0.0))
      }
      StationPresetUiEvent.ApplyStandardDefaultClicked -> updateAndRecompute {
        StationPresetStateHelpers.withStandardDefault(it, latestUnitSystem, latestPresets)
      }
      is StationPresetUiEvent.SelectPresetClicked -> latestPresets.firstOrNull { it.id == event.presetId }?.let { preset ->
        updateAndRecompute { StationPresetStateHelpers.withAppliedPreset(it, preset, forEdit = false, latestPresets) }
      }
      is StationPresetUiEvent.EditPresetClicked -> latestPresets.firstOrNull { it.id == event.presetId }?.let { preset ->
        updateAndRecompute { StationPresetStateHelpers.withAppliedPreset(it, preset, forEdit = true, latestPresets) }
      }
      is StationPresetUiEvent.DeletePresetClicked -> actions.deletePreset(event.presetId)
      StationPresetUiEvent.ClearPresetSelectionClicked -> updateAndRecompute {
        it.copy(editingPresetId = null, selectedPresetId = null, presetNameInput = "", presetNameError = null)
      }
      StationPresetUiEvent.SavePresetClicked -> actions.savePreset()
      StationPresetUiEvent.TogglePlateCalculator -> updateContent {
        it.copy(plateBreakdownExpanded = !it.plateBreakdownExpanded)
      }
      StationPresetUiEvent.ApplyOrDoneClicked -> actions.submitApplyOrDone()
    }
  }

  private fun loadInitial() {
    loadJob?.cancel()
    _uiState.value = StationPresetUiState(loadState = UiLoadState.Loading)
    loadJob = viewModelScope.launch(dispatchers.io) {
      val draftInfo = actions.loadDraftExerciseContext(draftExerciseId)
      val bwPage = bodyweightStore.getBodyweightPage(cursor = null, limit = 50)
      val bwEffKg = BodyweightEff.compute(clockProvider.currentLocalDate(), bwPage.items)?.bwEffKg

      combine(exerciseStore.observeStationPresets(), preferencesStore.observePreferences()) { presets, prefs ->
        presets to prefs.unitSystem
      }.flowOn(dispatchers.io)
        .catch { err ->
          _uiState.value = StationPresetUiState(
            loadState = UiLoadState.Error(err.message ?: "Unable to load station presets.", retryLabel = "Retry"),
          )
        }
        .collect { (presets, unitSystem) ->
          latestPresets = presets
          latestUnitSystem = unitSystem
          val bwLabel = bwEffKg?.let { UnitFormatters.formatWeight(it, unitSystem) }
          val existing = currentContent()
          val baseContent = if (!initializedForm || existing == null) {
            initializedForm = true
            StationPresetStateHelpers.buildInitialContent(
              mode, draftExerciseId, draftInfo, bwEffKg, bwLabel, unitSystem, presets,
            )
          } else {
            existing.copy(
              bwEffKg = bwEffKg,
              bwEffLabel = bwLabel,
              presets = presets.map { StationPresetUiMapper.mapPresetRow(it, existing.selectedPresetId) },
            )
          }
          _uiState.value = StationPresetUiState(
            loadState = UiLoadState.Success(StationPresetStateHelpers.recomputeDerived(baseContent, unitSystem)),
          )
        }
    }
  }

  private inline fun updateAndRecompute(transform: (StationPresetContent) -> StationPresetContent) {
    updateContent { current -> StationPresetStateHelpers.recomputeDerived(transform(current), latestUnitSystem) }
  }

  private fun currentContent(): StationPresetContent? = (_uiState.value.loadState as? UiLoadState.Success)?.data

  private inline fun updateContent(transform: (StationPresetContent) -> StationPresetContent) {
    _uiState.update { state ->
      val current = state.loadState
      if (current is UiLoadState.Success) state.copy(loadState = UiLoadState.Success(transform(current.data))) else state
    }
  }
}
