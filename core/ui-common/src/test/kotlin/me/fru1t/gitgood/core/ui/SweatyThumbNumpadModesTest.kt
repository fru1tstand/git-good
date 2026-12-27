package me.fru1t.gitgood.core.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import me.fru1t.gitgood.core.model.SiConversions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SweatyThumbNumpadModesTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun validator_durationMmSs_parsesColonAndPlainSeconds_andSteps() {
    assertEquals(
      NumpadValidationResult.Valid(90.0),
      NumpadValidator.validate("01:30", NumpadMode.DURATION_MM_SS),
    )
    assertEquals(
      NumpadValidationResult.Valid(45.0),
      NumpadValidator.validate("45", NumpadMode.DURATION_MM_SS),
    )
    assertEquals(
      NumpadValidationResult.Valid(3909.0),
      NumpadValidator.validate("1:05:09", NumpadMode.DURATION_MM_SS),
    )
    assertTrue(
      NumpadValidator.validate("1:65", NumpadMode.DURATION_MM_SS) is NumpadValidationResult.Invalid,
    )
    assertTrue(
      NumpadValidator.validate("1:30.5", NumpadMode.DURATION_MM_SS) is NumpadValidationResult.Invalid,
    )

    assertEquals("0:", NumpadValidator.appendColon("", NumpadMode.DURATION_MM_SS))
    assertEquals("12:", NumpadValidator.appendColon("12", NumpadMode.DURATION_MM_SS))
    assertEquals("12:3", NumpadValidator.appendColon("12:3", NumpadMode.DURATION_MM_SS))

    assertEquals("01:45", NumpadValidator.step("01:30", 15.0, NumpadMode.DURATION_MM_SS))
    assertEquals("00:00", NumpadValidator.step("00:10", -15.0, NumpadMode.DURATION_MM_SS))
  }

  @Test
  fun validator_paceMmSs_convertsToSpeedMpsAndRejectsZeroOrMalformed() {
    val mileRes = NumpadValidator.validate("8:15", NumpadMode.PACE_MM_SS, paceUnit = PaceUnit.MIN_PER_MILE)
    assertTrue(mileRes is NumpadValidationResult.Valid)
    assertEquals(
      SiConversions.paceSecPerMileToSpeedMps(495.0),
      (mileRes as NumpadValidationResult.Valid).value,
      1e-6,
    )

    val ergRes = NumpadValidator.validate("2:05", NumpadMode.PACE_MM_SS, paceUnit = PaceUnit.MIN_PER_500M)
    assertTrue(ergRes is NumpadValidationResult.Valid)
    assertEquals(
      SiConversions.paceSecPer500mToSpeedMps(125.0),
      (ergRes as NumpadValidationResult.Valid).value,
      1e-6,
    )

    assertTrue(
      NumpadValidator.validate("8", NumpadMode.PACE_MM_SS) is NumpadValidationResult.Invalid,
    )
    assertTrue(
      NumpadValidator.validate("0:00", NumpadMode.PACE_MM_SS) is NumpadValidationResult.Invalid,
    )
    assertTrue(
      NumpadValidator.validate("5:70", NumpadMode.PACE_MM_SS) is NumpadValidationResult.Invalid,
    )
    assertEquals("8:10", NumpadValidator.step("8:15", -5.0, NumpadMode.PACE_MM_SS))
    assertEquals("0:01", NumpadValidator.step("0:03", -5.0, NumpadMode.PACE_MM_SS))
  }

  @Test
  fun durationNumpad_entersMmSsAndStepsFineAndLarge() {
    val confirmed = mutableListOf<Double>()
    composeRule.setContent {
      SweatyThumbNumpad(
        mode = NumpadMode.DURATION_MM_SS,
        initialText = "",
        incrementStep = 15.0,
        largeIncrementStep = 60.0,
        onConfirm = { confirmed += it },
      )
    }

    composeRule.onNodeWithTag("numpad_key_colon").assertIsDisplayed()
    composeRule.onNodeWithTag("numpad_step_large_minus").assertIsDisplayed()
    composeRule.onNodeWithTag("numpad_step_large_plus").assertIsDisplayed()

    composeRule.onNodeWithTag("numpad_key_1").performClick()
    composeRule.onNodeWithTag("numpad_key_colon").performClick()
    composeRule.onNodeWithTag("numpad_key_3").performClick()
    composeRule.onNodeWithTag("numpad_key_0").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("1:30")

    composeRule.onNodeWithTag("numpad_step_large_plus").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("02:30")

    composeRule.onNodeWithTag("numpad_step_minus").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("02:15")
    composeRule.onNodeWithTag("numpad_confirm").assertIsEnabled().performClick()

    assertEquals(listOf(135.0), confirmed)
  }

  @Test
  fun paceNumpad_togglesUnitsAndConvertsToCanonicalSpeedMps() {
    val confirmed = mutableListOf<Double>()
    val selectedUnits = mutableListOf<PaceUnit>()
    composeRule.setContent {
      SweatyThumbNumpad(
        mode = NumpadMode.PACE_MM_SS,
        initialText = "8:15",
        incrementStep = 5.0,
        largeIncrementStep = 15.0,
        initialPaceUnit = PaceUnit.MIN_PER_MILE,
        onPaceUnitChanged = { selectedUnits += it },
        onConfirm = { confirmed += it },
      )
    }

    composeRule.onNodeWithTag("numpad_display").assertTextContains("8:15 /mi")
    composeRule.onNodeWithTag("numpad_pace_unit_MIN_PER_KM").performClick()
    composeRule.onNodeWithTag("numpad_display").assertTextContains("5:08 /km")

    composeRule.onNodeWithTag("numpad_pace_unit_MIN_PER_500M").performClick()
    composeRule.onNodeWithTag("numpad_clear").performClick()
    composeRule.onNodeWithTag("numpad_confirm").assertIsNotEnabled()

    composeRule.onNodeWithTag("numpad_key_2").performClick()
    composeRule.onNodeWithTag("numpad_key_colon").performClick()
    composeRule.onNodeWithTag("numpad_key_0").performClick()
    composeRule.onNodeWithTag("numpad_key_5").performClick()
    composeRule.onNodeWithTag("numpad_confirm").assertIsEnabled().performClick()

    assertEquals(listOf(PaceUnit.MIN_PER_KM, PaceUnit.MIN_PER_500M), selectedUnits)
    assertEquals(1, confirmed.size)
    assertEquals(4.0, confirmed.single(), 1e-6)
  }

  @Test
  fun anchorNumpad_hidesLargeSteppersWhenNull_andShowsWhenProvided() {
    composeRule.setContent {
      SweatyThumbNumpad(
        mode = NumpadMode.ANCHOR_DECIMAL,
        initialText = "50",
        incrementStep = 5.0,
        largeIncrementStep = null,
        onConfirm = {},
      )
    }

    composeRule.onNodeWithTag("numpad_step_minus").assertIsDisplayed()
    composeRule.onNodeWithTag("numpad_step_plus").assertIsDisplayed()
    composeRule.onNodeWithTag("numpad_step_large_minus").assertDoesNotExist()
    composeRule.onNodeWithTag("numpad_step_large_plus").assertDoesNotExist()
  }
}
