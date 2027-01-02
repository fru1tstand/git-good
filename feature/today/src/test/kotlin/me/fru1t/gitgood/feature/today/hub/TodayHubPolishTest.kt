package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlin.math.abs
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.core.ui.components.ContributionGraphSection
import me.fru1t.gitgood.core.ui.components.defaultNonagonTargetShares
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
class TodayHubPolishTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun floatingStartCta_interpolatesHeightContinuouslyAndPreservesActiveHeight() {
    var squish by mutableFloatStateOf(0f)
    var action by mutableStateOf(
      PrimaryWorkoutActionUi(
        derivedState = DerivedDraftState.IDLE,
        buttonLabel = "Start",
      ),
    )
    var clicked = false

    composeRule.setContent {
      GitGoodTheme {
        FloatingTopRightControls(
          action = action,
          pendingLootbox = null,
          squishRatio = squish,
          onSettingsClick = {},
          onPrimaryClick = { clicked = true },
        )
      }
    }

    composeRule.onNodeWithTag("today_primary_workout_button").assertHeightIsEqualTo(44.dp)
    composeRule.onNodeWithTag("today_spoke_settings").assertHeightIsEqualTo(44.dp)
    squish = 0.5f
    composeRule.onNodeWithTag("today_primary_workout_button").assertHeightIsEqualTo(41.dp)
    composeRule.onNodeWithTag("today_spoke_settings").assertHeightIsEqualTo(41.dp)
    squish = 1f
    composeRule.onNodeWithTag("today_primary_workout_button")
      .assertHeightIsEqualTo(38.dp)
      .performClick()
    composeRule.onNodeWithTag("today_spoke_settings").assertHeightIsEqualTo(38.dp)
    assertTrue(clicked)

