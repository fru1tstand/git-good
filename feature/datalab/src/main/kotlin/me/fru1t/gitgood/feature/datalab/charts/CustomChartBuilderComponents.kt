package me.fru1t.gitgood.feature.datalab.charts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.ChartAxisMode
import me.fru1t.gitgood.core.model.ChartMetric
import me.fru1t.gitgood.core.model.ChartScopeType
import me.fru1t.gitgood.core.model.MajorMuscleGroup

@Composable
internal fun ChartTitleAndAxisSection(
  content: CustomChartBuilderContentUi,
  onEvent: (CustomChartBuilderUiEvent) -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("chart_builder_header_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = content.title,
        onValueChange = { onEvent(CustomChartBuilderUiEvent.TitleChanged(it)) },
        label = { Text(text = "Chart Title") },
        isError = content.titleError != null,
        singleLine = true,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("chart_builder_title_input"),
      )
      content.titleError?.let { err ->
        Text(
          text = err,
          modifier = Modifier.testTag("chart_builder_title_error"),
        )
      }

      Text(text = "Axis Mode (Max ${CustomChartBuilderContentUi.MAX_SERIES_PER_CHART} series)")
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        ChartModeButton(
          label = "Single Axis",
          selected = content.axisMode == ChartAxisMode.SINGLE,
          tag = "chart_builder_axis_single",
          onClick = { onEvent(CustomChartBuilderUiEvent.AxisModeChanged(ChartAxisMode.SINGLE)) },
          modifier = Modifier.weight(1f),
        )
        ChartModeButton(
          label = "Dual Axis",
          selected = content.axisMode == ChartAxisMode.DUAL,
          tag = "chart_builder_axis_dual",
          onClick = { onEvent(CustomChartBuilderUiEvent.AxisModeChanged(ChartAxisMode.DUAL)) },
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SeriesEditorCard(
  title: String,
  slot: SeriesSlot,
  series: ChartSeriesDraftUi,
  availableExercises: List<ExerciseOptionUi>,
  onEvent: (CustomChartBuilderUiEvent) -> Unit,
) {
  val slotPrefix = slot.name.lowercase()
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("chart_builder_series_${slotPrefix}_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = title)

      Text(text = "Metric")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ChartMetric.entries.forEach { metric ->
          ChartModeButton(
            label = CustomChartBuilderValidator.metricLabel(metric),
            selected = series.metric == metric,
            tag = "chart_builder_${slotPrefix}_metric_${metric.name}",
            onClick = { onEvent(CustomChartBuilderUiEvent.MetricSelected(slot, metric)) },
          )
        }
      }

      Text(text = "Scope")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        ChartScopeType.entries.forEach { scopeType ->
          val compatible = CustomChartBuilderValidator.isScopeCompatible(series.metric, scopeType)
          val label = CustomChartBuilderValidator.scopeLabel(scopeType) +
            if (compatible) "" else " (Incompatible)"
          ChartModeButton(
            label = label,
            selected = series.scopeType == scopeType,
            tag = "chart_builder_${slotPrefix}_scope_${scopeType.name}",
            onClick = { onEvent(CustomChartBuilderUiEvent.ScopeTypeSelected(slot, scopeType)) },
          )
        }
      }

      if (series.scopeType == ChartScopeType.MUSCLE) {
        Text(text = "Muscle Group")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          MajorMuscleGroup.entries.forEach { muscle ->
            ChartModeButton(
              label = muscle.name,
              selected = series.scopeId == muscle.name,
              tag = "chart_builder_${slotPrefix}_muscle_${muscle.name}",
              onClick = { onEvent(CustomChartBuilderUiEvent.ScopeIdSelected(slot, muscle.name)) },
            )
          }
        }
      }

      if (series.scopeType == ChartScopeType.EXERCISE) {
        Text(text = "Exercise")
        if (availableExercises.isEmpty()) {
          Text(text = "No exercises in catalog.")
        } else {
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            availableExercises.forEach { ex ->
              ChartModeButton(
                label = ex.name,
                selected = series.scopeId == ex.exerciseId,
                tag = "chart_builder_${slotPrefix}_exercise_${ex.exerciseId}",
                onClick = { onEvent(CustomChartBuilderUiEvent.ScopeIdSelected(slot, ex.exerciseId)) },
              )
            }
          }
        }
        OutlinedTextField(
          value = series.pinnedTupleKey,
          onValueChange = { onEvent(CustomChartBuilderUiEvent.PinnedTupleChanged(slot, it)) },
          label = { Text(text = "Pinned Tuple Key (optional)") },
          singleLine = true,
          modifier = Modifier
            .fillMaxWidth()
            .testTag("chart_builder_${slotPrefix}_tuple_input"),
        )
      }

      series.validationError?.let { err ->
        Text(
          text = err,
          modifier = Modifier.testTag("chart_builder_${slotPrefix}_validation_error"),
        )
      }
    }
  }
}

@Composable
internal fun ChartModeButton(
  label: String,
  selected: Boolean,
  tag: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (selected) {
    Button(
      onClick = onClick,
      modifier = modifier.testTag(tag),
    ) {
      Text(text = label)
    }
  } else {
    OutlinedButton(
      onClick = onClick,
      modifier = modifier.testTag(tag),
    ) {
      Text(text = label)
    }
  }
}
