package me.fru1t.gitgood.feature.workout.station

import androidx.compose.runtime.Immutable
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.ui.UiLoadState

/** Top-level UI state for View 9 (`StationPresetSheet`). */
@Immutable
data class StationPresetUiState(
  val loadState: UiLoadState<StationPresetContent> = UiLoadState.Loading,
)

/** Sub-view active inside [StationPresetScreenContent]. */
enum class StationSheetView {
  PICKER,
  MANAGE,
  EDITOR,
}

/** Semantic hardware micro-badge kind rendered icon-above-text on preset rows. */
enum class StationBadgeKind {
  PULLEY_1X,
  PULLEY_HALF,
  STEP_INCREMENT,
  BASE_WEIGHT,
}

@Immutable
data class StationHardwareBadgeUi(
  val kind: StationBadgeKind,
  val label: String,
)

@Immutable
data class StationPresetRowUi(
  val id: String,
  val name: String,
  val equipmentCategory: StationEquipmentCategory,
  val badges: List<StationHardwareBadgeUi>,
  val isSelected: Boolean,
  val isHidden: Boolean = false,
)

@Immutable
data class StationEquipmentGroupUi(
  val category: StationEquipmentCategory,
  val presets: List<StationPresetRowUi>,
)

@Immutable
data class VariantSetupUi(
  val exerciseName: String,
  val implementCount: Int,
  val loadModeLabel: String,
)

@Immutable
data class StationUsageConfirmDialogUi(
  val presetId: String,
  val presetName: String,
  val isDeleteAction: Boolean,
  val loggedSetCount: Int,
  val affectedExerciseNames: List<String>,
  val affectedTemplateNames: List<String>,
)

@Immutable
data class UnitStepInputs(
  val fineInput: String = "",
  val largeInput: String = "",
)

@Immutable
data class StationPresetContent(
  val mode: StationSheetMode,
  val activeView: StationSheetView = if (mode == StationSheetMode.LIBRARY_MANAGE) {
    StationSheetView.MANAGE
  } else {
    StationSheetView.PICKER
  },
  val editorReturnView: StationSheetView = activeView,
  val canReturnToPicker: Boolean = mode != StationSheetMode.LIBRARY_MANAGE,
  val draftExerciseId: String? = null,
  val exerciseId: String? = null,
  val exerciseEquipmentType: EquipmentType? = null,
  val exerciseNeedsDefaultPrompt: Boolean = false,
  val variantSetup: VariantSetupUi? = null,
  val selectedPresetId: String? = null,
  val showHidden: Boolean = false,
  val hiddenPresetsCount: Int = 0,
  val equipmentGroups: List<StationEquipmentGroupUi> = emptyList(),
  val editingPresetId: String? = null,
  val editorCategory: StationEquipmentCategory = StationEquipmentCategory.OTHER,
  val editorSupportedTypes: Set<EquipmentType> = emptySet(),
  val editorShowAllEquipmentTypes: Boolean = false,
  val presetNameInput: String = "",
  val pulleyRatioInput: String = "1.0",
  val baseWeightInput: String = "0",
  val incrementStepInput: String = "5",
  val largeIncrementStepInput: String = "50",
  val inputUnit: InputUnit = InputUnit.LB,
  val stepsByUnit: Map<InputUnit, UnitStepInputs> = mapOf(
    InputUnit.LB to UnitStepInputs(fineInput = "5", largeInput = "50"),
    InputUnit.KG to UnitStepInputs(fineInput = "2.5", largeInput = "20"),
  ),
  val exerciseImplementCount: Int = 1,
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
  val supportedTypesError: String? = null,
  val previewRawError: String? = null,
  val submitError: String? = null,
  val pendingUsageConfirm: StationUsageConfirmDialogUi? = null,
  val isSaving: Boolean = false,
)

sealed interface StationPresetUiEvent {
  data object RetryLoad : StationPresetUiEvent
  data object DismissClicked : StationPresetUiEvent
  data object OpenManageClicked : StationPresetUiEvent
  data object BackToPickerClicked : StationPresetUiEvent
  data object NewStationClicked : StationPresetUiEvent
  data object CancelEditorClicked : StationPresetUiEvent
  data object ToggleShowHiddenClicked : StationPresetUiEvent
  data class SelectPresetClicked(val presetId: String) : StationPresetUiEvent
  data class EditPresetClicked(val presetId: String) : StationPresetUiEvent
  data class RequestHidePresetClicked(val presetId: String) : StationPresetUiEvent
  data class RequestDeletePresetClicked(val presetId: String) : StationPresetUiEvent
  data class UnhidePresetClicked(val presetId: String) : StationPresetUiEvent
  data object ConfirmUsageActionClicked : StationPresetUiEvent
  data object DismissUsageConfirmClicked : StationPresetUiEvent
  data class PresetNameChanged(val text: String) : StationPresetUiEvent
  data class CategorySelected(val category: StationEquipmentCategory) : StationPresetUiEvent
  data class ToggleSupportedEquipmentType(val equipmentType: EquipmentType) : StationPresetUiEvent
  data object ToggleShowAllEquipmentTypes : StationPresetUiEvent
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
  data object SavePresetClicked : StationPresetUiEvent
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
