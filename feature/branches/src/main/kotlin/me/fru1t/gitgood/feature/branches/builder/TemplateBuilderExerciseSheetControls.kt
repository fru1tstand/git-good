package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.core.ui.components.FlankedNumericStepper
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TemplateBuilderSetAndGoalControls(
  item: TemplateBuilderItemUi,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  var setsInput by remember(item.localId) { mutableStateOf(item.targetSetCount.toString()) }
  var warmupsInput by remember(item.localId) { mutableStateOf(item.warmupSetCount.toString()) }

  LaunchedEffect(item.localId, item.targetSetCount) {
    val expected = item.targetSetCount.toString()
    if (setsInput != expected) setsInput = expected
  }
  LaunchedEffect(item.localId, item.warmupSetCount) {
    val expected = item.warmupSetCount.toString()
    if (warmupsInput != expected) warmupsInput = expected
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    FlankedNumericStepper(
      value = setsInput,
      onValueChange = { raw ->
        setsInput = raw
        raw.toIntOrNull()?.takeIf { it >= 1 }?.let { parsed ->
          onEvent(TemplateBuilderUiEvent.ItemSetCountSet(item.localId, parsed))
        }
      },
      onDecrement = { onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(item.localId, -1)) },
      onIncrement = { onEvent(TemplateBuilderUiEvent.ItemSetCountChanged(item.localId, 1)) },
      label = "WORKING SETS",
      decrementLabel = "−1",
      incrementLabel = "+1",
      decrementEnabled = (setsInput.toIntOrNull() ?: item.targetSetCount) > 1,
      incrementEnabled = (setsInput.toIntOrNull() ?: item.targetSetCount) < 20,
      placeholder = item.targetSetCount.toString(),
      onDone = {
        val parsed = setsInput.toIntOrNull()
        if (parsed == null || parsed < 1) {
          setsInput = item.targetSetCount.toString()
        }
      },
      minusTestTag = "template_builder_sets_minus_${item.localId}",
      plusTestTag = "template_builder_sets_plus_${item.localId}",
      inputTestTag = "template_builder_sets_input_${item.localId}",
    )

    FlankedNumericStepper(
      value = warmupsInput,
      onValueChange = { raw ->
        warmupsInput = raw
        raw.toIntOrNull()?.let { parsed ->
          onEvent(TemplateBuilderUiEvent.ItemWarmupCountSet(item.localId, parsed))
        }
      },
      onDecrement = { onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, -1)) },
      onIncrement = { onEvent(TemplateBuilderUiEvent.ItemWarmupCountChanged(item.localId, 1)) },
      label = "WARMUP SETS",
      decrementLabel = "−1",
      incrementLabel = "+1",
      decrementEnabled = (warmupsInput.toIntOrNull() ?: item.warmupSetCount) > 0,
      incrementEnabled = (warmupsInput.toIntOrNull() ?: item.warmupSetCount) < 10,
      placeholder = item.warmupSetCount.toString(),
      onDone = {
        if (warmupsInput.toIntOrNull() == null) {
          warmupsInput = item.warmupSetCount.toString()
        }
      },
      minusTestTag = "template_builder_warmups_minus_${item.localId}",
      plusTestTag = "template_builder_warmups_plus_${item.localId}",
      inputTestTag = "template_builder_warmups_input_${item.localId}",
    )

    val (minLabel, maxLabel) = when (item.reactiveDimension) {
      ReactiveDimension.REPS -> "MIN REPS" to "MAX REPS"
      ReactiveDimension.DURATION -> "MIN (MM:SS)" to "MAX (MM:SS)"
      ReactiveDimension.DISTANCE -> "MIN DIST (M)" to "MAX DIST (M)"
      ReactiveDimension.CYCLES -> "MIN CYCLES" to "MAX CYCLES"
    }
    val isDuration = item.reactiveDimension == ReactiveDimension.DURATION
    val goalKeyboardType = if (isDuration) KeyboardType.Text else KeyboardType.Number
    val hasRangeError = item.reactiveRangeError != null

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      FlankedNumericStepper(
        value = item.reactiveGoalMinText,
        onValueChange = { onEvent(TemplateBuilderUiEvent.ItemReactiveMinChanged(item.localId, it)) },
        onDecrement = {
          onEvent(
            TemplateBuilderUiEvent.ItemReactiveMinChanged(
              item.localId,
              stepReactiveGoalText(item.reactiveGoalMinText, item.reactiveDimension, -1),
            ),
          )
        },
        onIncrement = {
          onEvent(
            TemplateBuilderUiEvent.ItemReactiveMinChanged(
              item.localId,
              stepReactiveGoalText(item.reactiveGoalMinText, item.reactiveDimension, 1),
            ),
          )
        },
        label = minLabel,
        decrementEnabled = canStepDownReactiveGoal(item.reactiveGoalMinText, item.reactiveDimension),
        keyboardType = goalKeyboardType,
        allowColonTime = isDuration,
        isError = hasRangeError,
        compact = true,
        minusTestTag = "template_builder_min_reps_minus_${item.localId}",
        plusTestTag = "template_builder_min_reps_plus_${item.localId}",
        inputTestTag = "template_builder_min_reps_${item.localId}",
        modifier = Modifier.weight(1f),
      )

      FlankedNumericStepper(
        value = item.reactiveGoalMaxText,
        onValueChange = { onEvent(TemplateBuilderUiEvent.ItemReactiveMaxChanged(item.localId, it)) },
        onDecrement = {
          onEvent(
            TemplateBuilderUiEvent.ItemReactiveMaxChanged(
              item.localId,
              stepReactiveGoalText(item.reactiveGoalMaxText, item.reactiveDimension, -1),
            ),
          )
        },
        onIncrement = {
          onEvent(
            TemplateBuilderUiEvent.ItemReactiveMaxChanged(
              item.localId,
              stepReactiveGoalText(item.reactiveGoalMaxText, item.reactiveDimension, 1),
            ),
          )
        },
        label = maxLabel,
        decrementEnabled = canStepDownReactiveGoal(item.reactiveGoalMaxText, item.reactiveDimension),
        keyboardType = goalKeyboardType,
        allowColonTime = isDuration,
        isError = hasRangeError,
        compact = true,
        minusTestTag = "template_builder_max_reps_minus_${item.localId}",
        plusTestTag = "template_builder_max_reps_plus_${item.localId}",
        inputTestTag = "template_builder_max_reps_${item.localId}",
        modifier = Modifier.weight(1f),
      )
    }

    item.reactiveRangeError?.let { err ->
      Text(
        text = err,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("template_builder_sheet_range_error_${item.localId}"),
      )
    }
  }
}

internal fun stepReactiveGoalText(
  currentText: String,
  reactive: ReactiveDimension,
  deltaSteps: Int,
): String = if (reactive == ReactiveDimension.DURATION) {
  val currentSec = NumpadValidator.parseDurationSeconds(currentText.trim())?.toInt() ?: 60
  val nextSec = (currentSec + deltaSteps * 5).coerceAtLeast(5)
  UnitFormatters.formatDuration(nextSec)
} else {
  val currentVal = currentText.trim().toIntOrNull() ?: 1
  (currentVal + deltaSteps).coerceAtLeast(1).toString()
}

private fun canStepDownReactiveGoal(
  currentText: String,
  reactive: ReactiveDimension,
): Boolean = if (reactive == ReactiveDimension.DURATION) {
  (NumpadValidator.parseDurationSeconds(currentText.trim()) ?: 0L) > 5L
} else {
  (currentText.trim().toIntOrNull() ?: 0) > 1
}
