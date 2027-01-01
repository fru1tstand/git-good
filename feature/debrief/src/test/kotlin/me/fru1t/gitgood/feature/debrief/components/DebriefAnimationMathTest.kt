package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DebriefAnimationMathTest {

  @Test
  fun computeLootChestTopClearanceDp_scalesResponsivelyAcrossViewports() {
    assertTrue(computeLootChestTopClearanceDp(1120f) >= 115f)
    assertTrue(computeLootChestTopClearanceDp(844f) >= 90f)
    assertTrue(computeLootChestTopClearanceDp(640f) >= 68f)
    assertEquals(68f, computeLootChestTopClearanceDp(400f), 0.001f)
    assertEquals(124f, computeLootChestTopClearanceDp(2000f), 0.001f)
  }

  @Test
  fun evaluateCoinOffset_reachesFullDropDistanceAtCompletionAndStaysVisibleUntilImpact() {
    val (dxEnd, dyEnd, alphaEnd) = evaluateCoinOffset(1f, 84f, -40f, 360f)
    assertEquals(0f, dxEnd, 0.001f)
    assertEquals(360f, dyEnd, 0.001f)
    assertEquals(0f, alphaEnd, 0.001f)

    val (_, _, alphaImpact) = evaluateCoinOffset(0.85f, 84f, -40f, 360f)
    assertEquals(1f, alphaImpact, 0.001f)
  }

  @Test
  fun edgeFadeStrengths_returnsZeroWhenContentFitsAndClampsDuringScroll() {
    assertEquals(0f to 0f, computeEdgeFadeStrengths(0f, 1f, 36f))
    assertEquals(0f to 0f, computeEdgeFadeStrengths(0f, 100f, 0f))

    val atTop = computeEdgeFadeStrengths(0f, 120f, 36f)
    assertEquals(0f, atTop.first, 0.001f)
    assertEquals(1f, atTop.second, 0.001f)

    val midScroll = computeEdgeFadeStrengths(18f, 18f, 36f)
    assertEquals(0.5f, midScroll.first, 0.001f)
    assertEquals(0.5f, midScroll.second, 0.001f)

    val atBottom = computeEdgeFadeStrengths(120f, 0f, 36f)
    assertEquals(1f, atBottom.first, 0.001f)
    assertEquals(0f, atBottom.second, 0.001f)
  }

  @Test
  fun portalFlipTransform_interpolatesFromBoundsAndFallsBackWhenNull() {
    val bounds = Rect(left = 40f, top = 200f, right = 360f, bottom = 500f)

    val start = computePortalFlipTransform(0f, bounds, 400f, 1000f)
    assertTrue(start.usesPortalBounds)
    assertEquals(TransformOrigin(0f, 0f), start.transformOrigin)
    assertEquals(40f, start.translationX, 0.001f)
    assertEquals(200f, start.translationY, 0.001f)
    assertEquals(0.8f, start.scaleX, 0.001f)
    assertEquals(0.3f, start.scaleY, 0.001f)
    assertEquals(20f, start.cornerRadiusDp, 0.001f)

    val end = computePortalFlipTransform(1f, bounds, 400f, 1000f)
    assertEquals(0f, end.translationX, 0.001f)
    assertEquals(0f, end.translationY, 0.001f)
    assertEquals(1f, end.scaleX, 0.001f)
    assertEquals(1f, end.scaleY, 0.001f)
    assertEquals(0f, end.cornerRadiusDp, 0.001f)

    val fallback = computePortalFlipTransform(0f, null, 400f, 1000f)
    assertFalse(fallback.usesPortalBounds)
    assertEquals(TransformOrigin.Center, fallback.transformOrigin)
    assertEquals(0.90f, fallback.scaleX, 0.001f)
    assertEquals(16f, fallback.cornerRadiusDp, 0.001f)
  }

  @Test
  fun seasonBarExplodeAndShards_matchKeyframesAndStagger() {
    assertEquals(8, SEASON_BAR_SHARDS.size)

    val k0 = evaluateBarExplodeOut(0f)
    assertEquals(1f, k0.scaleY, 0.001f)
    assertEquals(0f, k0.translationXFraction, 0.001f)
    assertEquals(1f, k0.alpha, 0.001f)

    val peak = evaluateBarExplodeOut(0.38f)
    assertEquals(2.1f, peak.scaleY, 0.001f)
    assertEquals(1f, peak.glowStrength, 0.001f)

    val midOut = evaluateBarExplodeOut(0.70f)
    assertEquals(1.3f, midOut.scaleY, 0.001f)
    assertEquals(0.14f, midOut.translationXFraction, 0.001f)
    assertEquals(0.85f, midOut.alpha, 0.001f)

    val done = evaluateBarExplodeOut(1f)
    assertEquals(0.85f, done.scaleY, 0.001f)
    assertEquals(1.15f, done.translationXFraction, 0.001f)
    assertEquals(0f, done.alpha, 0.001f)

    assertTrue(evaluateShardProgress(0.1f, 0) > evaluateShardProgress(0.1f, 7))
    assertEquals(1f, evaluateShardProgress(1f, 0), 0.001f)
    assertEquals(1f, evaluateShardProgress(1f, 7), 0.001f)
  }

  @Test
  fun windowPullbackAndCardNestle_computeExactBoundsAndGuardInvalidTargets() {
    val portal = Rect(left = 16f, top = 200f, right = 374f, bottom = 456f)
    val (r0, c0) = computeWindowPullbackRect(0f, portal, 390f, 844f, 20f)
    assertEquals(portal, r0)
    assertEquals(20f, c0, 0.001f)
    val (rHalf, cHalf) = computeWindowPullbackRect(0.5f, portal, 390f, 844f, 20f)
    assertEquals(8f, rHalf.left, 0.001f)
    assertEquals(10f, cHalf, 0.001f)
    val (r1, c1) = computeWindowPullbackRect(1f, portal, 390f, 844f, 20f)
    assertEquals(Rect(0f, 0f, 390f, 844f), r1)
    assertEquals(0f, c1, 0.001f)
    assertEquals(Rect(0f, 0f, 390f, 844f) to 0f, computeWindowPullbackRect(0f, null, 390f, 844f, 20f))

    val feed = Rect(30f, 100f, 360f, 400f)
    val target = Rect(30f, 460f, 360f, 656f)
    val nestleEnd = computeCardNestleTransform(1f, feed, target, 844f)
    assertTrue(nestleEnd.validTarget)
    assertEquals(0f, nestleEnd.translationX, 0.001f)
    assertEquals(360f, nestleEnd.translationY, 0.001f)
    assertEquals(1f, nestleEnd.uniformScale, 0.001f)
    assertEquals(196f, nestleEnd.clipHeightPx, 0.001f)
    assertEquals(1f, nestleEnd.borderRestingBlend, 0.001f)

    assertFalse(computeCardNestleTransform(1f, feed, null, 844f).validTarget)
    assertFalse(computeCardNestleTransform(1f, feed, Rect(30f, -10f, 360f, 180f), 844f).validTarget)
    assertFalse(computeCardNestleTransform(1f, feed, Rect(30f, 700f, 360f, 860f), 844f).validTarget)

    val insetWithHeadroom = insetFeedRect(Rect(0f, 100f, 390f, 456f), 30f, 56f)
    assertEquals(Rect(30f, 100f, 360f, 400f), insetWithHeadroom)
    assertEquals(Rect(30f, 100f, 360f, 456f), insetFeedRect(Rect(0f, 100f, 390f, 456f), 30f, 0f))
  }
}
