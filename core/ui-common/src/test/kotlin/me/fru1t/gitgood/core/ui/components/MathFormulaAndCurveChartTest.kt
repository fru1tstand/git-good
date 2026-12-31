package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
  fun formatMathFormulaText_rendersSubscriptsAndSuperscriptsWithoutRawMarkers() {
    val raw = "A_{1,e} = 240 · A_1 · k_e=0.21 · s_{e,m} · s_{e,Legs} · s_em · MSI_{chest} · R^{-k_e} · R^(-k_e)"
    val formatted = formatMathFormulaText(
      raw = raw,
      baseFontSize = 14.sp,
      subscriptColor = Color.Cyan,
    )

    assertFalse(formatted.text.contains("_"))
    assertFalse(formatted.text.contains("{"))
    assertFalse(formatted.text.contains("}"))
    assertFalse(formatted.text.contains("^"))
    assertEquals(
      "A1,e = 240 · A1 · ke=0.21 · se,m · se,Legs · sem · MSIchest · R-ke · R-ke",
      formatted.text,
    )

    val subSpans = formatted.spanStyles.filter { it.item.baselineShift == BaselineShift.Subscript }
    assertTrue("Expected subscript spans for A_{1,e}, A_1, k_e, s_{e,...}, MSI_{chest}", subSpans.size >= 7)
    assertTrue(subSpans.all { it.item.color == Color.Cyan && it.item.fontSize < 14.sp })

    val superSpans = formatted.spanStyles.filter { it.item.baselineShift == BaselineShift.Superscript }
    assertEquals(2, superSpans.size)
    assertTrue(superSpans.all { it.item.fontSize < 14.sp })
  }

  @Test
  fun buildMathSymbol_handlesUnspecifiedFontSizeAndAppliesShifts() {
    val annotated = buildMathSymbol(
      base = "s",
      subscript = "e,m",
      superscript = "2",
      baseFontSize = TextUnit.Unspecified,
      subscriptColor = Color.Yellow,
    )
    assertEquals("se,m2", annotated.text)
    assertTrue(annotated.spanStyles.any { it.item.baselineShift == BaselineShift.Subscript && it.item.color == Color.Yellow })
    assertTrue(annotated.spanStyles.any { it.item.baselineShift == BaselineShift.Superscript })
  }

  @Test
  fun computeNiceAxisTicks_producesCleanHumanIntervalsAndHandlesFlatBaseline() {
    val strengthTicks = computeNiceAxisTicks(minVal = 95f, maxVal = 265f, targetCount = 4)
    assertEquals(listOf(100f, 150f, 200f, 250f), strengthTicks)

    val smallTicks = computeNiceAxisTicks(minVal = 2.0f, maxVal = 4.5f, targetCount = 4)
    assertTrue(smallTicks.size in 3..6)
    assertTrue(smallTicks.first() >= 2.0f && smallTicks.last() <= 4.5f)

    val flatChart = PredictionCurveChartData(
      xMin = 0f,
      xMax = 30f,
      xUnitLabel = "min",
      yUnitLabel = "W",
      xTicks = listOf(CurveAxisTick(0f, "0"), CurveAxisTick(30f, "30")),
      updatedCurve = listOf(CurvePlotPoint(0f, 220f), CurvePlotPoint(30f, 220f)),
    )
    val layout = computeChartYAxisLayout(flatChart)
    assertTrue("Expected padded lower bound < 220, got ${layout.yMin}", layout.yMin < 220f)
    assertTrue("Expected padded upper bound > 220, got ${layout.yMax}", layout.yMax > 220f)
    assertTrue("Expected at least 2 Y-axis ticks", layout.ticks.size >= 2)
  }

  @Test
  fun formatDefaultCurveTick_formatsIntegersDecimalsAndNegativeZeroCleanly() {
    assertEquals("0", formatDefaultCurveTick(-0.0f))
    assertEquals("150", formatDefaultCurveTick(150.0001f))
    assertEquals("2.5", formatDefaultCurveTick(2.5f))
    assertEquals("0.25", formatDefaultCurveTick(0.25f))
  }

  @Test
  fun mathFormulaText_rendersFormattedTextInCompose() {
    composeRule.setContent {
      GitGoodTheme {
        Column {
          MathFormulaText(
            text = "s_{e,m}=1 • k_e=0.21 • 6 sessions",
            style = GitGoodTheme.typography.monoLabelSm,
            color = GitGoodTheme.colors.inkSecondary,
          )
          MathFormulaText(
            text = "Power law: A(R) = A_1 * R^(-k_e)",
            style = GitGoodTheme.typography.labelSm,
            color = GitGoodTheme.colors.inkPrimary,
          )
        }
      }
    }

    composeRule.onNodeWithText("se,m=1 • ke=0.21 • 6 sessions").assertIsDisplayed()
    composeRule.onNodeWithText("Power law: A(R) = A1 * R-ke").assertIsDisplayed()
  }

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
