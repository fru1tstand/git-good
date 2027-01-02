package me.fru1t.gitgood.feature.workout.station

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val STATION_PREVIEW_BG = 0xFF0B0E14

private fun samplePickerGroups(): List<StationEquipmentGroupUi> = listOf(
  StationEquipmentGroupUi(
    category = StationEquipmentCategory.CABLES,
    presets = listOf(
      StationPresetRowUi(
        id = "preset_cable_2to1",
        name = "Cable (2:1 Pulley)",
        equipmentCategory = StationEquipmentCategory.CABLES,
        badges = listOf(
          StationHardwareBadgeUi(StationBadgeKind.PULLEY_HALF, "2:1"),
          StationHardwareBadgeUi(StationBadgeKind.STEP_INCREMENT, "2.5/10 LB"),
        ),
        isSelected = true,
      ),
      StationPresetRowUi(
        id = "preset_cable_stack",
        name = "Cable Stack (1:1 Pulley)",
        equipmentCategory = StationEquipmentCategory.CABLES,
        badges = listOf(
          StationHardwareBadgeUi(StationBadgeKind.PULLEY_1X, "1:1"),
          StationHardwareBadgeUi(StationBadgeKind.STEP_INCREMENT, "2.5/10 LB"),
          StationHardwareBadgeUi(StationBadgeKind.BASE_WEIGHT, "5 LB"),
        ),
        isSelected = false,
      ),
    ),
  ),
)

private fun sampleManageGroups(): List<StationEquipmentGroupUi> = listOf(
  StationEquipmentGroupUi(
    category = StationEquipmentCategory.BARBELLS,
    presets = listOf(
      StationPresetRowUi(
        id = "preset_barbell_standard",
        name = "Barbell Standard",
        equipmentCategory = StationEquipmentCategory.BARBELLS,
        badges = listOf(StationHardwareBadgeUi(StationBadgeKind.STEP_INCREMENT, "5/50 LB")),
        isSelected = false,
      ),
      StationPresetRowUi(
        id = "preset_barbell_hidden",
        name = "Fat Axle Bar",
        equipmentCategory = StationEquipmentCategory.BARBELLS,
        badges = listOf(
          StationHardwareBadgeUi(StationBadgeKind.STEP_INCREMENT, "5/25 LB"),
          StationHardwareBadgeUi(StationBadgeKind.BASE_WEIGHT, "25 LB"),
        ),
        isSelected = false,
        isHidden = true,
      ),
    ),
  ),
  StationEquipmentGroupUi(
    category = StationEquipmentCategory.DUMBBELLS,
    presets = listOf(
      StationPresetRowUi(
        id = "preset_dumbbell",
        name = "Dumbbell",
        equipmentCategory = StationEquipmentCategory.DUMBBELLS,
        badges = listOf(StationHardwareBadgeUi(StationBadgeKind.STEP_INCREMENT, "2.5/5 LB")),
        isSelected = false,
      ),
    ),
  ),
)

@Preview(name = "Station Picker Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = STATION_PREVIEW_BG)
@Composable
private fun StationPickerFoldedPreview() {
  GitGoodTheme {
    StationPresetScreenContent(
      state = StationPresetUiState(
        UiLoadState.Success(
          StationPresetContent(
            mode = StationSheetMode.DRAFT_APPLY,
            activeView = StationSheetView.PICKER,
            variantSetup = VariantSetupUi("Dual-Arm Cable Row", 2, "Symmetric (Per Side)"),
            selectedPresetId = "preset_cable_2to1",
            equipmentGroups = samplePickerGroups(),
          ),
        ),
      ),
      onEvent = {},
    )
  }
}

@Preview(name = "Station Picker Phone (390dp)", widthDp = 390, heightDp = 760, showBackground = true, backgroundColor = STATION_PREVIEW_BG)
@Composable
private fun StationPickerPhonePreview() {
  GitGoodTheme {
    StationPresetScreenContent(
      state = StationPresetUiState(
        UiLoadState.Success(
          StationPresetContent(
            mode = StationSheetMode.DEFAULT_PICK,
            activeView = StationSheetView.PICKER,
            variantSetup = VariantSetupUi("Cable Triceps Pushdown", 1, "Combined Bilateral"),
            selectedPresetId = "preset_cable_2to1",
            equipmentGroups = samplePickerGroups(),
          ),
        ),
      ),
      onEvent = {},
    )
  }
}

@Preview(name = "Station Manage Phone (390dp)", widthDp = 390, heightDp = 760, showBackground = true, backgroundColor = STATION_PREVIEW_BG)
@Composable
private fun StationManagePhonePreview() {
  GitGoodTheme {
    StationPresetScreenContent(
      state = StationPresetUiState(
        UiLoadState.Success(
          StationPresetContent(
            mode = StationSheetMode.LIBRARY_MANAGE,
            activeView = StationSheetView.MANAGE,
            showHidden = true,
            hiddenPresetsCount = 1,
            equipmentGroups = sampleManageGroups(),
          ),
        ),
      ),
      onEvent = {},
    )
  }
}

@Preview(name = "Station Editor Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = STATION_PREVIEW_BG)
@Composable
private fun StationEditorFoldedPreview() {
  GitGoodTheme {
    StationPresetScreenContent(
      state = StationPresetUiState(
        UiLoadState.Success(
          StationPresetContent(
            mode = StationSheetMode.DRAFT_APPLY,
            activeView = StationSheetView.EDITOR,
            editorReturnView = StationSheetView.PICKER,
            editorCategory = StationEquipmentCategory.CABLES,
            editorSupportedTypes = setOf(EquipmentType.CABLE),
            presetNameInput = "Cable (2:1 Pulley)",
            pulleyRatioInput = "0.5",
            baseWeightInput = "0",
            incrementStepInput = "2.5",
            largeIncrementStepInput = "10",
            inputUnit = InputUnit.LB,
            previewRawInput = "80",
            effectiveLoadSi = 18.14,
            perSideEffectiveLoadSi = 9.07,
            effectiveLoadDisplay = "40 lb",
            perSideEffectiveLoadDisplay = "20 lb",
          ),
        ),
      ),
      onEvent = {},
    )
  }
}

@Preview(name = "Station Editor Unfolded (674dp)", widthDp = 674, heightDp = 760, showBackground = true, backgroundColor = STATION_PREVIEW_BG)
@Composable
private fun StationEditorUnfoldedPreview() {
  GitGoodTheme {
    StationPresetScreenContent(
      state = StationPresetUiState(
        UiLoadState.Success(
          StationPresetContent(
            mode = StationSheetMode.LIBRARY_MANAGE,
            activeView = StationSheetView.EDITOR,
            editorReturnView = StationSheetView.MANAGE,
            editingPresetId = "preset_cable_2to1",
            editorCategory = StationEquipmentCategory.CABLES,
            editorSupportedTypes = setOf(EquipmentType.CABLE),
            presetNameInput = "Cable (2:1 Pulley)",
            pulleyRatioInput = "0.5",
            baseWeightInput = "5",
            incrementStepInput = "2.5",
            largeIncrementStepInput = "10",
            inputUnit = InputUnit.LB,
            previewRawInput = "80",
            effectiveLoadSi = 20.41,
            perSideEffectiveLoadSi = 10.21,
            effectiveLoadDisplay = "45 lb",
            perSideEffectiveLoadDisplay = "22.5 lb",
          ),
        ),
      ),
      onEvent = {},
    )
  }
}
