package me.fru1t.gitgood.feature.history.feed

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import me.fru1t.gitgood.core.model.EffectiveRecoveryMode
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.core.ui.components.MuscleSetCount
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14
private val SAMPLE_TODAY = LocalDate.of(2027, 1, 18)

@Preview(name = "History Feed Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutHistoryFeedFoldedPreview() {
  GitGoodTheme { WorkoutHistoryScreen(state = sampleHistoryState(HistoryViewMode.FEED), onEvent = {}) }
}

@Preview(name = "History Feed Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutHistoryFeedPhonePreview() {
  GitGoodTheme { WorkoutHistoryScreen(state = sampleHistoryState(HistoryViewMode.FEED), onEvent = {}) }
}

@Preview(name = "History Calendar Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutHistoryCalendarPhonePreview() {
  GitGoodTheme { WorkoutHistoryScreen(state = sampleHistoryState(HistoryViewMode.CALENDAR), onEvent = {}) }
}

@Preview(name = "History Calendar Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutHistoryCalendarFoldedPreview() {
  GitGoodTheme { WorkoutHistoryScreen(state = sampleHistoryState(HistoryViewMode.CALENDAR), onEvent = {}) }
}

@Preview(name = "History Graph Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutHistoryGraphUnfoldedPreview() {
  GitGoodTheme { WorkoutHistoryScreen(state = sampleHistoryState(HistoryViewMode.GRAPH), onEvent = {}) }
}

private fun sampleHistoryState(mode: HistoryViewMode): WorkoutHistoryUiState {
  val rows = listOf(
    CommitRowUi(
      commitId = "c_1",
      localDate = LocalDate.of(2027, 1, 18),
      title = "Upper A Hypertrophy",
      dateLabel = "Jan 18, 2027",
      subtitleLine = "Jan 18, 2027 · 3-Day Maintenance · 22 sets",
      zoneLabel = "America/Los_Angeles (UTC-8)",
      segmentCount = 1,
      originSummary = "TEMPLATE",
      branchName = "3-Day Maintenance",
      muscleSetCounts = listOf(
        MuscleSetCount(MajorMuscleGroup.CHEST, 9),
        MuscleSetCount(MajorMuscleGroup.BACK, 7),
        MuscleSetCount(MajorMuscleGroup.TRICEPS, 6),
      ),
      prMuscles = setOf(MajorMuscleGroup.CHEST),
      completedSetsCount = 24,
      workingSetsCount = 22,
      totalXpAwarded = 1110,
      prCount = 2,
      hasPendingLootbox = true,
    ),
    CommitRowUi(
      commitId = "c_2",
      localDate = LocalDate.of(2027, 1, 15),
      title = "Legs & Core Workout",
      dateLabel = "Jan 15, 2027",
      subtitleLine = "Jan 15, 2027 · 16 sets · 2 workouts",
      zoneLabel = "America/Los_Angeles (UTC-8)",
      segmentCount = 2,
      originSummary = "BLANK + RETRO",
      muscleSetCounts = listOf(
        MuscleSetCount(MajorMuscleGroup.LEGS, 11),
        MuscleSetCount(MajorMuscleGroup.CORE, 5),
      ),
      completedSetsCount = 18,
      workingSetsCount = 16,
      totalXpAwarded = 540,
    ),
    CommitRowUi(
      commitId = "c_3",
      localDate = LocalDate.of(2027, 1, 12),
      title = "Recovery Flush",
      dateLabel = "Jan 12, 2027",
      subtitleLine = "Jan 12, 2027 · 6 sets",
      zoneLabel = "UTC (UTC+0)",
      segmentCount = 1,
      originSummary = "RETRO",
      muscleSetCounts = listOf(MuscleSetCount(MajorMuscleGroup.CARDIO, 6)),
      completedSetsCount = 6,
      workingSetsCount = 6,
      totalXpAwarded = 0,
    ),
  )

  val janWeeks = buildPreviewMonthWeeks(YearMonth.of(2027, 1))
  val decWeeks = buildPreviewMonthWeeks(YearMonth.of(2026, 12))
  val months = listOf(
    CalendarMonthUi(YearMonth.of(2027, 1), "January 2027", janWeeks),
    CalendarMonthUi(YearMonth.of(2026, 12), "December 2026", decWeeks),
  )
  val contribDays = listOf(
    ContributionDayUi(LocalDate.of(2026, 9, 24), 1, 420, emptyList()),
    ContributionDayUi(LocalDate.of(2026, 12, 19), 1, 610, emptyList()),
    ContributionDayUi(LocalDate.of(2027, 1, 12), 1, 0, listOf(EffectiveRecoveryMode.DELOAD)),
    ContributionDayUi(LocalDate.of(2027, 1, 15), 2, 540, emptyList()),
    ContributionDayUi(LocalDate.of(2027, 1, 18), 1, 1110, emptyList()),
  )
  val content = WorkoutHistoryContent(
    pickerMode = false,
    viewMode = mode,
    commits = rows,
    todayDate = SAMPLE_TODAY,
    weekStartDay = DayOfWeek.MONDAY,
    calendarMonths = months,
    contributionDays = contribDays,
  )
  return WorkoutHistoryUiState(
    pickerMode = false,
    viewMode = mode,
    loadState = UiLoadState.Success(content),
  )
}

private fun buildPreviewMonthWeeks(month: YearMonth): List<List<CalendarDayCellUi?>> {
  val leading = (month.atDay(1).dayOfWeek.value - DayOfWeek.MONDAY.value + 7) % 7
  val slots = MutableList<CalendarDayCellUi?>(leading) { null }
  for (d in 1..month.lengthOfMonth()) {
    val date = month.atDay(d)
    val sets = when (d) {
      5, 15 -> 16
      18 -> 22
      else -> 0
    }
    slots += CalendarDayCellUi(
      date = date,
      dayOfMonth = d,
      commitCount = if (sets > 0) 1 else 0,
      workingSetsCount = sets,
      recoveryModes = if (d in 11..13) listOf(EffectiveRecoveryMode.DELOAD) else emptyList(),
      isToday = date == SAMPLE_TODAY,
      isFuture = date.isAfter(SAMPLE_TODAY),
    )
  }
  while (slots.size % 7 != 0) slots += null
  return slots.chunked(7)
}
