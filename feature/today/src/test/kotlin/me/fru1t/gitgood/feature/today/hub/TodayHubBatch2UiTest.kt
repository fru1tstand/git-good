package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayHubBatch2UiTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun flankSkillBadges_compactHeightEliminatesOld76dpBottomWhitespace_at344dpAnd390dp() {
    var widthDp by mutableStateOf(344.dp)

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(widthDp)) {
          UnifiedCharacterCard(
            summary = sampleSummary(),
            bodyweightCard = BodyweightCardUi("176.2 lb", "EWMA · logged today", todayCheckinLogged = true),
            onBodyweightClick = {},
            onHeaderClick = {},
            onMuscleClick = {},
          )
        }
      }
    }

    listOf(344.dp, 390.dp).forEach { targetWidth ->
      widthDp = targetWidth
      composeRule.waitForIdle()
      listOf(
        "today_muscle_CHEST",
        "today_muscle_SHOULDERS",
        "today_muscle_LEGS",
        "today_muscle_BACK",
        "today_muscle_ARMS",
        "today_muscle_CORE",
      ).forEach { tag ->
        val node = composeRule.onNodeWithTag(tag)
        node.assertIsDisplayed()
        node.assertHeightIsAtLeast(44.dp)
        val bounds = node.getBoundsInRoot()
        val heightDp = bounds.bottom - bounds.top
        assertTrue(
          "Expected $tag at $targetWidth to be compact (< 74.dp), was $heightDp",
          heightDp < 74.dp,
        )
      }
    }
  }

  @Test
  fun bodyweightCornerChip_rendersUnclippedOverhangingXpStickerWhenUnlogged_andHidesWhenLogged() {
    var logged by mutableStateOf(false)

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          UnifiedCharacterCard(
            summary = sampleSummary(),
            bodyweightCard = BodyweightCardUi("176.2 lb", "EWMA · 2d ago", todayCheckinLogged = logged),
            onBodyweightClick = {},
            onHeaderClick = {},
            onMuscleClick = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("today_bodyweight_card").assertIsDisplayed()
    val xpNode = composeRule.onNodeWithTag("today_bodyweight_xp_badge", useUnmergedTree = true)
    xpNode.assertIsDisplayed()
    composeRule.onNodeWithText("+20 XP", useUnmergedTree = true).assertIsDisplayed()

    val rootCardBounds = composeRule.onNodeWithTag("today_character_card").getBoundsInRoot()
    val bwCardBounds = composeRule.onNodeWithTag("today_bodyweight_card").getBoundsInRoot()
    val xpBounds = xpNode.getBoundsInRoot()
    val hpBounds = composeRule.onNodeWithTag("today_cardio_hp").getBoundsInRoot()

    assertTrue("Sticker should overhang top edge of bodyweight chip", xpBounds.top < bwCardBounds.top)
    assertTrue("Sticker should overhang right edge of bodyweight chip", xpBounds.right > bwCardBounds.right)
    assertTrue("Sticker should stay inside outer character card top", xpBounds.top >= rootCardBounds.top)
    assertTrue("Sticker should not overlap Cardio HP widget", xpBounds.right <= hpBounds.left)

    logged = true
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("today_bodyweight_xp_badge", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun playerVisualMode_rendersFemaleMaleAndStickContentDescriptionsOnTodayHub() {
    var mode by mutableStateOf(PlayerVisualMode.FEMALE)

    composeRule.setContent {
      GitGoodTheme {
        UnifiedCharacterCard(
          summary = sampleSummary(playerVisualMode = mode),
          bodyweightCard = BodyweightCardUi("176.2 lb", "EWMA · logged today", todayCheckinLogged = true),
          onBodyweightClick = {},
          onHeaderClick = {},
          onMuscleClick = {},
        )
      }
    }

    composeRule.onNodeWithContentDescription("Body Map: Female", useUnmergedTree = true).assertIsDisplayed()

    mode = PlayerVisualMode.MALE
    composeRule.waitForIdle()
    composeRule.onNodeWithContentDescription("Body Map: Male", useUnmergedTree = true).assertIsDisplayed()

    mode = PlayerVisualMode.STICK
    composeRule.waitForIdle()
    composeRule.onNodeWithContentDescription("Body Map: Stick Figure", useUnmergedTree = true).assertIsDisplayed()
  }

  private fun sampleSummary(
    playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
  ): CharacterSummaryCardUi = CharacterSummaryCardUi(
    seasonLabel = "S2026Q1",
    seasonalLevel = 12,
    seasonalXp = 1_420,
    seasonalXpToNext = 1_800,
    lifetimeLevel = 27,
    lifetimeXp = 3_150,
    lifetimeXpToNext = 4_500,
    consecutiveWorkoutDays = 6,
    streakLabel = "6d streak",
    freeRestLabel = "2 rest tokens",
    cardioStaminaLabel = "76 / 100",
    cardioHpPercent = 76,
    balancePercent = 88,
    playerVisualMode = playerVisualMode,
    muscles = MajorMuscleGroup.entries.mapIndexed { idx, group ->
      MuscleNodeUi(
        muscleId = group,
        label = group.name.lowercase().replaceFirstChar { it.uppercase() },
        nonagonScore = 70f + idx,
        nonagonScoreLabel = "${70 + idx}",
        freshnessPct = 80f,
        freshnessLabel = "80%",
        seasonalLevel = 8 + idx,
        neglectState = NeglectState.NONE,
        isColdStart = false,
        lifetimeLevel = 16 + idx,
      )
    },
  )
}
