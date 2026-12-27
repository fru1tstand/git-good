package me.fru1t.gitgood.feature.workout.station

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.ui.UiLoadState

@Immutable
data class StationPresetUiState(
  val loadState: UiLoadState<StationPresetContent> = UiLoadState.Loading,
)

@Immutable
data class UnitStepInputs(
  val fineInput: String = "",
  val largeInput: String = "",
)

@Immutable
data class StationPresetContent(
  val mode: StationSheetMode,
  val draftExerciseId: String? = null,
  val editingPresetId: String? = null,
  val selectedPresetId: String? = null,
  val presetNameInput: String = "",
  val implementCount: Int = 1,
  val pulleyRatioInput: String = "1.0",
  val baseWeightInput: String = "0",
  val incrementStepInput: String = "5",
  val largeIncrementStepInput: String = "50",
  val inputUnit: InputUnit = InputUnit.LB,
  val stepsByUnit: Map<InputUnit, UnitStepInputs> = mapOf(
    InputUnit.LB to UnitStepInputs(fineInput = "5", largeInput = "50"),
    InputUnit.KG to UnitStepInputs(fineInput = "2.5", largeInput = "20"),
  ),
  val exerciseLoadMode: LoadMode = LoadMode.COMBINED_BILATERAL,
  val exerciseBodyweightFraction: Double = 0.0,
  val previewRawInput: String = "45",
  val isBodyweightRelative: Boolean = false,
  val isBodyweightToggleAllowed: Boolean = true,
  val bwEffKg: Double? = null,
  val bwEffLabel: String? = null,
  val effectiveLoadSi: Double = 0.0,
  val perSideEffectiveLoadSi: Double = 0.0,
  val effectiveLoadDisplay: String = "0 lb",
  val perSideEffectiveLoadDisplay: String = "0 lb",
  val isClampedToZero: Boolean = false,
  val pulleyRatioError: String? = null,
  val baseWeightError: String? = null,
  val incrementStepError: String? = null,
  val presetNameError: String? = null,
  val previewRawError: String? = null,
  val submitError: String? = null,
  val presets: List<StationPresetRowUi> = emptyList(),
  val selectedBarWeight: Double = 45.0,
  val plateBreakdownExpanded: Boolean = false,
  val plateBreakdown: PlateBreakdownUi = PlateBreakdownUi(),
  val isSaving: Boolean = false,
)

@Immutable
data class StationPresetRowUi(
  val id: String,
  val name: String,
  val summaryLabel: String,
  val isSelected: Boolean,
)

@Immutable
data class PlateBreakdownUi(
  val isSupported: Boolean = true,
  val perSidePlates: List<Pair<String, Int>> = emptyList(),
  val perSideTotalLabel: String = "0",
  val barWeightLabel: String? = null,
  val remainderLabel: String? = null,
  val message: String? = null,
)

sealed interface StationPresetUiEvent {
  data object RetryLoad : StationPresetUiEvent
  data object DismissClicked : StationPresetUiEvent
  data class PresetNameChanged(val text: String) : StationPresetUiEvent
  data class ImplementCountSelected(val implementCount: Int) : StationPresetUiEvent
  data class PulleyRatioChanged(val text: String) : StationPresetUiEvent
  data class BaseWeightChanged(val text: String) : StationPresetUiEvent
  data class IncrementStepChanged(val text: String) : StationPresetUiEvent
  data class LargeIncrementStepChanged(val text: String) : StationPresetUiEvent
  data class UnitStepsChanged(
    val unit: InputUnit,
    val fineText: String,
    val largeText: String,
  ) : StationPresetUiEvent

  data class InputUnitSelected(val inputUnit: InputUnit) : StationPresetUiEvent
  data class PreviewRawInputChanged(val text: String) : StationPresetUiEvent
  data class BodyweightRelativePreviewToggled(val enabled: Boolean) : StationPresetUiEvent
  data class BarWeightSelected(val barWeight: Double) : StationPresetUiEvent
  data object ApplyStandardDefaultClicked : StationPresetUiEvent
  data class SelectPresetClicked(val presetId: String) : StationPresetUiEvent
  data class EditPresetClicked(val presetId: String) : StationPresetUiEvent
  data class DeletePresetClicked(val presetId: String) : StationPresetUiEvent
  data object ClearPresetSelectionClicked : StationPresetUiEvent
  data object SavePresetClicked : StationPresetUiEvent
  data object TogglePlateCalculator : StationPresetUiEvent
  data object ApplyOrDoneClicked : StationPresetUiEvent
}

sealed interface StationPresetUiEffect {
  data class CompletedWithSnapshot(
    val resultKey: String,
    val snapshotJson: String,
    val presetId: String?,
  ) : StationPresetUiEffect

  data object Dismissed : StationPresetUiEffect
  data class ShowMessage(val message: String) : StationPresetUiEffect
}