    action = PrimaryWorkoutActionUi(
      derivedState = DerivedDraftState.ACTIVE,
      buttonLabel = "Resume",
      timerReadout = "12:34",
    )
    composeRule.onNodeWithTag("today_primary_workout_button").assertHeightIsEqualTo(44.dp)
    composeRule.onNodeWithTag("today_spoke_settings").assertHeightIsEqualTo(44.dp)
  }

  @Test
  fun pinnedChartSparkline_scrubShowsLiveReadoutAndClearsOnRelease() {
    val chart = PinnedChartCardUi(
      chartId = "c_bench",
      title = "Bench Press",
      metricLabel = "EST_1RM",
      timeframeLabel = "M3",
      latestValueLabel = "120.0 (Jan 15)",
      pointCount = 3,
      sparklineValues = listOf(100f, 110f, 120f),
      sparklineLabels = listOf("Jan 1", "Jan 8", "Jan 15"),
    )

    composeRule.setContent {
      GitGoodTheme {
        PinnedChartsEmbeddedSection(
          charts = listOf(chart),
          onEvent = {},
        )
      }
    }

    composeRule.onNodeWithTag("today_pinned_chart_sparkline_c_bench", useUnmergedTree = true)
      .assertIsDisplayed()
      .performTouchInput {
        down(Offset(width * 0.1f, height * 0.5f))
        moveBy(Offset(32f, 0f))
        moveTo(Offset(width * 0.5f, height * 0.5f))
      }

    composeRule.onNodeWithTag("today_pinned_chart_scrub_readout_c_bench", useUnmergedTree = true)
      .assertIsDisplayed()
      .assertTextContains("Jan 8 · 110.0")

    composeRule.onNodeWithTag("today_pinned_chart_sparkline_c_bench", useUnmergedTree = true)
      .performTouchInput { up() }
    composeRule.onNodeWithTag("today_pinned_chart_scrub_readout_c_bench", useUnmergedTree = true)
      .assertDoesNotExist()
  }

  @Test
  fun contributionGrid_rendersDynamicSeasonHeadersCutoffAndLongPressTooltip() {
    val q4Days = (0L..6L).map { offset ->
      ContributionDayUi(
        localDate = LocalDate.of(2025, 12, 22).plusDays(offset),
        commitCount = if (offset == 0L) 1 else 0,
        xpAwarded = if (offset == 0L) 120 else 0,
        recoveryModes = emptyList(),
      )
    }
    val q1Days = (0L..6L).map { offset ->
      ContributionDayUi(
        localDate = LocalDate.of(2026, 1, 1).plusDays(offset),
        commitCount = if (offset == 6L) 2 else 0,
        xpAwarded = if (offset == 6L) 240 else 0,
        recoveryModes = if (offset == 2L) listOf(EffectiveRecoveryMode.DELOAD) else emptyList(),
      )
    }
    var clickedSeason: String? = null
    var clickedDay: ContributionDayUi? = null

    composeRule.setContent {
      GitGoodTheme {
        ContributionGraphSection(
          days = q4Days + q1Days,
          onDayClick = { clickedDay = it },
          onSeasonClick = { clickedSeason = it },
        )
      }
    }

    composeRule.onNodeWithTag("today_contrib_season_S2025Q4").assertIsDisplayed().performClick()
    assertEquals("2025-Q4", clickedSeason)
    composeRule.onNodeWithTag("today_contrib_season_S2026Q1").assertIsDisplayed()
    composeRule.onNodeWithTag("today_contrib_cutoff_S2026Q1").assertIsDisplayed()

    composeRule.onNodeWithTag("today_contrib_day_2026-01-07").performClick()
    assertEquals(LocalDate.of(2026, 1, 7), clickedDay?.localDate)

    composeRule.mainClock.autoAdvance = false
    composeRule.onNodeWithTag("today_contrib_day_2026-01-07").performTouchInput {
      down(center)
    }
    composeRule.mainClock.advanceTimeBy(700L)
    composeRule.mainClock.advanceTimeBy(300L)
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("today_contrib_tooltip").assertIsDisplayed()
    composeRule.onNodeWithText("2 commits · +240 XP", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_contrib_day_2026-01-07").performTouchInput { up() }
    composeRule.mainClock.autoAdvance = true
  }

  @Test
  fun characterStage_rendersOnlySixMajorBadgesInCanonicalOrderAndKeepsNineMusclesOnNonagon() {
    val muscles = MajorMuscleGroup.entries.mapIndexed { idx, group ->
      val freshness = 80f - idx * 5f
      MuscleNodeUi(
        muscleId = group,
        label = group.name.lowercase().replaceFirstChar { it.uppercase() },
        nonagonScore = 1.0f,
        nonagonScoreLabel = "1.0x",
        freshnessPct = freshness,
        freshnessLabel = "${freshness.toInt()}%",
        seasonalLevel = 10 + idx,
        neglectState = NeglectState.NONE,
        isColdStart = false,
      )
    }
    val summary = CharacterSummaryCardUi(
      seasonLabel = "S2026Q4",
      seasonalLevel = 12,
      seasonalXp = 1200,
      seasonalXpToNext = 2000,
      lifetimeLevel = 64,
      streakLabel = "6d streak",
      freeRestLabel = "2 free rest",
      cardioStaminaLabel = "76%",
      cardioHpPercent = 76,
      balancePercent = 92,
      playerVisualMode = PlayerVisualMode.MALE,
      muscles = muscles,
    )
    val bodyweight = BodyweightCardUi(
      formattedBwEff = "175 lb",
      sourceLabel = "7-day avg",
      todayCheckinLogged = true,
    )
    var deepDiveMuscle: MajorMuscleGroup? = null

    composeRule.setContent {
      GitGoodTheme {
        UnifiedCharacterCard(
          summary = summary,
          bodyweightCard = bodyweight,
          onBodyweightClick = {},
          onHeaderClick = {},
          onMuscleClick = { deepDiveMuscle = it },
        )
      }
    }

    // 6 major flanking badges are present (with Arms replacing Biceps); bottom Triceps/Forearms/Cardio strip is absent.
    val leftTags = listOf("today_muscle_CHEST", "today_muscle_SHOULDERS", "today_muscle_LEGS")
    val rightTags = listOf("today_muscle_BACK", "today_muscle_ARMS", "today_muscle_CORE")
    (leftTags + rightTags).forEach { tag ->
      composeRule.onNodeWithTag(tag).assertIsDisplayed()
    }
    listOf(
      MajorMuscleGroup.BICEPS,
      MajorMuscleGroup.TRICEPS,
      MajorMuscleGroup.FOREARMS,
      MajorMuscleGroup.CARDIO,
    ).forEach { group ->
      composeRule.onNodeWithTag("today_muscle_${group.name}").assertDoesNotExist()
    }
    composeRule.onNodeWithTag("today_cardio_hp").assertIsDisplayed()

    // Verify canonical column placement & top-to-bottom order.
    val leftBounds = leftTags.map { composeRule.onNodeWithTag(it).getBoundsInRoot() }
    val rightBounds = rightTags.map { composeRule.onNodeWithTag(it).getBoundsInRoot() }
    assertTrue(leftBounds[0].top < leftBounds[1].top && leftBounds[1].top < leftBounds[2].top)
    assertTrue(rightBounds[0].top < rightBounds[1].top && rightBounds[1].top < rightBounds[2].top)
    assertTrue(leftBounds.all { l -> rightBounds.all { r -> l.right < r.left } })

    // Tapping Arms opens the 3-muscle breakdown with individual Deep-Dive chips.
    composeRule.onNodeWithTag("today_muscle_ARMS").performClick()
    composeRule.onNodeWithTag("today_muscle_detail_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("today_arms_deepdive_BICEPS").assertIsDisplayed()
    composeRule.onNodeWithTag("today_arms_deepdive_TRICEPS").assertIsDisplayed()
    composeRule.onNodeWithTag("today_arms_deepdive_FOREARMS").assertIsDisplayed()
    composeRule.onNodeWithTag("today_muscle_detail_back").performClick()

    // All 9 muscles remain inspectable via the expandable Nonagon radar (e.g. Triceps).
    composeRule.onNodeWithTag("today_muscle_balance_card").performClick()
    composeRule.onNodeWithTag("today_nonagon_expanded").assertIsDisplayed()
    MajorMuscleGroup.entries.forEach { group ->
      composeRule.onNodeWithTag("today_nonagon_full_axis_${group.name.lowercase()}").assertIsDisplayed()
    }
    composeRule.onNodeWithTag("today_nonagon_full_axis_triceps").performClick()
    composeRule.onNodeWithTag("today_muscle_detail_panel").assertIsDisplayed()
    composeRule.onNodeWithTag("today_muscle_detail_open").performClick()
    assertEquals(MajorMuscleGroup.TRICEPS, deepDiveMuscle)
  }

  @Test
  fun muscleBalanceStrip_placesMiniNonagonRightOfTitleAndKeepsTitleStationaryOnExpand() {
    var expanded by mutableStateOf(false)
    val shares = defaultNonagonTargetShares()

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          MuscleBalanceExpandableStrip(
            balancePercent = 94,
            shares = shares,
            targetShares = shares,
            readinessByMuscle = emptyMap(),
            neglectedMuscles = emptySet(),
            expanded = expanded,
            dimmedForSkill = false,
            onToggle = { expanded = !expanded },
            onAxisClick = {},
          )
        }
      }
    }

    composeRule.onNodeWithTag("today_muscle_balance_title", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_nonagon_mini", useUnmergedTree = true).assertIsDisplayed()
    val titleBoundsCollapsed = composeRule.onNodeWithTag("today_muscle_balance_title", useUnmergedTree = true)
      .getBoundsInRoot()
    val miniBounds = composeRule.onNodeWithTag("today_nonagon_mini", useUnmergedTree = true)
      .getBoundsInRoot()
    assertTrue(
      "Expected mini nonagon (${miniBounds.left}) to the right of title (${titleBoundsCollapsed.right})",
      miniBounds.left >= titleBoundsCollapsed.right,
    )

    composeRule.onNodeWithTag("today_muscle_balance_card").performClick()
    composeRule.waitForIdle()

    composeRule.onNodeWithTag("today_nonagon_expanded", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_nonagon_full", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_nonagon_mini", useUnmergedTree = true).assertDoesNotExist()
    val titleBoundsExpanded = composeRule.onNodeWithTag("today_muscle_balance_title", useUnmergedTree = true)
      .getBoundsInRoot()
    val fullBounds = composeRule.onNodeWithTag("today_nonagon_full", useUnmergedTree = true)
      .getBoundsInRoot()
    assertTrue(fullBounds.top >= titleBoundsExpanded.bottom)
    assertTrue(
      "Expected stationary title left (${titleBoundsCollapsed.left} -> ${titleBoundsExpanded.left})",
      abs(titleBoundsExpanded.left.value - titleBoundsCollapsed.left.value) <= 1f,
    )
    assertTrue(
      "Expected stationary title top (${titleBoundsCollapsed.top} -> ${titleBoundsExpanded.top})",
      abs(titleBoundsExpanded.top.value - titleBoundsCollapsed.top.value) <= 1f,
    )

    composeRule.onNodeWithTag("today_muscle_balance_card").performClick()
    composeRule.waitForIdle()
    composeRule.onNodeWithTag("today_nonagon_mini", useUnmergedTree = true).assertIsDisplayed()
    composeRule.onNodeWithTag("today_nonagon_expanded", useUnmergedTree = true).assertDoesNotExist()
  }
}
