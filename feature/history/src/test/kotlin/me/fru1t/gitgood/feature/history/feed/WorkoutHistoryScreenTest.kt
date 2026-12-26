package me.fru1t.gitgood.feature.history.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.time.LocalDate
import java.time.YearMonth
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WorkoutHistoryScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun stateHost_rendersLoadingEmptyAndErrorStates() {
    val events = mutableListOf<WorkoutHistoryUiEvent>()
    var state by mutableStateOf(WorkoutHistoryUiState(loadState = UiLoadState.Loading))

    composeRule.setContent {
      WorkoutHistoryScreen(state = state, onEvent = { events.add(it) })
    }
    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    state = WorkoutHistoryUiState(
      filter = HistoryFilterState(fromLocalDate = LocalDate.of(2026, 1, 10), toLocalDate = LocalDate.of(2026, 1, 10)),
      loadState = UiLoadState.Empty(message = "No matches", actionLabel = "Clear Filters"),
    )
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("history_filter_date_clear_chip").assertIsDisplayed()
    composeRule.onNodeWithTag("state_empty_action").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.ClearAllFilters))

    state = WorkoutHistoryUiState(
      loadState = UiLoadState.Error(message = "Query error", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.RetryLoad))
  }

  @Test
  fun feedRow_exposesOverflowFallbackMenuAndPickerModeHeader() {
    val events = mutableListOf<WorkoutHistoryUiEvent>()
    val row = CommitRowUi(
      commitId = "c_1",
      localDate = LocalDate.of(2026, 1, 14),
      localDateLabel = "2026-01-14",
      zoneLabel = "UTC (UTC+0)",
      segmentCount = 1,
      originSummary = "TEMPLATE",
      branchName = "Push/Pull",
      completedSetsCount = 4,
      totalXpAwarded = 55,
      prCount = 1,
    )
    val content = WorkoutHistoryContent(
      pickerMode = false,
      viewMode = HistoryViewMode.FEED,
      commits = listOf(row),
      activeYearMonth = YearMonth.of(2026, 1),
    )

    composeRule.setContent {
      WorkoutHistoryScreen(
        state = WorkoutHistoryUiState(
          pickerMode = false,
          viewMode = HistoryViewMode.FEED,
          loadState = UiLoadState.Success(content),
        ),
        onEvent = { events.add(it) },
      )
    }

    composeRule.onNodeWithTag("history_log_past_button").assertIsDisplayed()
    composeRule.onNodeWithTag("history_import_fitnotes_button").assertIsDisplayed()
    composeRule.onNodeWithTag("history_commit_row_c_1").assertIsDisplayed()

    composeRule.onNodeWithTag("history_commit_c_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("history_commit_c_1_overflow_amend").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.AmendCommitClicked("c_1")))
  }

  @Test
  fun feedRow_negativeXpRendersWithoutDoublePlusMinusSign() {
    val row = CommitRowUi(
      commitId = "c_neg",
      localDate = LocalDate.of(2026, 1, 15),
      localDateLabel = "2026-01-15",
      zoneLabel = "UTC (UTC+0)",
      segmentCount = 1,
      originSummary = "TEMPLATE",
      completedSetsCount = 3,
      totalXpAwarded = -30,
    )
    val content = WorkoutHistoryContent(
      pickerMode = false,
      viewMode = HistoryViewMode.FEED,
      commits = listOf(row),
      activeYearMonth = YearMonth.of(2026, 1),
    )
    composeRule.setContent {
      WorkoutHistoryScreen(
        state = WorkoutHistoryUiState(
          pickerMode = false,
          viewMode = HistoryViewMode.FEED,
          loadState = UiLoadState.Success(content),
        ),
        onEvent = {},
      )
    }

    composeRule.onNodeWithText("3 sets · -30 XP").assertIsDisplayed()
    composeRule.onNodeWithText("+-30 XP", substring = true).assertDoesNotExist()
  }
}
