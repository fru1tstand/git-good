package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.workout.DraftSummary
import me.fru1t.gitgood.core.contracts.workout.PendingLootboxRef
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.contracts.workout.PinnedChartPoint
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.gateway.FakeTimerServiceController
import me.fru1t.gitgood.core.testing.usecase.FakeObserveTodayHubUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayHubScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun rendersLoadingEmptyErrorAndSuccessStatesAndFourStatePrimaryCta() {
    val emptySnapshot = FakeObserveTodayHubUseCase.defaultSnapshot()
    val timer = FakeTimerServiceController()
    val emptyContent = TodayHubUiMapper.map(
      snapshot = emptySnapshot,
      unitSystem = UnitSystem.IMPERIAL,
      timerSnapshot = timer.timerState.value,
    )
    var uiState by mutableStateOf(TodayHubUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<TodayHubUiEvent>()

    composeRule.setContent {
      GitGoodTheme {
        TodayHubContentView(
          state = uiState,
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    // Empty + Idle Start CTA
    uiState = TodayHubUiState(
      loadState = UiLoadState.Empty(message = "First launch", actionLabel = "Start Workout"),
      emptyContent = emptyContent,
    )
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("today_spoke_nav_section").assertIsDisplayed()
    composeRule.onNodeWithTag("today_spoke_settings").assertIsDisplayed()
    composeRule.onNodeWithTag("today_primary_state_label", useUnmergedTree = true).assertTextContains("Start")
    composeRule.onNodeWithTag("today_primary_workout_button").performClick()
    assertTrue(events.contains(TodayHubUiEvent.PrimaryWorkoutActionClicked))

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_split_card"))
    composeRule.onNodeWithTag("today_no_active_branch", useUnmergedTree = true).assertIsDisplayed()

    // Active/Paused Resume CTA
    val pausedContent = TodayHubUiMapper.map(
      snapshot = emptySnapshot.copy(
        draftSummary = DraftSummary(
          draftId = "d_1",
          derivedState = DerivedDraftState.PAUSED,
          templateName = "Upper A",
          originLocalDate = SyntheticFixtures.DEFAULT_DATE,
          completedSets = 2,
          totalSets = 6,
        ),
      ),
      unitSystem = UnitSystem.IMPERIAL,
      timerSnapshot = timer.timerState.value,
    )
    uiState = TodayHubUiState(loadState = UiLoadState.Success(pausedContent))
    composeRule.onNodeWithTag("today_primary_state_label", useUnmergedTree = true).assertTextContains("Resume")

    // Stale Fast-Forward CTA
    val staleContent = TodayHubUiMapper.map(
      snapshot = emptySnapshot.copy(
        draftSummary = DraftSummary(
          draftId = "d_2",
          derivedState = DerivedDraftState.STALE,
          templateName = "Lower A",
          originLocalDate = SyntheticFixtures.DEFAULT_DATE.minusDays(2),
          completedSets = 1,
          totalSets = 5,
        ),
      ),
      unitSystem = UnitSystem.IMPERIAL,
      timerSnapshot = timer.timerState.value,
    )
    uiState = TodayHubUiState(loadState = UiLoadState.Success(staleContent))
    composeRule.onNodeWithTag("today_primary_state_label", useUnmergedTree = true).assertTextContains("Fast-Forward")

    // Pending Lootbox Gold Debrief CTA
    val debriefContent = TodayHubUiMapper.map(
      snapshot = emptySnapshot.copy(
        pendingLootboxes = listOf(
          PendingLootboxRef("c_lb", "seg_lb", SyntheticFixtures.DEFAULT_DATE, OriginType.TEMPLATE, 210),
        ),
      ),
      unitSystem = UnitSystem.IMPERIAL,
      timerSnapshot = timer.timerState.value,
    )
    uiState = TodayHubUiState(loadState = UiLoadState.Success(debriefContent))
    composeRule.onNodeWithTag("today_primary_state_label", useUnmergedTree = true).assertTextContains("Debrief")
    composeRule.onNodeWithTag("today_primary_workout_button").performClick()
    assertTrue(events.contains(TodayHubUiEvent.PendingLootboxClicked))

    // Error state
    uiState = TodayHubUiState(
      loadState = UiLoadState.Error(message = "DB error", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(TodayHubUiEvent.RetryObserve))
  }

  @Test
  fun inlineRadarAndSkillBadgeExpansionBannersAndPinnedChartOverflow_dispatchExpectedEvents() {
    val injuryWindow = SyntheticFixtures.recoveryWindow(
      id = "inj_1",
      type = RecoveryWindowType.INJURY,
      targetMuscleIds = setOf(MajorMuscleGroup.LEGS),
    )
    val snapshot = FakeObserveTodayHubUseCase.defaultSnapshot().copy(
      pendingLootboxes = listOf(
        PendingLootboxRef(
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
          primaryPoints = listOf(
            PinnedChartPoint("Jan 10", 500L, 135.0),
            PinnedChartPoint("Jan 15", 1000L, 140.0),
          ),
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
      GitGoodTheme {
        TodayHubContentView(
          state = TodayHubUiState(loadState = UiLoadState.Success(content)),
          onEvent = { events += it },
        )
      }
    }

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_pending_lootbox_banner"))
    composeRule.onNodeWithTag("today_pending_lootbox_banner").performClick()
    assertTrue(events.contains(TodayHubUiEvent.PendingLootboxClicked))

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_recovery_section"))
    composeRule.onNodeWithTag("today_injury_checkin_banner").performClick()
    assertTrue(events.contains(TodayHubUiEvent.InjuryCheckinClicked("inj_1")))

    // Character card: expand Nonagon radar inline, then expand Chest SkillBadge -> deep-dive
    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_character_card"))
    composeRule.onNodeWithTag("today_bodyweight_xp_badge", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_muscle_balance_card").performClick()
    composeRule.onNodeWithTag("today_nonagon_expanded").assertIsDisplayed()
    composeRule.onNodeWithTag("today_muscle_balance_card").performClick()

    composeRule.onNodeWithTag("today_muscle_CHEST").performClick()
    composeRule.onNodeWithTag("today_muscle_detail_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("today_hud_subregion_MID_CHEST", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithTag("today_hud_subregion_UPPER_CHEST", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithTag("today_hud_subregion_LOWER_CHEST", useUnmergedTree = true).assertExists()
    composeRule.onNodeWithText("Mid Chest", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Mid / Sternal", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithTag("today_muscle_detail_open").performClick()
    assertTrue(events.contains(TodayHubUiEvent.MuscleNodeClicked(MajorMuscleGroup.CHEST)))

    // Split card: Pinned chart overflow menu
    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_split_card"))
    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_move_down").performClick()
    assertEquals(TodayHubUiEvent.PinnedChartMoveDownClicked("chart_1"), events.last())

    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("today_pinned_chart_chart_1_overflow_unpin").performClick()
    assertEquals(TodayHubUiEvent.PinnedChartUnpinClicked("chart_1"), events.last())

    composeRule.onNodeWithText("Squat 1RM").assertIsDisplayed()

    composeRule.onNodeWithTag("today_hub_list")
      .performScrollToNode(hasTestTag("today_contribution_section"))
    composeRule.onNodeWithTag("today_history_link").performClick()
    assertTrue(events.contains(TodayHubUiEvent.SpokeClicked(NavRoute.WorkoutHistory())))
  }
}
