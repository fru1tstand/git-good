package me.fru1t.gitgood.feature.history.retro

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.time.LocalDate
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RetroactiveLoggerScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun futureDateError_disablesSaveButtonAndClosedSeasonBadgeShowsForPastQuarter() {
    val events = mutableListOf<RetroactiveLoggerUiEvent>()
    val today = LocalDate.of(2026, 1, 15)
    val ex = RetroExerciseUi(
      localKey = "ex_1",
      exerciseId = "ex_press_1",
      canonicalName = "Synthetic Bench",
      sets = listOf(
        RetroSetUi(
          localKey = "set_1",
          rawAnchorText = "135",
          rawReactiveText = "8",
          stationSnapshot = StationSnapshot(),
        ),
      ),
    )

    var state by mutableStateOf(
      RetroactiveLoggerUiState(
        loadState = UiLoadState.Success(
          RetroactiveLoggerContent(
            selectedDate = today.plusDays(1),
            dateInputText = today.plusDays(1).toString(),
            todayLocalDate = today,
            dateValidationError = "Future dates are not allowed for retroactive workouts.",
            exercises = listOf(ex),
          ),
        ),
      ),
    )

    composeRule.setContent {
      RetroactiveLoggerScreen(state = state, onEvent = { events.add(it) })
    }

    composeRule.onNodeWithTag("retro_date_error").assertIsDisplayed()
    composeRule.onNodeWithTag("retro_save_button").performScrollTo().assertIsNotEnabled()

    val closedDate = LocalDate.of(2025, 11, 10)
    state = RetroactiveLoggerUiState(
      loadState = UiLoadState.Success(
        RetroactiveLoggerContent(
          selectedDate = closedDate,
          dateInputText = closedDate.toString(),
          todayLocalDate = today,
          targetSeasonId = SeasonId.fromLocalDate(closedDate),
          isClosedSeason = true,
          exercises = listOf(ex),
        ),
      ),
    )

    composeRule.onNodeWithTag("retro_closed_season_badge").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithTag("retro_effort_label").performScrollTo().assertIsDisplayed()
    composeRule.onNodeWithText("Effort: Improvement (3/6)").assertIsDisplayed()
    composeRule.onNodeWithTag("retro_set_set_1_overflow_trigger").performScrollTo().performClick()
    composeRule.onNodeWithTag("retro_set_set_1_overflow_duplicate").performClick()
    assertTrue(events.contains(RetroactiveLoggerUiEvent.DuplicateSet("ex_1", "set_1")))
  }
}
