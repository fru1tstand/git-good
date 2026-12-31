package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CompactEffortAndRirTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun compactEffortStrip_supportsDismissLockAndHoldToUnlockTransitions() {
    var effort by mutableStateOf(3f)
    var isLocked by mutableStateOf(false)
    var lockApplyClicks = 0
    var dismissClicks = 0
    var unlockCount = 0

    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          CompactEffortStrip(
            effortValue = effort,
            onEffortChange = { effort = it },
            isFixedThreeSets = false,
            onToggleSetCountMode = {},
            hasManualPins = true,
            onResetManualPins = {},
            isLocked = isLocked,
            onLockAndApply = {
              lockApplyClicks++
              isLocked = true
            },
            onDismissEffort = {
              dismissClicks++
              isLocked = true
            },
            onUnlockEffort = {
              unlockCount++
              isLocked = false
            },
          )
        }
      }
    }

    composeRule.onNodeWithTag("effort_strip_reset_pins").assertTextContains("Reset Manual", substring = true)
    composeRule.onNodeWithText("Edit any set metric to pin it — pinned metrics ignore Effort.")
      .assertIsDisplayed()

    composeRule.onNodeWithTag("effort_strip_dismiss").assertTextContains("Dismiss").performClick()
    composeRule.waitForIdle()
    assertEquals(1, dismissClicks)
    composeRule.onNodeWithTag("effort_strip_locked").assertIsDisplayed()
    composeRule.onNodeWithTag("effort_strip_hold_unlock")
      .assertTextContains("Hold to Unlock", substring = true)
      .performSemanticsAction(SemanticsActions.OnLongClick)
    composeRule.waitForIdle()
    assertEquals(1, unlockCount)

    composeRule.onNodeWithTag("effort_strip_lock_apply")
      .assertTextContains("Lock & Set Goal")
      .performClick()
    composeRule.waitForIdle()
    assertEquals(1, lockApplyClicks)
    composeRule.onNodeWithTag("effort_strip_locked").assertIsDisplayed()
  }

  @Test
  fun muscleSetChips_rendersAllChipsInSingleLineWithoutOverflowWhenUncapped() {
    val allCounts = MajorMuscleGroup.entries.map { MuscleSetCount(it, 3) }
    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          MuscleSetChips(counts = allCounts)
        }
      }
    }

    composeRule.onNodeWithTag("muscle_set_chip_overflow").assertDoesNotExist()
    composeRule.onNodeWithTag("muscle_set_chip_chest").assertIsDisplayed()
  }

  @Test
  fun rirDisplayFormatters_andResponsiveStepperSize_returnExpectedValues() {
    assertEquals("Easy" to "(4+ RIR)", RirDisplayFormatters.splitLabel(RirFeedback.EASY))
    assertEquals("Moderate" to "(~2 RIR)", RirDisplayFormatters.splitLabel(RirFeedback.MODERATE))
    assertEquals("Hard" to "(0–1 RIR)", RirDisplayFormatters.splitLabel(RirFeedback.HARD))
    assertEquals("Moderate (~2 RIR)", RirDisplayFormatters.fullLabel(RirFeedback.MODERATE))

    assertEquals(38.dp, responsiveSquareStepperSize(344.dp))
    assertEquals(38.dp, responsiveSquareStepperSize(359.dp))
    assertEquals(44.dp, responsiveSquareStepperSize(360.dp))
    assertEquals(44.dp, responsiveSquareStepperSize(390.dp))
  }
}
