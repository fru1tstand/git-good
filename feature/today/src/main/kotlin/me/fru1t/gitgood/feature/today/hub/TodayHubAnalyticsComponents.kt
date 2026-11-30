package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@Composable
internal fun PinnedChartsSection(
  charts: List<PinnedChartCardUi>,
  onEvent: (TodayHubUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_pinned_charts_section"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Pinned Charts (${charts.size})")
      if (charts.isEmpty()) {
        Text(
          text = "No pinned charts yet — create and pin charts in Data Lab.",
          modifier = Modifier.testTag("today_pinned_charts_empty"),
        )
        TextButton(
          onClick = { onEvent(TodayHubUiEvent.SpokeClicked(NavRoute.DataLabOverview)) },
          modifier = Modifier.testTag("today_pinned_charts_open_datalab"),
        ) {
          Text(text = "Open Data Lab")
        }
      } else {
        charts.forEachIndexed { index, chart ->
          OutlinedCard(
            onClick = { onEvent(TodayHubUiEvent.PinnedChartClicked(chart.chartId)) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("today_pinned_chart_card_${chart.chartId}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(modifier = Modifier.weight(1f)) {
                Text(text = chart.title)
                Text(text = "${chart.metricLabel} • ${chart.timeframeLabel} • ${chart.latestValueLabel}")
              }
              RowOverflowFallbackMenu(
                actions = listOf(
                  OverflowMenuAction(id = "edit", label = "Edit Chart"),
                  OverflowMenuAction(
                    id = "move_up",
                    label = "Move Up",
                    enabled = index > 0,
                  ),
                  OverflowMenuAction(
                    id = "move_down",
                    label = "Move Down",
                    enabled = index < charts.lastIndex,
                  ),
                  OverflowMenuAction(
                    id = "unpin",
                    label = "Unpin",
                    isDestructive = true,
                  ),
                ),
                onActionClick = { action ->
                  when (action.id) {
                    "edit" -> onEvent(TodayHubUiEvent.PinnedChartClicked(chart.chartId))
                    "move_up" -> onEvent(TodayHubUiEvent.PinnedChartMoveUpClicked(chart.chartId))
                    "move_down" -> onEvent(TodayHubUiEvent.PinnedChartMoveDownClicked(chart.chartId))
                    "unpin" -> onEvent(TodayHubUiEvent.PinnedChartUnpinClicked(chart.chartId))
                  }
                },
                tagPrefix = "today_pinned_chart_${chart.chartId}",
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ContributionGraphSection(
  days: List<ContributionDayUi>,
  hasArchivedRewinds: Boolean,
  onDayClick: (ContributionDayUi) -> Unit,
  onPastRewindsClick: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_contribution_section"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Exercise Contribution Graph")
        TextButton(
          onClick = onPastRewindsClick,
          modifier = Modifier.testTag("today_past_rewinds_link"),
        ) {
          Text(
            text = if (hasArchivedRewinds) "Past Quarterly Rewinds" else "Quarterly Rewinds",
          )
        }
      }

      if (days.isEmpty() || days.none { it.commitCount > 0 }) {
        Text(
          text = "No commits recorded yet.",
          modifier = Modifier.testTag("today_contribution_empty"),
        )
      }

      if (days.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          days.forEach { day ->
            OutlinedButton(
              onClick = { onDayClick(day) },
              modifier = Modifier.testTag("today_contrib_day_${day.localDate}"),
            ) {
              Text(text = "${day.localDate} (${day.commitCount})")
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpokeNavigationSection(
  onSpokeClick: (NavRoute) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_spoke_nav_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(text = "Navigate")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onSpokeClick(NavRoute.BranchesHub) },
        modifier = Modifier.testTag("today_spoke_branches"),
      ) { Text(text = "Branches") }

      OutlinedButton(
        onClick = { onSpokeClick(NavRoute.DataLabOverview) },
        modifier = Modifier.testTag("today_spoke_datalab"),
      ) { Text(text = "Data Lab") }

      OutlinedButton(
        onClick = { onSpokeClick(NavRoute.WorkoutHistory()) },
        modifier = Modifier.testTag("today_spoke_history"),
      ) { Text(text = "History") }

      OutlinedButton(
        onClick = { onSpokeClick(NavRoute.CharacterSheet) },
        modifier = Modifier.testTag("today_spoke_character"),
      ) { Text(text = "Character") }

      OutlinedButton(
        onClick = { onSpokeClick(NavRoute.ExerciseLibrary) },
        modifier = Modifier.testTag("today_spoke_library"),
      ) { Text(text = "Library") }

      OutlinedButton(
        onClick = { onSpokeClick(NavRoute.Settings()) },
        modifier = Modifier.testTag("today_spoke_settings"),
      ) { Text(text = "Settings") }
    }
  }
}
