package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.model.WorkoutSentiment
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.DebriefTestFixtures.uiPendingContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebriefScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun stateHost_rendersLoadingEmptyAndErrorStates() {
    val events = mutableListOf<DebriefUiEvent>()
    var state by mutableStateOf(DebriefUiState(loadState = UiLoadState.Loading))

    composeRule.setContent {
      DebriefScreen(state = state, onEvent = { events.add(it) })
    }
    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    state = DebriefUiState(loadState = UiLoadState.Empty(message = "Not found", actionLabel = "Back"))
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("state_empty_action").performClick()
    assertTrue(events.contains(DebriefUiEvent.DoneClicked))

    state = DebriefUiState(loadState = UiLoadState.Error(message = "Load failed", retryLabel = "Retry"))
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(DebriefUiEvent.RetryLoad))
  }

  @Test
  fun inputPhase_enforcesUpdateTemplateVisibilityAndNoResumeActions() {
    val events = mutableListOf<DebriefUiEvent>()
    var state by mutableStateOf(
      DebriefUiState(loadState = UiLoadState.Success(uiPendingContent(canUpdateTemplate = true))),
    )

    composeRule.setContent {
      DebriefScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithText("Back / Add More Sets").assertDoesNotExist()
    composeRule.onNodeWithText("Confirm Commit").assertDoesNotExist()

    composeRule.onNodeWithTag("debrief_update_template_checkbox").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_rir_ce_1_MODERATE").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.SelectExerciseRir("ce_1", RirFeedback.MODERATE)))

    composeRule.onNodeWithTag("debrief_sentiment_GOOD").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.SelectSentiment(WorkoutSentiment.GOOD)))

    composeRule.onNodeWithTag("debrief_note_input").performScrollTo().performTextInput("Good pump")
    assertTrue(events.any { it is DebriefUiEvent.DebriefNoteChanged })

    composeRule.onNodeWithTag("debrief_update_template_checkbox").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.ToggleUpdateTemplate(true)))

    composeRule.onNodeWithTag("debrief_close_finalize_button").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.CloseDebriefAndFinalize))

    state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiPendingContent(canUpdateTemplate = true).copy(finalizeError = "Network/DB error"),
      ),
    )
    composeRule.onNodeWithTag("debrief_finalize_error_banner").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_finalize_error_banner_retry").performScrollTo().performClick()
    assertTrue(events.count { it == DebriefUiEvent.CloseDebriefAndFinalize } == 2)

    state = DebriefUiState(loadState = UiLoadState.Success(uiPendingContent(canUpdateTemplate = false)))
    composeRule.onNodeWithTag("debrief_update_template_checkbox").assertDoesNotExist()
  }

  @Test
  fun inputPhase_rendersObsidianEffortCardDataLabFactGitDiffAndMultiSegmentPills() {
    val events = mutableListOf<DebriefUiEvent>()
    val state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiPendingContent(canUpdateTemplate = true, totalSegments = 2, isRoughOrLight = false),
      ),
    )

    composeRule.setContent {
      DebriefScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("debrief_provisional_summary").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_input_segment_pills").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_segment_tab_seg_2").performClick()
    assertTrue(events.contains(DebriefUiEvent.SelectSegment("seg_2")))

    composeRule.onNodeWithTag("debrief_data_lab_fact_banner").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_data_lab_fact_banner").performClick()

    composeRule.onNodeWithTag("debrief_effort_card").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Easy").assertIsDisplayed()
    composeRule.onNodeWithText("(4+ RIR)").assertIsDisplayed()
    composeRule.onNodeWithText("Moderate").assertIsDisplayed()
    composeRule.onNodeWithText("(~2 RIR)").assertIsDisplayed()
    composeRule.onNodeWithText("Hard").assertIsDisplayed()
    composeRule.onNodeWithText("(0–1 RIR)").assertIsDisplayed()
    composeRule.onNodeWithText("Rough").assertIsDisplayed()
    composeRule.onNodeWithText("Dialed").assertIsDisplayed()

    composeRule.onNodeWithTag("debrief_sentiment_DRAINED").performScrollTo().performClick()
    assertTrue(events.contains(DebriefUiEvent.SelectSentiment(WorkoutSentiment.DRAINED)))

    composeRule.onNodeWithTag("debrief_template_diff_preview").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Finalize & Open XP Loot Chest →").performScrollTo().assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w344dp-h760dp")
  fun inputPhase_twoLineRirAndTightSegmentPillsFitFoldedWidthWithoutExcessHeight() {
    assertEquals("Easy (4+ RIR)", DebriefUiMapper.rirLabel(RirFeedback.EASY))
    assertEquals("Moderate (~2 RIR)", DebriefUiMapper.rirLabel(RirFeedback.MODERATE))
    assertEquals("Hard (0–1 RIR)", DebriefUiMapper.rirLabel(RirFeedback.HARD))

    val state = DebriefUiState(
      loadState = UiLoadState.Success(
        uiPendingContent(canUpdateTemplate = false, totalSegments = 2),
      ),
    )
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          DebriefScreen(state = state, onEvent = {})
        }
      }
    }

    val segPillBounds = composeRule.onNodeWithTag("debrief_segment_tab_seg_1").fetchSemanticsNode().boundsInRoot
    val maxCompactPillPx = with(composeRule.density) { 47.dp.toPx() }
    assertTrue(
      "Expected segment pill height (${segPillBounds.height}) < M3 48dp minimum ($maxCompactPillPx)",
      segPillBounds.height < maxCompactPillPx,
    )

    composeRule.onNodeWithTag("debrief_rir_ce_1_MODERATE").performScrollTo().assertIsDisplayed()
    val rirBounds = composeRule.onNodeWithTag("debrief_rir_ce_1_MODERATE").fetchSemanticsNode().boundsInRoot
    val rootWidthPx = with(composeRule.density) { 344.dp.toPx() }
    assertTrue(rirBounds.right <= rootWidthPx + 0.5f)
    composeRule.onNodeWithText("Moderate", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("(~2 RIR)", useUnmergedTree = true).assertIsDisplayed()
  }
}
