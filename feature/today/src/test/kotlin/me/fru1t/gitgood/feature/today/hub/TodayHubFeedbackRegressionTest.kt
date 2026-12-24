package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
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
    composeRule.onNodeWithText("🔥 3d streak", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithText("3.0d streak", substring = true, useUnmergedTree = true).assertDoesNotExist()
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

    val dividerGap = pinnedBounds.top - branchBounds.bottom
    val headerTopInset = exploreBounds.top - pinnedBounds.top
    val headerToChartSpan = firstChartBounds.top - pinnedBounds.top

    // 14.dp ActiveRotationSplitHalf bottom padding + 1.dp HorizontalDivider = 15.dp (no M3 touch-box bloat).
    assertTrue("Expected compact divider gap <= 16.dp, was $dividerGap", dividerGap <= 16.dp)
    assertTrue("Expected zero extra top padding above Explore CTA, was $headerTopInset", headerTopInset <= 2.dp)
    assertTrue("Expected compact header span <= 48.dp, was $headerToChartSpan", headerToChartSpan <= 48.dp)
  }

  @Test
  fun keyInteractiveTargets_meetGymProofMinimumTouchTargetHeight() {
    composeRule.setContent {
      GitGoodTheme {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
          SpokeNavigationSection(onSpokeClick = {})
          UnifiedCharacterCard(
            summary = syntheticCharacterSummary(),
            bodyweightCard = BodyweightCardUi("175.0 lb", "7-day avg", todayCheckinLogged = false),
            onBodyweightClick = {},
            onHeaderClick = {},
            onMuscleClick = {},
          )
          TodaySplitCard(
            streakLabel = "4d streak",
            branch = null,
            pinnedCharts = emptyList(),
            onEvent = {},
          )
          ContributionGraphSection(
            days = emptyList(),
            hasArchivedRewinds = false,
            onDayClick = {},
            onPastRewindsClick = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("today_spoke_branches").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_spoke_library").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_character_header").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_cardio_hp").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_bodyweight_card").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_muscle_balance_card").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_muscle_CHEST").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithText("Set up →").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_pinned_charts_open_datalab").assertHeightIsAtLeast(44.dp)
    composeRule.onNodeWithTag("today_past_rewinds_link").assertHeightIsAtLeast(44.dp)
  }

  @Test
  fun activeBranchLaunchCta_meetsGymProofMinimumTouchTargetHeight() {
    val activeBranch = ActiveBranchCardUi(
      branchId = "br_1",
      name = "Alpha Split",
      cycleId = "cy_1",
      sequenceIntact = true,
      completedCount = 1,
      totalCount = 3,
      templates = listOf(
        BranchTemplateChipUi("t1", "Upper A", CycleTemplateStatus.COMPLETE),
        BranchTemplateChipUi("t2", "Lower A", CycleTemplateStatus.PENDING),
      ),
      nextExpectedTemplateId = "t2",
      nextExpectedTemplateName = "Lower A",
    )

    composeRule.setContent {
      GitGoodTheme {
        TodaySplitCard(
          streakLabel = "4d streak",
          branch = activeBranch,
          pinnedCharts = emptyList(),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("today_branch_next_expected_button").assertHeightIsAtLeast(44.dp)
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
    stickFigureMode = false,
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
      )
    },
  )
}
