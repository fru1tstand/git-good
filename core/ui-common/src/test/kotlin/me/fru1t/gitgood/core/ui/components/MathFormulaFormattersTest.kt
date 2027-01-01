package me.fru1t.gitgood.core.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MathFormulaFormattersTest {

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
}
