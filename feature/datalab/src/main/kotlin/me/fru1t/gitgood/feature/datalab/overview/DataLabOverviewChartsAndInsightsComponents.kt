package me.fru1t.gitgood.feature.datalab.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@Composable
internal fun RecoveryShortcutCard(
  onEvent: (DataLabOverviewUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_recovery_banner"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = "Recovery Windows")
        Text(text = "Manage Deload, Injury/Tweak, Vacation & Layoff Re-Entry")
      }
      OutlinedButton(
        onClick = { onEvent(DataLabOverviewUiEvent.ManageRecoveryClicked) },
        modifier = Modifier.testTag("datalab_manage_recovery_button"),
      ) {
        Text(text = "Manage")
      }
    }
  }
}

@Composable
internal fun CustomChartsSection(
  charts: List<SavedChartRowUi>,
  pinnedChartIdsInOrder: List<String>,
  onEvent: (DataLabOverviewUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_charts_section"),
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
        Text(text = "Custom Charts (${charts.size})")
        Button(
          onClick = { onEvent(DataLabOverviewUiEvent.NewCustomChartClicked) },
          modifier = Modifier.testTag("datalab_new_chart_button"),
        ) {
          Text(text = "+ New Custom Chart")
        }
      }

      if (charts.isEmpty()) {
        Text(
          text = "No custom charts yet. Build a Single or Dual-axis chart to track any metric.",
          modifier = Modifier.testTag("datalab_charts_empty"),
        )
      } else {
        charts.forEach { chart ->
          val pinIdx = pinnedChartIdsInOrder.indexOf(chart.chartId)
          val canMoveUp = chart.pinnedToToday && pinIdx > 0
          val canMoveDown = chart.pinnedToToday && pinIdx >= 0 && pinIdx < pinnedChartIdsInOrder.lastIndex

          val actions = buildList {
            add(OverflowMenuAction(id = "edit", label = "Edit"))
            add(
              OverflowMenuAction(
                id = if (chart.pinnedToToday) "unpin" else "pin",
                label = if (chart.pinnedToToday) "Unpin from Today" else "Pin to Today",
              ),
            )
            if (chart.pinnedToToday) {
              add(OverflowMenuAction(id = "move_up", label = "Move Up", enabled = canMoveUp))
              add(OverflowMenuAction(id = "move_down", label = "Move Down", enabled = canMoveDown))
            }
            add(OverflowMenuAction(id = "delete", label = "Delete", isDestructive = true))
          }

          OutlinedCard(
            onClick = { onEvent(DataLabOverviewUiEvent.EditChartClicked(chart.chartId)) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("datalab_chart_card_${chart.chartId}"),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
              ) {
                val pinLabel = if (chart.pinnedToToday) " [Pinned]" else ""
                Text(text = "${chart.title}$pinLabel")
                Text(text = chart.subtitle)
                chart.latestPointSummary?.let { Text(text = it) }
              }
              RowOverflowFallbackMenu(
                actions = actions,
                tagPrefix = "datalab_chart_${chart.chartId}",
                onActionClick = { action ->
                  when (action.id) {
                    "edit" -> onEvent(DataLabOverviewUiEvent.EditChartClicked(chart.chartId))
                    "pin" -> onEvent(DataLabOverviewUiEvent.ToggleChartPinned(chart.chartId, true))
                    "unpin" -> onEvent(DataLabOverviewUiEvent.ToggleChartPinned(chart.chartId, false))
                    "move_up" -> onEvent(DataLabOverviewUiEvent.MovePinnedChart(chart.chartId, -1))
                    "move_down" -> onEvent(DataLabOverviewUiEvent.MovePinnedChart(chart.chartId, +1))
                    "delete" -> onEvent(DataLabOverviewUiEvent.RequestDeleteChart(chart.chartId, chart.title))
                  }
                },
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun InsightsSection(
  insights: List<InsightCardUi>,
  totalCommitsCount: Int,
  onDismiss: (String) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("datalab_insights_section"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Auto-Mined Insights (N >= 10)")

      if (insights.isEmpty()) {
        Text(
          text = "Insights unlock once buckets reach 10+ commits ($totalCommitsCount logged so far).",
          modifier = Modifier.testTag("datalab_insights_placeholder"),
        )
      } else {
        insights.forEach { insight ->
          OutlinedCard(
            modifier = Modifier
              .fillMaxWidth()
              .testTag("datalab_insight_card_${insight.insightId}"),
          ) {
            Column(
              modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = insight.title,
                  modifier = Modifier.weight(1f),
                )
                TextButton(
                  onClick = { onDismiss(insight.insightId) },
                  modifier = Modifier.testTag("datalab_insight_dismiss_${insight.insightId}"),
                ) {
                  Text(text = "Dismiss")
                }
              }
              Text(text = insight.summary)
              Text(text = "${insight.sampleBadge} · Delta ${insight.metricDeltaLabel}")
            }
          }
        }
      }
    }
  }
}
