package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MathFormulaAndCurveChartTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun predictionCurveChart_rendersAtFoldedAndPhoneWidthsWithoutClipping() {
    val repTicks = listOf(1, 5, 10, 15, 20, 30).map { CurveAxisTick(it.toFloat(), it.toString()) }
    val strengthData = PredictionCurveChartData(
      xMin = 1f,
      xMax = 30f,
      xUnitLabel = "reps",
      yUnitLabel = "eff lb",
      xTicks = repTicks,
      updatedCurve = listOf(
        CurvePlotPoint(1f, 240f),
        CurvePlotPoint(10f, 158f),
        CurvePlotPoint(30f, 120f),
      ),
      priorCurve = listOf(
        CurvePlotPoint(1f, 232f),
        CurvePlotPoint(10f, 152f),
        CurvePlotPoint(30f, 115f),
      ),
      scatterPoints = listOf(
        CurveScatterPoint(10f, 155f, CurveScatterStyle.PRIOR_HISTORY),
        CurveScatterPoint(8f, 168f, CurveScatterStyle.TODAY_HIGHLIGHT),
      ),
    )

    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          PredictionCurveChart(
            data = strengthData,
            curveColor = GitGoodTheme.colors.commitHi,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("chart_folded"),
          )
        }
      }
    }

    val bounds = composeRule.onNodeWithTag("chart_folded").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected default chartHeight >= 120.dp, got ${bounds.height}", bounds.height >= 120.dp)
    assertTrue("Expected chart to fit within 344.dp, got ${bounds.right}", bounds.right <= 344.dp)
    composeRule.onNodeWithContentDescription("eff lb vs reps").assertIsDisplayed()
  }

  @Test
  fun obsidianLineChart_rendersMultiPointAndSinglePointTimeSeriesWithin344dp() {
    val monthTicks = listOf(
      LineChartAxisTick(0f, "Oct"),
      LineChartAxisTick(30f, "Nov"),
      LineChartAxisTick(60f, "Dec"),
      LineChartAxisTick(89f, "Jan"),
    )
    val multiPointData = ObsidianLineChartData(
      xMin = 0f,
      xMax = 89f,
      yUnitLabel = "lb",
      xTicks = monthTicks,
      primaryCurve = listOf(
        LineChartPoint(5f, 176.2f),
        LineChartPoint(45f, 174.5f),
        LineChartPoint(89f, 173.1f),
      ),
      scatterPoints = listOf(
        LineChartScatterPoint(5f, 176.2f, LineChartScatterStyle.HOLLOW),
        LineChartScatterPoint(45f, 174.3f, LineChartScatterStyle.HOLLOW),
        LineChartScatterPoint(89f, 172.9f, LineChartScatterStyle.ACCENT),
      ),
      semanticDescription = "3-month bodyweight trend in lb",
    )
    val singlePointData = ObsidianLineChartData(
      xMin = 0f,
      xMax = 89f,
      yUnitLabel = "kg",
      xTicks = monthTicks,
      referenceCurve = listOf(
        LineChartPoint(0f, 78.5f),
        LineChartPoint(89f, 78.5f),
      ),
      scatterPoints = listOf(
        LineChartScatterPoint(89f, 78.5f, LineChartScatterStyle.ACCENT),
      ),
      semanticDescription = "3-month bodyweight trend in kg",
    )

    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.width(344.dp)) {
          ObsidianLineChart(
            data = multiPointData,
            primaryColor = GitGoodTheme.colors.xp,
            chartHeight = 112.dp,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("obsidian_multi_chart"),
          )
          ObsidianLineChart(
            data = singlePointData,
            primaryColor = GitGoodTheme.colors.xp,
            chartHeight = 112.dp,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("obsidian_single_chart"),
          )
        }
      }
    }

    val multiBounds = composeRule.onNodeWithTag("obsidian_multi_chart").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected height >= 100.dp, got ${multiBounds.height}", multiBounds.height >= 100.dp)
    assertTrue("Expected chart to fit within 344.dp, got ${multiBounds.right}", multiBounds.right <= 344.dp)
    composeRule.onNodeWithContentDescription("3-month bodyweight trend in lb").assertIsDisplayed()

    val singleBounds = composeRule.onNodeWithTag("obsidian_single_chart").assertIsDisplayed().getUnclippedBoundsInRoot()
    assertTrue("Expected height >= 100.dp, got ${singleBounds.height}", singleBounds.height >= 100.dp)
    assertTrue("Expected chart to fit within 344.dp, got ${singleBounds.right}", singleBounds.right <= 344.dp)
    composeRule.onNodeWithContentDescription("3-month bodyweight trend in kg").assertIsDisplayed()
  }
}
