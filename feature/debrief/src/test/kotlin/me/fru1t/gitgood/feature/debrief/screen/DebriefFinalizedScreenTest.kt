package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.uiFinalizedContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebriefFinalizedScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun finalizedPhase_rendersZeroRepReceiptAndLootChestAndCalibrationDrawer() {
    val events = mutableListOf<DebriefUiEvent>()
    var state by mutableStateOf(
      DebriefUiState(
        loadState = UiLoadState.Success(
          uiFinalizedContent(
            launchMode = DebriefLaunchMode.LIVE,
            lootboxOpened = false,
            isSoleZeroRep = true,
            totalSegments = 2,
          ),
        ),
      ),
    )

    composeRule.setContent {
      DebriefScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("debrief_loot_reveal_button").performScrollTo().performClick()
    composeRule.onNodeWithTag("debrief_loot_skip_button").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.RevealLootChest))
    assertTrue(events.contains(DebriefUiEvent.SkipLootChest))

    composeRule.onNodeWithTag("debrief_appended_segment_badge").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_segment_switcher").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_zero_rep_receipt").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("debrief_amend_commit_button").assertDoesNotExist()

    composeRule.onNodeWithTag("debrief_view_calibration_diff_button").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.OpenCalibrationDiffDrawer))

    state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiFinalizedContent(
          launchMode = DebriefLaunchMode.HISTORY_REPLAY,
          lootboxOpened = true,
          isSoleZeroRep = false,
          totalSegments = 2,
          drawerOpen = true,
        ),
      ),
    )
    composeRule.onNodeWithTag("debrief_calibration_diff_drawer").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_calib_exercise_ex_press_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_calib_clamp_ex_press_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_calib_sem_ex_press_1_CHEST").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_calib_reanchor_section").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    assertTrue(events.contains(DebriefUiEvent.CloseCalibrationDiffDrawer))

    state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiFinalizedContent(
          launchMode = DebriefLaunchMode.HISTORY_REPLAY,
          lootboxOpened = true,
          isSoleZeroRep = false,
          totalSegments = 2,
          drawerOpen = false,
        ),
      ),
    )
    composeRule.onNodeWithTag("debrief_loot_items_container").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_bucket_a").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_bucket_b").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_level_ups").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_amend_commit_button").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.AmendCommitClicked))
  }

  @Test
  fun finalizedPhase_rendersBodyNonagonSkillBadgesLootBarsPredictionCurveAndStaminaCard() {
    val events = mutableListOf<DebriefUiEvent>()
    var state by mutableStateOf(
      DebriefUiState(
        loadState = UiLoadState.Success(
          uiFinalizedContent(
            launchMode = DebriefLaunchMode.LIVE,
            lootboxOpened = false,
            isSoleZeroRep = false,
            totalSegments = 1,
          ),
        ),
      ),
    )

    composeRule.setContent {
      DebriefScreen(state = state, onEvent = { events.add(it) })
    }

    // Body section: NonagonRadar + SkillBadge + Capacity High + Sub-region summary
    composeRule.onNodeWithTag("debrief_body_section").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_nonagon_radar").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_capacity_high_badge_CHEST").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_skill_badge_chest").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.TapMuscleRow(MajorMuscleGroup.CHEST)))
    composeRule.onNodeWithTag("debrief_body_subregion_summary").performScrollTo().assertIsDisplayed()

    // HoldFillButton long-press reveal on XP Loot Chest
    composeRule.onNodeWithTag("debrief_loot_reveal_button")
      .performScrollTo()
      .performSemanticsAction(SemanticsActions.OnLongClick)
    assertTrue(events.contains(DebriefUiEvent.RevealLootChest))

    // Opened state shows itemized rewards + Season/Lifetime XP bars
    state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiFinalizedContent(
          launchMode = DebriefLaunchMode.LIVE,
          lootboxOpened = true,
          isSoleZeroRep = false,
          totalSegments = 1,
        ),
      ),
    )
    composeRule.onNodeWithTag("debrief_loot_xp_bars").performScrollTo().assertIsDisplayed()

    // Prediction Engine card + curve canvas
    composeRule.onNodeWithTag("debrief_prediction_engine_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_exercise_diff_row_ex_press_1").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_prediction_curve_ex_press_1", useUnmergedTree = true).assertIsDisplayed()

    // Muscle Stamina Used card + indented sub-region bar
    composeRule.onNodeWithTag("debrief_muscle_stamina_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_muscle_load_row_CHEST").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_stamina_subregion_MID_CHEST", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_subregion_shift_section").performScrollTo().assertIsDisplayed()

    // Primary Done CTA
    composeRule.onNodeWithText("Done · Return to Today Hub").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_done_button").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.DoneClicked))
  }
}
