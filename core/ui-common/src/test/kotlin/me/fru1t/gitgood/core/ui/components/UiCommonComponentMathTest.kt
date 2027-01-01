package me.fru1t.gitgood.core.ui.components

import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.RirFeedback
import me.fru1t.gitgood.core.ui.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiCommonComponentMathTest {

  @Test
  fun rirDisplayFormatters_andResponsiveStepperSize_returnExpectedValues() {
    assertEquals("Easy" to "(4+ RIR)", RirDisplayFormatters.splitLabel(RirFeedback.EASY))
    assertEquals("Moderate" to "(~2 RIR)", RirDisplayFormatters.splitLabel(RirFeedback.MODERATE))
    assertEquals("Hard" to "(0–1 RIR)", RirDisplayFormatters.splitLabel(RirFeedback.HARD))
    assertEquals("Moderate (~2 RIR)", RirDisplayFormatters.fullLabel(RirFeedback.MODERATE))

    assertEquals(38.dp, responsiveSquareStepperSize(344.dp))
    assertEquals(38.dp, responsiveSquareStepperSize(359.dp))
    assertEquals(44.dp, responsiveSquareStepperSize(360.dp))
    assertEquals(44.dp, responsiveSquareStepperSize(390.dp))
  }

  @Test
  fun screenHorizontalSpacing_equals8Dp() {
    assertEquals(8.dp, GitGoodSpacing.screenHorizontal)
  }

  @Test
  fun muscleSubRegion_displayName_coversAll31EntriesWithoutUnderscores() {
    assertEquals(31, MuscleSubRegion.entries.size)
    MuscleSubRegion.entries.forEach { subRegion ->
      val label = subRegion.displayName
      assertTrue("Expected non-blank displayName for $subRegion", label.isNotBlank())
      assertFalse("Expected no underscores in '$label'", label.contains('_'))
    }
    assertEquals("Zone 3–4", MuscleSubRegion.ZONE_3_4.displayName)
    assertEquals("Wrist Flexors", MuscleSubRegion.WRIST_FLEXORS_GRIP.displayName)
    assertEquals("Abductors", MuscleSubRegion.ABDUCTORS.displayName)
  }

  @Test
  fun shareToRadius_mapsZeroTargetReferenceAndFullSaturationCorrectly() {
    assertEquals(0f, shareToRadius(0f, 100f), 0.001f)
    assertEquals(75f, shareToRadius(0.22f, 100f), 0.01f)
    val fullR = shareToRadius(1.0f, 100f)
    assertTrue("Expected 100% radius in 118..119.5, got $fullR", fullR in 118f..119.5f)
  }

  @Test
  fun evaluateXpCoinOffset_matchesSpreadApexAndLandingBoundaries() {
    val start = evaluateXpCoinOffset(0f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(0f, start.first, 0.001f)
    assertEquals(0f, start.second, 0.001f)
    assertEquals(0f, start.third, 0.001f)

    val apex = evaluateXpCoinOffset(0.16f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(-60f, apex.second, 0.01f)
    assertEquals(1f, apex.third, 0.001f)

    val maxSpread = evaluateXpCoinOffset(0.40f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(40f, maxSpread.first, 0.01f)

    val absorb = evaluateXpCoinOffset(0.92f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(1f, absorb.third, 0.01f)

    val end = evaluateXpCoinOffset(1.0f, cxPx = 40f, cyPx = -60f, dropDistPx = 240f)
    assertEquals(0f, end.first, 0.001f)
    assertEquals(240f, end.second, 0.01f)
    assertEquals(0f, end.third, 0.001f)
  }

  @Test
  fun depthFixedFactor_mapsFarMidNearLayersExactly() {
    assertEquals(1.00f, depthFixedFactor(0.38f), 0.0001f)
    assertEquals(0.90f, depthFixedFactor(0.68f), 0.0001f)
    assertEquals(0.80f, depthFixedFactor(1.00f), 0.0001f)
  }
}
