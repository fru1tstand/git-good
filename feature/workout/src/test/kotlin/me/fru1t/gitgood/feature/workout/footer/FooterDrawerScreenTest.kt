package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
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

    composeRule.onNodeWithTag("footer_drawer_pause_hub").assertDoesNotExist()
    composeRule.onNodeWithTag("footer_drawer_finish_hint").assertDoesNotExist()

    val discardBounds = composeRule.onNodeWithTag("footer_drawer_discard")
      .performScrollTo()
      .assertIsDisplayed()
      .assertIsEnabled()
      .fetchSemanticsNode().boundsInRoot
    val finishBounds = composeRule.onNodeWithTag("footer_drawer_finish_early")
      .performScrollTo()
      .assertIsNotEnabled()
      .fetchSemanticsNode().boundsInRoot
    assertTrue("Discard must be left of Finish Early", discardBounds.right <= finishBounds.left + 1f)
    val discardCenterY = (discardBounds.top + discardBounds.bottom) / 2f
    val finishCenterY = (finishBounds.top + finishBounds.bottom) / 2f
    assertTrue("Discard and Finish Early should share one row", abs(discardCenterY - finishCenterY) < 6f)

    composeRule.onNodeWithTag("footer_drawer_discard").performClick()
    assertTrue(events.contains(FooterUiEvent.RequestDiscardWorkout))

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

    composeRule.onNodeWithTag("footer_drawer_rest_minus_30").performScrollTo().performClick()
    assertEquals(FooterUiEvent.AdjustRestSeconds(-30), events.last())

    composeRule.onNodeWithTag("footer_drawer_rest_plus_30").performScrollTo().performClick()
    assertEquals(FooterUiEvent.AdjustRestSeconds(30), events.last())

    composeRule.onNodeWithTag("footer_drawer_rest_skip").performScrollTo().performClick()
    assertEquals(FooterUiEvent.SkipRest, events.last())

    // Idle rest shows Start Manual Rest
    footerState = footerState.copy(restRemainingMs = null, restRemainingFormatted = "00:00")
    composeRule.onNodeWithTag("footer_drawer_rest_start").performScrollTo().performClick()
    assertEquals(FooterUiEvent.StartManualRest, events.last())

    // Switch to Stopwatch mode
    composeRule.onNodeWithTag("footer_drawer_mode_stopwatch").performScrollTo().performClick()
    assertEquals(FooterUiEvent.SelectTimerMode(TimerMode.STOPWATCH), events.last())

    footerState = footerState.copy(
      timerMode = TimerMode.STOPWATCH,
      stopwatchMs = 15_000L,
      stopwatchFormatted = "00:15",
      stopwatchRunning = false,
    )
    composeRule.onNodeWithTag("footer_drawer_stopwatch_toggle").performScrollTo().performClick()
    assertEquals(FooterUiEvent.ToggleStopwatch, events.last())

    composeRule.onNodeWithTag("footer_drawer_stopwatch_reset").performScrollTo().performClick()
    assertEquals(FooterUiEvent.ResetStopwatch, events.last())

    // Effort slider + Lock & Set Goal commits value & closes drawer; Dismiss emits DismissEffortCard
    composeRule.onNodeWithTag("footer_drawer_effort_slider")
      .performScrollTo()
      .performTouchInput { swipeRight(startX = width * 0.25f, endX = width * 0.9f) }
    composeRule.onNodeWithTag("footer_drawer_effort_lock_apply").performScrollTo().performClick()
    assertTrue(events.any { it is FooterUiEvent.LockAndApplyEffortGoal })
    assertTrue(events.contains(FooterUiEvent.CloseDrawer))
    composeRule.onNodeWithTag("footer_drawer_effort_dismiss").performScrollTo().performClick()
    assertEquals(FooterUiEvent.DismissEffortCard, events.last())

    footerState = footerState.copy(hasManualPins = true, setCountMode = DraftSetCountMode.FIXED_3)
    composeRule.onNodeWithText("Working sets: 3", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("footer_drawer_effort_set_mode_toggle").performScrollTo().performClick()
    assertEquals(FooterUiEvent.ToggleSetCountMode, events.last())
    footerState = footerState.copy(setCountMode = DraftSetCountMode.AUTO)
    composeRule.onNodeWithText("Working sets: Auto", useUnmergedTree = true).performScrollTo().assertIsDisplayed()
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
          onConfirmComplete = { events += FooterUiEvent.DoneClicked },
          onDismiss = { events += FooterUiEvent.DismissPauseDialog },
        )
      }
    }

    composeRule.onNodeWithTag("workout_discard_dialog").assertIsDisplayed()
    composeRule.onNodeWithTag("workout_discard_dialog_confirm").performClick()
    assertEquals(FooterUiEvent.ConfirmDiscardWorkout, events.last())

    showDiscard = false
    showBackPause = true
    composeRule.onNodeWithTag("workout_back_pause_dialog_title").assertIsDisplayed()
    composeRule.onNodeWithText("Pause or Finish?").assertIsDisplayed()
    composeRule.onNodeWithText(
      "There's nothing left planned in this workout. Do you want to finish, or just pause it?",
    ).assertIsDisplayed()
    composeRule.onNodeWithTag("workout_back_pause_dialog_pause").performClick()
    assertEquals(FooterUiEvent.PauseAndReturnToHub, events.last())
    composeRule.onNodeWithTag("workout_back_pause_dialog_complete").performClick()
    assertEquals(FooterUiEvent.DoneClicked, events.last())
    composeRule.onNodeWithTag("workout_back_pause_dialog_dismiss").performClick()
    assertEquals(FooterUiEvent.DismissPauseDialog, events.last())
  }

  @Test
  @Config(sdk = [35], qualifiers = "w344dp-h700dp-xxhdpi")
  fun backPauseDialogFitsThreeButtonsInSingleRowOnFolded344dpAndDisablesCompleteWhileCommitting() {
    var committing by mutableStateOf(false)
    composeRule.setContent {
      BackPauseConfirmationDialog(
        onConfirmPause = {},
        onConfirmComplete = {},
        onDismiss = {},
        isCommitting = committing,
      )
    }

    val dismissBounds = composeRule.onNodeWithTag("workout_back_pause_dialog_dismiss")
      .assertIsDisplayed()
      .assertIsEnabled()
      .fetchSemanticsNode().boundsInRoot
    val pauseBounds = composeRule.onNodeWithTag("workout_back_pause_dialog_pause")
      .assertIsDisplayed()
      .assertIsEnabled()
      .fetchSemanticsNode().boundsInRoot
    val completeBounds = composeRule.onNodeWithTag("workout_back_pause_dialog_complete")
      .assertIsDisplayed()
      .assertIsEnabled()
      .fetchSemanticsNode().boundsInRoot

    assertTrue("Cancel must be left of Pause", dismissBounds.right <= pauseBounds.left)
    assertTrue("Pause must be left of Complete", pauseBounds.right <= completeBounds.left)
    val dismissCenterY = (dismissBounds.top + dismissBounds.bottom) / 2f
    val pauseCenterY = (pauseBounds.top + pauseBounds.bottom) / 2f
    val completeCenterY = (completeBounds.top + completeBounds.bottom) / 2f
    assertTrue("Cancel and Pause should share one row", abs(dismissCenterY - pauseCenterY) < 6f)
    assertTrue("Pause and Complete should share one row", abs(pauseCenterY - completeCenterY) < 6f)

    committing = true
    composeRule.onNodeWithTag("workout_back_pause_dialog_complete").assertIsNotEnabled()
    composeRule.onNodeWithTag("workout_back_pause_dialog_pause").assertIsEnabled()
    composeRule.onNodeWithTag("workout_back_pause_dialog_dismiss").assertIsEnabled()
  }

  @Test
  fun pinnedFooterBarOmitsChevronAndCentersThreeEqualColumnsOnFoldedWidth() {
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
          showDoneButton = true,
          isDrawerOpen = false,
        ),
        onEvent = {},
        modifier = Modifier.width(344.dp),
      )
    }

    val barBounds = composeRule.onNodeWithTag("workout_footer_bar", useUnmergedTree = true)
      .assertIsDisplayed()
      .fetchSemanticsNode().boundsInRoot
    val elapsedBounds = composeRule.onNodeWithTag("workout_footer_elapsed", useUnmergedTree = true)
      .assertIsDisplayed()
      .fetchSemanticsNode().boundsInRoot
    val secondaryBounds = composeRule.onNodeWithTag("workout_footer_secondary_timer", useUnmergedTree = true)
      .assertIsDisplayed()
      .fetchSemanticsNode().boundsInRoot
    val progressBounds = composeRule.onNodeWithTag("workout_footer_progress", useUnmergedTree = true)
      .assertIsDisplayed()
      .fetchSemanticsNode().boundsInRoot
    composeRule.onNodeWithTag("workout_footer_done_button").assertIsDisplayed()
    composeRule.onNodeWithText("▴", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("▾", useUnmergedTree = true).assertDoesNotExist()

    val barCenterX = (barBounds.left + barBounds.right) / 2f
    val secondaryCenterX = (secondaryBounds.left + secondaryBounds.right) / 2f
    val leftGap = secondaryCenterX - ((elapsedBounds.left + elapsedBounds.right) / 2f)
    val rightGap = ((progressBounds.left + progressBounds.right) / 2f) - secondaryCenterX
    assertTrue("Middle column should stay centered inside pill", abs(barCenterX - secondaryCenterX) < 12f)
    assertTrue("Columns should be evenly spaced", abs(leftGap - rightGap) < 12f)
  }

  @Test
  @Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
  fun doneButtonExitTransitionKeepsFooterHeightBoundedAndAnchoredAtBottom() {
    composeRule.mainClock.autoAdvance = false
    var footerState by mutableStateOf(
      FooterUiState(
        elapsedFormatted = "12:34",
        timerMode = TimerMode.REST_COUNTDOWN,
        restRemainingMs = null,
        restRemainingFormatted = "00:00",
        completedSets = 6,
        totalSets = 6,
        completedReps = 48,
        showDoneButton = true,
        isDrawerOpen = false,
      ),
    )
    var maxDoneHeightPx = 0f

    composeRule.setContent {
      maxDoneHeightPx = with(LocalDensity.current) { 72.dp.toPx() }
      GitGoodTheme {
        Box(modifier = Modifier.fillMaxSize()) {
          Column(modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            PinnedWorkoutFooterBar(state = footerState, onEvent = {})
          }
        }
      }
    }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(300L)
    composeRule.mainClock.advanceTimeByFrame()

    val initialBarBounds = composeRule.onNodeWithTag("workout_footer_bar", useUnmergedTree = true)
      .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    val initialDoneBounds = composeRule.onNodeWithTag("workout_footer_done_button", useUnmergedTree = true)
      .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    assertTrue("Initial DONE height ${initialDoneBounds.height} <= $maxDoneHeightPx", initialDoneBounds.height <= maxDoneHeightPx)

    footerState = footerState.copy(totalSets = 9, showDoneButton = false)
    for (stepMs in listOf(32L, 68L, 80L)) {
      composeRule.mainClock.advanceTimeBy(stepMs)
      composeRule.mainClock.advanceTimeByFrame()
      val barBounds = composeRule.onNodeWithTag("workout_footer_bar", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
      assertTrue("Footer jumped during DONE exit: ${initialBarBounds.top} vs ${barBounds.top}", abs(barBounds.top - initialBarBounds.top) <= 4f)
      composeRule.onAllNodesWithTag("workout_footer_done_button", useUnmergedTree = true).fetchSemanticsNodes().firstOrNull()?.let { node ->
        assertTrue("DONE expanded during exit: ${node.boundsInRoot.height} > $maxDoneHeightPx", node.boundsInRoot.height <= maxDoneHeightPx)
      }
    }

    composeRule.mainClock.advanceTimeBy(400L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("workout_footer_done_button", useUnmergedTree = true).assertDoesNotExist()
    val finalBarBounds = composeRule.onNodeWithTag("workout_footer_bar", useUnmergedTree = true)
      .assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    assertTrue("Footer shifted after DONE exit: ${initialBarBounds.top} vs ${finalBarBounds.top}", abs(finalBarBounds.top - initialBarBounds.top) <= 4f)
  }
}
