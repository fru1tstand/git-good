package me.fru1t.gitgood.feature.character.overlay

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import me.fru1t.gitgood.core.contracts.nav.SubRegionCallerView
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.SubRegionWindow
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SubRegionOverlayScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun rendersStatesWindowSwitcherDeepDiveCtaAndClose() {
    var uiState by mutableStateOf(
      SubRegionOverlayUiState(
        muscleId = MajorMuscleGroup.CHEST,
        muscleLabel = "Chest",
        callerView = SubRegionCallerView.TODAY_HUB,
        selectedWindow = SubRegionWindow.DAYS_42,
        loadState = UiLoadState.Loading,
      ),
    )
    val events = mutableListOf<SubRegionOverlayUiEvent>()

    composeRule.setContent {
      SubRegionOverlayContentView(
        state = uiState,
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("subregion_caller_label")
      .assertTextContains("Today Hub", substring = true)
    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = uiState.copy(loadState = UiLoadState.Empty("No data yet"))
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()

    uiState = uiState.copy(loadState = UiLoadState.Error("Load failed", retryLabel = "Retry"))
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(SubRegionOverlayUiEvent.RetryObserve))

    uiState = uiState.copy(
      callerView = SubRegionCallerView.CHARACTER_SHEET,
      loadState = UiLoadState.Success(
        SubRegionOverlayContent(
          muscleId = MajorMuscleGroup.CHEST,
          window = SubRegionWindow.DAYS_42,
          rows = listOf(
            SubRegionRowUi(
              subRegion = MuscleSubRegion.MID_CHEST,
              label = "Mid Chest",
              targetPercentLabel = "45%",
              actualPercentLabel = "50%",
              deltaPercentLabel = "+5%",
              targetFraction = 0.45f,
              actualFraction = 0.50f,
            ),
          ),
          l1ErrorLabel = "10.0%",
          recentBalanceBonusEarned = true,
        ),
      ),
    )

    composeRule.onNodeWithTag("subregion_caller_label")
      .assertTextContains("Character Sheet", substring = true)
    composeRule.onNodeWithTag("subregion_l1_error").assertTextContains("10.0%", substring = true)
    composeRule.onNodeWithTag("subregion_balance_bonus")
      .assertTextContains("Earned", substring = true)
    composeRule.onNodeWithTag("subregion_row_MID_CHEST").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Mid Chest").assertIsDisplayed()

    composeRule.onNodeWithTag("subregion_window_DAYS_7").performClick()
    assertTrue(events.contains(SubRegionOverlayUiEvent.WindowSelected(SubRegionWindow.DAYS_7)))

    composeRule.onNodeWithTag("subregion_open_deepdive").performClick()
    assertTrue(events.contains(SubRegionOverlayUiEvent.OpenMuscleDeepDiveClicked))

    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.runOnIdle {
      assertTrue(events.contains(SubRegionOverlayUiEvent.CloseClicked))
    }
  }

  @Test
  fun zeroTargetAbductors_rendersBonusBadgeAndNonPenalizedSubtitle() {
    val uiState = SubRegionOverlayUiState(
      muscleId = MajorMuscleGroup.LEGS,
      muscleLabel = "Legs",
      callerView = SubRegionCallerView.CHARACTER_SHEET,
      selectedWindow = SubRegionWindow.DAYS_42,
      loadState = UiLoadState.Success(
        SubRegionOverlayContent(
          muscleId = MajorMuscleGroup.LEGS,
          window = SubRegionWindow.DAYS_42,
          rows = listOf(
            SubRegionRowUi(
              subRegion = MuscleSubRegion.ABDUCTORS,
              label = "Abductors",
              targetPercentLabel = "0%",
              actualPercentLabel = "8%",
              deltaPercentLabel = "Bonus (0%)",
              targetFraction = 0f,
              actualFraction = 0.08f,
              isBonusOnly = true,
            ),
          ),
          l1ErrorLabel = "0.0%",
          recentBalanceBonusEarned = true,
        ),
      ),
    )

    composeRule.setContent {
      SubRegionOverlayContentView(state = uiState, onEvent = {})
    }

    composeRule.onNodeWithTag("subregion_bonus_badge_ABDUCTORS").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Bonus (0%)").assertIsDisplayed()
    composeRule.onNodeWithText("Bonus work: 8% (0% target · non-penalized)").assertIsDisplayed()
  }

  @Test
  fun backPress_animatesScrimExitAndDispatchesCloseClicked() {
    val events = mutableListOf<SubRegionOverlayUiEvent>()
    var backDispatcher: OnBackPressedDispatcher? = null

    composeRule.setContent {
      backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
      SubRegionOverlayContentView(
        state = SubRegionOverlayUiState(
          muscleId = MajorMuscleGroup.CHEST,
          muscleLabel = "Chest",
          callerView = SubRegionCallerView.TODAY_HUB,
          selectedWindow = SubRegionWindow.DAYS_42,
          loadState = UiLoadState.Loading,
        ),
        onEvent = { events += it },
      )
    }

    composeRule.runOnUiThread { backDispatcher!!.onBackPressed() }
    composeRule.waitForIdle()
    assertTrue(events.contains(SubRegionOverlayUiEvent.CloseClicked))
  }
}
