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
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SiConversions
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
      StationPresetUiEvent.RetryLoad -> {
        initializedForm = false
        loadInitial()
      }

      StationPresetUiEvent.DismissClicked -> _effects.tryEmit(StationPresetUiEffect.Dismissed)
      is StationPresetUiEvent.PresetNameChanged -> updateContent {
        it.copy(presetNameInput = event.text, presetNameError = null, submitError = null)
      }

      is StationPresetUiEvent.LoadModeSelected -> updateAndRecompute { it.copy(loadMode = event.loadMode) }
      is StationPresetUiEvent.PulleyRatioChanged -> updateAndRecompute { it.copy(pulleyRatioInput = event.text) }
      is StationPresetUiEvent.BaseWeightChanged -> updateAndRecompute { it.copy(baseWeightInput = event.text) }
      is StationPresetUiEvent.IncrementStepChanged -> updateAndRecompute { it.copy(incrementStepInput = event.text) }
      is StationPresetUiEvent.InputUnitSelected -> updateAndRecompute { it.copy(inputUnit = event.inputUnit) }
      is StationPresetUiEvent.PreviewRawInputChanged -> updateAndRecompute { it.copy(previewRawInput = event.text) }
      is StationPresetUiEvent.BodyweightRelativePreviewToggled -> updateAndRecompute {
        it.copy(isBodyweightRelative = event.enabled)
      }

      StationPresetUiEvent.ApplyStandardDefaultClicked -> applyStandardDefault()
      is StationPresetUiEvent.SelectPresetClicked -> applyPresetToForm(event.presetId, forEdit = false)
      is StationPresetUiEvent.EditPresetClicked -> applyPresetToForm(event.presetId, forEdit = true)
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
      val today = clockProvider.currentLocalDate()
      val bwPage = bodyweightStore.getBodyweightPage(cursor = null, limit = 50)
      val bwEffKg = BodyweightEff.compute(today, bwPage.items)?.bwEffKg

      combine(
        exerciseStore.observeStationPresets(),
        preferencesStore.observePreferences(),
      ) { presets, prefs -> presets to prefs.unitSystem }
        .flowOn(dispatchers.io)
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
            buildInitialContent(draftInfo, bwEffKg, bwLabel, unitSystem, presets)
          } else {
            existing.copy(
              bwEffKg = bwEffKg,
              bwEffLabel = bwLabel,
              presets = presets.map { StationPresetUiMapper.mapPresetRow(it, existing.selectedPresetId) },
            )
          }
          _uiState.value = StationPresetUiState(loadState = UiLoadState.Success(recomputeDerived(baseContent)))
        }
    }
  }

  private fun buildInitialContent(
    draftInfo: StationPresetActionsHandler.DraftStationContext?,
    bwEffKg: Double?,
    bwLabel: String?,
    unitSystem: UnitSystem,
    presets: List<StationPreset>,
  ): StationPresetContent {
    val snap = draftInfo?.snapshot
    val unit = snap?.inputUnit ?: if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    val baseWeight = snap?.let { SiConversions.siToInput(it.baseWeightSi, it.inputUnit) } ?: 0.0
    val step = snap?.incrementStep ?: if (unit == InputUnit.KG) 2.5 else 5.0
    val previewAnchor = draftInfo?.previewRawAnchor ?: if (draftInfo?.isBodyweightRelative == true) 0.0 else 45.0
    return StationPresetContent(
      mode = mode,
      draftExerciseId = draftExerciseId,
      selectedPresetId = snap?.presetId,
      presetNameInput = snap?.presetName.orEmpty(),
      loadMode = snap?.loadMode ?: LoadMode.TOTAL,
      pulleyRatioInput = StationPresetUiMapper.formatDecimal(snap?.pulleyRatio ?: 1.0),
      baseWeightInput = StationPresetUiMapper.formatDecimal(baseWeight),
      incrementStepInput = StationPresetUiMapper.formatDecimal(step),
      inputUnit = unit,
      previewRawInput = StationPresetUiMapper.formatDecimal(previewAnchor),
      isBodyweightRelative = draftInfo?.isBodyweightRelative ?: false,
      isBodyweightToggleAllowed = draftInfo == null,
      bwEffKg = bwEffKg,
      bwEffLabel = bwLabel,
      presets = presets.map { StationPresetUiMapper.mapPresetRow(it, snap?.presetId) },
    )
  }

  private fun applyStandardDefault() {
    val unit = if (latestUnitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    val step = if (unit == InputUnit.KG) "2.5" else "5"
    updateAndRecompute {
      it.copy(
        editingPresetId = null,
        selectedPresetId = null,
        presetNameInput = "Standard (1:1, Total)",
        loadMode = LoadMode.TOTAL,
        pulleyRatioInput = "1.0",
        baseWeightInput = "0",
        incrementStepInput = step,
        inputUnit = unit,
        presets = latestPresets.map { p -> StationPresetUiMapper.mapPresetRow(p, null) },
      )
    }
  }

  private fun applyPresetToForm(presetId: String, forEdit: Boolean) {
    val preset = latestPresets.firstOrNull { it.id == presetId } ?: return
    updateAndRecompute {
      it.copy(
        editingPresetId = if (forEdit) preset.id else null,
        selectedPresetId = preset.id,
        presetNameInput = preset.name,
        loadMode = preset.loadMode,
        pulleyRatioInput = StationPresetUiMapper.formatDecimal(preset.pulleyRatio),
        baseWeightInput = StationPresetUiMapper.formatDecimal(preset.baseWeight),
        incrementStepInput = StationPresetUiMapper.formatDecimal(preset.incrementStep),
        inputUnit = preset.inputUnit,
        presetNameError = null,
        presets = latestPresets.map { p -> StationPresetUiMapper.mapPresetRow(p, preset.id) },
      )
    }
  }

  private fun recomputeDerived(content: StationPresetContent): StationPresetContent {
    val form = StationPresetUiMapper.validateStationForm(
      content.pulleyRatioInput, content.baseWeightInput, content.incrementStepInput,
    )
    val preview = StationPresetUiMapper.computeEffectiveLoadPreview(
      previewRawText = content.previewRawInput,
      pulleyRatio = form.pulleyRatio ?: 1.0,
      baseWeight = form.baseWeight ?: 0.0,
      loadMode = content.loadMode,
      inputUnit = content.inputUnit,
      isBodyweightRelative = content.isBodyweightRelative,
      bwEffKg = content.bwEffKg,
      unitSystem = latestUnitSystem,
    )
    val plateBreakdown = StationPresetUiMapper.computePlateBreakdown(
      previewRawText = content.previewRawInput,
      baseWeightText = content.baseWeightInput,
      inputUnit = content.inputUnit,
    )
    return content.copy(
      pulleyRatioError = form.pulleyRatioError,
      baseWeightError = form.baseWeightError,
      incrementStepError = form.incrementStepError,
      effectiveLoadSi = preview.effectiveLoadSi,
      effectiveLoadDisplay = preview.effectiveLoadDisplay,
      isClampedToZero = preview.isClampedToZero,
      previewRawError = preview.previewRawError,
      plateBreakdown = plateBreakdown,
      submitError = null,
    )
  }

  private inline fun updateAndRecompute(transform: (StationPresetContent) -> StationPresetContent) {
    updateContent { current -> recomputeDerived(transform(current)) }
  }

  private fun currentContent(): StationPresetContent? = (_uiState.value.loadState as? UiLoadState.Success)?.data

  private inline fun updateContent(transform: (StationPresetContent) -> StationPresetContent) {
    _uiState.update { state ->
      val current = state.loadState
      if (current is UiLoadState.Success) state.copy(loadState = UiLoadState.Success(transform(current.data))) else state
    }
  }
}
