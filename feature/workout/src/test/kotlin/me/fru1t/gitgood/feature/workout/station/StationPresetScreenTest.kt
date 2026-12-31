package me.fru1t.gitgood.feature.workout.station

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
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
  fun emptyPresets_showsStandardDefaultOptionAndClampNoticeAndPlateCalculator() {
    val events = mutableListOf<StationPresetUiEvent>()
    composeRule.setContent {
      StationPresetScreenContent(
        state = StationPresetUiState(
          UiLoadState.Success(
            StationPresetContent(
              mode = StationSheetMode.DRAFT_APPLY,
              draftExerciseId = "dex_1",
              isBodyweightRelative = true,
              bwEffKg = 80.0,
              bwEffLabel = "176.4 lb",
              effectiveLoadSi = 0.0,
              effectiveLoadDisplay = "0 lb",
              isClampedToZero = true,
              presets = emptyList(),
              plateBreakdownExpanded = true,
              plateBreakdown = PlateBreakdownUi(
                isSupported = true,
                perSidePlates = listOf("45" to 1),
                perSideTotalLabel = "45 lb / side",
              ),
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("station_presets_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("station_standard_default_button").performClick()
    assertTrue(events.contains(StationPresetUiEvent.ApplyStandardDefaultClicked))

    composeRule.onNodeWithTag("station_clamp_notice").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_plate_calc_total")
      .performScrollTo()
      .assertTextContains("45 lb / side", substring = true)
  }

  @Test
  fun presetsOverflowMenuAndValidationErrors_behaveCorrectly() {
    val events = mutableListOf<StationPresetUiEvent>()
    composeRule.setContent {
      StationPresetScreenContent(
        state = StationPresetUiState(
          UiLoadState.Success(
            StationPresetContent(
              mode = StationSheetMode.DEFAULT_PICK,
              pulleyRatioError = "Pulley ratio must be > 0",
              presets = listOf(
                StationPresetRowUi("p1", "Cable Row", "1× Single · 0.50x · base 0 · step 5 LB", isSelected = false),
              ),
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("station_pulley_ratio_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("station_apply_button").assertIsNotEnabled()

    composeRule.onNodeWithTag("station_preset_p1_overflow_trigger").performScrollTo().performClick()
    composeRule.onNodeWithTag("station_preset_p1_overflow_delete").performClick()
    assertTrue(events.contains(StationPresetUiEvent.DeletePresetClicked("p1")))
  }

  @Test
  fun backPress_animatesScrimExitAndDispatchesDismissClicked() {
    val events = mutableListOf<StationPresetUiEvent>()
    var backDispatcher: OnBackPressedDispatcher? = null

    composeRule.setContent {
      backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
      StationPresetScreenContent(
        state = StationPresetUiState(
          UiLoadState.Success(
            StationPresetContent(mode = StationSheetMode.DEFAULT_PICK),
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
