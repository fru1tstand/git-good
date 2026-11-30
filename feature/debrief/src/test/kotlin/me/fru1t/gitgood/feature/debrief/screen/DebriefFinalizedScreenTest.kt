package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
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
}
