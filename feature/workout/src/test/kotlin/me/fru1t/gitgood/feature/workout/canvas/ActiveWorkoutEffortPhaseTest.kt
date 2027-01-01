package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import me.fru1t.gitgood.core.contracts.workout.TimerSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ActiveWorkoutEffortPhaseTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun preLockCanvasDisplaysRangeCellsAndDisablesCompletionUntilLocked() {
    val state = ActiveWorkoutUiMapper.map(
      draft = buildPreLockEffortDraft(isEffortLocked = false),
      timer = TimerSnapshot(),
      unitSystem = UnitSystem.IMPERIAL,
      flags = CanvasInteractionFlags(),
    )
    composeRule.setContent { ActiveWorkoutContent(state = state, onEvent = {}) }

    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_set_w"))
    // Warmup remains discrete scalar "8", completion box disabled ("—")
    composeRule.onNodeWithTag("workout_set_set_w_reactive_metric").assertTextContains("8")
    composeRule.onNodeWithTag("workout_set_set_w_complete_box").assertIsNotEnabled()

    // Unpinned working set renders "4–8" range & disabled "—" box, omitting Complete TalkBack action
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_set_1"))
    composeRule.onNodeWithTag("workout_set_set_1_reactive_metric").assertTextContains("4–8")
    composeRule.onNodeWithTag("workout_set_set_1_complete_box").assertIsNotEnabled().assertTextContains("—")
    val customLabels = composeRule.onNodeWithTag("workout_set_set_1")
      .fetchSemanticsNode().config[SemanticsActions.CustomActions].map { it.label }
    assertFalse("Complete set as planned" in customLabels)

    // Duration working set renders compact "0:45–1:00"
    composeRule.onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag("workout_set_set_dur"))
    composeRule.onNodeWithTag("workout_set_set_dur_reactive_metric")
      .assertTextContains("0:45–1:00")
  }
}

internal fun ComposeTestRule.scrollWorkoutNodeAboveFooter(
  itemTag: String,
  targetTag: String = itemTag,
): SemanticsNodeInteraction {
  onNodeWithTag("workout_canvas_list").performScrollToNode(hasTestTag(itemTag))
  val targetNode = onNodeWithTag(targetTag)
  val bounds = targetNode.fetchSemanticsNode().boundsInRoot
  val footerTop = onNodeWithTag("workout_footer_bar").fetchSemanticsNode().boundsInRoot.top
  if (bounds.bottom > footerTop - 4f) {
    val deltaY = (bounds.bottom - footerTop) + 24f
    onNodeWithTag("workout_canvas_list").performSemanticsAction(SemanticsActions.ScrollBy) { action ->
      action(0f, deltaY)
    }
    waitForIdle()
  }
  return targetNode
}
