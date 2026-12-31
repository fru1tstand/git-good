package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import kotlin.math.abs
import me.fru1t.gitgood.core.model.SetAttributes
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
class WorkoutSetPrimitivesTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun setAttributePills_togglesInactiveVisibilityAndClick() {
    var clicks = 0
    composeRule.setContent {
      GitGoodTheme {
        Column {
          SetAttributePills(
            attributes = SetAttributes(warmup = true, restPause = true),
            showInactiveWdf = true,
            onClick = { clicks++ },
            modifier = Modifier.testTag("pills_full"),
          )
          SetAttributePills(
            attributes = SetAttributes(failure = true),
            showInactiveWdf = false,
            modifier = Modifier.testTag("pills_active_only"),
          )
        }
      }
    }

    composeRule.onNodeWithTag("pills_full").performClick()
    assertEquals(1, clicks)
    composeRule.onNodeWithText("D", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("RP", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("pills_active_only").assertIsDisplayed()
  }

  @Test
  fun sectionHeaderMetricPairAndBadges_renderAndInvokeCallbacks() {
    var anchorClicks = 0
    var reactiveClicks = 0
    var reactiveLongClicks = 0

    composeRule.setContent {
      GitGoodTheme {
        Column {
          WorkoutSectionHeaderRow(
            title = "Incline Dumbbell Press",
            subtitle = "Bench 30°",
            restSeconds = 90,
            isSupersetGroup = true,
          )
          WorkoutSetMetricPair(
            anchorValue = "75",
            anchorUnit = "lb",
            reactiveValue = "8",
            reactiveUnit = "reps",
            isAnchorPinned = true,
            isReactivePinned = true,
            anchorModifier = Modifier.testTag("metric_anchor"),
            reactiveModifier = Modifier.testTag("metric_reactive"),
            anchorPinDotModifier = Modifier.testTag("anchor_dot"),
            reactivePinDotModifier = Modifier.testTag("reactive_dot"),
            onAnchorClick = { anchorClicks++ },
            onReactiveClick = { reactiveClicks++ },
            onReactiveLongClick = { reactiveLongClicks++ },
          )
          SetAchievedBadge(label = "✓ 8", isPr = true, modifier = Modifier.testTag("achieved_pr"))
          SetPrBadge(modifier = Modifier.testTag("pr_pill"))
          SetStatusTagPill(
            label = "SUPERSET",
            accent = GitGoodTheme.colors.supersetSlotA,
            modifier = Modifier.testTag("status_pill"),
          )
        }
      }
    }

    composeRule.onNodeWithText("Incline Dumbbell Press").assertIsDisplayed()
    composeRule.onNodeWithText("90s").assertIsDisplayed()
    composeRule.onNodeWithText("💤 90s").assertDoesNotExist()
    composeRule.onNodeWithTag("anchor_dot", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("reactive_dot", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("metric_anchor").performClick()
    composeRule.onNodeWithTag("metric_reactive").performClick()
    composeRule.onNodeWithTag("metric_reactive").performTouchInput { longClick() }

    assertEquals(1, anchorClicks)
    assertEquals(1, reactiveClicks)
    assertEquals(1, reactiveLongClicks)

    composeRule.onNodeWithTag("achieved_pr").assertIsDisplayed()
    composeRule.onNodeWithTag("pr_pill").assertIsDisplayed()
    composeRule.onNodeWithText("PR", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("🏆 PR", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithTag("status_pill").assertIsDisplayed()
  }

  @Test
  fun workoutSetMetricPair_rendersPerMetricDiagonalPrPillsAndBwNarrowSpacing() {
    composeRule.setContent {
      GitGoodTheme {
        Column {
          WorkoutSetMetricPair(
            anchorValue = "BW + 25",
            anchorUnit = "lb",
            reactiveValue = "10",
            reactiveUnit = "reps",
            isAnchorPinned = true,
            isReactivePinned = false,
            isAnchorPr = true,
            isReactivePr = true,
            anchorPinDotModifier = Modifier.testTag("bw_anchor_manual_icon"),
            anchorPrModifier = Modifier.testTag("bw_anchor_pr"),
            reactivePrModifier = Modifier.testTag("bw_reactive_pr"),
          )
          WorkoutSetMetricPair(
            anchorValue = "BW",
            anchorUnit = "",
            reactiveValue = "8",
            reactiveUnit = "reps",
            isAnchorPinned = true,
            isAnchorPr = false,
            isReactivePr = false,
            anchorPinDotModifier = Modifier.testTag("pure_bw_manual_icon"),
            anchorPrModifier = Modifier.testTag("pure_bw_anchor_pr"),
            reactivePrModifier = Modifier.testTag("pure_bw_reactive_pr"),
          )
        }
      }
    }

    composeRule.onNodeWithText("BW + 25").assertIsDisplayed()
    composeRule.onNodeWithTag("bw_anchor_manual_icon", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("bw_anchor_pr", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("bw_reactive_pr", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("pure_bw_manual_icon", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("pure_bw_anchor_pr").assertDoesNotExist()
    composeRule.onNodeWithTag("pure_bw_reactive_pr").assertDoesNotExist()
  }

  @Test
  fun workoutSetMetricPair_skipsPopOnNonZeroInitialTriggerAndAnimatesOnIncrement() {
    var reactiveTrigger by mutableIntStateOf(0)
    lateinit var anchorAnim: Animatable<Float, *>
    lateinit var reactiveAnim: Animatable<Float, *>
    composeRule.setContent {
      GitGoodTheme {
        anchorAnim = rememberPopScale(trigger = 1)
        reactiveAnim = rememberPopScale(trigger = reactiveTrigger)
        WorkoutSetMetricPair(
          anchorValue = "100",
          anchorUnit = "lb",
          reactiveValue = "8",
          reactiveUnit = "reps",
          anchorPopTrigger = 1,
          reactivePopTrigger = reactiveTrigger,
          anchorModifier = Modifier.testTag("pop_anchor"),
          reactiveModifier = Modifier.testTag("pop_reactive"),
        )
      }
    }
    composeRule.waitForIdle()
    composeRule.mainClock.autoAdvance = false
    composeRule.mainClock.advanceTimeBy(80L)
    composeRule.waitForIdle()
    assertTrue(
      "Non-zero initial pop trigger must not animate on initial composition (was ${anchorAnim.value})",
      abs(anchorAnim.value - 1f) < 0.001f,
    )
    assertTrue(
      "Zero initial pop trigger must stay at 1.0x (was ${reactiveAnim.value})",
      abs(reactiveAnim.value - 1f) < 0.001f,
    )

    composeRule.runOnUiThread { reactiveTrigger = 1 }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    composeRule.mainClock.advanceTimeBy(80L)
    composeRule.waitForIdle()
    assertTrue(
      "Incrementing pop trigger from 0 -> 1 must scale reactive metric up (was ${reactiveAnim.value})",
      reactiveAnim.value > 1.05f,
    )

    composeRule.mainClock.advanceTimeBy(200L)
    composeRule.waitForIdle()
    assertTrue(
      "Pop animation should settle back to 1.0x (was ${reactiveAnim.value})",
      abs(reactiveAnim.value - 1f) < 0.001f,
    )
  }
}
