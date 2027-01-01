package me.fru1t.gitgood.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class HoldFillButtonTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun resetFillOnCompleteFalse_completesAtDurationWithoutShortTapAndAllowsSubsequentHold() {
    var shortTaps = 0
    var holdCompletions = 0

    composeRule.setContent {
      GitGoodTheme {
        HoldFillButton(
          onHoldComplete = { holdCompletions++ },
          onShortTap = { shortTaps++ },
          holdDurationMs = 200L,
          resetFillOnComplete = false,
          modifier = Modifier.testTag("hold_btn_no_reset"),
        ) {
          Text(text = "Log")
        }
      }
    }

    composeRule.onNodeWithTag("hold_btn_no_reset").performClick()
    assertEquals(1, shortTaps)
    assertEquals(0, holdCompletions)

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("hold_btn_no_reset").performTouchInput { down(center) }
    composeRule.mainClock.advanceTimeBy(240L)
    composeRule.onNodeWithTag("hold_btn_no_reset").performTouchInput { up() }
    composeRule.mainClock.advanceTimeBy(150L)
    assertEquals(1, shortTaps)
    assertEquals(1, holdCompletions)

    composeRule.onNodeWithTag("hold_btn_no_reset").performTouchInput { down(center) }
    composeRule.mainClock.advanceTimeBy(240L)
    composeRule.onNodeWithTag("hold_btn_no_reset").performTouchInput { up() }
    composeRule.mainClock.advanceTimeBy(150L)
    assertEquals(1, shortTaps)
    assertEquals(2, holdCompletions)
  }

  @Test
  fun resetFillOnCompleteTrue_completesAndAcceptsSubsequentHolds() {
    var shortTaps = 0
    var holdCompletions = 0

    composeRule.setContent {
      GitGoodTheme {
        HoldFillButton(
          onHoldComplete = { holdCompletions++ },
          onShortTap = { shortTaps++ },
          holdDurationMs = 200L,
          resetFillOnComplete = true,
          modifier = Modifier.testTag("hold_btn_reset"),
        ) {
          Text(text = "Log")
        }
      }
    }

    composeRule.mainClock.autoAdvance = false
    repeat(2) { expectedIndex ->
      composeRule.onNodeWithTag("hold_btn_reset").performTouchInput { down(center) }
      composeRule.mainClock.advanceTimeBy(240L)
      composeRule.onNodeWithTag("hold_btn_reset").performTouchInput { up() }
      composeRule.mainClock.advanceTimeBy(150L)
      assertEquals(0, shortTaps)
      assertEquals(expectedIndex + 1, holdCompletions)
    }
  }

  @Test
  fun resetTrigger_resetsFillWithoutDroppingHoldCallback() {
    var holdCompletions = 0
    var resetTrigger by mutableIntStateOf(0)

    composeRule.setContent {
      GitGoodTheme {
        HoldFillButton(
          onHoldComplete = { holdCompletions++ },
          holdDurationMs = 200L,
          resetFillOnComplete = false,
          resetTrigger = resetTrigger,
          modifier = Modifier.testTag("hold_btn_trigger"),
        ) {
          Text(text = "Log")
        }
      }
    }

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("hold_btn_trigger").performTouchInput { down(center) }
    composeRule.mainClock.advanceTimeBy(240L)
    composeRule.onNodeWithTag("hold_btn_trigger").performTouchInput { up() }
    composeRule.mainClock.advanceTimeBy(60L)
    assertEquals(1, holdCompletions)

    resetTrigger++
    composeRule.mainClock.advanceTimeBy(200L)
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("hold_btn_trigger").performTouchInput { down(center) }
    composeRule.mainClock.advanceTimeBy(240L)
    composeRule.onNodeWithTag("hold_btn_trigger").performTouchInput { up() }
    composeRule.mainClock.advanceTimeBy(60L)
    assertEquals(2, holdCompletions)
  }

  @Test
  fun externalProgress_drivesHoldAndReportsHoldingStateTransitions() {
    var holdCompletions = 0
    val holdingTransitions = mutableListOf<Boolean>()
    lateinit var capturedProgress: Animatable<Float, *>

    composeRule.setContent {
      GitGoodTheme {
        capturedProgress = remember { Animatable(0f) }
        HoldFillButton(
          onHoldComplete = { holdCompletions++ },
          holdDurationMs = 200L,
          fillDirection = HoldFillDirection.HORIZONTAL_LTR,
          drawInternalFill = false,
          externalProgress = capturedProgress,
          onHoldingChanged = { holdingTransitions += it },
          modifier = Modifier.testTag("hold_btn_external"),
        ) {
          Text(text = "Log")
        }
      }
    }

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("hold_btn_external").performTouchInput { down(center) }
    composeRule.mainClock.advanceTimeBy(80L)
    assertTrue(holdingTransitions.last())
    assertTrue(capturedProgress.value > 0.1f)
    composeRule.onNodeWithTag("hold_btn_external").performTouchInput { up() }
    composeRule.mainClock.advanceTimeBy(150L)
    assertFalse(holdingTransitions.last())
    assertEquals(0, holdCompletions)

    composeRule.onNodeWithTag("hold_btn_external").performTouchInput { down(center) }
    composeRule.mainClock.advanceTimeBy(240L)
    composeRule.onNodeWithTag("hold_btn_external").performTouchInput { up() }
    composeRule.mainClock.advanceTimeBy(60L)
    assertEquals(1, holdCompletions)
    assertFalse(holdingTransitions.last())
  }

  @Test
  fun disabledButton_tapInvokesOnDisabledTapWithoutTriggeringShortTapOrHold() {
    var disabledTaps = 0
    var shortTaps = 0
    var holdCompletions = 0

    composeRule.setContent {
      GitGoodTheme {
        HoldFillButton(
          onHoldComplete = { holdCompletions++ },
          onShortTap = { shortTaps++ },
          onDisabledTap = { disabledTaps++ },
          enabled = false,
          modifier = Modifier.testTag("hold_btn_disabled"),
        ) {
          Text(text = "—")
        }
      }
    }

    composeRule.onNodeWithTag("hold_btn_disabled").performClick()
    assertEquals(1, disabledTaps)
    assertEquals(0, shortTaps)
    assertEquals(0, holdCompletions)

    composeRule.onNodeWithTag("hold_btn_disabled")
      .performSemanticsAction(SemanticsActions.OnClick)
    assertEquals(2, disabledTaps)
    assertEquals(0, shortTaps)
    assertEquals(0, holdCompletions)
  }
}
