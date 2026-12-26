package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.components.WormholeTransitionKind
import me.fru1t.gitgood.core.ui.components.WormholeTransitionOverlay
import me.fru1t.gitgood.core.ui.components.evaluatePaperSmack
import me.fru1t.gitgood.core.ui.components.layoffStripes
import me.fru1t.gitgood.core.ui.components.recoveryStripes
import me.fru1t.gitgood.core.ui.components.rememberWormholeTransitionController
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
class Batch1PolishTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun modalScrimScaffold_dragHandleSwipeDownDismisses() {
    var dismissCount = 0
    composeRule.setContent {
      GitGoodTheme {
        ModalScrimScaffold(
          title = "Draggable Scrim",
          onDismiss = { dismissCount++ },
        ) {
          Text(text = "Body line 1")
          Text(text = "Body line 2")
          Text(text = "Body line 3")
        }
      }
    }

    composeRule.onNodeWithTag("scrim_drag_handle").assertIsDisplayed().performTouchInput {
      swipeDown(startY = centerY, endY = centerY + 320f, durationMillis = 120L)
    }
    composeRule.waitForIdle()
    assertEquals(1, dismissCount)
  }

  @Test
  fun wormholeTransitionOverlay_rendersBloomHalosAndInvokesMidpointSwap() {
    var swapped = false
    lateinit var controller: me.fru1t.gitgood.core.ui.components.WormholeTransitionController

    composeRule.setContent {
      GitGoodTheme {
        controller = rememberWormholeTransitionController()
        WormholeTransitionOverlay(controller = controller)
      }
    }

    composeRule.waitForIdle()
    composeRule.mainClock.autoAdvance = false
    composeRule.runOnUiThread {
      controller.trigger(WormholeTransitionKind.START_WORKOUT) { swapped = true }
    }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    assertTrue("activeTransition should be set", controller.activeTransition != null)

    composeRule.mainClock.advanceTimeBy(180L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("wormhole_bloom_top").assertIsDisplayed()
    composeRule.onNodeWithTag("wormhole_bloom_bottom").assertIsDisplayed()

    composeRule.mainClock.advanceTimeBy(260L)
    composeRule.waitForIdle()
    assertTrue("onMidpointSwap should fire", swapped)
    composeRule.onNodeWithText("START WORKOUT").assertExists()

    composeRule.mainClock.advanceTimeBy(1000L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("wormhole_transition_overlay").assertDoesNotExist()
  }

  @Test
  fun wormholeEvaluatePaperSmack_staysTransparentAtBoundsAndOpaqueMidWipe() {
    assertEquals(0f, evaluatePaperSmack(0f, 1000f).alpha, 0.001f)
    assertEquals(1f, evaluatePaperSmack(0.20f, 1000f).alpha, 0.001f)
    assertEquals(1f, evaluatePaperSmack(0.50f, 1000f).alpha, 0.001f)
    assertEquals(1f, evaluatePaperSmack(0.80f, 1000f).alpha, 0.001f)
    assertEquals(0f, evaluatePaperSmack(0.95f, 1000f).alpha, 0.001f)
    assertEquals(0f, evaluatePaperSmack(1f, 1000f).alpha, 0.001f)
  }

  @Test
  fun modalScrimScaffold_backdropClickAnimatesExitBeforeDismissCallback() {
    var dismissCount = 0
    composeRule.setContent {
      GitGoodTheme {
        ModalScrimScaffold(
          title = "Animated Backdrop",
          onDismiss = { dismissCount++ },
        ) {
          Text(text = "Sheet Content")
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("scrim_backdrop").performClick()
    assertEquals(0, dismissCount)

    composeRule.mainClock.advanceTimeBy(250L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.waitForIdle()
    assertEquals(1, dismissCount)
  }

  @Test
  fun recoveryStripes_renderAllWindowTypesAndLayoff() {
    composeRule.setContent {
      GitGoodTheme {
        val colors = GitGoodTheme.colors
        RecoveryWindowType.entries.forEach { type ->
          Box(
            modifier = Modifier
              .size(width = 120.dp, height = 36.dp)
              .recoveryStripes(type, colors),
          )
        }
        Box(
          modifier = Modifier
            .size(width = 120.dp, height = 36.dp)
            .layoffStripes(colors),
        )
      }
    }
    composeRule.waitForIdle()
  }
}
