package me.fru1t.gitgood.feature.today.stale

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class StaleDraftScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun enforcesExactVisibilityRulesAndFastForwardHierarchyAcrossAllThreeCountCombinations() {
    var uiState by mutableStateOf(
      StaleDraftUiState(
        loadState = UiLoadState.Success(
          StaleDraftContent(
            draftId = "d_1",
            originLocalDateLabel = "Draft from Jan 12, 2026",
            originShortLabel = "Jan 12",
            templateName = "Upper A",
            loggedSetsCount = 2,
            unloggedSetsCount = 3,
            showCommitAndCopyRemaining = true,
            showCommitLoggedOnly = true,
            showCarryForwardPlan = false,
          ),
        ),
      ),
    )

    composeRule.setContent {
      GitGoodTheme {
        StaleDraftModalContent(
          state = uiState,
          onEvent = {},
        )
      }
    }

    // Back button, snapshot & halted status + disabled rebase card
    composeRule.onNodeWithTag("scrim_dismiss").assertIsDisplayed()
    composeRule.onNodeWithTag("stale_draft_snapshot_card").assertIsDisplayed()
    composeRule.onNodeWithTag("stale_draft_halted_badge").assertIsDisplayed()
    composeRule.onNodeWithTag("stale_action_rebase_disabled").performScrollTo().assertIsDisplayed()

    // logged > 0 && unlogged > 0
    composeRule.onNodeWithTag("stale_action_commit_only").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("stale_action_commit_and_copy").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("stale_action_carry_forward").assertDoesNotExist()
    composeRule.onNodeWithTag("stale_action_discard").performScrollTo().assertIsDisplayed()

    // logged > 0 && unlogged == 0
    uiState = StaleDraftUiState(
      loadState = UiLoadState.Success(
        StaleDraftContent(
          draftId = "d_1",
          originLocalDateLabel = "Draft from Jan 12, 2026",
          templateName = "Upper A",
          loggedSetsCount = 3,
          unloggedSetsCount = 0,
          showCommitAndCopyRemaining = false,
          showCommitLoggedOnly = true,
          showCarryForwardPlan = false,
        ),
      ),
    )
    composeRule.onNodeWithTag("stale_action_commit_and_copy").assertDoesNotExist()
    composeRule.onNodeWithTag("stale_action_commit_only").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("stale_action_carry_forward").assertDoesNotExist()
    composeRule.onNodeWithTag("stale_action_discard").performScrollTo().assertIsDisplayed()

    // logged == 0 && unlogged > 0
    uiState = StaleDraftUiState(
      loadState = UiLoadState.Success(
        StaleDraftContent(
          draftId = "d_1",
          originLocalDateLabel = "Draft from Jan 12, 2026",
          templateName = "Upper A",
          loggedSetsCount = 0,
          unloggedSetsCount = 4,
          showCommitAndCopyRemaining = false,
          showCommitLoggedOnly = false,
          showCarryForwardPlan = true,
        ),
      ),
    )
    composeRule.onNodeWithTag("stale_action_commit_and_copy").assertDoesNotExist()
    composeRule.onNodeWithTag("stale_action_commit_only").assertDoesNotExist()
    composeRule.onNodeWithTag("stale_action_carry_forward").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("stale_action_discard").performScrollTo().assertIsDisplayed()
  }

  @Test
  fun discardConfirmationDialog_rendersAndConfirms() {
    val events = mutableListOf<StaleDraftUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        StaleDraftModalContent(
          state = StaleDraftUiState(
            loadState = UiLoadState.Success(
              StaleDraftContent(
                draftId = "d_1",
                originLocalDateLabel = "Draft from Jan 12, 2026",
                templateName = null,
                loggedSetsCount = 0,
                unloggedSetsCount = 2,
                showCommitAndCopyRemaining = false,
                showCommitLoggedOnly = false,
                showCarryForwardPlan = true,
                showDiscardConfirmation = true,
              ),
            ),
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("stale_discard_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("stale_discard_dialog_confirm").performClick()
    assertTrue(events.contains(StaleDraftUiEvent.ConfirmDiscardClicked))
  }

  @Test
  fun backButton_emitsDismissModal() {
    val events = mutableListOf<StaleDraftUiEvent>()
    composeRule.setContent {
      GitGoodTheme {
        StaleDraftModalContent(
          state = StaleDraftUiState(loadState = UiLoadState.Loading),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    assertTrue(events.contains(StaleDraftUiEvent.DismissModal))
  }
}
