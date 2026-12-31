package me.fru1t.gitgood.feature.datalab.overview

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.contracts.datalab.DataLabOverview
import me.fru1t.gitgood.core.contracts.datalab.HeatmapMuscleItem
import me.fru1t.gitgood.core.contracts.datalab.NonagonVertex
import me.fru1t.gitgood.core.contracts.workout.ContributionDaySummary
import me.fru1t.gitgood.core.contracts.workout.PinnedChartData
import me.fru1t.gitgood.core.model.CachedInsight
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.ChartSeriesSpec
import me.fru1t.gitgood.core.model.CustomChartConfig
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.testing.fixture.SyntheticFixtures
import me.fru1t.gitgood.core.testing.usecase.FakeObserveDataLabUseCase
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DataLabOverviewScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun rendersLoadingEmptyErrorAndSuccessStates() {
    val emptyContent = DataLabOverviewUiMapper.map(
      overview = FakeObserveDataLabUseCase.defaultOverview(),
      heatmapLayer = HeatmapLayer.CAPACITY_GROWTH,
      unitSystem = UnitSystem.IMPERIAL,
    )
    var uiState by mutableStateOf(DataLabOverviewUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<DataLabOverviewUiEvent>()

    composeRule.setContent {
      DataLabOverviewContentView(
        state = uiState,
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = DataLabOverviewUiState(
      loadState = UiLoadState.Empty(message = "No workouts logged yet"),
      emptyContent = emptyContent,
    )
    composeRule.onNodeWithTag("state_empty").assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_insights_section"))
    composeRule.onNodeWithTag("datalab_insights_placeholder", useUnmergedTree = true).assertIsDisplayed()

    uiState = DataLabOverviewUiState(
      loadState = UiLoadState.Error(message = "Failed", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(DataLabOverviewUiEvent.RetryObserve))

    uiState = DataLabOverviewUiState(
      loadState = UiLoadState.Success(emptyContent.copy(isEmptyHistory = false)),
    )
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()
  }

  @Test
  fun heatmapSwitcherMuscleTapChartOverflowAndInsightDismiss_dispatchEvents() {
    val c1 = CustomChartConfig(
      id = "c1",
      title = "Squat Volume",
      primarySeries = ChartSeriesSpec(ChartMetric.VOLUME, ChartScopeType.EXERCISE, "ex_sq"),
      pinnedToToday = true,
      pinOrder = 0,
    )
    val overview = DataLabOverview(
      nonagonVertices = listOf(
        NonagonVertex(MajorMuscleGroup.LEGS, 18.0, 0.30, 0.22, 1.5, true),
      ),
      pushPullRatio = 1.0,
      posteriorQuadsRatio = 0.9,
      heatmapMuscles = listOf(
        HeatmapMuscleItem(
          muscleId = MajorMuscleGroup.LEGS,
          capacity42d = 18.0,
          acute7d = 14.0,
          freshness = 0.78,
          neglectRatio = 0.78,
          neglectState = NeglectState.NONE,
          isColdStart = false,
          isInjuryFlagged = true,
        ),
      ),
      playerVisualMode = PlayerVisualMode.STICK,
      contributionDays = listOf(
        ContributionDaySummary(
          localDate = SyntheticFixtures.DEFAULT_DATE,
          commitCount = 1,
          dailySystemicLoad = 4.0,
          dailyXpAwarded = 250,
        ),
      ),
      archivedRewindsCount = 1,
      pinnedCharts = listOf(PinnedChartData(c1, emptyList())),
      savedCharts = listOf(c1),
      insights = listOf(
        CachedInsight(
          id = "ins_1",
          ruleId = "rule_1",
          title = "Morning Sessions Higher Output",
          summary = "N>=10 morning sessions show +8% density.",
          bucketAN = 11,
          bucketBN = 10,
          metricDelta = 8.0,
          dismissed = false,
          computedAtUtc = SyntheticFixtures.DEFAULT_UTC_MILLIS,
        ),
      ),
      totalCommitsCount = 15,
    )

    val mapped = DataLabOverviewUiMapper.map(overview, HeatmapLayer.CAPACITY_GROWTH, UnitSystem.IMPERIAL)
    val events = mutableListOf<DataLabOverviewUiEvent>()

    composeRule.setContent {
      DataLabOverviewContentView(
        state = DataLabOverviewUiState(loadState = UiLoadState.Success(mapped)),
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_nonagon_muscle_LEGS"))
    composeRule.onNodeWithTag("datalab_nonagon_muscle_LEGS").performClick()
    assertTrue(events.contains(DataLabOverviewUiEvent.MuscleClicked(MajorMuscleGroup.LEGS)))

    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_heatmap_section"))
    composeRule.onNodeWithText("Visual: Stick").assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_heatmap_layer_fatigue").performClick()
    assertTrue(events.contains(DataLabOverviewUiEvent.HeatmapLayerSelected(HeatmapLayer.FATIGUE_READINESS)))

    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_contribution_day_2026-01-15"))
    composeRule.onNodeWithTag("datalab_contribution_day_2026-01-15").performClick()
    assertTrue(events.contains(DataLabOverviewUiEvent.ContributionDayClicked(SyntheticFixtures.DEFAULT_DATE)))

    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_charts_section"))
    composeRule.onNodeWithTag("datalab_chart_c1_overflow_trigger").performClick()
    composeRule.onNodeWithTag("datalab_chart_c1_overflow_unpin").performClick()
    assertTrue(events.contains(DataLabOverviewUiEvent.ToggleChartPinned("c1", false)))

    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_insight_dismiss_ins_1"))
    composeRule.onNodeWithTag("datalab_insight_dismiss_ins_1").performClick()
    assertTrue(events.contains(DataLabOverviewUiEvent.DismissInsightClicked("ins_1")))

    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_todo_card_acwr_readiness"))
    composeRule.onNodeWithTag("datalab_todo_card_acwr_readiness", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_todo_card_powerlaw_overload"))
    composeRule.onNodeWithTag("datalab_todo_card_powerlaw_overload", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_todo_card_warmup_pap"))
    composeRule.onNodeWithTag("datalab_todo_card_warmup_pap", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("datalab_overview_list")
      .performScrollToNode(hasTestTag("datalab_todo_card_sex_neutral_math"))
    composeRule.onNodeWithTag("datalab_todo_card_sex_neutral_math", useUnmergedTree = true).assertIsDisplayed()
  }
}
