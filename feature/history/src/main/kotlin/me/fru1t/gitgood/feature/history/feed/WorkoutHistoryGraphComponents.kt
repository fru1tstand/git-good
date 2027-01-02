package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ContributionGraphSection
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

/** All-time contribution heatmap tab backed by `:core:ui-common`'s [ContributionGraphSection]. */
@Composable
internal fun HistoryGraphPane(
  content: WorkoutHistoryContent,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp)
      .testTag("history_graph_pane"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ContributionGraphSection(
      days = content.contributionDays,
      onDayClick = { day -> onEvent(WorkoutHistoryUiEvent.CalendarDayClicked(day.localDate)) },
      onSeasonClick = { seasonId -> onEvent(WorkoutHistoryUiEvent.GraphSeasonClicked(seasonId)) },
      title = "Commit Graph",
      headerActionLabel = if (content.pickerMode) null else "Past Rewinds →",
      headerActionTag = if (content.pickerMode) null else "history_graph_past_rewinds_link",
      onHeaderActionClick = if (content.pickerMode) {
        null
      } else {
        { onEvent(WorkoutHistoryUiEvent.PastRewindsClicked) }
      },
      todayDate = content.todayDate,
      tagPrefix = "history_graph",
      emptyMessage = "No commits recorded yet. Log a past workout or complete a session to grow your graph.",
    )
  }
}
