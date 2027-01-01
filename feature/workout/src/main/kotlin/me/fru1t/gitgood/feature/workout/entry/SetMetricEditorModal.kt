package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** View 7 — Obsidian Forge Inline Entry & Custom Achieved modal. */
@Composable
fun SetMetricEditorModal(
  state: SetEntryOverlayState.MetricEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  onGoToSessionEffort: () -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val form = rememberSetMetricEditorFormState(state = state, onEvent = onEvent)

  ModalScrimScaffold(
    onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
    dismissBehavior = ScrimDismissBehavior.CANCEL,
    dismissAsCloseIcon = true,
    dismissLabel = "Cancel",
    modifier = modifier.testTag("entry_metric_editor"),
    header = { SetMetricEditorHeader(state) },
    footer = {
      SetMetricEditorFooter(
        isCompleted = state.isCompleted,
        isShortfall = form.isShortfall,
        isEffortLocked = state.isEffortLocked,
        validationErrorCount = form.validationErrorCount,
        onSaveTarget = { form.submitSaveTarget() },
        onHoldToLog = { form.submitMetrics(forceCompletion = true) },
        onSaveCompleted = { form.submitMetrics(forceCompletion = false) },
        onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
        onGoToSessionEffort = onGoToSessionEffort,
      )
    },
  ) {
    MetricLoadStepperCard(
      state = state,
      anchorText = form.anchorText,
      speedUnit = form.speedUnit,
      onSpeedUnitChanged = form::onSpeedUnitChanged,
      onStep = form::stepAnchor,
      onAnchorTextChange = form::onAnchorEdited,
      onToggleAnchorSign = {
        form.onAnchorEdited(
          NumpadValidator.toggleSign(form.anchorText, NumpadMode.ANCHOR_DECIMAL, state.allowNegativeAnchor),
        )
      },
      isAnchorManual = form.isAnchorManual,
      onSelectAnchorEffort = form::onSelectAnchorEffort,
      onSelectAnchorManual = form::onSelectAnchorManual,
    )

    MetricReactiveStepperCard(
      state = state,
      reactiveText = form.reactiveText,
      leftText = form.leftText,
      rightText = form.rightText,
      reactiveMinText = form.reactiveMinText,
      reactiveMaxText = form.reactiveMaxText,
      isLrChained = form.isLrChained,
      effortPreviewLine = form.effortPreviewLine,
      onStepSingle = { form.onDiscreteReactiveEdited(nextReactive = form.stepReactiveText(form.reactiveText, it)) },
      onSelectPreset = {
        form.onDiscreteReactiveEdited(nextReactive = formatReactiveValueForInput(it, state.reactiveDimension))
      },
      onReactiveTextChange = { form.onDiscreteReactiveEdited(nextReactive = it) },
      onStepLeft = { delta ->
        val next = form.stepReactiveText(form.leftText, delta)
        form.onDiscreteReactiveEdited(nextLeft = next, nextRight = if (form.isLrChained) next else form.rightText)
      },
      onStepRight = { delta ->
        val next = form.stepReactiveText(form.rightText, delta)
        form.onDiscreteReactiveEdited(nextLeft = if (form.isLrChained) next else form.leftText, nextRight = next)
      },
      onLeftTextChange = { next ->
        form.onDiscreteReactiveEdited(nextLeft = next, nextRight = if (form.isLrChained) next else form.rightText)
      },
      onRightTextChange = { next ->
        form.onDiscreteReactiveEdited(nextLeft = if (form.isLrChained) next else form.leftText, nextRight = next)
      },
      onReactiveMinChange = { next ->
        form.reactiveMinText = next; form.localError = null
        form.dispatchEffortPreview(reactiveManual = false, nextMinText = next)
      },
      onReactiveMaxChange = { next ->
        form.reactiveMaxText = next; form.localError = null
        form.dispatchEffortPreview(reactiveManual = false, nextMaxText = next)
      },
      onToggleLrChain = form::onToggleLrChain,
      onToggleLrSplit = { onEvent(SetEntryUiEvent.ToggleLrSplit(state.setId)) },
      isReactiveManual = form.isReactiveManual,
      onSelectReactiveEffort = form::onSelectReactiveEffort,
      onSelectReactiveManual = form::onSelectReactiveManual,
    )

    if (state.showTargetZoneSelector) {
      CardioTargetZoneRow(
        selectedZone = form.selectedZone,
        onSelectZone = { nextZone ->
          form.selectedZone = nextZone
          onEvent(SetEntryUiEvent.UpdateTargetZone(state.setId, nextZone))
        },
      )
    }

    form.localError?.let { errorMsg ->
      Text(
        text = errorMsg,
        style = typography.labelSm,
        color = colors.destructive,
        modifier = Modifier.testTag("entry_metric_error"),
      )
    }

    if (state.pinnedDimensions.isNotEmpty()) {
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.pinnedDimensions.forEach { dim ->
          OutlinedTextField(
            value = form.pinnedTexts[dim].orEmpty(),
            onValueChange = { form.pinnedTexts[dim] = it },
            label = { Text(SetEntryUiMapper.pinnedDimensionLabel(dim)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("entry_field_pinned_${dim.key}"),
          )
        }
      }
    }
  }
}
