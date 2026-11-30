package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import java.time.LocalDate
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class QuickBodyweightScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun missingBodyweightActiveWorkoutContext_displaysFallbackNoteErrorsAndDismisses() {
    val today = LocalDate.of(2026, 1, 15)
    val events = mutableListOf<QuickBodyweightUiEvent>()

    composeRule.setContent {
      QuickBodyweightModalContent(
        state = QuickBodyweightUiState(
          loadState = UiLoadState.Success(
            QuickBodyweightContent(
              isEditMode = false,
              callerContext = BodyweightCallerContext.ACTIVE_WORKOUT,
              weightInput = "",
              selectedUnit = WeightUnit.LB,
              selectedDate = today,
              dateInputText = today.toString(),
              today = today,
              bwEffLabel = null,
              bwEffSourceLabel = null,
              hasPriorBodyweight = false,
              todayCheckinXpAvailable = true,
              callerContextNote = "Log bodyweight for accurate Bodyweight-relative loads, or dismiss to display relative-only load.",
              weightError = "Enter a weight greater than 0",
              dateError = "Date cannot be in the future",
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("bodyweight_context_note")
      .assertTextContains("relative-only load", substring = true)
    composeRule.onNodeWithTag("bodyweight_weight_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_date_error").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("bodyweight_weight_input").performTextReplacement("180.5")
    assertTrue(events.contains(QuickBodyweightUiEvent.WeightInputChanged("180.5")))

    composeRule.onNodeWithTag("bodyweight_cancel_button").performScrollTo().performClick()
    assertTrue(events.contains(QuickBodyweightUiEvent.DismissClicked))
  }

  @Test
  fun editMode_showsEditTitleAndSaveAndUnitToggle() {
    val today = LocalDate.of(2026, 1, 15)
    val events = mutableListOf<QuickBodyweightUiEvent>()

    composeRule.setContent {
      QuickBodyweightModalContent(
        state = QuickBodyweightUiState(
          loadState = UiLoadState.Success(
            QuickBodyweightContent(
              isEditMode = true,
              editRecordId = "bw_1",
              callerContext = BodyweightCallerContext.CHARACTER_SHEET,
              weightInput = "82.5",
              selectedUnit = WeightUnit.KG,
              selectedDate = today.minusDays(2),
              dateInputText = today.minusDays(2).toString(),
              today = today,
              bwEffLabel = "82.5 kg",
              bwEffSourceLabel = "Last reading",
              hasPriorBodyweight = true,
              todayCheckinXpAvailable = false,
              callerContextNote = "Manage bodyweight check-in.",
            ),
          ),
        ),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("bodyweight_eff_summary")
      .assertTextContains("Last reading", substring = true)
    composeRule.onNodeWithTag("bodyweight_unit_LB").performClick()
    assertTrue(events.contains(QuickBodyweightUiEvent.UnitChanged(WeightUnit.LB)))

    composeRule.onNodeWithTag("bodyweight_save_button").performScrollTo().performClick()
    assertTrue(events.contains(QuickBodyweightUiEvent.SaveClicked))
  }
}
