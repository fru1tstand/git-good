package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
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
class NonagonAndStepperUnitTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun shareToRadius_mapsZeroTargetReferenceAndFullSaturationCorrectly() {
    assertEquals(0f, shareToRadius(0f, 100f), 0.001f)
    assertEquals(75f, shareToRadius(0.22f, 100f), 0.01f)
    val fullR = shareToRadius(1.0f, 100f)
    assertTrue("Expected 100% radius in 118..119.5, got $fullR", fullR in 118f..119.5f)
  }

  @Test
  fun evaluateXpCoinOffset_matchesSpreadApexAndLandingBoundaries() {
    val start = evaluateXpCoinOffset(0f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(0f, start.first, 0.001f)
    assertEquals(0f, start.second, 0.001f)
    assertEquals(0f, start.third, 0.001f)

    val apex = evaluateXpCoinOffset(0.16f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(-60f, apex.second, 0.01f)
    assertEquals(1f, apex.third, 0.001f)

    val maxSpread = evaluateXpCoinOffset(0.40f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(40f, maxSpread.first, 0.01f)

    val absorb = evaluateXpCoinOffset(0.92f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(1f, absorb.third, 0.01f)

    val end = evaluateXpCoinOffset(1.0f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(0f, end.first, 0.001f)
    assertEquals(240f, end.second, 0.01f)
    assertEquals(0f, end.third, 0.001f)
  }

  @Test
  fun flankedSteppersAndInlineRestStepper_fitWithinFoldedWidthAndUpdateValues() {
    var minReps by mutableStateOf("8")
    var maxReps by mutableStateOf("12")
    var restInput by mutableStateOf("90")
    val steppedRest = mutableListOf<Int>()
    var committedRest = 0

    composeRule.setContent {
      GitGoodTheme {
        Column(
          modifier = Modifier.width(344.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            FlankedNumericStepper(
              value = minReps,
              onValueChange = { minReps = it },
              onDecrement = { minReps = ((minReps.toIntOrNull() ?: 8) - 1).toString() },
              onIncrement = { minReps = ((minReps.toIntOrNull() ?: 8) + 1).toString() },
              label = "MIN REPS",
              compact = true,
              modifier = Modifier.weight(1f),
              minusTestTag = "min_minus",
              plusTestTag = "min_plus",
              inputTestTag = "min_input",
            )
            FlankedNumericStepper(
              value = maxReps,
              onValueChange = { maxReps = it },
              onDecrement = { maxReps = ((maxReps.toIntOrNull() ?: 12) - 1).toString() },
              onIncrement = { maxReps = ((maxReps.toIntOrNull() ?: 12) + 1).toString() },
              label = "MAX REPS",
              compact = true,
              modifier = Modifier.weight(1f),
              minusTestTag = "max_minus",
              plusTestTag = "max_plus",
              inputTestTag = "max_input",
            )
          }
          InlineRestStepperBlock(
            restInput = restInput,
            placeholderSeconds = 90,
            onRestInputChange = { restInput = it },
            onStepSeconds = { delta ->
              steppedRest += delta
              restInput = ((restInput.toIntOrNull() ?: 90) + delta).toString()
            },
            onCommitInput = { committedRest++ },
            tagPrefix = "test_rest",
          )
        }
      }
    }

    val maxPlusBounds = composeRule.onNodeWithTag("max_plus").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected compact right stepper <= 344.dp, got ${maxPlusBounds.right}", maxPlusBounds.right <= 344.dp)

    val restPlus30Bounds = composeRule.onNodeWithTag("test_rest_plus_30").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected +30s stepper <= 344.dp, got ${restPlus30Bounds.right}", restPlus30Bounds.right <= 344.dp)

    composeRule.onNodeWithTag("min_plus").performClick()
    assertEquals("9", minReps)
    composeRule.onNodeWithTag("max_input").performTextReplacement("15")
    assertEquals("15", maxReps)
    composeRule.onNodeWithTag("test_rest_minus_5").performClick()
    assertEquals(listOf(-5), steppedRest)
    assertEquals("85", restInput)
    assertEquals(0, committedRest)
  }

  @Test
  fun flankedNumericStepper_buttonsClearFocusAndInputWidthIsBounded() {
    var count by mutableStateOf("3")

    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          FlankedNumericStepper(
            value = count,
            onValueChange = { count = it },
            onDecrement = { count = ((count.toIntOrNull() ?: 3) - 1).toString() },
            onIncrement = { count = ((count.toIntOrNull() ?: 3) + 1).toString() },
            minusTestTag = "s_minus",
            plusTestTag = "s_plus",
            inputTestTag = "s_input",
          )
        }
      }
    }

    val inputWidth = composeRule.onNodeWithTag("s_input").assertIsDisplayed().getUnclippedBoundsInRoot().width
    assertTrue("Expected bounded stepper input width <= 56.dp, got $inputWidth", inputWidth <= 56.dp)

    composeRule.onNodeWithTag("s_input").performClick()
    composeRule.onNodeWithTag("s_input").assertIsFocused()
    composeRule.onNodeWithTag("s_plus").performClick()
    composeRule.onNodeWithTag("s_input").assertIsNotFocused()
    assertEquals("4", count)

    composeRule.onNodeWithTag("s_input").performSemanticsAction(SemanticsActions.RequestFocus)
    composeRule.onNodeWithTag("s_input").assertIsFocused()
    composeRule.onNodeWithTag("s_minus").performClick()
    composeRule.onNodeWithTag("s_input").assertIsNotFocused()
    assertEquals("3", count)
  }

  @Test
  fun flankedStepperFillCenterFalse_andInlineRestStepper_fitNarrowAndClearFocus() {
    var reps by mutableStateOf("8")
    var restInput by mutableStateOf("90")
    val stepped = mutableListOf<Int>()

    composeRule.setContent {
      GitGoodTheme {
        Column(
          modifier = Modifier.width(344.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Reps",
              modifier = Modifier.weight(1f).testTag("inline_label"),
            )
            FlankedNumericStepper(
              value = reps,
              onValueChange = { reps = it },
              onDecrement = { reps = ((reps.toIntOrNull() ?: 8) - 1).toString() },
              onIncrement = { reps = ((reps.toIntOrNull() ?: 8) + 1).toString() },
              compact = true,
              fillCenterSpace = false,
              minusTestTag = "inline_minus",
              plusTestTag = "inline_plus",
              inputTestTag = "inline_input",
            )
          }
          InlineRestStepperBlock(
            restInput = restInput,
            placeholderSeconds = 90,
            onRestInputChange = { restInput = it },
            onStepSeconds = { delta ->
              stepped += delta
              restInput = ((restInput.toIntOrNull() ?: 90) + delta).toString()
            },
            onCommitInput = {},
            tagPrefix = "rest_focus",
          )
        }
      }
    }

    composeRule.onNodeWithTag("inline_label").assertIsDisplayed()
    val inlineWidth = composeRule.onNodeWithTag("inline_input").assertIsDisplayed().getUnclippedBoundsInRoot().width
    assertTrue("Expected compact inline input <= 48.dp, got $inlineWidth", inlineWidth <= 48.dp)
    val inlinePlusBounds = composeRule.onNodeWithTag("inline_plus").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected inline stepper <= 344.dp, got ${inlinePlusBounds.right}", inlinePlusBounds.right <= 344.dp)

    val restWidth = composeRule.onNodeWithTag("rest_focus_input").assertIsDisplayed().getUnclippedBoundsInRoot().width
    assertTrue("Expected bounded rest input <= 72.dp, got $restWidth", restWidth <= 72.dp)
    composeRule.onNodeWithText("s").assertDoesNotExist()

    composeRule.onNodeWithTag("rest_focus_input").performClick()
    composeRule.onNodeWithTag("rest_focus_input").assertIsFocused()
    composeRule.onNodeWithTag("rest_focus_plus_5").performClick()
    composeRule.onNodeWithTag("rest_focus_input").assertIsNotFocused()
    assertEquals(listOf(5), stepped)
  }

  @Test
  fun suffixVisualTransformation_andFlankedNumericStepperWithSuffix_renderInlineWithoutSeparateNode() {
    val transformation = SuffixVisualTransformation(suffix = "s", suffixColor = Color.Gray)

    val emptyResult = transformation.filter(AnnotatedString(""))
    assertEquals("", emptyResult.text.text)

    val transformedResult = transformation.filter(AnnotatedString("150"))
    assertEquals("150s", transformedResult.text.text)
    assertEquals(3, transformedResult.offsetMapping.originalToTransformed(3))
    assertEquals(3, transformedResult.offsetMapping.transformedToOriginal(4))

    var seconds by mutableStateOf("90")
    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          FlankedNumericStepper(
            value = seconds,
            onValueChange = { seconds = it },
            onDecrement = {},
            onIncrement = {},
            suffix = "s",
            minusTestTag = "suffix_minus",
            plusTestTag = "suffix_plus",
            inputTestTag = "suffix_input",
          )
        }
      }
    }

    val plusBounds = composeRule.onNodeWithTag("suffix_plus").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected suffix stepper <= 344.dp, got ${plusBounds.right}", plusBounds.right <= 344.dp)
    composeRule.onNodeWithTag("suffix_input").assertIsDisplayed()
    composeRule.onNodeWithText("s").assertDoesNotExist()
  }
}
