package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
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
