package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.MuscleHubSummary
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.components.ContributionGraphSection
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayHubFeedbackRegressionTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun characterHeader_rendersSeasonAndLifetimeTracksWithBarAndMetadata() {
    var headerClicked = false

    composeRule.setContent {
      GitGoodTheme {
        UnifiedCharacterCard(
          summary = syntheticCharacterSummary(
            seasonalLevel = 12,
            seasonalXp = 1_420,
            seasonalXpToNext = 1_800,
            lifetimeLevel = 27,
            lifetimeXp = 3_150,
            lifetimeXpToNext = 4_500,
          ),
          bodyweightCard = BodyweightCardUi("175.0 lb", "7-day avg", todayCheckinLogged = true),
          onBodyweightClick = {},
          onHeaderClick = { headerClicked = true },
          onMuscleClick = {},
        )
      }
    }

    composeRule.onNodeWithTag("today_character_header")
      .assertIsDisplayed()
      .assertHeightIsAtLeast(48.dp)
    composeRule.onNodeWithText("Season: S2026Q1", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Lv.12", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("78% to Lv.13", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("1,420 / 1,800 XP", useUnmergedTree = true).assertIsDisplayed()

    composeRule.onNodeWithText("Lifetime", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("Lv.27", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_lifetime_xp_bar", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("70% to Lv.28", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("3,150 / 4,500 XP", useUnmergedTree = true).assertIsDisplayed()

    composeRule.onNodeWithTag("today_character_header").performClick()
    assertTrue(headerClicked)
  }

  @Test
  fun splitCard_showsIntegerConsecutiveWorkoutStreakWithoutDecimals() {
    composeRule.setContent {
      GitGoodTheme {
        TodaySplitCard(
          streakLabel = "3d streak",
          branch = null,
          pinnedCharts = emptyList(),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("today_split_card").assertIsDisplayed()
    composeRule.onNodeWithText("3d streak", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("🔥 3d streak", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("3.0d streak", substring = true, useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun cardioHpWidget_clampsOverflowAbove100PercentAndUsesHeartVector() {
    val mapped = TodayHubMuscleMapper.mapCharacterSummary(
      summary = me.fru1t.gitgood.core.contracts.workout.CharacterHubSummary(
        seasonalLevel = 5, seasonalXp = 100, seasonalXpToNext = 500, lifetimeLevel = 9,
        effectiveStreakDisplay = 3.0, freeRestAllowed = 1, freeRestRemaining = 1,
        muscleSummaries = emptyList(), cardioStaminaRatio = 1.46, playerVisualMode = PlayerVisualMode.MALE,
      ),
      seasonCode = "S2026Q1",
    )
    assertEquals(100, mapped.cardioHpPercent)

    val summary = syntheticCharacterSummary().copy(cardioHpPercent = 146)
    val cardioLv = summary.muscles.first { it.muscleId == MajorMuscleGroup.CARDIO }.seasonalLevel
    composeRule.setContent {
      GitGoodTheme {
        UnifiedCharacterCard(
          summary = summary,
          bodyweightCard = BodyweightCardUi("175.0 lb", "7-day avg", todayCheckinLogged = true),
          onBodyweightClick = {}, onHeaderClick = {}, onMuscleClick = {},
        )
      }
    }

    composeRule.onNodeWithTag("today_cardio_hp_level", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("HP Lv.$cardioLv", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("100%", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("146%", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun pinnedChartsSection_rendersCompactHeaderWithoutExcessTopWhitespace() {
    val chart = PinnedChartCardUi(
      chartId = "c_1",
      title = "Barbell Press Est 1RM",
      metricLabel = "Est. 1RM",
      timeframeLabel = "90D",
      latestValueLabel = "215 lb",
      pointCount = 3,
      sparklineValues = listOf(205f, 210f, 215f),
      sparklineLabels = listOf("Jan", "Feb", "Mar"),
    )

    composeRule.setContent {
      GitGoodTheme {
        TodaySplitCard(
          streakLabel = "6d streak",
          branch = null,
          pinnedCharts = listOf(chart),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("today_pinned_charts_section").assertIsDisplayed()
    composeRule.onNodeWithText("DATA LAB · PINNED (1)", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_pinned_charts_open_datalab").assertIsDisplayed()
    composeRule.onNodeWithText("Explore →", useUnmergedTree = true).assertIsDisplayed()

    val branchBounds = composeRule.onNodeWithTag("today_active_branch_card").getBoundsInRoot()
    val pinnedBounds = composeRule.onNodeWithTag("today_pinned_charts_section").getBoundsInRoot()
    val exploreBounds = composeRule.onNodeWithTag("today_pinned_charts_open_datalab").getBoundsInRoot()
    val firstChartBounds = composeRule.onNodeWithTag("today_pinned_chart_card_c_1").getBoundsInRoot()
    assertTrue("Expected compact divider gap <= 16.dp", pinnedBounds.top - branchBounds.bottom <= 16.dp)
    assertTrue("Expected zero extra top padding", exploreBounds.top - pinnedBounds.top <= 2.dp)
    assertTrue("Expected compact header span <= 48.dp", firstChartBounds.top - pinnedBounds.top <= 48.dp)
  }

  @Test
  fun keyInteractiveTargets_meetGymProofMinimumTouchTargetHeight() {
    var historyClicked = false
    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SpokeNavigationSection(onSpokeClick = {})
          UnifiedCharacterCard(syntheticCharacterSummary(), BodyweightCardUi("175.0 lb", "7-day avg", false), {}, {}, {})
          TodaySplitCard("4d streak", null, emptyList(), {})
          ContributionGraphSection(
            days = emptyList(),
            onDayClick = {},
            onSeasonClick = {},
            headerActionLabel = "History →",
            headerActionTag = "today_history_link",
            onHeaderActionClick = { historyClicked = true },
          )
        }
      }
    }

    listOf(
      "today_spoke_library", "today_spoke_datalab", "today_character_header",
      "today_cardio_hp", "today_bodyweight_card", "today_muscle_balance_card",
      "today_muscle_CHEST", "today_pinned_charts_open_datalab", "today_history_link",
    ).forEach { composeRule.onNodeWithTag(it).assertHeightIsAtLeast(44.dp) }
    composeRule.onNodeWithTag("today_spoke_branches").assertDoesNotExist()
    composeRule.onNodeWithTag("today_spoke_history").assertDoesNotExist()
    listOf(
      "today_spoke_library" to "Library",
      "today_spoke_datalab" to "Data Lab",
      "today_spoke_character" to "Character",
    ).forEach { (tag, label) ->
      composeRule.onNodeWithTag("today_spoke_nav_section").performScrollToNode(hasTestTag(tag))
      composeRule.onNodeWithTag(tag).assertIsDisplayed()
      composeRule.onNodeWithText(label, useUnmergedTree = true).assertIsDisplayed()
    }
    composeRule.onNodeWithTag("today_history_link").performClick()
    assertTrue(historyClicked)
    composeRule.onNodeWithText("Set up →").assertHeightIsEqualTo(36.dp)
  }

  @Test
  fun flankBadges_renderSeasonLifetimeColdStart100AndArmsHudOpensRightWithBreakdown() {
    var clickedMuscle: MajorMuscleGroup? = null
    val coldChest = TodayHubMuscleMapper.resolveReadinessPct(
      MuscleHubSummary(MajorMuscleGroup.CHEST, 0.0, 0.0, 0.0, 0.0, NeglectState.NONE, isColdStart = true),
    )
    assertEquals(100f, coldChest)

    val base = syntheticCharacterSummary()
    val summary = base.copy(
      muscles = base.muscles.map { m ->
        when (m.muscleId) {
          MajorMuscleGroup.CHEST -> m.copy(seasonalLevel = 12, lifetimeLevel = 27, freshnessPct = coldChest)
          MajorMuscleGroup.BICEPS -> m.copy(seasonalLevel = 9, lifetimeLevel = 20, freshnessPct = 80f)
          MajorMuscleGroup.TRICEPS -> m.copy(seasonalLevel = 11, lifetimeLevel = 24, freshnessPct = 60f)
          MajorMuscleGroup.FOREARMS -> m.copy(seasonalLevel = 7, lifetimeLevel = 16, freshnessPct = 70f)
          else -> m
        }
      },
    )

    composeRule.setContent {
      GitGoodTheme {
        Column {
          FloatingTopRightControls(PrimaryWorkoutActionUi(DerivedDraftState.IDLE, buttonLabel = "Start"), null, onSettingsClick = {}, onPrimaryClick = {})
          UnifiedCharacterCard(summary, BodyweightCardUi("175.0 lb", "7-day avg", todayCheckinLogged = true), {}, {}, { clickedMuscle = it })
          ContributionGraphSection(days = emptyList(), onDayClick = {}, onSeasonClick = {})
        }
      }
    }

    composeRule.onNodeWithTag("today_spoke_settings").assertIsDisplayed()
    composeRule.onNodeWithText("⚙", useUnmergedTree = true).assertDoesNotExist()
    composeRule.onNodeWithText("▶", useUnmergedTree = true).assertDoesNotExist()

    composeRule.onNodeWithTag("today_muscle_CHEST_level", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("12", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("/27", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_muscle_CHEST_status", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("100%", useUnmergedTree = true).assertIsDisplayed()

    composeRule.onNodeWithText("Commit", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("None", useUnmergedTree = true).assertDoesNotExist()

    composeRule.onNodeWithTag("today_muscle_ARMS").performClick()
    val cardBounds = composeRule.onNodeWithTag("today_character_card").getBoundsInRoot()
    val panelBounds = composeRule.onNodeWithTag("today_muscle_detail_panel").assertIsDisplayed().getBoundsInRoot()
    val cardCenterX = (cardBounds.left + cardBounds.right) / 2f
    val panelCenterX = (panelBounds.left + panelBounds.right) / 2f
    assertTrue("Arms HUD should open on right flank", panelCenterX > cardCenterX)
    composeRule.onNodeWithText("ARMS", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_arms_deepdive_FOREARMS").performClick()
    assertEquals(MajorMuscleGroup.FOREARMS, clickedMuscle)
  }

  private fun syntheticCharacterSummary(
    seasonalLevel: Int = 12,
    seasonalXp: Int = 1_420,
    seasonalXpToNext: Int = 1_800,
    lifetimeLevel: Int = 27,
    lifetimeXp: Int = 3_150,
    lifetimeXpToNext: Int = 4_500,
    consecutiveWorkoutDays: Int = 6,
  ): CharacterSummaryCardUi = CharacterSummaryCardUi(
    seasonLabel = "S2026Q1",
    seasonalLevel = seasonalLevel,
    seasonalXp = seasonalXp,
    seasonalXpToNext = seasonalXpToNext,
    lifetimeLevel = lifetimeLevel,
    lifetimeXp = lifetimeXp,
    lifetimeXpToNext = lifetimeXpToNext,
    consecutiveWorkoutDays = consecutiveWorkoutDays,
    streakLabel = "${consecutiveWorkoutDays}d streak",
    freeRestLabel = "2 rest tokens",
    cardioStaminaLabel = "76 / 100",
    cardioHpPercent = 76,
    balancePercent = 88,
    playerVisualMode = PlayerVisualMode.MALE,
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
