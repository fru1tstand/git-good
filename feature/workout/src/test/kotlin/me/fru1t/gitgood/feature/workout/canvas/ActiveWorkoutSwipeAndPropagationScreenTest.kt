package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.sampleActiveDraftExercise
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSection
import me.fru1t.gitgood.feature.workout.sampleActiveDraftSet
import me.fru1t.gitgood.feature.workout.sampleActiveDraftState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ActiveWorkoutSwipeAndPropagationScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  private fun buildCanvasState(
    prompt: TargetPropagationPromptUi? = null,
  ): ActiveWorkoutUiState {
    val sets = (1..2).map { idx ->
      sampleActiveDraftSet(
        setId = "set_p$idx",
        sequenceIndex = idx - 1,
        plannedAnchor = 115.0,
      )
    }
    val ex = sampleActiveDraftExercise(sets = sets)
    val draft = sampleActiveDraftState(
      draftId = "draft_swipe",
      originLocalDate = LocalDate.of(2026, 2, 12),
      effortSlider = 5,
      sections = listOf(sampleActiveDraftSection(exercises = listOf(ex))),
    )
    val base = ActiveWorkoutUiMapper.map(draft, TimerSnapshot(), UnitSystem.IMPERIAL, CanvasInteractionFlags())
    val success = (base.loadState as me.fru1t.gitgood.core.ui.UiLoadState.Success).data
    return base.copy(
      loadState = me.fru1t.gitgood.core.ui.UiLoadState.Success(
        success.copy(targetPropagationPrompt = prompt),
      ),
    )
  }

  @Test
  fun partialSwipeLeftShutsBackAndDoesNotDelete() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    composeRule.setContent {
      GitGoodTheme { ActiveWorkoutContent(state = buildCanvasState(), onEvent = { events += it }) }
    }

    val partialDistPx = with(composeRule.density) { (SET_ROW_DELETE_REVEAL_WIDTH * 0.45f).toPx() }
    composeRule.onNodeWithTag("workout_set_set_p1").performTouchInput {
      swipeLeft(startX = centerX, endX = centerX - partialDistPx, durationMillis = 150)
    }
    composeRule.waitForIdle()

    assertTrue(events.none { it is ActiveWorkoutUiEvent.DeleteSet })
    composeRule.onNodeWithTag("workout_set_set_p1_delete_button").assertDoesNotExist()
  }

  @Test
  fun fullSwipeLeftRevealsDeleteButtonWithoutAutoDeletingAndTapDeletes() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    composeRule.setContent {
      GitGoodTheme { ActiveWorkoutContent(state = buildCanvasState(), onEvent = { events += it }) }
    }

    val fullDistPx = with(composeRule.density) { (SET_ROW_DELETE_REVEAL_WIDTH + 56.dp).toPx() }
    composeRule.onNodeWithTag("workout_set_set_p1").performTouchInput {
      swipeLeft(startX = right - 12f, endX = (right - 12f) - fullDistPx, durationMillis = 200)
    }
    composeRule.waitForIdle()

    assertTrue(events.none { it is ActiveWorkoutUiEvent.DeleteSet })
    composeRule.onNodeWithTag("workout_set_set_p1_delete_button")
      .assertIsDisplayed()
      .assertIsEnabled()
      .performClick()
    composeRule.waitForIdle()

    assertTrue(events.contains(ActiveWorkoutUiEvent.DeleteSet("set_p1")))
  }

  @Test
  fun targetPropagationDrawerRendersButtonsAndDispatchesApplyAndClose() {
    val events = mutableListOf<ActiveWorkoutUiEvent>()
    val prompt = TargetPropagationPromptUi(
      sourceSetId = "set_p1",
      remainingCount = 1,
      summaryLabel = "Apply 115 lb × 8 reps to 1 remaining set?",
    )
    composeRule.setContent {
      GitGoodTheme {
        ActiveWorkoutContent(state = buildCanvasState(prompt = prompt), onEvent = { events += it })
      }
    }

    composeRule.onNodeWithTag("workout_set_set_p1_propagate_drawer").assertIsDisplayed()
    composeRule.onNodeWithText("Apply 115 lb × 8 reps to 1 remaining set?").assertIsDisplayed()

    composeRule.onNodeWithTag("workout_set_set_p1_propagate_apply").performClick()
    assertEquals(ActiveWorkoutUiEvent.ApplyTargetPropagation, events.last())

    composeRule.onNodeWithTag("workout_set_set_p1_propagate_close").performClick()
    assertEquals(ActiveWorkoutUiEvent.DismissTargetPropagation, events.last())
  }
}
