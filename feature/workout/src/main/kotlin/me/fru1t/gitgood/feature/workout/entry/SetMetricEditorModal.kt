package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * View 7 — Obsidian Forge Inline Entry & Custom Achieved modal.
 * Exposes flanked Load & Reps (or L/R) steppers, centered bold rep presets, auto-`[F]` shortfall
 * indicator, and bottom actions (`Save Target` with implicit field-level pinning + `Hold to Log`
 * via [HoldFillButton]) or `Save` for already-completed sets.
 */
@Composable
fun SetMetricEditorModal(
  state: SetEntryOverlayState.MetricEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  var anchorText by remember(state.setId, state.initialAnchorText) { mutableStateOf(state.initialAnchorText) }
  var reactiveText by remember(state.setId, state.initialReactiveText) { mutableStateOf(state.initialReactiveText) }
  var leftText by remember(state.setId, state.initialReactiveLeftText) { mutableStateOf(state.initialReactiveLeftText) }
  var rightText by remember(state.setId, state.initialReactiveRightText) { mutableStateOf(state.initialReactiveRightText) }
  var touchedAnchor by remember(state.setId) { mutableStateOf(false) }
  var touchedReactive by remember(state.setId) { mutableStateOf(false) }
  val pinnedTexts = remember(state.setId, state.initialPinnedValues) {
    mutableStateMapOf<MetricDimension, String>().apply { putAll(state.initialPinnedValues) }
  }
  var localError by remember(state.setId, state.validationError) { mutableStateOf(state.validationError) }

  val isShortfall = !state.isCompleted && !state.isWarmup && !state.isDropSet &&
    state.plannedReactive != null && run {
    val entered = if (state.isUnilateralSplit) {
      val l = leftText.toIntOrNull()
      val r = rightText.toIntOrNull()
      if (l != null && r != null) minOf(l, r) else null
    } else {
      reactiveText.toIntOrNull()
    }
    entered != null && entered < state.plannedReactive
  }

  fun submitMetrics(forceCompletion: Boolean) {
    when (
      val parsed = SetEntryValidator.validateAndBuildMetricSave(
        state = state,
        anchorText = anchorText,
        reactiveText = reactiveText,
        leftText = leftText,
        rightText = rightText,
        pinnedTexts = pinnedTexts,
        forceCustomCompletion = forceCompletion,
      )
    ) {
      is SetEntryValidator.ParsedMetricSave.Valid -> {
        localError = null
        onEvent(parsed.event)
      }
      is SetEntryValidator.ParsedMetricSave.Invalid -> localError = parsed.error
    }
  }

  fun submitSaveTarget() {
    when (
      val parsed = SetEntryValidator.validateAndBuildPlannedTarget(
        state = state,
        anchorText = anchorText,
        reactiveText = reactiveText,
        leftText = leftText,
        rightText = rightText,
        pinnedTexts = pinnedTexts,
        touchedAnchor = touchedAnchor,
        touchedReactive = touchedReactive,
      )
    ) {
      is SetEntryValidator.ParsedPlannedTarget.Valid -> {
        localError = null
        onEvent(parsed.event)
      }
      is SetEntryValidator.ParsedPlannedTarget.Invalid -> localError = parsed.error
    }
  }

  fun stepAnchor(delta: Double) {
    touchedAnchor = true
    localError = null
    val base = anchorText.trim().toDoubleOrNull() ?: 0.0
    val next = if (state.allowNegativeAnchor) base + delta else (base + delta).coerceAtLeast(0.0)
    anchorText = NumpadValidator.formatNumber(next)
  }

  fun stepIntText(current: String, delta: Int): String =
    ((current.trim().toIntOrNull() ?: 0) + delta).coerceAtLeast(0).toString()

  ModalScrimScaffold(
    onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
    dismissLabel = "✕",
    modifier = modifier.testTag("entry_metric_editor"),
    header = {
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = state.exerciseName,
          style = typography.titleMd.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
          color = colors.inkPrimary,
          modifier = Modifier.testTag("entry_metric_exercise_name"),
        )
        Text(
          text = "Set ${state.setNumber}" + if (state.isCompleted) " · Completed" else "",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.SemiBold),
          color = colors.inkSecondary,
          modifier = Modifier.testTag("entry_metric_set_number"),
        )
      }
    },
    footer = {
      SetMetricEditorFooter(
        isCompleted = state.isCompleted,
        isShortfall = isShortfall,
        onSaveTarget = ::submitSaveTarget,
        onHoldToLog = { submitMetrics(forceCompletion = true) },
        onSaveCompleted = { submitMetrics(forceCompletion = false) },
        onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
      )
    },
  ) {
    MetricLoadStepperCard(
      state = state,
      anchorText = anchorText,
      onStep = ::stepAnchor,
      onAnchorTextChange = { updated ->
        touchedAnchor = true
        localError = null
        anchorText = updated
      },
      onToggleAnchorSign = {
        touchedAnchor = true
        localError = null
        anchorText = NumpadValidator.toggleSign(
          current = anchorText,
          mode = NumpadMode.ANCHOR_DECIMAL,
          allowNegativeLoad = state.allowNegativeAnchor,
        )
      },
    )

    MetricReactiveStepperCard(
      state = state,
      reactiveText = reactiveText,
      leftText = leftText,
      rightText = rightText,
      isShortfall = isShortfall,
      onStepSingle = { delta ->
        touchedReactive = true
        localError = null
        reactiveText = stepIntText(reactiveText, delta)
      },
      onSelectPreset = { preset ->
        touchedReactive = true
        localError = null
        reactiveText = preset.toString()
      },
      onReactiveTextChange = { updated ->
        touchedReactive = true
        localError = null
        reactiveText = updated
      },
      onStepLeft = { delta ->
        touchedReactive = true
        localError = null
        leftText = stepIntText(leftText, delta)
      },
      onStepRight = { delta ->
        touchedReactive = true
        localError = null
        rightText = stepIntText(rightText, delta)
      },
      onLeftTextChange = { updated ->
        touchedReactive = true
        localError = null
        leftText = updated
      },
      onRightTextChange = { updated ->
        touchedReactive = true
        localError = null
        rightText = updated
      },
    )

    if (localError != null) {
      Text(
        text = localError!!,
        style = typography.labelSm,
        color = colors.destructive,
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
  }
}
