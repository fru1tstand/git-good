package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
  fun singleDayAndEmptyHistory_padLeftToMinWeeksWithThisWeekAtFarRight() {
    val today = LocalDate.of(2026, 12, 24) // Thursday, ISO week 52 (Mon Dec 21 .. Sun Dec 27)
    val singleDay = listOf(
      ContributionDayUi(localDate = today, commitCount = 1, xpAwarded = 150, recoveryModes = emptyList()),
    )

    val singleColumns = buildContributionColumns(days = singleDay, todayDate = today, minWeeks = 19)
    assertEquals(19, singleColumns.size)
    val thisWeek = singleColumns.last()
    assertEquals(LocalDate.of(2026, 12, 21), thisWeek.weekStart)
    assertEquals("S2026Q4", thisWeek.seasonCode)
    assertEquals(7, thisWeek.cells.size)

    // Mon..Thu are non-future; Thu is today with 1 commit; Fri..Sun are future placeholders.
    val todayCell = thisWeek.cells[3]
    assertEquals(today, todayCell.day.localDate)
    assertEquals(1, todayCell.day.commitCount)
    assertTrue(todayCell.isToday)
    assertFalse(todayCell.isFuture)
    assertTrue(thisWeek.cells[4].isFuture)
    assertTrue(thisWeek.cells[5].isFuture)
    assertTrue(thisWeek.cells[6].isFuture)

    // Earlier padded weeks are all non-future empty rest days.
    assertTrue(singleColumns.dropLast(1).all { col ->
      col.cells.size == 7 && col.cells.all { !it.isFuture && it.day.commitCount == 0 }
    })

    // Empty history still anchors "this week" at far right when todayDate is provided.
    val emptyColumns = buildContributionColumns(days = emptyList(), todayDate = today, minWeeks = 16)
    assertEquals(16, emptyColumns.size)
    assertEquals(LocalDate.of(2026, 12, 21), emptyColumns.last().weekStart)
    assertTrue(emptyColumns.last().cells[3].isToday)
    assertTrue(emptyColumns.last().cells[4].isFuture)
  }

  @Test
  fun multiWeekHistoryExceedingViewport_preservesAllWeeksWithThisWeekAtFarRight() {
    val today = LocalDate.of(2026, 12, 24)
    val yearHistory = (0L..364L).map { offset ->
      ContributionDayUi(
        localDate = today.minusDays(364L - offset),
        commitCount = if (offset % 3L == 0L) 1 else 0,
        xpAwarded = if (offset % 3L == 0L) 120 else 0,
        recoveryModes = emptyList(),
      )
    }

    val columns = buildContributionColumns(days = yearHistory, todayDate = today, minWeeks = 19)
    assertTrue("Expected >50 weeks for 365-day history, got ${columns.size}", columns.size >= 52)
    assertEquals(LocalDate.of(2026, 12, 21), columns.last().weekStart)
    assertEquals(today, columns.last().cells[3].day.localDate)
    assertTrue(columns.last().cells[4].isFuture)
    assertTrue("First week should contain earliest history date", !columns.first().weekStart.isAfter(today.minusDays(364L)))
  }

  @Test
  fun widthToColumnCalculation_scalesAcrossBreakpointsAndFitsWithoutOverflow() {
    val today = LocalDate.of(2026, 12, 24)
    val rightmostWeekStart = LocalDate.of(2026, 12, 21)

    // Inner widths at 344dp, 390dp, 480dp, 674dp viewports (minus 32dp list + 28dp card padding)
    val w344 = computeMinWeeksToFillWidth(284f, rightmostWeekStart, today)
    val w390 = computeMinWeeksToFillWidth(330f, rightmostWeekStart, today)
    val w480 = computeMinWeeksToFillWidth(420f, rightmostWeekStart, today)
    val w674 = computeMinWeeksToFillWidth(614f, rightmostWeekStart, today)

    assertTrue("344dp inner should fit >=15 weeks (got $w344)", w344 in 15..17)
    assertTrue("390dp inner should fit more weeks than 344dp ($w390 vs $w344)", w390 > w344)
    assertTrue("480dp inner should fit more weeks than 390dp ($w480 vs $w390)", w480 > w390)
    assertTrue("674dp inner should fit more weeks than 480dp ($w674 vs $w480)", w674 > w480)

    listOf(284f to w344, 330f to w390, 420f to w480, 614f to w674).forEach { (availWidth, weeks) ->
      val cols = buildContributionColumns(emptyList(), todayDate = today, minWeeks = weeks)
      val cutoffs = cols.count { it.isSeasonCutoff }
      val renderedWidth = computeSpanWidthDp(cols.size, cutoffs)
      assertTrue(
        "Rendered width ($renderedWidth) must fit within $availWidth dp",
        renderedWidth <= availWidth,
      )
      assertTrue(
        "Rendered width ($renderedWidth) should fill most of $availWidth dp",
        availWidth - renderedWidth < CONTRIB_CELL_SIZE_DP + CONTRIB_COL_GAP_DP + CONTRIB_CUTOFF_EXTRA_DP,
      )
    }
  }

  @Test
  fun quarterBoundaryWeek_doesNotPrematurelyAdvanceSeasonFromFutureDays() {
    val endOfQ1 = LocalDate.of(2026, 3, 31) // Tuesday; Sun Apr 5 is in Q2 but in the future
    val q1Cols = buildContributionColumns(emptyList(), todayDate = endOfQ1, minWeeks = 4)
    assertEquals("S2026Q1", q1Cols.last().seasonCode)
    assertFalse(q1Cols.last().isSeasonCutoff)

    val startOfQ2 = LocalDate.of(2026, 4, 1) // Wednesday; Q2 has begun
    val q2Cols = buildContributionColumns(emptyList(), todayDate = startOfQ2, minWeeks = 4)
    assertEquals("S2026Q2", q2Cols.last().seasonCode)
    assertTrue(q2Cols.last().isSeasonCutoff)
  }

  @Test
  fun scrubOffset_skipsFutureDaysAndResolvesTodayAccurately() {
    val today = LocalDate.of(2026, 12, 24) // Thursday (row 3)
    val cols = buildContributionColumns(
      days = listOf(ContributionDayUi(today, commitCount = 2, xpAwarded = 210, recoveryModes = emptyList())),
      todayDate = today,
      minWeeks = 3,
    )
    val density = Density(1f)
    val lastColX = 2 * (CONTRIB_CELL_SIZE_DP + CONTRIB_COL_GAP_DP) + CONTRIB_CELL_SIZE_DP * 0.5f
    val rowStride = CONTRIB_CELL_SIZE_DP + CONTRIB_CELL_GAP_DP

    val todayHit = resolveContributionDayAtOffset(Offset(lastColX, 3 * rowStride + 5f), cols, density)
    assertNotNull(todayHit)
    assertEquals(today, todayHit?.localDate)
    assertEquals(2, todayHit?.commitCount)

    // Row 4 (Friday Dec 25) is strictly in the future and must not resolve to a scrub tooltip.
    val futureHit = resolveContributionDayAtOffset(Offset(lastColX, 4 * rowStride + 5f), cols, density)
    assertNull(futureHit)
  }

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
            hasArchivedRewinds = false,
            onDayClick = { clicked += it.localDate },
            onPastRewindsClick = {},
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
            hasArchivedRewinds = true,
            onDayClick = {},
            onPastRewindsClick = {},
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
