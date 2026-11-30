package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.contracts.workout.PinnedChartPoint
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTodayHubUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TodayHubScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun rendersLoadingEmptyErrorAndSuccessStates() {
    val emptySnapshot = FakeObserveTodayHubUseCase.defaultSnapshot()
    val emptyContent = TodayHubUiMapper.map(
      snapshot = emptySnapshot,
      unitSystem = UnitSystem.IMPERIAL,
      timerSnapshot = FakeTimerServiceController().timerState.value,
    )
    var uiState by mutableStateOf(TodayHubUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<TodayHubUiEvent>()

    composeRule.setContent {
      TodayHubContentView(
        state = uiState,
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = TodayHubUiState(
      loadState = UiLoadState.Empty(message = "First launch", actionLabel = "Start Workout"),
      emptyContent = emptyContent,
    )
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_active_branch_card"))
    composeRule.onNodeWithTag("today_no_active_branch", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_primary_action_card"))
    composeRule.onNodeWithTag("today_primary_workout_button").performClick()
    assertTrue(events.contains(TodayHubUiEvent.PrimaryWorkoutActionClicked))

    uiState = TodayHubUiState(
      loadState = UiLoadState.Error(message = "DB error", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(TodayHubUiEvent.RetryObserve))

    uiState = TodayHubUiState(
      loadState = UiLoadState.Success(emptyContent.copy(isFirstLaunchEmpty = false)),
    )
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
  }

  @Test
  fun bannersMuscleTapAndPinnedChartOverflowMenu_dispatchExpectedEvents() {
    val injuryWindow = SyntheticFixtures.recoveryWindow(
      id = "inj_1",
      type = RecoveryWindowType.INJURY,
      targetMuscleIds = setOf(MajorMuscleGroup.LEGS),
    )
    val snapshot = FakeObserveTodayHubUseCase.defaultSnapshot().copy(
      pendingLootboxes = listOf(
        me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef(
          commitId = "c_1",
          segmentId = "seg_1",
          localDate = SyntheticFixtures.DEFAULT_DATE,
          originType = OriginType.TEMPLATE,
          xpDeltaTotal = 200,
        ),
      ),
      pendingInjuryCheckins = listOf(injuryWindow),
      pinnedCharts = listOf(
        PinnedChartData(
          config = CustomChartConfig(
            id = "chart_1",
            title = "Squat 1RM",
            primarySeries = ChartSeriesSpec(ChartMetric.EST_1RM, ChartScopeType.EXERCISE, "ex_sq"),
            pinnedToToday = true,
            pinOrder = 0,
          ),
          primaryPoints = listOf(PinnedChartPoint("Jan 15", 1000L, 140.0)),
        ),
        PinnedChartData(
          config = CustomChartConfig(
            id = "chart_2",
            title = "Legs Capacity",
            primarySeries = ChartSeriesSpec(ChartMetric.CAPACITY, ChartScopeType.MUSCLE, "LEGS"),
            pinnedToToday = true,
            pinOrder = 1,
          ),
          primaryPoints = listOf(PinnedChartPoint("Jan 15", 1000L, 55.0)),
        ),
      ),
    )
    val content = TodayHubUiMapper.map(
      snapshot = snapshot,
      unitSystem = UnitSystem.IMPERIAL,
      timerSnapshot = FakeTimerServiceController().timerState.value,
    )
    val events = mutableListOf<TodayHubUiEvent>()

    composeRule.setContent {
      TodayHubContentView(
        state = TodayHubUiState(loadState = UiLoadState.Success(content)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_pending_lootbox_banner"))
    composeRule.onNodeWithTag("today_pending_lootbox_banner").performClick()
    assertTrue(events.contains(TodayHubUiEvent.PendingLootboxClicked))

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_recovery_section"))
    composeRule.onNodeWithTag("today_injury_checkin_banner").performClick()
    assertTrue(events.contains(TodayHubUiEvent.InjuryCheckinClicked("inj_1")))

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_character_card"))
    composeRule.onNodeWithTag("today_muscle_CHEST").performScrollTo().performClick()
    assertTrue(events.contains(TodayHubUiEvent.MuscleNodeClicked(MajorMuscleGroup.CHEST)))

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_pinned_charts_section"))
    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_move_down").performClick()
    assertEquals(
      TodayHubUiEvent.PinnedChartMoveDownClicked("chart_1"),
      events.last(),
    )

    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_unpin").performClick()
    assertEquals(
      TodayHubUiEvent.PinnedChartUnpinClicked("chart_1"),
      events.last(),
    )

    composeRule.onNodeWithText("Squat 1RM").assertIsDisplayed()
  }
}
