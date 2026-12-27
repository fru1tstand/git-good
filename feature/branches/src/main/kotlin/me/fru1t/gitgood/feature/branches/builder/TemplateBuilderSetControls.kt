package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.UnitFormatters

@Composable
internal fun TemplateBuilderItemSetControls(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = "Sets: ${item.targetSetCount}")
    OutlinedButton(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(item.localId, -1)) },
      enabled = item.targetSetCount > 1,
      modifier = Modifier.testTag("template_builder_sets_minus_${item.localId}"),
    ) { Text(text = "-1") }
    OutlinedButton(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(item.localId, 1)) },
      modifier = Modifier.testTag("template_builder_sets_plus_${item.localId}"),
    ) { Text(text = "+1") }

    Text(text = "Warmups: ${item.warmupSetCount}")
    OutlinedButton(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, -1)) },
      enabled = item.warmupSetCount > 0,
    ) { Text(text = "-W") }
    OutlinedButton(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, 1)) },
    ) { Text(text = "+W") }
  }

  val (minLabel, maxLabel, keyboardType) = when (item.reactiveDimension) {
    ReactiveDimension.REPS -> Triple("Min Reps", "Max Reps", KeyboardType.Number)
    ReactiveDimension.DURATION -> Triple("Min Duration (mm:ss)", "Max Duration (mm:ss)", KeyboardType.Ascii)
    ReactiveDimension.DISTANCE -> Triple("Min Distance (m)", "Max Distance (m)", KeyboardType.Number)
    ReactiveDimension.CYCLES -> Triple("Min Cycles", "Max Cycles", KeyboardType.Number)
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedTextField(
      value = item.reactiveGoalMinText,
      onValueChange = {
        onEvent(TemplateBuilderUiEvent.ItemReactiveMinChanged(item.localId, it))
      },
      label = { Text(text = minLabel) },
      singleLine = true,
      isError = item.reactiveRangeError != null,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
      modifier = Modifier
        .weight(1f)
        .testTag("template_builder_min_reps_${item.localId}"),
    )
    OutlinedTextField(
      value = item.reactiveGoalMaxText,
      onValueChange = {
        onEvent(TemplateBuilderUiEvent.ItemReactiveMaxChanged(item.localId, it))
      },
      label = { Text(text = maxLabel) },
      singleLine = true,
      isError = item.reactiveRangeError != null,
      keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
      modifier = Modifier
        .weight(1f)
        .testTag("template_builder_max_reps_${item.localId}"),
    )
  }

  val rangeError = item.reactiveRangeError
  if (rangeError != null) {
    Text(
      text = rangeError,
      modifier = Modifier.testTag("template_builder_range_error_${item.localId}"),
    )
  }

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val restLabel = if (item.restSecondsOverride != null) {
      "Rest Override: ${UnitFormatters.formatDuration(item.effectiveRestSeconds)}"
    } else {
      "Rest: ${UnitFormatters.formatDuration(item.effectiveRestSeconds)} (Default)"
    }
    OutlinedButton(
      onClick = { onEvent(TemplateBuilderUiEvent.ItemRestPickerOpened(item.localId)) },
      modifier = Modifier.testTag("template_builder_rest_button_${item.localId}"),
    ) {
      Text(text = restLabel)
    }
    if (item.restSecondsOverride != null) {
      TextButton(
        onClick = { onEvent(TemplateBuilderUiEvent.ItemRestOverrideCleared(item.localId)) },
      ) {
        Text(text = "Clear")
      }
    }
    if (item.canPairWithNext) {
      TextButton(
        onClick = { onEvent(TemplateBuilderUiEvent.ItemToggleSupersetWithNext(item.localId)) },
        modifier = Modifier.testTag("template_builder_superset_toggle_${item.localId}"),
      ) {
        Text(text = if (item.isGroupedInSuperset) "Ungroup" else "Superset")
      }
    }
  }
}
