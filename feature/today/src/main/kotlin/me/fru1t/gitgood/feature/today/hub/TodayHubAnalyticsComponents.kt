package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.Composable
import java.time.LocalDate
import me.fru1t.gitgood.core.ui.components.ContributionDayUi
import me.fru1t.gitgood.core.ui.components.ContributionGraphSection

@Composable
internal fun TodayHubContributionSection(
  days: List<ContributionDayUi>,
  todayDate: LocalDate?,
  onDayClick: (ContributionDayUi) -> Unit,
  onHistoryClick: () -> Unit,
  onSeasonClick: (String) -> Unit,
) {
  ContributionGraphSection(
    days = days,
    onDayClick = onDayClick,
    onSeasonClick = onSeasonClick,
    headerActionLabel = "History →",
    headerActionTag = "today_history_link",
    onHeaderActionClick = onHistoryClick,
    todayDate = todayDate,
    tagPrefix = "today",
  )
}
