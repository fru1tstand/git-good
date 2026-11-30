package me.fru1t.gitgood.feature.library.editor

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
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.contracts.common.DispatcherProvider
import me.fru1t.gitgood.core.contracts.library.ExerciseDetail
import me.fru1t.gitgood.core.contracts.library.ExerciseStore
import me.fru1t.gitgood.core.contracts.library.ManageExerciseUseCase
import me.fru1t.gitgood.core.contracts.nav.NavResultKeys
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.contracts.settings.PreferencesStore
import me.fru1t.gitgood.core.model.ExerciseVersion
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.UiLoadState

/** ViewModel for View 29: Exercise Editor & Gemini AI Creator. */
@HiltViewModel
class ExerciseEditorViewModel @Inject constructor(
  private val exerciseStore: ExerciseStore,
  manageExerciseUseCase: ManageExerciseUseCase,
  private val preferencesStore: PreferencesStore,
  private val savedStateHandle: SavedStateHandle,
  private val dispatchers: DispatcherProvider,
) : ViewModel() {

  private val navArgs: NavRoute.ExerciseEditor? =
    runCatching { savedStateHandle.toRoute<NavRoute.ExerciseEditor>() }.getOrNull()

  private val exerciseId: String? =
    savedStateHandle.get<String>("exerciseId") ?: navArgs?.exerciseId

  private val seedName: String? =
    savedStateHandle.get<String>("seedName") ?: navArgs?.seedName

  private val seedMuscleId: MajorMuscleGroup? =
    when (val raw = savedStateHandle.get<Any?>("seedMuscleId")) {
      is MajorMuscleGroup -> raw
      is String -> runCatching { MajorMuscleGroup.valueOf(raw) }.getOrNull()
      else -> null
    } ?: navArgs?.seedMuscleId

  private val isMidWorkout: Boolean =
    when (val raw = savedStateHandle.get<Any?>("isMidWorkout")) {
      is Boolean -> raw
      is String -> raw.toBooleanStrictOrNull()
      else -> null
    } ?: navArgs?.isMidWorkout ?: false

  private val _uiState = MutableStateFlow(ExerciseEditorUiState())
  val uiState: StateFlow<ExerciseEditorUiState> = _uiState.asStateFlow()

  private val _effects = MutableSharedFlow<ExerciseEditorUiEffect>(extraBufferCapacity = 16)
  val effects: SharedFlow<ExerciseEditorUiEffect> = _effects.asSharedFlow()

  private var versions: List<ExerciseVersion> = emptyList()
  private var loadJob: Job? = null
  private var initializedForm = false

  private val actions = ExerciseEditorActionsHandler(
    exerciseStore = exerciseStore,
    manageExerciseUseCase = manageExerciseUseCase,
    dispatchers = dispatchers,
    scope = viewModelScope,
    uiState = _uiState,
    versionsProvider = { versions },
    emitEffect = { _effects.tryEmit(it) },
  )

  init {
    loadInitial()
    observeStationSnapshotResult()
  }

  fun onEvent(event: ExerciseEditorUiEvent) {
    when (event) {
      ExerciseEditorUiEvent.RetryLoad -> {
        initializedForm = false
        loadInitial()
      }
      ExerciseEditorUiEvent.CancelClicked -> _effects.tryEmit(ExerciseEditorUiEffect.NavigateBack)
      ExerciseEditorUiEvent.SaveClicked -> actions.saveExercise()

      is ExerciseEditorUiEvent.FreeformDescriptionChanged -> {
        actions.updateContent { it.copy(freeformDescription = event.text) }
        val c = actions.currentContent()
        actions.scheduleLocalDuplicateScan(c?.canonicalName.orEmpty(), event.text, exerciseId)
      }
      ExerciseEditorUiEvent.AssistWithGeminiClicked,
      ExerciseEditorUiEvent.RetryGeminiClicked -> actions.assistWithGemini()
      ExerciseEditorUiEvent.CancelGeminiClicked -> actions.cancelGemini()
      is ExerciseEditorUiEvent.UseDuplicateClicked -> actions.useDuplicate(event.exerciseId, event.isHidden)

      is ExerciseEditorUiEvent.CanonicalNameChanged -> {
        actions.updateContent {
          it.copy(canonicalName = event.text, validationErrors = it.validationErrors.copy(nameError = null))
        }
        val c = actions.currentContent()
        actions.scheduleLocalDuplicateScan(event.text, c?.freeformDescription.orEmpty(), exerciseId)
      }
      is ExerciseEditorUiEvent.SynonymsChanged -> actions.updateContent { it.copy(synonymsInput = event.text) }
      is ExerciseEditorUiEvent.MovementVerbSelected -> actions.updateContent { it.copy(movementVerb = event.verb) }
      is ExerciseEditorUiEvent.EquipmentTypeSelected -> actions.updateContent { it.copy(equipmentType = event.equipment) }
      is ExerciseEditorUiEvent.HiddenToggled -> actions.updateContent { it.copy(isHidden = event.hidden) }
      is ExerciseEditorUiEvent.BodyweightRelativeToggled -> actions.updateContent {
        it.copy(isBodyweightRelative = event.enabled)
      }
      is ExerciseEditorUiEvent.SetupNotesChanged -> actions.updateContent { it.copy(setupNotes = event.text) }
      is ExerciseEditorUiEvent.SystemicCostChanged -> actions.updateContent {
        it.copy(systemicCostInput = event.text, validationErrors = it.validationErrors.copy(systemicCostError = null))
      }

      ExerciseEditorUiEvent.OpenRestPickerClicked -> actions.updateContent { it.copy(isRestDialogVisible = true) }
      is ExerciseEditorUiEvent.RestSecondsConfirmed -> actions.updateContent {
        it.copy(defaultRestSeconds = event.seconds, isRestDialogVisible = false)
      }
      ExerciseEditorUiEvent.DismissRestPicker -> actions.updateContent { it.copy(isRestDialogVisible = false) }
      ExerciseEditorUiEvent.ClearRestOverrideClicked -> actions.updateContent { it.copy(defaultRestSeconds = null) }

      ExerciseEditorUiEvent.PickDefaultStationClicked -> _effects.tryEmit(
        ExerciseEditorUiEffect.Navigate(NavRoute.StationPresetSheet(mode = StationSheetMode.DEFAULT_PICK)),
      )
      ExerciseEditorUiEvent.ClearDefaultStationClicked -> actions.updateContent {
        it.copy(defaultStationPresetId = null, defaultStationLabel = null)
      }

      is ExerciseEditorUiEvent.FamilySelected -> actions.updateContent {
        ExerciseEditorStateBuilder.selectFamily(it, event.familyId)
      }
      ExerciseEditorUiEvent.OpenCreateFamilyDialog -> actions.updateContent {
        it.copy(isCreateFamilyDialogVisible = true, newFamilyReactive = it.reactiveDimension, newFamilyError = null)
      }
      is ExerciseEditorUiEvent.NewFamilyNameChanged -> actions.updateContent {
        it.copy(newFamilyNameInput = event.text, newFamilyError = null)
      }
      is ExerciseEditorUiEvent.NewFamilyReactiveSelected -> actions.updateContent {
        it.copy(newFamilyReactive = event.reactive)
      }
      ExerciseEditorUiEvent.ConfirmCreateFamily -> actions.createFamily()
      ExerciseEditorUiEvent.DismissCreateFamilyDialog -> actions.updateContent {
        it.copy(isCreateFamilyDialogVisible = false, newFamilyError = null)
      }

      is ExerciseEditorUiEvent.MuscleRoleSelected -> actions.updateContent {
        ExerciseEditorStateBuilder.selectMuscleRole(it, event.muscle, event.role)
      }
      is ExerciseEditorUiEvent.SecondaryWeightChanged -> actions.updateContent {
        val clamped = event.weight.coerceIn(0.25, 0.50)
        it.copy(muscleWeights = it.muscleWeights + (event.muscle to clamped))
      }
      is ExerciseEditorUiEvent.SubRegionPercentChanged -> actions.updateContent {
        ExerciseEditorStateBuilder.updateSubRegionPercent(it, event)
      }

      is ExerciseEditorUiEvent.AnchorDimensionSelected -> actions.updateContent {
        it.copy(
          anchorDimension = event.anchor,
          anchorUnitClass = ExerciseEditorValidation.defaultUnitClassFor(event.anchor),
          validationErrors = it.validationErrors.copy(profileError = null),
        )
      }
      is ExerciseEditorUiEvent.AnchorUnitClassSelected -> actions.updateContent {
        it.copy(anchorUnitClass = event.unitClass)
      }
      is ExerciseEditorUiEvent.ReactiveDimensionSelected -> actions.updateContent {
        ExerciseEditorStateBuilder.selectReactiveDimension(it, event.reactive)
      }
      is ExerciseEditorUiEvent.PinnedDimensionToggled -> actions.updateContent {
        ExerciseEditorStateBuilder.togglePinnedDimension(it, event.dimension)
      }

      ExerciseEditorUiEvent.ToggleVersionHistory -> actions.updateContent {
        it.copy(isVersionHistoryExpanded = !it.isVersionHistoryExpanded)
      }
      ExerciseEditorUiEvent.DismissSaveError -> actions.updateContent { it.copy(saveError = null) }
    }
  }

  private fun loadInitial() {
    loadJob?.cancel()
    _uiState.value = ExerciseEditorUiState(loadState = UiLoadState.Loading)
    loadJob = viewModelScope.launch(dispatchers.io) {
      val detail: ExerciseDetail? = exerciseId?.let { exerciseStore.getExerciseWithVersions(it) }
      if (exerciseId != null && detail == null) {
        _uiState.value = ExerciseEditorUiState(
          loadState = UiLoadState.Error("Exercise ($exerciseId) not found.", retryLabel = "Retry"),
        )
        return@launch
      }
      versions = detail?.versions.orEmpty()
      combine(
        exerciseStore.observeFamilies(),
        exerciseStore.observeStationPresets(),
        preferencesStore.observePreferences(),
      ) { families, presets, prefs -> Triple(families, presets, prefs.defaultRestSeconds) }
        .catch { err ->
          _uiState.value = ExerciseEditorUiState(
            loadState = UiLoadState.Error(err.message ?: "Unable to load exercise editor.", retryLabel = "Retry"),
          )
        }
        .collect { (families, presets, globalRest) ->
          val existing = actions.currentContent()
          val updated = if (!initializedForm || existing == null) {
            initializedForm = true
            ExerciseEditorStateBuilder.buildInitialContent(
              detail, seedName, seedMuscleId, isMidWorkout, families, presets, globalRest,
            )
          } else {
            val resolvedStation = existing.defaultStationLabel
              ?: existing.defaultStationPresetId?.let { id -> presets.firstOrNull { it.id == id }?.name }
            existing.copy(
              families = families,
              stationPresets = presets,
              globalDefaultRestSeconds = globalRest,
              defaultStationLabel = resolvedStation,
              familyId = existing.familyId ?: families.firstOrNull {
                it.reactiveDimension == existing.reactiveDimension
              }?.id ?: families.firstOrNull()?.id,
              versionHistory = versions.sortedByDescending { it.versionNum }.map { ver ->
                ExerciseEditorValidation.mapVersionRow(ver, detail?.commitsPerVersionId?.get(ver.id) ?: 0, families)
              },
            )
          }
          _uiState.value = ExerciseEditorUiState(loadState = UiLoadState.Success(updated))
          if (!seedName.isNullOrBlank() && exerciseId == null) {
            actions.scheduleLocalDuplicateScan(updated.canonicalName, updated.freeformDescription, null)
          }
        }
    }
  }

  private fun observeStationSnapshotResult() {
    viewModelScope.launch(dispatchers.main) {
      savedStateHandle
        .getStateFlow<String?>(NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT, null)
        .collect { rawJson ->
          if (!rawJson.isNullOrBlank()) {
            savedStateHandle.remove<String>(NavResultKeys.RESULT_SELECTED_STATION_SNAPSHOT)
            val snapshot = runCatching {
              Json.decodeFromString(StationSnapshot.serializer(), rawJson)
            }.getOrNull() ?: return@collect
            val label = snapshot.presetName?.takeIf { it.isNotBlank() }
              ?: "${snapshot.loadMode} · ${snapshot.pulleyRatio}x"
            actions.updateContent {
              it.copy(defaultStationPresetId = snapshot.presetId, defaultStationLabel = label)
            }
          }
        }
    }
  }
}
