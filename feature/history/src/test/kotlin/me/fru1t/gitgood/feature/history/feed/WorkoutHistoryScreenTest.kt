package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onChild
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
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
      GitGoodTheme {
        WorkoutHistoryScreen(state = state, onEvent = { events.add(it) })
      }
    }
    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    state = WorkoutHistoryUiState(
      filter = HistoryFilterState(
        fromLocalDate = LocalDate.of(2026, 1, 10),
        toLocalDate = LocalDate.of(2026, 1, 10),
      ),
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
  fun headerOverflowMenu_exposesAllThreeActionsAndHidesInPickerMode() {
    val events = mutableListOf<WorkoutHistoryUiEvent>()
    var pickerMode by mutableStateOf(false)
    val content = WorkoutHistoryContent(
      pickerMode = false,
      viewMode = HistoryViewMode.FEED,
      todayDate = LocalDate.of(2027, 1, 18),
    )

    composeRule.setContent {
      GitGoodTheme {
        WorkoutHistoryScreen(
          state = WorkoutHistoryUiState(
            pickerMode = pickerMode,
            viewMode = HistoryViewMode.FEED,
            loadState = UiLoadState.Success(content.copy(pickerMode = pickerMode)),
          ),
          onEvent = { events.add(it) },
        )
      }
    }

    composeRule.onNodeWithTag("history_header_overflow_trigger").performClick()
    composeRule.onNodeWithTag("history_menu_log_past").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.LogPastWorkoutClicked))

    composeRule.onNodeWithTag("history_header_overflow_trigger").performClick()
    composeRule.onNodeWithTag("history_menu_import_fitnotes").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.ImportFitNotesClicked))

    composeRule.onNodeWithTag("history_header_overflow_trigger").performClick()
    composeRule.onNodeWithTag("history_menu_past_rewinds").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.PastRewindsClicked))

    pickerMode = true
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("history_header_overflow_trigger").assertDoesNotExist()
  }

  @Test
  fun tabsAndFilterBar_showFilterBarOnlyOnFeedWithRotationLabel() {
    val events = mutableListOf<WorkoutHistoryUiEvent>()
    var mode by mutableStateOf(HistoryViewMode.FEED)
    val today = LocalDate.of(2027, 1, 18)

    composeRule.setContent {
      GitGoodTheme {
        val content = WorkoutHistoryContent(
          viewMode = mode,
          todayDate = today,
          contributionDays = listOf(ContributionDayUi(today, 1, 450, emptyList())),
        )
        WorkoutHistoryScreen(
          state = WorkoutHistoryUiState(
            viewMode = mode,
            loadState = UiLoadState.Success(content),
          ),
          onEvent = { events.add(it) },
        )
      }
    }

    composeRule.onNodeWithTag("history_search_input").assertIsDisplayed()
    composeRule.onNodeWithText("Rotation").assertIsDisplayed()

    composeRule.onNodeWithTag("history_mode_calendar").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.CALENDAR)))
    mode = HistoryViewMode.CALENDAR
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("history_search_input").assertDoesNotExist()

    composeRule.onNodeWithTag("history_mode_graph").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.GRAPH)))
    mode = HistoryViewMode.GRAPH
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("history_search_input").assertDoesNotExist()
    composeRule.onNodeWithTag("history_graph_past_rewinds_link").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.PastRewindsClicked))
  }

  @Test
  fun feedRow_omitsOverflowMenu_formatsNegativeXp_andClicksRow() {
    val events = mutableListOf<WorkoutHistoryUiEvent>()
    val positiveRow = CommitRowUi(
      commitId = "c_1",
      localDate = LocalDate.of(2027, 1, 14),
      title = "Upper A",
      dateLabel = "Jan 14, 2027",
      subtitleLine = "Jan 14, 2027 · 3-Day Maintenance · 22 sets",
      zoneLabel = "UTC (UTC+0)",
      segmentCount = 1,
      originSummary = "TEMPLATE",
      branchName = "3-Day Maintenance",
      muscleSetCounts = listOf(MuscleSetCount(MajorMuscleGroup.CHEST, 8)),
      prMuscles = setOf(MajorMuscleGroup.CHEST),
      completedSetsCount = 22,
      totalXpAwarded = 1110,
      prCount = 1,
    )
    val negRow = CommitRowUi(
      commitId = "c_neg",
      localDate = LocalDate.of(2027, 1, 15),
      title = "Recovery Flush",
      dateLabel = "Jan 15, 2027",
      subtitleLine = "Jan 15, 2027 · 3 sets",
      zoneLabel = "UTC (UTC+0)",
      segmentCount = 1,
      originSummary = "RETRO",
      completedSetsCount = 3,
      totalXpAwarded = -30,
    )
    val content = WorkoutHistoryContent(
      viewMode = HistoryViewMode.FEED,
      commits = listOf(positiveRow, negRow),
      todayDate = LocalDate.of(2027, 1, 18),
    )

    composeRule.setContent {
      GitGoodTheme {
        WorkoutHistoryScreen(
          state = WorkoutHistoryUiState(
            viewMode = HistoryViewMode.FEED,
            loadState = UiLoadState.Success(content),
          ),
          onEvent = { events.add(it) },
        )
      }
    }

    composeRule.onNodeWithTag("history_commit_c_1_overflow_trigger").assertDoesNotExist()
    composeRule.onNodeWithTag("history_commit_row_c_1").performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.CommitClicked("c_1")))

    composeRule.onNodeWithTag("history_feed_list")
      .performScrollToNode(hasTestTag("history_commit_row_c_neg"))
    composeRule.onNodeWithTag("history_commit_xp_c_neg", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("-30 XP", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("+-30 XP", substring = true, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun calendarPane_rendersUniformCellsAndStickyHeadersWithin344dpWithoutPrevNext() {
    val events = mutableListOf<WorkoutHistoryUiEvent>()
    val today = LocalDate.of(2027, 1, 18)
    val months = WorkoutHistoryUiMapper.buildCalendarMonths(
      earliestDate = LocalDate.of(2026, 12, 10),
      today = today,
      projections = listOf(
        me.fru1t.gitgood.core.contracts.history.DailyProjection(
          localDate = today,
          commitCount = 1,
          commitIds = listOf("c_1"),
          totalXpAwarded = 450,
          activeRecoveryModes = listOf(EffectiveRecoveryMode.DELOAD),
          completedSetsCount = 14,
          workingSetsCount = 12,
        ),
      ),
      recoveryWindows = emptyList(),
      weekStartDay = DayOfWeek.MONDAY,
      selectedFilterDate = null,
    )
    val content = WorkoutHistoryContent(
      viewMode = HistoryViewMode.CALENDAR,
      todayDate = today,
      calendarMonths = months,
    )

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          WorkoutHistoryScreen(
            state = WorkoutHistoryUiState(
              viewMode = HistoryViewMode.CALENDAR,
              loadState = UiLoadState.Success(content),
            ),
            onEvent = { events.add(it) },
          )
        }
      }
    }

    composeRule.onNodeWithTag("history_calendar_prev_month").assertDoesNotExist()
    composeRule.onNodeWithTag("history_calendar_next_month").assertDoesNotExist()
    composeRule.onNodeWithTag("history_calendar_month_header_2027-01").assertIsDisplayed()

    val dayCell = composeRule.onNodeWithTag("history_calendar_day_2027-01-18")
    dayCell.assertIsDisplayed()
    val bounds = dayCell.getUnclippedBoundsInRoot()
    assertTrue("Day cell clipped past 344dp: $bounds", bounds.right <= 344.dp)

    dayCell.performClick()
    assertTrue(events.contains(WorkoutHistoryUiEvent.CalendarDayClicked(today)))
  }

  @Test
  fun calendarTimelineScrubber_rendersUncrushedMonthBubbleDuringDrag() {
    val today = LocalDate.of(2027, 1, 18)
    val months = WorkoutHistoryUiMapper.buildCalendarMonths(
      earliestDate = LocalDate.of(2026, 7, 1),
      today = today,
      projections = emptyList(),
      recoveryWindows = emptyList(),
      weekStartDay = DayOfWeek.MONDAY,
      selectedFilterDate = null,
    )
    val content = WorkoutHistoryContent(
      viewMode = HistoryViewMode.CALENDAR,
      todayDate = today,
      calendarMonths = months,
    )

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp).height(600.dp)) {
          WorkoutHistoryScreen(
            state = WorkoutHistoryUiState(
              viewMode = HistoryViewMode.CALENDAR,
              loadState = UiLoadState.Success(content),
            ),
            onEvent = {},
          )
        }
      }
    }

    val scrubber = composeRule.onNodeWithTag("history_calendar_timeline_scrubber")
    scrubber.performTouchInput {
      down(center)
      moveBy(Offset(0f, 80f))
    }
    composeRule.waitForIdle()

    val bubble = composeRule.onNodeWithTag("history_calendar_timeline_bubble")
    val thumb = composeRule.onNodeWithTag("history_calendar_timeline_thumb")
    bubble.assertIsDisplayed()
    thumb.assertIsDisplayed()
    val scrubberBounds = scrubber.getUnclippedBoundsInRoot()
    val bubbleBounds = bubble.getUnclippedBoundsInRoot()
    val thumbBounds = thumb.getUnclippedBoundsInRoot()
    assertTrue(
      "Expected bubble to extend left of 36dp scrubber strip: bubble=$bubbleBounds, scrubber=$scrubberBounds",
      bubbleBounds.left < scrubberBounds.left,
    )
    assertTrue(
      "Expected bubble left of thumb without overlap: bubble=$bubbleBounds, thumb=$thumbBounds",
      bubbleBounds.right < thumbBounds.left && thumbBounds.right <= 344.dp,
    )
    val bubbleText = bubble.onChild().fetchSemanticsNode().config[SemanticsProperties.Text]
      .joinToString("") { it.text }
    assertTrue(
      "Expected full MMM yyyy label in scrubber bubble, got '$bubbleText'",
      Regex("^[A-Z][a-z]{2} \\d{4}$").matches(bubbleText),
    )

    scrubber.performTouchInput { up() }
  }
}
