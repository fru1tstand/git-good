package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import me.fru1t.gitgood.core.contracts.nav.BodyweightCallerContext
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.LineChartAxisTick
import me.fru1t.gitgood.core.ui.components.LineChartPoint
import me.fru1t.gitgood.core.ui.components.LineChartScatterPoint
import me.fru1t.gitgood.core.ui.components.LineChartScatterStyle
import me.fru1t.gitgood.core.ui.components.ObsidianLineChartData
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class QuickBodyweightScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun logMode_omitsContextNoteAndCancelButton_andSupportsSteppersAndLogCta() {
    val today = LocalDate.of(2026, 1, 15)
    val events = mutableListOf<QuickBodyweightUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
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
    }

    composeRule.onNodeWithTag("bodyweight_context_note").assertDoesNotExist()
    composeRule.onNodeWithTag("bodyweight_cancel_button").assertDoesNotExist()
    composeRule.onNodeWithTag("bodyweight_xp_ribbon").assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_weight_error").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_date_error").performScrollTo().assertIsDisplayed()

    composeRule.onNodeWithTag("bodyweight_unit_KG").performScrollTo().performClick()
    assertTrue(events.contains(QuickBodyweightUiEvent.UnitChanged(WeightUnit.KG)))

    composeRule.onNodeWithTag("bodyweight_step_minus_1").performScrollTo().performClick()
    composeRule.onNodeWithTag("bodyweight_step_minus_0_1").performClick()
    composeRule.onNodeWithTag("bodyweight_step_plus_0_1").performClick()
    composeRule.onNodeWithTag("bodyweight_step_plus_1").performClick()
    assertTrue(events.contains(QuickBodyweightUiEvent.StepWeight(-1.0)))
    assertTrue(events.contains(QuickBodyweightUiEvent.StepWeight(-0.1)))
    assertTrue(events.contains(QuickBodyweightUiEvent.StepWeight(0.1)))
    assertTrue(events.contains(QuickBodyweightUiEvent.StepWeight(1.0)))

    composeRule.onNodeWithTag("bodyweight_weight_input").performScrollTo().performTextReplacement("180.5")
    assertTrue(events.contains(QuickBodyweightUiEvent.WeightInputChanged("180.5")))

    composeRule.onNodeWithTag("bodyweight_date_subtitle", useUnmergedTree = true).assertTextContains("Today")
    composeRule.onNodeWithTag("bodyweight_trend_card").assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_trend_empty").assertIsDisplayed()

    composeRule.onNodeWithTag("bodyweight_date_prev").performScrollTo().performClick()
    composeRule.onNodeWithTag("bodyweight_date_next").assertIsNotEnabled()
    assertTrue(events.contains(QuickBodyweightUiEvent.StepDateBack))

    composeRule.onNodeWithTag("bodyweight_save_button")
      .performScrollTo()
      .assertTextContains("Log")
      .performClick()
    assertTrue(events.contains(QuickBodyweightUiEvent.SaveClicked))
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Test
  fun dateCard_opensMaterialDatePickerDialogAndEmitsDateSelected() {
    val today = LocalDate.of(2026, 1, 15)
    val targetDate = LocalDate.of(2026, 1, 10)
    val targetDayLabel = DatePickerDefaults.dateFormatter().formatDate(
      dateMillis = targetDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
      locale = Locale.getDefault(),
      forContentDescription = true,
    )!!
    val events = mutableListOf<QuickBodyweightUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        QuickBodyweightModalContent(
          state = QuickBodyweightUiState(
            loadState = UiLoadState.Success(
              QuickBodyweightContent(
                isEditMode = false,
                callerContext = BodyweightCallerContext.TODAY_HUB,
                weightInput = "178.0",
                selectedUnit = WeightUnit.LB,
                selectedDate = today,
                dateInputText = today.toString(),
                today = today,
                bwEffLabel = "178.0 lb",
                bwEffSourceLabel = "Last reading",
                hasPriorBodyweight = true,
                todayCheckinXpAvailable = false,
                callerContextNote = "",
              ),
            ),
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("bodyweight_date_input").performScrollTo().performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("bodyweight_date_picker_confirm").assertIsDisplayed()
    composeRule.onNodeWithText(targetDayLabel, substring = true).performClick()
    composeRule.onNodeWithTag("bodyweight_date_picker_confirm").performClick()
    composeRule.waitForIdle()

    assertTrue(events.contains(QuickBodyweightUiEvent.DateSelected(targetDate)))
  }

  @Test
  fun editMode_hidesXpRibbonShowsEffSummaryUnitToggleLoggingStateAndDismissesViaCloseIcon() {
    val today = LocalDate.of(2026, 1, 15)
    val events = mutableListOf<QuickBodyweightUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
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
                dateSubtitle = "Tuesday",
                canStepDateForward = true,
                bwEffLabel = "82.5 kg",
                bwEffSourceLabel = "Last reading",
                hasPriorBodyweight = true,
                todayCheckinXpAvailable = false,
                callerContextNote = "Manage bodyweight check-in.",
                isSaving = true,
              ),
            ),
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("bodyweight_xp_ribbon").assertDoesNotExist()
    composeRule.onNodeWithTag("bodyweight_eff_summary", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_date_subtitle", useUnmergedTree = true).assertTextContains("Tuesday")
    composeRule.onNodeWithTag("bodyweight_save_button").performScrollTo().assertTextContains("Logging…")

    composeRule.onNodeWithTag("scrim_dismiss").performClick()
    composeRule.waitForIdle()
    assertTrue(events.contains(QuickBodyweightUiEvent.DismissClicked))
  }

  @Test
  fun folded344dp_fitsAllSteppersAndCardsWithoutHorizontalClipping() {
    val today = LocalDate.of(2026, 1, 15)
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          QuickBodyweightModalContent(
            state = QuickBodyweightUiState(
              loadState = UiLoadState.Success(
                QuickBodyweightContent(
                  isEditMode = false,
                  callerContext = BodyweightCallerContext.TODAY_HUB,
                  weightInput = "182.4",
                  selectedUnit = WeightUnit.LB,
                  selectedDate = today,
                  dateInputText = today.toString(),
                  today = today,
                  bwEffLabel = "182.0 lb",
                  bwEffSourceLabel = "7-day avg (4 readings)",
                  trendChartData = sampleScreenTrendChartData(),
                  hasSmoothedTrendLine = true,
                  hasPriorBodyweight = true,
                  todayCheckinXpAvailable = true,
                  callerContextNote = "",
                ),
              ),
            ),
            onEvent = {},
          )
        }
      }
    }

    val rootBounds = composeRule.onNodeWithTag("bodyweight_modal").getBoundsInRoot()
    val tags = listOf(
      "bodyweight_trend_card",
      "bodyweight_trend_chart",
      "bodyweight_weight_card",
      "bodyweight_step_minus_1",
      "bodyweight_step_minus_0_1",
      "bodyweight_weight_input",
      "bodyweight_step_plus_0_1",
      "bodyweight_step_plus_1",
      "bodyweight_date_card",
      "bodyweight_date_prev",
      "bodyweight_date_input",
      "bodyweight_date_subtitle",
      "bodyweight_date_next",
      "bodyweight_save_button",
    )
    tags.forEach { tag ->
      val bounds = composeRule.onNodeWithTag(tag, useUnmergedTree = true).getBoundsInRoot()
      assertTrue("$tag left ${bounds.left} < root left ${rootBounds.left}", bounds.left >= rootBounds.left - 0.5.dp)
      assertTrue("$tag right ${bounds.right} > root right ${rootBounds.right}", bounds.right <= rootBounds.right + 0.5.dp)
    }
  }

  @Test
  fun pastDateAndTrendChart_enablesForwardStepperShowsSubtitleAndRendersChart() {
    val today = LocalDate.of(2026, 1, 15)
    val events = mutableListOf<QuickBodyweightUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        QuickBodyweightModalContent(
          state = QuickBodyweightUiState(
            loadState = UiLoadState.Success(
              QuickBodyweightContent(
                isEditMode = false,
                callerContext = BodyweightCallerContext.TODAY_HUB,
                weightInput = "182.0",
                selectedUnit = WeightUnit.LB,
                selectedDate = today.minusDays(1),
                dateInputText = today.minusDays(1).toString(),
                today = today,
                dateSubtitle = "Yesterday",
                canStepDateForward = true,
                bwEffLabel = "182.0 lb",
                bwEffSourceLabel = "7-day avg (3 readings)",
                trendChartData = sampleScreenTrendChartData(),
                hasSmoothedTrendLine = true,
                hasPriorBodyweight = true,
                todayCheckinXpAvailable = true,
                callerContextNote = "",
              ),
            ),
          ),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("bodyweight_trend_card").assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_trend_chart").assertIsDisplayed()
    composeRule.onNodeWithTag("bodyweight_trend_empty").assertDoesNotExist()
    composeRule.onNodeWithTag("bodyweight_date_subtitle", useUnmergedTree = true).assertTextContains("Yesterday")
    composeRule.onNodeWithTag("bodyweight_date_next").performScrollTo().assertIsEnabled().performClick()
    assertTrue(events.contains(QuickBodyweightUiEvent.StepDateForward))
  }

  private fun sampleScreenTrendChartData(): ObsidianLineChartData = ObsidianLineChartData(
    xMin = 0f,
    xMax = 89f,
    yUnitLabel = "lb",
    xTicks = listOf(LineChartAxisTick(0f, "Oct"), LineChartAxisTick(58f, "Dec")),
    primaryCurve = listOf(LineChartPoint(10f, 183.0f), LineChartPoint(88f, 182.0f)),
    scatterPoints = listOf(LineChartScatterPoint(88f, 182.0f, LineChartScatterStyle.ACCENT)),
    semanticDescription = "3-month bodyweight trend in lb",
  )
}
