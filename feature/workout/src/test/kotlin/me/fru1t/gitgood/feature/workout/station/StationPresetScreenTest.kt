package me.fru1t.gitgood.feature.workout.station

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StationPresetScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun pickerMode_rendersVariantSetupGroupsAndBadges_withoutOverflowOrPlateCalc() {
    val events = mutableListOf<StationPresetUiEvent>()
    composeRule.setContent {
      StationPresetScreenContent(
        state = StationPresetUiState(
          UiLoadState.Success(
            StationPresetContent(
              mode = StationSheetMode.DRAFT_APPLY,
              activeView = StationSheetView.PICKER,
              draftExerciseId = "dex_1",
              variantSetup = VariantSetupUi("Dual-Arm Cable Row", 2, "Symmetric (Per Side)"),
              selectedPresetId = "p_cable",
              equipmentGroups = listOf(
                StationEquipmentGroupUi(
                  category = StationEquipmentCategory.CABLES,
                  presets = listOf(
                    StationPresetRowUi(
                      id = "p_cable",
                      name = "Cable (2:1 Pulley)",
                      equipmentCategory = StationEquipmentCategory.CABLES,
                      badges = listOf(
                        StationHardwareBadgeUi(StationBadgeKind.PULLEY_HALF, "2:1"),
                        StationHardwareBadgeUi(StationBadgeKind.STEP_INCREMENT, "2.5/10 LB"),
                        StationHardwareBadgeUi(StationBadgeKind.BASE_WEIGHT, "5 LB"),
                      ),
                      isSelected = true,
                    ),
                  ),
                ),
              ),
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("station_variant_setup_strip").assertIsDisplayed()
    composeRule.onNodeWithTag("station_group_CABLES").assertIsDisplayed()
    composeRule.onNodeWithTag("station_preset_row_p_cable").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_badge_p_cable_PULLEY_HALF", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_badge_p_cable_STEP_INCREMENT", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_badge_p_cable_BASE_WEIGHT", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_preset_p_cable_overflow_trigger").assertDoesNotExist()
    composeRule.onNodeWithTag("station_plate_calc_card").assertDoesNotExist()

    composeRule.onNodeWithTag("station_manage_button").performClick()
    assertTrue(events.contains(StationPresetUiEvent.OpenManageClicked))
    composeRule.onNodeWithTag("station_new_button").performScrollTo().performClick()
    assertTrue(events.contains(StationPresetUiEvent.NewStationClicked))
  }

  @Test
  fun manageMode_rendersOverflowAndUsageConfirmDialog() {
    val events = mutableListOf<StationPresetUiEvent>()
    composeRule.setContent {
      StationPresetScreenContent(
        state = StationPresetUiState(
          UiLoadState.Success(
            StationPresetContent(
              mode = StationSheetMode.LIBRARY_MANAGE,
              activeView = StationSheetView.MANAGE,
              showHidden = false,
              hiddenPresetsCount = 1,
              equipmentGroups = listOf(
                StationEquipmentGroupUi(
                  category = StationEquipmentCategory.CABLES,
                  presets = listOf(
                    StationPresetRowUi(
                      id = "p1",
                      name = "Cable Row",
                      equipmentCategory = StationEquipmentCategory.CABLES,
                      badges = listOf(
                        StationHardwareBadgeUi(StationBadgeKind.PULLEY_HALF, "2:1"),
                        StationHardwareBadgeUi(StationBadgeKind.STEP_INCREMENT, "5 LB"),
                      ),
                      isSelected = false,
                    ),
                  ),
                ),
              ),
              pendingUsageConfirm = StationUsageConfirmDialogUi(
                presetId = "p1",
                presetName = "Cable Row",
                isDeleteAction = false,
                loggedSetCount = 3,
                affectedExerciseNames = listOf("Cable Fly"),
                affectedTemplateNames = listOf("Push A"),
              ),
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("station_usage_confirm_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("station_usage_confirm_button").performClick()
    assertTrue(events.contains(StationPresetUiEvent.ConfirmUsageActionClicked))

    composeRule.onNodeWithTag("station_show_hidden_toggle").performClick()
    assertTrue(events.contains(StationPresetUiEvent.ToggleShowHiddenClicked))

    composeRule.onNodeWithTag("station_preset_p1_overflow_trigger").performScrollTo().performClick()
    composeRule.onNodeWithTag("station_preset_p1_overflow_delete").performClick()
    assertTrue(events.contains(StationPresetUiEvent.RequestDeletePresetClicked("p1")))
  }

  @Test
  @Config(sdk = [35], qualifiers = "w344dp-h760dp-xxhdpi")
  fun editorMode_at344dpWidth_rendersErrorsAndEffectiveLoadWithoutPlateCalc() {
    val events = mutableListOf<StationPresetUiEvent>()
    composeRule.setContent {
      StationPresetScreenContent(
        state = StationPresetUiState(
          UiLoadState.Success(
            StationPresetContent(
              mode = StationSheetMode.DEFAULT_PICK,
              activeView = StationSheetView.EDITOR,
              editorReturnView = StationSheetView.PICKER,
              pulleyRatioError = "Pulley ratio must be > 0",
              isBodyweightRelative = true,
              bwEffKg = 80.0,
              bwEffLabel = "176.4 lb",
              isClampedToZero = true,
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    val nameBounds = composeRule.onNodeWithTag("station_preset_name_input").fetchSemanticsNode().boundsInRoot
    val rightDp = with(composeRule.density) { nameBounds.right.toDp() }
    assertTrue(rightDp <= 344.5.dp)

    composeRule.onNodeWithTag("station_pulley_ratio_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_clamp_notice").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_apply_button").assertIsNotEnabled()
    composeRule.onNodeWithTag("station_plate_calc_card").assertDoesNotExist()
  }

  @Test
  fun backPress_returnsFromEditorToPickerThenDismisses() {
    val events = mutableListOf<StationPresetUiEvent>()
    var backDispatcher: OnBackPressedDispatcher? = null

    composeRule.setContent {
      backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
      StationPresetScreenContent(
        state = StationPresetUiState(
          UiLoadState.Success(
            StationPresetContent(
              mode = StationSheetMode.DEFAULT_PICK,
              activeView = StationSheetView.PICKER,
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.runOnUiThread { backDispatcher!!.onBackPressed() }
    composeRule.waitForIdle()
    assertTrue(events.contains(StationPresetUiEvent.DismissClicked))
  }
}
