package me.fru1t.gitgood.feature.datalab.charts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.ui.UiLoadState
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CustomChartBuilderScreenTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun rendersLoadingErrorAndSuccessStatesAndAll9Metrics() {
    var uiState by mutableStateOf(CustomChartBuilderUiState(loadState = UiLoadState.Loading))
    val events = mutableListOf<CustomChartBuilderUiEvent>()

    composeRule.setContent {
      CustomChartBuilderContentView(
        state = uiState,
        onEvent = { events += it },
      )
    }

    composeRule.onNodeWithTag("state_loading").assertIsDisplayed()

    uiState = CustomChartBuilderUiState(
      loadState = UiLoadState.Error(message = "Not found", retryLabel = "Retry"),
    )
    composeRule.onNodeWithTag("state_error").assertIsDisplayed()
    composeRule.onNodeWithTag("state_error_retry").performClick()
    assertTrue(events.contains(CustomChartBuilderUiEvent.RetryLoad))

    val content = CustomChartBuilderValidator.validateAndAnnotate(
      CustomChartBuilderContentUi(
        title = "Dual Chart",
        axisMode = ChartAxisMode.DUAL,
        primarySeries = ChartSeriesDraftUi(
          metric = ChartMetric.EST_1RM,
          scopeType = ChartScopeType.ATHLETE, // Incompatible!
        ),
        secondarySeries = ChartSeriesDraftUi(
          metric = ChartMetric.VOLUME,
          scopeType = ChartScopeType.ATHLETE,
        ),
        existingPinnedCount = 5,
        wasOriginallyPinned = false,
        pinLimitError = "Maximum 5 charts can be pinned to Today Hub.",
        preview = ChartPreviewUi(isLoading = false, isEmpty = true),
      ),
    )

    uiState = CustomChartBuilderUiState(loadState = UiLoadState.Success(content))
    composeRule.onNodeWithTag("state_success").assertIsDisplayed()

    // All 9 metrics are rendered in primary series editor
    composeRule.onNodeWithTag("chart_builder_form_list")
      .performScrollToNode(hasTestTag("chart_builder_series_primary_card"))
    ChartMetric.entries.forEach { metric ->
      composeRule.onNodeWithTag("chart_builder_primary_metric_${metric.name}", useUnmergedTree = true)
        .assertIsDisplayed()
    }
    composeRule.onNodeWithTag("chart_builder_primary_validation_error", useUnmergedTree = true)
      .assertIsDisplayed()

    // Secondary series appears in DUAL mode
    composeRule.onNodeWithTag("chart_builder_form_list")
      .performScrollToNode(hasTestTag("chart_builder_series_secondary_card"))
    composeRule.onNodeWithTag("chart_builder_series_secondary_card").assertIsDisplayed()

    // Pin toggle disabled when 5 charts already pinned
    composeRule.onNodeWithTag("chart_builder_form_list")
      .performScrollToNode(hasTestTag("chart_builder_options_card"))
    composeRule.onNodeWithTag("chart_builder_pin_toggle", useUnmergedTree = true)
      .assertIsNotEnabled()

    // Empty preview message displayed
    composeRule.onNodeWithTag("chart_builder_form_list")
      .performScrollToNode(hasTestTag("chart_builder_preview_card"))
    composeRule.onNodeWithTag("chart_builder_preview_empty", useUnmergedTree = true)
      .assertIsDisplayed()
  }
}
