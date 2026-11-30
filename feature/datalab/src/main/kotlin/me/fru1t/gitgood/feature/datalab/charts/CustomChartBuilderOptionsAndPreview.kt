package me.fru1t.gitgood.feature.datalab.charts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.ChartTimeframe

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChartOptionsSection(
  content: CustomChartBuilderContentUi,
  onEvent: (CustomChartBuilderUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("chart_builder_options_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Timeframe")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ChartTimeframe.entries.forEach { tf ->
          ChartModeButton(
            label = tf.name,
            selected = content.timeframe == tf,
            tag = "chart_builder_timeframe_${tf.name}",
            onClick = { onEvent(CustomChartBuilderUiEvent.TimeframeSelected(tf)) },
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Normalize series at view-time")
        Switch(
          checked = content.useViewTimeNormalized,
          onCheckedChange = { onEvent(CustomChartBuilderUiEvent.NormalizedToggled(it)) },
          modifier = Modifier.testTag("chart_builder_normalized_toggle"),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = "Pin to Today Hub")
          Text(
            text = "${content.existingPinnedCount}/${CustomChartBuilderContentUi.MAX_PINNED_CHARTS} other charts pinned",
          )
        }
        Switch(
          checked = content.pinnedToToday,
          enabled = content.canPinAnother || content.pinnedToToday,
          onCheckedChange = { onEvent(CustomChartBuilderUiEvent.PinToTodayToggled(it)) },
          modifier = Modifier.testTag("chart_builder_pin_toggle"),
        )
      }

      content.pinLimitError?.let { err ->
        Text(
          text = err,
          modifier = Modifier.testTag("chart_builder_pin_limit_error"),
        )
      }
    }
  }
}

@Composable
internal fun ChartPreviewSection(
  preview: ChartPreviewUi,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("chart_builder_preview_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "Live Chart Preview")
      when {
        preview.errorMessage != null -> {
          Text(
            text = preview.errorMessage,
            modifier = Modifier.testTag("chart_builder_preview_error"),
          )
        }
        preview.isLoading -> {
          Text(
            text = "Computing preview...",
            modifier = Modifier.testTag("chart_builder_preview_loading"),
          )
        }
        preview.isEmpty -> {
          Text(
            text = "No data points in selected timeframe",
            modifier = Modifier.testTag("chart_builder_preview_empty"),
          )
        }
        else -> {
          preview.primarySummary?.let {
            Text(
              text = it,
              modifier = Modifier.testTag("chart_builder_preview_primary"),
            )
          }
          preview.secondarySummary?.let {
            Text(
              text = it,
              modifier = Modifier.testTag("chart_builder_preview_secondary"),
            )
          }
        }
      }
    }
  }
}
