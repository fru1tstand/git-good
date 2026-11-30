package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.SweatyThumbNumpad

/**
 * View 7 — Custom Achieved Entry & Inline Metric Editor modal backed by [SweatyThumbNumpad]
 * and equipment `± incrementStep` steppers. Accepts `0` and `> 30` (`100+`) integer reps,
 * allows negative load ONLY when `isBodyweightRelative == true`, and exposes paired `L / R`
 * inputs when `isUnilateralSplit == true`.
 */
@Composable
fun SetMetricEditorModal(
  state: SetEntryOverlayState.MetricEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  var activeField by remember(state.setId, state.initialField) {
    mutableStateOf(state.initialField)
  }
  var anchorText by remember(state.setId, state.initialAnchorText) {
    mutableStateOf(state.initialAnchorText)
  }
  var reactiveText by remember(state.setId, state.initialReactiveText) {
    mutableStateOf(state.initialReactiveText)
  }
  var leftText by remember(state.setId, state.initialReactiveLeftText) {
    mutableStateOf(state.initialReactiveLeftText)
  }
  var rightText by remember(state.setId, state.initialReactiveRightText) {
    mutableStateOf(state.initialReactiveRightText)
  }
  val pinnedTexts = remember(state.setId, state.initialPinnedValues) {
    mutableStateMapOf<me.fru1t.gitgood.core.model.MetricDimension, String>().apply {
      putAll(state.initialPinnedValues)
    }
  }
  var localError by remember(state.setId, state.validationError) {
    mutableStateOf(state.validationError)
  }

  fun submitSave() {
    when (
      val parsed = SetEntryUiMapper.validateAndBuildMetricSave(
        state = state,
        anchorText = anchorText,
        reactiveText = reactiveText,
        leftText = leftText,
        rightText = rightText,
        pinnedTexts = pinnedTexts,
      )
    ) {
      is SetEntryUiMapper.ParsedMetricSave.Valid -> {
        localError = null
        onEvent(parsed.event)
      }
      is SetEntryUiMapper.ParsedMetricSave.Invalid -> {
        localError = parsed.error
      }
    }
  }

  fun onBackdropOrClose() {
    if (state.isCustomAchievedCompletion) {
      onEvent(SetEntryUiEvent.Dismiss)
    } else {
      when (
        val parsed = SetEntryUiMapper.validateAndBuildMetricSave(
          state = state,
          anchorText = anchorText,
          reactiveText = reactiveText,
          leftText = leftText,
          rightText = rightText,
          pinnedTexts = pinnedTexts,
        )
      ) {
        is SetEntryUiMapper.ParsedMetricSave.Valid -> onEvent(parsed.event)
        is SetEntryUiMapper.ParsedMetricSave.Invalid -> onEvent(SetEntryUiEvent.Dismiss)
      }
    }
  }

  val title = if (state.isCustomAchievedCompletion) {
    "Log Actual Set — ${state.exerciseName}"
  } else {
    "Edit Metrics — ${state.exerciseName}"
  }

  ModalScrimScaffold(
    title = title,
    onDismiss = ::onBackdropOrClose,
    dismissLabel = if (state.isCustomAchievedCompletion) "Close" else "Done",
    modifier = modifier.testTag("entry_metric_editor"),
    footer = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        TextButton(
          onClick = { onEvent(SetEntryUiEvent.Dismiss) },
          modifier = Modifier.weight(1f).testTag("entry_metric_cancel"),
        ) { Text("Cancel") }
        Button(
          onClick = ::submitSave,
          modifier = Modifier.weight(1f).testTag("entry_metric_save"),
        ) {
          Text(if (state.isCustomAchievedCompletion) "Complete Set" else "Save")
        }
      }
    },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      FieldSelectorButton(
        label = "${state.anchorDimension.name} (${state.anchorUnitLabel}): ${anchorText.ifEmpty { "—" }}",
        selected = activeField == MetricTargetField.ANCHOR,
        onClick = { activeField = MetricTargetField.ANCHOR },
        modifier = Modifier.weight(1f).testTag("entry_field_anchor"),
      )
      if (state.isUnilateralSplit) {
        FieldSelectorButton(
          label = "L: ${leftText.ifEmpty { "—" }}",
          selected = activeField == MetricTargetField.LEFT_REACTIVE,
          onClick = { activeField = MetricTargetField.LEFT_REACTIVE },
          modifier = Modifier.weight(1f).testTag("entry_field_left"),
        )
        FieldSelectorButton(
          label = "R: ${rightText.ifEmpty { "—" }}",
          selected = activeField == MetricTargetField.RIGHT_REACTIVE,
          onClick = { activeField = MetricTargetField.RIGHT_REACTIVE },
          modifier = Modifier.weight(1f).testTag("entry_field_right"),
        )
      } else {
        FieldSelectorButton(
          label = "${state.reactiveUnitLabel}: ${reactiveText.ifEmpty { "—" }}",
          selected = activeField == MetricTargetField.REACTIVE,
          onClick = { activeField = MetricTargetField.REACTIVE },
          modifier = Modifier.weight(1f).testTag("entry_field_reactive"),
        )
      }
    }

    if (localError != null) {
      Text(
        text = localError!!,
        modifier = Modifier.testTag("entry_metric_error"),
      )
    }

    if (state.pinnedDimensions.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.pinnedDimensions.forEach { dim ->
          OutlinedTextField(
            value = pinnedTexts[dim].orEmpty(),
            onValueChange = { pinnedTexts[dim] = it },
            label = { Text(SetEntryUiMapper.pinnedDimensionLabel(dim)) },
            singleLine = true,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("entry_field_pinned_${dim.key}"),
          )
        }
      }
    }

    key(activeField) {
      val mode = if (activeField == MetricTargetField.ANCHOR) {
        NumpadMode.ANCHOR_DECIMAL
      } else {
        NumpadMode.REACTIVE_INTEGER
      }
      val initialText = when (activeField) {
        MetricTargetField.ANCHOR -> anchorText
        MetricTargetField.REACTIVE -> reactiveText
        MetricTargetField.LEFT_REACTIVE -> leftText
        MetricTargetField.RIGHT_REACTIVE -> rightText
      }
      val step = if (activeField == MetricTargetField.ANCHOR) state.incrementStep else 1.0
      val allowNegative = activeField == MetricTargetField.ANCHOR && state.allowNegativeAnchor
      val unitLabel = if (activeField == MetricTargetField.ANCHOR) {
        state.anchorUnitLabel
      } else {
        state.reactiveUnitLabel
      }

      SweatyThumbNumpad(
        mode = mode,
        initialText = initialText,
        incrementStep = step,
        allowNegativeLoad = allowNegative,
        unitLabel = unitLabel,
        confirmLabel = if (state.isCustomAchievedCompletion) "Complete" else "Save",
        onValueTextChanged = { updated ->
          localError = null
          when (activeField) {
            MetricTargetField.ANCHOR -> anchorText = updated
            MetricTargetField.REACTIVE -> reactiveText = updated
            MetricTargetField.LEFT_REACTIVE -> leftText = updated
            MetricTargetField.RIGHT_REACTIVE -> rightText = updated
          }
        },
        onConfirm = { submitSave() },
        modifier = Modifier.testTag("entry_metric_numpad"),
      )
    }
  }
}

@Composable
private fun FieldSelectorButton(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  if (selected) {
    Button(onClick = onClick, modifier = modifier) { Text(text = label) }
  } else {
    OutlinedButton(onClick = onClick, modifier = modifier) { Text(text = label) }
  }
}
