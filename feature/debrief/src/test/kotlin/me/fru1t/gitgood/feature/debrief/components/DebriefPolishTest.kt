package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpBucket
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
class DebriefPolishTest {

  @get:Rule
  val composeRule = createComposeRule()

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
  fun lootRoomOverlay_nestlesBackBeforeCallingOnCloseWithPortalBounds() {
    composeRule.mainClock.autoAdvance = false
    var closed = false
    composeRule.setContent {
      DebriefLootRoomOverlay(
        loot = syntheticLootSummary(),
        seasonProgressBefore = 0.72f,
        seasonProgressAfter = 0.24f,
        lifetimeProgressAfter = 0.54f,
        portalBounds = Rect(left = 16f, top = 220f, right = 304f, bottom = 500f),
        onClose = { closed = true },
      )
    }

    // Advance past the 460ms portal expand while staying well before choreography ends (~3s).
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_room_overlay").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_room_season_bar").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_room_skip").assertIsDisplayed().performClick()

    // Skip flips roomDone = true immediately; advance past AnimatedVisibility (380ms) for Continue.
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_room_continue").assertIsDisplayed().performClick()

    composeRule.mainClock.advanceTimeBy(120L)
    composeRule.mainClock.advanceTimeByFrame()
    assertFalse(closed)

    composeRule.mainClock.advanceTimeBy(600L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.runOnIdle { assertTrue(closed) }
  }

  @Test
  fun lootRoomOverlay_nullPortalBoundsFallbackClosesCleanly() {
    composeRule.mainClock.autoAdvance = false
    var closed = false
    composeRule.setContent {
      DebriefLootRoomOverlay(
        loot = syntheticLootSummary(),
        seasonProgressBefore = 0.40f,
        seasonProgressAfter = 0.65f,
        lifetimeProgressAfter = 0.54f,
        portalBounds = null,
        onClose = { closed = true },
      )
    }

    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(450L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_room_skip").assertIsDisplayed().performClick()

    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_room_continue").assertIsDisplayed().performClick()

    composeRule.mainClock.advanceTimeBy(400L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.runOnIdle { assertTrue(closed) }
  }

  @Test
  fun receiptScrollAndStripedGhostBar_renderWithoutError() {
    composeRule.setContent {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(modifier = Modifier.width(300.dp)) {
          LootChestItemizedBreakdown(
            loot = syntheticLootSummary(),
            seasonProgressBefore = 0.4f,
            seasonProgressAfter = 0.7f,
            lifetimeProgressAfter = 0.5f,
            animateFilled = true,
          )
        }
        Box(modifier = Modifier.width(240.dp)) {
          GhostComparisonBar(
            ghostFraction = 0.85f,
            activeFraction = 0.45f,
            barColor = Color(0xFF22C55E),
            heightDp = 9,
          )
        }
      }
    }

    composeRule.onNodeWithTag("debrief_loot_receipt_scroll").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_xp_bars").assertIsDisplayed()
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

  @Test
  fun rewardCardGlowingXpBarsAndZeroJumpBackdrop_renderCleanly() {
    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.width(320.dp)) {
          LootRewardCard(
            item = LootLineItem("Chest Base Stimulus", 90, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS, "3 working sets · Bench Press"),
          )
          LootRewardCard(
            item = LootLineItem("Bench Beat Target", 35, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.EXERCISE_BONUS, "Exercise Success Outcome"),
          )
          LootRewardCard(
            item = LootLineItem("Estimated Max PR!", 45, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.CRIT_PR, "Overload & PR Crit"),
          )
          LootRewardCard(
            item = LootLineItem("Daily Streak", 30, XpBucket.B, null, LootItemCategory.STREAK, "Streak & Consistency"),
          )
          GlowingDeltaXpBar(0.3f, 0.7f, false, Color.Cyan, listOf(Color.Cyan, Color.Green), Color.Cyan, Color.DarkGray, 8)
          GlowingDeltaXpBar(0.9f, 0.0f, true, Color.Cyan, listOf(Color.Yellow, Color.White), Color.Yellow, Color.DarkGray, 8)
          GlowingDeltaXpBar(0.5f, 0.5f, false, Color.Gray, listOf(Color.Gray, Color.White), Color.Gray, Color.DarkGray, 6, baseColors = listOf(Color.Blue, Color.Cyan))
          Box(modifier = Modifier.size(200.dp, 260.dp)) { DebriefLootRoomBackdrop() }
        }
      }
    }

    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithText("Chest Base Stimulus").assertIsDisplayed()
    composeRule.onNodeWithText("3 working sets · Bench Press").assertIsDisplayed()
    composeRule.onNodeWithText("Exercise Success Outcome").assertIsDisplayed()
    composeRule.onNodeWithText("Overload & PR Crit").assertIsDisplayed()
    composeRule.onNodeWithText("Streak & Consistency").assertIsDisplayed()
  }

  private fun syntheticLootSummary(): LootChestSummary = LootChestSummary(
    totalXpDelta = 260,
    bucketA = listOf(
      LootLineItem("Chest Stimulus", 110, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS),
      LootLineItem("PR Bonus", 60, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.CRIT_PR),
    ),
    bucketB = listOf(
      LootLineItem("Streak Consistency", 50, XpBucket.B, category = LootItemCategory.STREAK),
      LootLineItem("Template Completion", 40, XpBucket.B, category = LootItemCategory.TEMPLATE_COMPLETION),
    ),
    levelUps = listOf(
      LevelUpEvent(
        track = LevelTrack.SEASONAL_ATHLETE,
        previousLevel = 18,
        newLevel = 19,
      ),
    ),
  )
}
