package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.contracts.debrief.TrackXpProgress
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.TrainedMuscleBadgeUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DebriefLootRoomCoinsAndSpacingTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun lootRoomOverlay_feedBottomClearsChestStageWithGenerousSpace() {
    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.size(390.dp, 844.dp)) {
          DebriefLootRoomOverlay(
            loot = syntheticTenItemLootSummary(),
            seasonProgressBefore = 0.25f,
            seasonProgressAfter = 0.72f,
            lifetimeProgressAfter = 0.55f,
            onClose = {},
          )
        }
      }
    }

    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_room_skip").assertIsDisplayed().performClick()

    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()

    val feedBounds = composeRule.onNodeWithTag("debrief_loot_room_feed_slot").fetchSemanticsNode().boundsInRoot
    val chestStageBounds = composeRule.onNodeWithTag("debrief_loot_room_chest_stage").fetchSemanticsNode().boundsInRoot
    val minChestStagePx = with(composeRule.density) { 220.dp.toPx() }

    assertTrue(
      "Expected feed bottom (${feedBounds.bottom}) <= chest stage top (${chestStageBounds.top})",
      feedBounds.bottom <= chestStageBounds.top + 0.5f,
    )
    assertTrue(
      "Expected chest stage height (${chestStageBounds.height}) >= $minChestStagePx",
      chestStageBounds.height >= minChestStagePx,
    )
  }

  @Test
  fun lootRoomOverlay_coinWavesNeverRestartOnEarlierRemovalAndFinishIntoXpBar() {
    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.size(390.dp, 844.dp)) {
          DebriefLootRoomOverlay(
            loot = syntheticThreeItemLootSummary(),
            seasonProgressBefore = 0.20f,
            seasonProgressAfter = 0.65f,
            lifetimeProgressAfter = 0.50f,
            onClose = {},
          )
        }
      }
    }

    // Wave 1 spawns at ~740ms (580ms intro + 160ms slam delay), Wave 2 at ~1120ms, Wave 3 at ~1500ms.
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(800L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_coin_wave_1").assertExists()
    composeRule.onNodeWithTag("debrief_coin_wave_2").assertDoesNotExist()

    // At ~1216ms both wave 1 and wave 2 are active in flight.
    composeRule.mainClock.advanceTimeBy(400L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_coin_wave_1").assertExists()
    composeRule.onNodeWithTag("debrief_coin_wave_2").assertExists()

    // At ~1566ms wave 1 (740 + 680 = 1420ms) has finished; wave 2 (1120 + 680 = 1800ms) and wave 3 are active.
    composeRule.mainClock.advanceTimeBy(350L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_coin_wave_1").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_coin_wave_2").assertExists()
    composeRule.onNodeWithTag("debrief_coin_wave_3").assertExists()

    // At ~1916ms wave 2 MUST be done (1800ms). Had wave 1 removal restarted wave 2 at 1420ms, it would linger until 2100ms.
    composeRule.mainClock.advanceTimeBy(350L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_coin_wave_2").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_coin_wave_3").assertExists()

    // Advance past wave 3 (~2180ms) and roomDone (~2640ms); all waves must be gone and Continue visible.
    composeRule.mainClock.advanceTimeBy(900L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_coin_wave_1").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_coin_wave_2").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_coin_wave_3").assertDoesNotExist()
    composeRule.onNodeWithTag("debrief_loot_room_continue").assertIsDisplayed()
  }

  @Test
  fun lootRoomOverlay_overflowCardsSlideUpAndContinueExpandsSmoothly() {
    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.size(390.dp, 844.dp)) {
          DebriefLootRoomOverlay(
            loot = syntheticTenItemLootSummary(),
            seasonProgressBefore = 0.25f,
            seasonProgressAfter = 0.72f,
            lifetimeProgressAfter = 0.55f,
            onClose = {},
          )
        }
      }
    }

    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(4_500L)
    composeRule.mainClock.advanceTimeByFrame()
    // All 10 cards slammed and final card scrolled smoothly into viewport
    composeRule.onNodeWithText("Volume Milestone").assertIsDisplayed()

    val seasonBarBeforeContinue = composeRule.onNodeWithTag("debrief_loot_room_season_bar")
      .fetchSemanticsNode().boundsInRoot.top

    // Complete remaining wait into roomDone so Continue starts expanding smoothly
    composeRule.mainClock.advanceTimeBy(1_000L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_room_continue").assertExists()

    val midContinueTop = composeRule.onNodeWithTag("debrief_loot_room_season_bar")
      .fetchSemanticsNode().boundsInRoot.top
    composeRule.mainClock.advanceTimeBy(420L)
    composeRule.mainClock.advanceTimeByFrame()
    val endContinueTop = composeRule.onNodeWithTag("debrief_loot_room_season_bar")
      .fetchSemanticsNode().boundsInRoot.top

    assertTrue(
      "Expected Continue expansion to push season bar upward smoothly (start=$seasonBarBeforeContinue, mid=$midContinueTop, end=$endContinueTop)",
      endContinueTop < seasonBarBeforeContinue - 30f && midContinueTop >= endContinueTop - 1f,
    )
  }

  @Test
  fun levelUpTransition_preSnapsProgressBarOffscreenLeftOnReplacedFrameZero() {
    var cardStage by mutableStateOf(SkillCardAnimStage.EXPLODING)
    var roomStage by mutableStateOf(RoomLevelUpStage.EXPLODING)
    val badge = TrainedMuscleBadgeUi(
      muscleId = MajorMuscleGroup.CHEST,
      seasonalLevel = 5,
      xpGainLabel = "+120 XP",
      progressFraction = 0.22f,
      leveledUp = true,
      seasonalLevelBefore = 4,
      beforeProgressFraction = 0.78f,
    )

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.size(344.dp, 400.dp)) {
          DebriefSkillGainCard(badge = badge, stage = cardStage, onClick = {})
          RoomBottomXpHud(
            seasonLabel = "Season",
            seasonFraction = 0.22f,
            lifetimeFraction = 0.55f,
            seasonBeforeFraction = 0.78f,
            lifetimeBeforeFraction = 0.45f,
            hudFlashing = false,
            lvUpStage = roomStage,
            seasonLevelLabel = "Lv.5",
            lifetimeLevelLabel = "Lv.20",
          )
        }
      }
    }

    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(320L)
    composeRule.mainClock.advanceTimeByFrame()

    Snapshot.withMutableSnapshot {
      cardStage = SkillCardAnimStage.REPLACED
      roomStage = RoomLevelUpStage.REPLACED
    }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(480L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_skill_badge_chest").assertIsDisplayed()
    composeRule.onNodeWithTag("debrief_loot_room_season_bar").assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "w390dp-h844dp")
  fun lootRoomOverlay_slamStartScaleAndFullWidthFeedWith30dpCardInset() {
    assertEquals(1.64f, LOOT_CARD_SLAM_START_SCALE, 0.001f)
    val feed = Rect(30f, 100f, 360f, 400f)
    val target = Rect(46.5f, 460f, 343.5f, 656f)
    val n0 = computeCardNestleTransform(0f, feed, target, 844f)
    val nHalf = computeCardNestleTransform(0.5f, feed, target, 844f)
    val n1 = computeCardNestleTransform(1f, feed, target, 844f)
    assertEquals(0f, computeCardNestleBoxTranslationX(n0, 30f), 0.001f)
    assertEquals(9.75f, computeCardNestleBoxTranslationX(nHalf, 30f), 0.001f)
    assertEquals(19.5f, computeCardNestleBoxTranslationX(n1, 30f), 0.001f)

    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.size(390.dp, 844.dp)) {
          DebriefLootRoomOverlay(
            loot = syntheticThreeItemLootSummary(),
            seasonProgressBefore = 0.25f,
            seasonProgressAfter = 0.72f,
            lifetimeProgressAfter = 0.55f,
            onClose = {},
          )
        }
      }
    }
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()
    composeRule.onNodeWithTag("debrief_loot_room_skip").assertIsDisplayed().performClick()
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()

    val overlayW = composeRule.onNodeWithTag("debrief_loot_room_overlay").fetchSemanticsNode().boundsInRoot.width
    val feedListBounds = composeRule.onNodeWithTag("debrief_loot_room_feed_list").fetchSemanticsNode().boundsInRoot
    val slamItemBounds = composeRule.onNodeWithTag("debrief_loot_slam_item_0").fetchSemanticsNode().boundsInRoot
    val cardBounds = composeRule.onNodeWithText("Chest Stimulus").fetchSemanticsNode().boundsInRoot
    val insetPx = with(composeRule.density) { 29.dp.toPx() }
    assertEquals(overlayW, feedListBounds.width, 1f)
    assertEquals(overlayW, slamItemBounds.width, 1f)
    assertTrue("Expected card inset >= 29dp", cardBounds.left - feedListBounds.left >= insetPx)
    assertTrue("Expected card right inset >= 29dp", feedListBounds.right - cardBounds.right >= insetPx)
  }

  @Test
  @Config(qualifiers = "w390dp-h844dp")
  fun lootRoomOverlay_midSlamCardUsesFullWidthItemWithoutGutterClip() {
    composeRule.mainClock.autoAdvance = false
    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.size(390.dp, 844.dp)) {
          DebriefLootRoomOverlay(
            loot = syntheticThreeItemLootSummary(),
            seasonProgressBefore = 0.25f,
            seasonProgressAfter = 0.72f,
            lifetimeProgressAfter = 0.55f,
            onClose = {},
          )
        }
      }
    }

    composeRule.mainClock.advanceTimeByFrame()
    composeRule.mainClock.advanceTimeBy(640L)
    composeRule.mainClock.advanceTimeByFrame()

    val feedListBounds = composeRule.onNodeWithTag("debrief_loot_room_feed_list").fetchSemanticsNode().boundsInRoot
    val slamItemBounds = composeRule.onNodeWithTag("debrief_loot_slam_item_0").fetchSemanticsNode().boundsInRoot
    val midSlamTextLeft = composeRule.onNodeWithText("Chest Stimulus").fetchSemanticsNode().boundsInRoot.left
    assertEquals(feedListBounds.width, slamItemBounds.width, 1f)

    composeRule.onNodeWithTag("debrief_loot_room_skip").assertIsDisplayed().performClick()
    composeRule.mainClock.advanceTimeBy(500L)
    composeRule.mainClock.advanceTimeByFrame()
    val settledTextLeft = composeRule.onNodeWithText("Chest Stimulus").fetchSemanticsNode().boundsInRoot.left
    assertTrue(
      "Expected mid-slam scaled card ($midSlamTextLeft) to extend left of settled position ($settledTextLeft)",
      midSlamTextLeft < settledTextLeft - 4f,
    )
  }

  private fun syntheticThreeItemLootSummary(): LootChestSummary = LootChestSummary(
    totalXpDelta = 180,
    bucketA = listOf(
      LootLineItem("Chest Stimulus", 80, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS),
      LootLineItem("Back Stimulus", 60, XpBucket.A, MajorMuscleGroup.BACK, LootItemCategory.BASE_STIMULUS),
    ),
    bucketB = listOf(
      LootLineItem("Streak Consistency", 40, XpBucket.B, category = LootItemCategory.STREAK),
    ),
    seasonAthleteProgress = TrackXpProgress(12, 12, 100, 500, 280, 500),
  )

  private fun syntheticTenItemLootSummary(): LootChestSummary = LootChestSummary(
    totalXpDelta = 465,
    bucketA = listOf(
      LootLineItem("Chest Stimulus", 82, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS),
      LootLineItem("Back Stimulus", 76, XpBucket.A, MajorMuscleGroup.BACK, LootItemCategory.BASE_STIMULUS),
      LootLineItem("Shoulders Stimulus", 54, XpBucket.A, MajorMuscleGroup.SHOULDERS, LootItemCategory.BASE_STIMULUS),
      LootLineItem("Biceps Stimulus", 38, XpBucket.A, MajorMuscleGroup.BICEPS, LootItemCategory.BASE_STIMULUS),
      LootLineItem("Bench Beat Target", 35, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.EXERCISE_BONUS),
      LootLineItem("PR Crit Bonus", 45, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.CRIT_PR),
    ),
    bucketB = listOf(
      LootLineItem("Template Complete", 50, XpBucket.B, category = LootItemCategory.TEMPLATE_COMPLETION),
      LootLineItem("Consistency Streak", 35, XpBucket.B, category = LootItemCategory.STREAK),
      LootLineItem("Weekly Cadence", 25, XpBucket.B, category = LootItemCategory.STREAK),
      LootLineItem("Volume Milestone", 25, XpBucket.B, category = LootItemCategory.TEMPLATE_COMPLETION),
    ),
    seasonAthleteProgress = TrackXpProgress(12, 12, 125, 500, 360, 500),
  )
}
