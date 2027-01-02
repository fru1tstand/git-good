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
import me.fru1t.gitgood.core.contracts.library.ManageStationPresetUseCase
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
  manageStationPresetUseCase: ManageStationPresetUseCase,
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
    manageStationPresetUseCase = manageStationPresetUseCase,
    dispatchers = dispatchers,
    scope = viewModelScope,
    latestPresets = { latestPresets },
    latestUnitSystem = { latestUnitSystem },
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
      StationPresetUiEvent.OpenManageClicked -> updateContent {
        StationPresetStateHelpers.refreshGroups(
          it.copy(activeView = StationSheetView.MANAGE, submitError = null),
          latestPresets,
          latestUnitSystem,
        )
      }
      StationPresetUiEvent.BackToPickerClicked -> updateContent {
        if (!it.canReturnToPicker) it else StationPresetStateHelpers.refreshGroups(
          it.copy(activeView = StationSheetView.PICKER, submitError = null),
          latestPresets,
          latestUnitSystem,
        )
      }
      StationPresetUiEvent.NewStationClicked -> updateAndRecompute {
        StationPresetStateHelpers.withNewStationEditor(it, latestUnitSystem)
      }
      StationPresetUiEvent.CancelEditorClicked -> updateContent {
        StationPresetStateHelpers.refreshGroups(
          it.copy(activeView = it.editorReturnView, editingPresetId = null, submitError = null),
          latestPresets,
          latestUnitSystem,
        )
      }
      StationPresetUiEvent.ToggleShowHiddenClicked -> updateContent {
        StationPresetStateHelpers.refreshGroups(
          it.copy(showHidden = !it.showHidden),
          latestPresets,
          latestUnitSystem,
        )
      }
      is StationPresetUiEvent.SelectPresetClicked -> updateContent {
        val next = it.copy(selectedPresetId = event.presetId, submitError = null)
        StationPresetStateHelpers.refreshGroups(next, latestPresets, latestUnitSystem)
      }
      is StationPresetUiEvent.EditPresetClicked -> latestPresets.firstOrNull { it.id == event.presetId }?.let { preset ->
        updateAndRecompute {
          StationPresetStateHelpers.withEditPresetEditor(it, preset, latestUnitSystem)
        }
      }
      is StationPresetUiEvent.RequestHidePresetClicked -> actions.requestUsageConfirm(event.presetId, requestedDelete = false)
      is StationPresetUiEvent.RequestDeletePresetClicked -> actions.requestUsageConfirm(event.presetId, requestedDelete = true)
      is StationPresetUiEvent.UnhidePresetClicked -> actions.unhidePreset(event.presetId)
      StationPresetUiEvent.ConfirmUsageActionClicked -> actions.confirmUsageAction()
      StationPresetUiEvent.DismissUsageConfirmClicked -> updateContent { it.copy(pendingUsageConfirm = null) }
      is StationPresetUiEvent.PresetNameChanged -> updateContent {
        it.copy(presetNameInput = event.text, presetNameError = null, submitError = null)
      }
      is StationPresetUiEvent.CategorySelected -> updateContent { cur ->
        val oldDefaults = StationPresetUiMapper.equipmentTypesForCategory(cur.editorCategory)
        val newTypes = if (cur.editingPresetId == null && cur.exerciseEquipmentType == null &&
          (cur.editorSupportedTypes.isEmpty() || cur.editorSupportedTypes == oldDefaults)
        ) {
          StationPresetUiMapper.equipmentTypesForCategory(event.category)
        } else {
          cur.editorSupportedTypes
        }
        cur.copy(editorCategory = event.category, editorSupportedTypes = newTypes, supportedTypesError = null)
      }
      is StationPresetUiEvent.ToggleSupportedEquipmentType -> updateContent { cur ->
        val next = if (event.equipmentType in cur.editorSupportedTypes) {
          cur.editorSupportedTypes - event.equipmentType
        } else {
          cur.editorSupportedTypes + event.equipmentType
        }
        cur.copy(editorSupportedTypes = next, supportedTypesError = null)
      }
      StationPresetUiEvent.ToggleShowAllEquipmentTypes -> updateContent {
        it.copy(editorShowAllEquipmentTypes = !it.editorShowAllEquipmentTypes)
      }
      is StationPresetUiEvent.PulleyRatioChanged -> updateAndRecompute { it.copy(pulleyRatioInput = event.text) }
      is StationPresetUiEvent.BaseWeightChanged -> updateAndRecompute { it.copy(baseWeightInput = event.text) }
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
        )
      }
      is StationPresetUiEvent.PreviewRawInputChanged -> updateAndRecompute { it.copy(previewRawInput = event.text) }
      is StationPresetUiEvent.BodyweightRelativePreviewToggled -> updateAndRecompute {
        it.copy(isBodyweightRelative = event.enabled, exerciseBodyweightFraction = if (event.enabled) 1.0 else 0.0)
      }
      StationPresetUiEvent.SavePresetClicked -> actions.savePreset()
      StationPresetUiEvent.ApplyOrDoneClicked -> actions.submitApplyOrDone()
    }
  }

  private fun loadInitial() {
    loadJob?.cancel()
    _uiState.value = StationPresetUiState(loadState = UiLoadState.Loading)
    loadJob = viewModelScope.launch(dispatchers.io) {
      val exerciseContext = actions.loadExerciseContext(draftExerciseId, navArgs)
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
              mode = mode,
              draftExerciseId = draftExerciseId,
              context = exerciseContext,
              bwEffKg = bwEffKg,
              bwLabel = bwLabel,
              unitSystem = unitSystem,
              presets = presets,
            )
          } else {
            StationPresetStateHelpers.refreshGroups(
              existing.copy(bwEffKg = bwEffKg, bwEffLabel = bwLabel),
              presets,
              unitSystem,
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
