package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.model.DerivedDraftState
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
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

    composeRule.onNodeWithTag("today_primary_workout_button").assertHeightIsEqualTo(50.dp)
    squish = 0.5f
    composeRule.onNodeWithTag("today_primary_workout_button").assertHeightIsEqualTo(43.dp)
    squish = 1f
    composeRule.onNodeWithTag("today_primary_workout_button")
      .assertHeightIsEqualTo(36.dp)
      .performClick()
    assertTrue(clicked)

    action = PrimaryWorkoutActionUi(
      derivedState = DerivedDraftState.ACTIVE,
      buttonLabel = "Resume",
      timerReadout = "12:34",
    )
    composeRule.onNodeWithTag("today_primary_workout_button").assertHeightIsEqualTo(48.dp)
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
          hasArchivedRewinds = true,
          onDayClick = { clickedDay = it },
          onPastRewindsClick = {},
          onSeasonClick = { clickedSeason = it },
        )
      }
    }

    composeRule.onNodeWithTag("today_contrib_season_S2025Q4").assertIsDisplayed().performClick()
    assertEquals("2025-Q4", clickedSeason)
    composeRule.onNodeWithTag("today_contrib_season_S2026Q1").assertIsDisplayed()
    composeRule.onNodeWithTag("today_contrib_cutoff_1").assertIsDisplayed()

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
}
