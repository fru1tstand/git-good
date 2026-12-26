package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FooterDrawerScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun footerDrawerFinishEarlyDisabledAtZeroSetsAndEnabledAtOneOrMore() {
    var footerState by mutableStateOf(
      FooterUiState(
        elapsedFormatted = "03:20",
        timerMode = TimerMode.REST_COUNTDOWN,
        restRemainingMs = 60_000L,
        restRemainingFormatted = "01:00",
        completedExercises = 0,
        completedSets = 0,
        totalSets = 3,
        completedReps = 0,
        canFinishEarly = false,
        isDrawerOpen = true,
      ),
    )
    val events = mutableListOf<FooterUiEvent>()

    composeRule.setContent {
      ActiveSessionFooterDrawer(state = footerState, onEvent = { events += it })
    }

    composeRule.onNodeWithTag("footer_drawer_finish_early")
      .performScrollTo()
      .assertIsNotEnabled()
    composeRule.onNodeWithTag("footer_drawer_finish_hint")
      .performScrollTo()
      .assertIsDisplayed()

    footerState = footerState.copy(completedSets = 1, canFinishEarly = true)
    composeRule.onNodeWithTag("footer_drawer_finish_early")
      .performScrollTo()
      .assertIsEnabled()
      .performClick()
    assertTrue(events.contains(FooterUiEvent.FinishEarlyClicked))
  }

  @Test
  fun timerControlsAndModeToggleAndEffortSliderDispatchEvents() {
    var footerState by mutableStateOf(
      FooterUiState(
        timerMode = TimerMode.REST_COUNTDOWN,
        restRemainingMs = 90_000L,
        restRemainingFormatted = "01:30",
        effortSlider = 5,
        isDrawerOpen = true,
      ),
    )
    val events = mutableListOf<FooterUiEvent>()

    composeRule.setContent {
      ActiveSessionFooterDrawer(state = footerState, onEvent = { events += it })
    }

    composeRule.onNodeWithTag("footer_drawer_rest_minus_30").performClick()
    assertEquals(FooterUiEvent.AdjustRestSeconds(-30), events.last())

    composeRule.onNodeWithTag("footer_drawer_rest_plus_30").performClick()
    assertEquals(FooterUiEvent.AdjustRestSeconds(30), events.last())

    composeRule.onNodeWithTag("footer_drawer_rest_skip").performClick()
    assertEquals(FooterUiEvent.SkipRest, events.last())

    // Idle rest shows Start Manual Rest
    footerState = footerState.copy(restRemainingMs = null, restRemainingFormatted = "00:00")
    composeRule.onNodeWithTag("footer_drawer_rest_start").performClick()
    assertEquals(FooterUiEvent.StartManualRest, events.last())

    // Switch to Stopwatch mode
    composeRule.onNodeWithTag("footer_drawer_mode_stopwatch").performClick()
    assertEquals(FooterUiEvent.SelectTimerMode(TimerMode.STOPWATCH), events.last())

    footerState = footerState.copy(
      timerMode = TimerMode.STOPWATCH,
      stopwatchMs = 15_000L,
      stopwatchFormatted = "00:15",
      stopwatchRunning = false,
    )
    composeRule.onNodeWithTag("footer_drawer_stopwatch_toggle").performClick()
    assertEquals(FooterUiEvent.ToggleStopwatch, events.last())

    composeRule.onNodeWithTag("footer_drawer_stopwatch_reset").performClick()
    assertEquals(FooterUiEvent.ResetStopwatch, events.last())

    // Effort slider release commits value + CompactEffortStrip pills dispatch set mode & reset pins
    composeRule.onNodeWithTag("footer_drawer_effort_slider")
      .performScrollTo()
      .performTouchInput { swipeRight(startX = width * 0.25f, endX = width * 0.9f) }
    assertTrue(events.any { it is FooterUiEvent.EffortSliderCommitted })

    footerState = footerState.copy(hasManualPins = true)
    composeRule.onNodeWithTag("footer_drawer_effort_set_mode_toggle").performScrollTo().performClick()
    assertEquals(FooterUiEvent.ToggleSetCountMode, events.last())
    composeRule.onNodeWithTag("footer_drawer_effort_reset_pins").performScrollTo().performClick()
    assertEquals(FooterUiEvent.ResetManualPins, events.last())
  }

  @Test
  fun discardConfirmationAndBackPauseDialogDispatchConfirmAndCancel() {
    val events = mutableListOf<FooterUiEvent>()
    var showDiscard by mutableStateOf(true)
    var showBackPause by mutableStateOf(false)

    composeRule.setContent {
      if (showDiscard) {
        DiscardWorkoutConfirmationDialog(
          onConfirmDiscard = { events += FooterUiEvent.ConfirmDiscardWorkout },
          onDismiss = { events += FooterUiEvent.DismissDiscardConfirm },
        )
      }
      if (showBackPause) {
        BackPauseConfirmationDialog(
          onConfirmPause = { events += FooterUiEvent.PauseAndReturnToHub },
          onDismiss = { events += FooterUiEvent.DismissPauseDialog },
        )
      }
    }

    composeRule.onNodeWithTag("workout_discard_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_discard_dialog_confirm").performClick()
    assertEquals(FooterUiEvent.ConfirmDiscardWorkout, events.last())

    showDiscard = false
    showBackPause = true
    composeRule.onNodeWithText("Pause & return to Hub?").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_back_pause_dialog_confirm").performClick()
    assertEquals(FooterUiEvent.PauseAndReturnToHub, events.last())
  }

  @Test
  fun pinnedFooterBarOmitsChevronAndRendersMetrics() {
    composeRule.setContent {
      PinnedWorkoutFooterBar(
        state = FooterUiState(
          elapsedFormatted = "12:34",
          timerMode = TimerMode.REST_COUNTDOWN,
          restRemainingMs = 45_000L,
          restRemainingFormatted = "00:45",
          completedSets = 2,
          totalSets = 6,
          completedReps = 16,
          isDrawerOpen = false,
        ),
        onEvent = {},
      )
    }

    composeRule.onNodeWithTag("workout_footer_elapsed", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("workout_footer_secondary_timer", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("workout_footer_progress", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("▴", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("▾", useUnmergedTree = true).assertDoesNotExist()
  }
}
