package me.fru1t.gitgood.core.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SweatyThumbNumpadTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun validator_reactiveMode_allowsZeroAndOver30_rejectsNegativeAndDecimal() {
    assertEquals(
      NumpadValidationResult.Valid(0.0),
      NumpadValidator.validate("0", NumpadMode.REACTIVE_INTEGER),
    )
    assertEquals(
      NumpadValidationResult.Valid(31.0),
      NumpadValidator.validate("31", NumpadMode.REACTIVE_INTEGER),
    )
    assertEquals(
      NumpadValidationResult.Valid(125.0),
      NumpadValidator.validate("125", NumpadMode.REACTIVE_INTEGER),
    )
    assertTrue(
      NumpadValidator.validate("-1", NumpadMode.REACTIVE_INTEGER) is NumpadValidationResult.Invalid,
    )
    assertTrue(
      NumpadValidator.validate("5.5", NumpadMode.REACTIVE_INTEGER) is NumpadValidationResult.Invalid,
    )
  }

  @Test
  fun validator_anchorMode_enforcesAllowNegativeLoadFlag() {
    assertTrue(
      NumpadValidator.validate(
        rawText = "-12.5",
        mode = NumpadMode.ANCHOR_DECIMAL,
        allowNegativeLoad = false,
      ) is NumpadValidationResult.Invalid,
    )
    assertEquals(
      NumpadValidationResult.Valid(-12.5),
      NumpadValidator.validate(
        rawText = "-12.5",
        mode = NumpadMode.ANCHOR_DECIMAL,
        allowNegativeLoad = true,
      ),
    )
    assertEquals(
      NumpadValidationResult.Valid(0.0),
      NumpadValidator.validate(
        rawText = "0",
        mode = NumpadMode.ANCHOR_DECIMAL,
        allowNegativeLoad = false,
      ),
    )
  }

  @Test
  fun reactiveNumpad_allowsZeroAndHighReps_hidesDecimalAndSign_clampsStepperAtZero() {
    val confirmed = mutableListOf<Double>()
    composeRule.setContent {
      SweatyThumbNumpad(
        mode = NumpadMode.REACTIVE_INTEGER,
        initialText = "0",
        incrementStep = 1.0,
        onConfirm = { confirmed += it },
      )
    }

    composeRule.onNodeWithTag("numpad_key_decimal").assertDoesNotExist()
    composeRule.onNodeWithTag("numpad_sign").assertDoesNotExist()

    // Stepping down from 0 stays 0 (never negative) and confirms 0.
    composeRule.onNodeWithTag("numpad_step_minus").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("0")
    composeRule.onNodeWithTag("numpad_confirm").assertIsEnabled().performClick()

    // Enter 31 and confirm.
    composeRule.onNodeWithTag("numpad_clear").performClick()
    composeRule.onNodeWithTag("numpad_key_3").performClick()
    composeRule.onNodeWithTag("numpad_key_1").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("31")
    composeRule.onNodeWithTag("numpad_confirm").performClick()

    // Enter 125 and confirm.
    composeRule.onNodeWithTag("numpad_clear").performClick()
    composeRule.onNodeWithTag("numpad_key_1").performClick()
    composeRule.onNodeWithTag("numpad_key_2").performClick()
    composeRule.onNodeWithTag("numpad_key_5").performClick()
    composeRule.onNodeWithTag("numpad_confirm").performClick()

    assertEquals(listOf(0.0, 31.0, 125.0), confirmed)
  }

  @Test
  fun anchorNumpad_disallowsNegativeWhenFlagFalse_supportsDecimalAndStep() {
    val confirmed = mutableListOf<Double>()
    composeRule.setContent {
      SweatyThumbNumpad(
        mode = NumpadMode.ANCHOR_DECIMAL,
        initialText = "2.5",
        incrementStep = 5.0,
        allowNegativeLoad = false,
        unitLabel = "lb",
        onConfirm = { confirmed += it },
      )
    }

    composeRule.onNodeWithTag("numpad_sign").assertDoesNotExist()
    composeRule.onNodeWithTag("numpad_key_decimal").assertIsDisplayed()

    // +5.0 -> 7.5
    composeRule.onNodeWithTag("numpad_step_plus").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("7.5 lb")

    // -5.0 twice clamps at 0 (does not go to -2.5)
    composeRule.onNodeWithTag("numpad_step_minus").performClick()
    composeRule.onNodeWithTag("numpad_step_minus").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("0 lb")

    // Type 12.5 via keys and confirm
    composeRule.onNodeWithTag("numpad_clear").performClick()
    composeRule.onNodeWithTag("numpad_key_1").performClick()
    composeRule.onNodeWithTag("numpad_key_2").performClick()
    composeRule.onNodeWithTag("numpad_key_decimal").performClick()
    composeRule.onNodeWithTag("numpad_key_5").performClick()
    composeRule.onNodeWithTag("numpad_confirm").performClick()

    assertEquals(listOf(12.5), confirmed)
  }

  @Test
  fun anchorNumpad_showsErrorIfNegativeInitialWhenDisallowed() {
    composeRule.setContent {
      SweatyThumbNumpad(
        mode = NumpadMode.ANCHOR_DECIMAL,
        initialText = "-10",
        allowNegativeLoad = false,
        onConfirm = {},
      )
    }

    composeRule.onNodeWithTag("numpad_error").assertIsDisplayed()
    composeRule.onNodeWithTag("numpad_confirm").assertIsNotEnabled()
  }

  @Test
  fun anchorNumpad_allowsNegativeWhenRelativeBwEnabled() {
    val confirmed = mutableListOf<Double>()
    composeRule.setContent {
      SweatyThumbNumpad(
        mode = NumpadMode.ANCHOR_DECIMAL,
        initialText = "",
        incrementStep = 5.0,
        allowNegativeLoad = true,
        onConfirm = { confirmed += it },
      )
    }

    composeRule.onNodeWithTag("numpad_sign").assertIsDisplayed()
    composeRule.onNodeWithTag("numpad_key_2").performClick()
    composeRule.onNodeWithTag("numpad_key_5").performClick()
    composeRule.onNodeWithTag("numpad_sign").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("-25")
    composeRule.onNodeWithTag("numpad_confirm").assertIsEnabled().performClick()

    // Step -5 from -25 -> -30
    composeRule.onNodeWithTag("numpad_step_minus").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("-30")
    composeRule.onNodeWithTag("numpad_confirm").performClick()

    assertEquals(listOf(-25.0, -30.0), confirmed)
  }
}
