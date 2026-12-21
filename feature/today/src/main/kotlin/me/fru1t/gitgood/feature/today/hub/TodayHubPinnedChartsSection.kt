package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.Locale
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PinnedChartsEmbeddedSection(
  charts: List<PinnedChartCardUi>,
  onEvent: (TodayHubUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(14.dp)
      .testTag("today_pinned_charts_section"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "DATA LAB · PINNED (${charts.size})", style = typography.monoMicro, color = colors.xp)
      TextButton(
        onClick = { onEvent(TodayHubUiEvent.SpokeClicked(NavRoute.DataLabOverview)) },
        modifier = Modifier.testTag("today_pinned_charts_open_datalab"),
      ) {
        Text(text = "Explore →", style = typography.monoMicro, color = colors.inkSecondary)
      }
    }

    if (charts.isEmpty()) {
      ObsidianCard(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("today_pinned_charts_empty"),
        containerColor = colors.canvas,
        borderColor = colors.border,
        cornerRadius = GitGoodRadii.sm,
        contentPadding = PaddingValues(12.dp),
      ) {
        Text(
          text = "No pinned charts yet — pin exercise goals or trends in Data Lab.",
          style = typography.labelSm,
          color = colors.inkSecondary,
        )
      }
    } else {
      charts.forEachIndexed { index, chart ->
        PinnedChartCard(
          chart = chart,
          canMoveUp = index > 0,
          canMoveDown = index < charts.lastIndex,
          onEvent = onEvent,
        )
      }
    }
  }
}

@Composable
private fun PinnedChartCard(
  chart: PinnedChartCardUi,
  canMoveUp: Boolean,
  canMoveDown: Boolean,
  onEvent: (TodayHubUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var scrubIndex by remember(chart.chartId, chart.sparklineValues) { mutableStateOf<Int?>(null) }
  val activeReadout = scrubIndex
    ?.takeIf { it in chart.sparklineValues.indices }
    ?.let { idx ->
      val valueLabel = String.format(Locale.US, "%.1f", chart.sparklineValues[idx])
      val dateLabel = chart.sparklineLabels.getOrNull(idx)?.takeIf { it.isNotBlank() }
      if (dateLabel != null) "$dateLabel · $valueLabel" else valueLabel
    }

  ObsidianCard(
    onClick = { onEvent(TodayHubUiEvent.PinnedChartClicked(chart.chartId)) },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_pinned_chart_card_${chart.chartId}"),
    containerColor = colors.canvas,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.sm,
    contentPadding = PaddingValues(10.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = chart.title, style = typography.titleMd, color = colors.inkPrimary)
          if (activeReadout != null) {
            Text(
              text = activeReadout,
              style = typography.monoMicro,
              color = colors.xpHi,
              modifier = Modifier.testTag("today_pinned_chart_scrub_readout_${chart.chartId}"),
            )
          } else {
            Text(
              text = "${chart.metricLabel} · ${chart.timeframeLabel} · ${chart.latestValueLabel}",
              style = typography.monoMicro,
              color = colors.commitHi,
            )
          }
        }
        RowOverflowFallbackMenu(
          actions = listOf(
            OverflowMenuAction(id = "edit", label = "Edit Chart"),
            OverflowMenuAction(id = "move_up", label = "Move Up", enabled = canMoveUp),
            OverflowMenuAction(id = "move_down", label = "Move Down", enabled = canMoveDown),
            OverflowMenuAction(id = "unpin", label = "Unpin", isDestructive = true),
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

      if (chart.sparklineValues.size >= 2) {
        ScrubbableSparkline(
          values = chart.sparklineValues,
          scrubIndex = scrubIndex,
          onScrubIndexChange = { scrubIndex = it },
          onTap = { onEvent(TodayHubUiEvent.PinnedChartClicked(chart.chartId)) },
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("today_pinned_chart_sparkline_${chart.chartId}"),
        )
      }
    }
  }
}
