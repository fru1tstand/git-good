package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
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
@Config(sdk = [35], qualifiers = "w700dp-h891dp-xxhdpi")
class TodayHubContributionGridTest {

  @get:Rule
  val composeRule = createComposeRule()

  @Test
  fun sparseHistoryUi_anchorsThisWeekAtFarRightAndFillsViewportWidth() {
    val today = LocalDate.of(2026, 12, 24)
    val singleDay = listOf(
      ContributionDayUi(localDate = today, commitCount = 1, xpAwarded = 140, recoveryModes = emptyList()),
    )
    val clicked = mutableListOf<LocalDate>()

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(390.dp)) {
          ContributionGraphSection(
            days = singleDay,
            onDayClick = { clicked += it.localDate },
            onSeasonClick = {},
            todayDate = today,
          )
        }
      }
    }

    composeRule.onNodeWithTag("today_contribution_grid").assertIsDisplayed()
    composeRule.onNodeWithTag("today_contrib_day_2026-12-24").assertIsDisplayed()
    composeRule.onNodeWithTag("today_contrib_future_2026-12-25").assertIsDisplayed()

    val gridBounds = composeRule.onNodeWithTag("today_contribution_grid").getUnclippedBoundsInRoot()
    val todayBounds = composeRule.onNodeWithTag("today_contrib_day_2026-12-24").getUnclippedBoundsInRoot()
    // "This week" must be anchored flush at the far right of the grid container (not left-aligned).
    assertTrue(
      "Expected today cell right (${todayBounds.right}) near grid right (${gridBounds.right})",
      gridBounds.right - todayBounds.right <= 8.dp,
    )

    // Clicking today fires onDayClick; future placeholder cells are non-clickable.
    composeRule.onNodeWithTag("today_contrib_day_2026-12-24").performClick()
    composeRule.onNodeWithTag("today_contrib_future_2026-12-25")
      .assertHasNoClickAction()
      .performClick()
    assertEquals(listOf(today), clicked)
  }

  @Test
  fun denseHistoryUi_autoScrollsToFarRightSoThisWeekIsImmediatelyVisible() {
    val today = LocalDate.of(2026, 12, 24)
    val yearDays = (0L..364L).map { offset ->
      ContributionDayUi(
        localDate = today.minusDays(364L - offset),
        commitCount = if (offset % 4L == 0L) 1 else 0,
        xpAwarded = if (offset % 4L == 0L) 110 else 0,
        recoveryModes = emptyList(),
      )
    }

    composeRule.setContent {
      GitGoodTheme {
        Box(modifier = Modifier.width(344.dp)) {
          ContributionGraphSection(
            days = yearDays,
            onDayClick = {},
            onSeasonClick = {},
            todayDate = today,
          )
        }
      }
    }

    composeRule.waitForIdle()
    composeRule.onNodeWithTag("today_contribution_grid").assertIsDisplayed()
    composeRule.onNodeWithTag("today_contrib_day_2026-12-24").assertIsDisplayed()
    composeRule.onNodeWithTag("today_contrib_season_S2026Q4").assertIsDisplayed()
  }
}
