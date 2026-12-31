package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayHubHolographicBackdropTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun holographicBackdrop_rendersCleanlyAndAdvancesAcrossAnimationFrames() {
    composeRule.setContent {
      GitGoodTheme {
        TodayHubHolographicBackdrop(modifier = Modifier.size(320.dp, 420.dp))
      }
    }

    composeRule.onNodeWithTag("today_character_holo_backdrop").assertIsDisplayed()

    composeRule.mainClock.autoAdvance = false
    try {
      composeRule.mainClock.advanceTimeBy(1_500L)
      composeRule.mainClock.advanceTimeBy(7_500L)
      composeRule.mainClock.advanceTimeBy(17_500L)
      composeRule.mainClock.advanceTimeBy(23_500L)
      composeRule.onNodeWithTag("today_character_holo_backdrop").assertIsDisplayed()
    } finally {
      composeRule.mainClock.autoAdvance = true
    }
  }

  @Test
  fun holographicBackdrop_handlesZeroSizeGracefully() {
    composeRule.setContent {
      GitGoodTheme {
        TodayHubHolographicBackdrop(modifier = Modifier.size(0.dp))
      }
    }

    composeRule.onNodeWithTag("today_character_holo_backdrop").assertExists()
  }

  @Test
  fun unifiedCharacterCard_preservesCardAndHoloBackdropTagsAcrossInteractions() {
    val summary = CharacterSummaryCardUi(
      seasonLabel = "S2026Q1",
      seasonalLevel = 12,
      seasonalXp = 1_420,
      seasonalXpToNext = 1_800,
      lifetimeLevel = 27,
      streakLabel = "6w streak",
      freeRestLabel = "2 rest tokens",
      cardioStaminaLabel = "74 / 100",
      cardioHpPercent = 74,
      balancePercent = 84,
      playerVisualMode = PlayerVisualMode.MALE,
      muscles = MajorMuscleGroup.entries.mapIndexed { idx, group ->
        MuscleNodeUi(
          muscleId = group,
          label = group.name.lowercase().replaceFirstChar { it.uppercase() },
          nonagonScore = 60f + (idx * 4) % 35,
          nonagonScoreLabel = "${60 + (idx * 4) % 35}",
          freshnessPct = 55f + (idx * 7) % 40,
          freshnessLabel = "${55 + (idx * 7) % 40}%",
          seasonalLevel = 8 + (idx % 5),
          neglectState = NeglectState.NONE,
          isColdStart = false,
        )
      },
    )
    val bodyweight = BodyweightCardUi(
      formattedBwEff = "176.4 lb",
      sourceLabel = "EWMA · logged today",
      todayCheckinLogged = true,
    )

    composeRule.setContent {
      GitGoodTheme {
        UnifiedCharacterCard(
          summary = summary,
          bodyweightCard = bodyweight,
          onBodyweightClick = {},
          onHeaderClick = {},
          onMuscleClick = {},
        )
      }
    }

    composeRule.onNodeWithTag("today_character_card").assertIsDisplayed()
    composeRule.onNodeWithTag("today_character_holo_backdrop", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("floating_geometric_backdrop", useUnmergedTree = true).assertIsDisplayed()

    // Expand Nonagon and verify backdrop resizes cleanly alongside card content
    composeRule.onNodeWithTag("today_muscle_balance_card").performClick()
    composeRule.onNodeWithTag("today_nonagon_expanded").assertIsDisplayed()
    composeRule.onNodeWithTag("today_character_holo_backdrop", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("floating_geometric_backdrop", useUnmergedTree = true).assertIsDisplayed()

    // Collapse Nonagon and open Chest skill detail HUD
    composeRule.onNodeWithTag("today_muscle_balance_card").performClick()
    composeRule.onNodeWithTag("today_muscle_CHEST").performClick()
    composeRule.onNodeWithTag("today_muscle_detail_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("today_character_card").assertIsDisplayed()
    composeRule.onNodeWithTag("today_character_holo_backdrop", useUnmergedTree = true).assertIsDisplayed()
  }
}
