package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * View 7 — Obsidian Forge Inline Entry & Custom Achieved modal.
 */
@Composable
fun SetMetricEditorModal(
  state: SetEntryOverlayState.MetricEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val currentState by rememberUpdatedState(state)

  var anchorText by remember(state.setId, state.initialAnchorText) { mutableStateOf(state.initialAnchorText) }
  var reactiveText by remember(state.setId, state.initialReactiveText) { mutableStateOf(state.initialReactiveText) }
  var leftText by remember(state.setId, state.initialReactiveLeftText) { mutableStateOf(state.initialReactiveLeftText) }
  var rightText by remember(state.setId, state.initialReactiveRightText) { mutableStateOf(state.initialReactiveRightText) }
  var paceUnit by remember(state.setId, state.defaultPaceUnit) { mutableStateOf(state.defaultPaceUnit) }
  var selectedZone by remember(state.setId, state.targetZone) { mutableStateOf(state.targetZone) }
  var isAnchorManual by remember(state.setId, state.isAnchorPinned) { mutableStateOf(state.isAnchorPinned) }
  var isReactiveManual by remember(state.setId, state.isReactivePinned) { mutableStateOf(state.isReactivePinned) }
  var editedAnchor by remember(state.setId) { mutableStateOf(false) }
  var editedReactive by remember(state.setId) { mutableStateOf(false) }
  var unpinAnchor by remember(state.setId) { mutableStateOf(false) }
  var unpinReactive by remember(state.setId) { mutableStateOf(false) }
  var previewRequestId by remember(state.setId) { mutableIntStateOf(0) }
  var previewBaseReactive by remember(state.setId, state.plannedReactive) { mutableStateOf(state.plannedReactive) }
  val pinnedTexts = remember(state.setId, state.initialPinnedValues) {
    mutableStateMapOf<MetricDimension, String>().apply { putAll(state.initialPinnedValues) }
  }
  var localError by remember(state.setId, state.validationError) { mutableStateOf(state.validationError) }
  var validationErrorCount by remember(state.setId) { mutableIntStateOf(0) }
  var isLrChained by remember(state.setId, state.isUnilateralSplit) {
    mutableStateOf(state.initialReactiveLeftText == state.initialReactiveRightText)
  }
  val isTier0Uncalibrated = state.predictionTier == 0 && state.plannedAnchor == null

  LaunchedEffect(state.effortPreview) {
    val preview = state.effortPreview ?: return@LaunchedEffect
    if (preview.requestId != previewRequestId) return@LaunchedEffect
    if (!isAnchorManual && preview.anchor != null) {
      anchorText = formatAnchorValueForInput(preview.anchor, currentState.anchorDimension, paceUnit)
    }
    if (!isReactiveManual) {
      preview.reactive?.let { r ->
        reactiveText = formatReactiveValueForInput(r, currentState.reactiveDimension)
        previewBaseReactive = r
      }
      if (currentState.isUnilateralSplit) {
        (preview.leftReactive ?: preview.reactive)?.let { leftText = formatReactiveValueForInput(it, currentState.reactiveDimension) }
        (preview.rightReactive ?: preview.reactive)?.let { rightText = formatReactiveValueForInput(it, currentState.reactiveDimension) }
      }
    }
  }

  val effectivePlannedReactive = previewBaseReactive ?: state.plannedReactive
  val isShortfall = computeMetricShortfall(state, effectivePlannedReactive, reactiveText, leftText, rightText)

  fun submitMetrics(forceCompletion: Boolean) {
    when (
      val parsed = SetEntryValidator.validateAndBuildMetricSave(
        currentState, anchorText, reactiveText, leftText, rightText, pinnedTexts,
        paceUnit = paceUnit, targetZone = selectedZone, forceCustomCompletion = forceCompletion,
      )
    ) {
      is SetEntryValidator.ParsedMetricSave.Valid -> { localError = null; onEvent(parsed.event) }
      is SetEntryValidator.ParsedMetricSave.Invalid -> { localError = parsed.error; validationErrorCount++ }
    }
  }

  fun submitSaveTarget() {
    when (
      val parsed = SetEntryValidator.validateAndBuildPlannedTarget(
        currentState, anchorText, reactiveText, leftText, rightText, pinnedTexts,
        pinAnchor = editedAnchor, pinReactive = editedReactive,
        unpinAnchor = unpinAnchor && !isAnchorManual, unpinReactive = unpinReactive && !isReactiveManual,
        paceUnit = paceUnit,
      )
    ) {
      is SetEntryValidator.ParsedPlannedTarget.Valid -> { localError = null; onEvent(parsed.event) }
      is SetEntryValidator.ParsedPlannedTarget.Invalid -> { localError = parsed.error; validationErrorCount++ }
    }
  }

  fun dispatchEffortPreview(nextAnchorText: String, anchorManual: Boolean, reactiveManual: Boolean) {
    val req = buildEffortPreviewRequestEvent(
      currentState, previewRequestId + 1, nextAnchorText, reactiveText, leftText, rightText,
      paceUnit, anchorManual, reactiveManual,
    ) ?: return
    previewRequestId = req.requestId
    onEvent(req)
  }

  fun onAnchorEdited(nextText: String) {
    anchorText = nextText; isAnchorManual = true; editedAnchor = true; unpinAnchor = false; localError = null
    if (currentState.isEffortLocked && !isReactiveManual) {
      dispatchEffortPreview(nextText, anchorManual = true, reactiveManual = false)
    }
  }

  fun stepAnchor(delta: Double) = onAnchorEdited(
    NumpadValidator.step(anchorText, delta, SetEntryValidator.anchorNumpadMode(currentState.anchorDimension), currentState.allowNegativeAnchor),
  )

  fun stepReactiveText(current: String, delta: Int): String =
    NumpadValidator.step(current, delta.toDouble(), SetEntryValidator.reactiveNumpadMode(currentState.reactiveDimension), false)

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
        isShortfall = isShortfall,
        validationErrorCount = validationErrorCount,
        onSaveTarget = { submitSaveTarget() },
        onHoldToLog = { submitMetrics(forceCompletion = true) },
        onSaveCompleted = { submitMetrics(forceCompletion = false) },
        onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
      )
    },
  ) {
    MetricLoadStepperCard(
      state = state,
      anchorText = anchorText,
      paceUnit = paceUnit,
      onPaceUnitChanged = { newUnit ->
        if (newUnit != paceUnit) {
          val valid = NumpadValidator.validate(anchorText, NumpadMode.PACE_MM_SS, paceUnit = paceUnit)
          if (valid is NumpadValidationResult.Valid && valid.value > 0.0) {
            anchorText = NumpadValidator.paceInputFromSpeedMps(valid.value, newUnit)
          }
          paceUnit = newUnit
        }
      },
      onStep = { stepAnchor(it) },
      onAnchorTextChange = ::onAnchorEdited,
      onToggleAnchorSign = {
        onAnchorEdited(NumpadValidator.toggleSign(anchorText, NumpadMode.ANCHOR_DECIMAL, currentState.allowNegativeAnchor))
      },
      isAnchorManual = isAnchorManual,
      onResetAnchorToEffort = {
        isAnchorManual = false
        editedAnchor = false
        unpinAnchor = true
        localError = null
        if (isTier0Uncalibrated || currentState.isWarmup) {
          anchorText = currentState.initialAnchorText
        } else {
          dispatchEffortPreview(anchorText, anchorManual = false, reactiveManual = isReactiveManual)
        }
      },
    )

    MetricReactiveStepperCard(
      state = state,
      reactiveText = reactiveText,
      leftText = leftText,
      rightText = rightText,
      isLrChained = isLrChained,
      isShortfall = isShortfall,
      onStepSingle = { isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null; reactiveText = stepReactiveText(reactiveText, it) },
      onSelectPreset = { isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null; reactiveText = formatReactiveValueForInput(it, currentState.reactiveDimension) },
      onReactiveTextChange = { isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null; reactiveText = it },
      onStepLeft = { delta ->
        isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null
        val next = stepReactiveText(leftText, delta)
        leftText = next
        if (isLrChained) rightText = next
      },
      onStepRight = { delta ->
        isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null
        val next = stepReactiveText(rightText, delta)
        rightText = next
        if (isLrChained) leftText = next
      },
      onLeftTextChange = { next ->
        isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null
        leftText = next
        if (isLrChained) rightText = next
      },
      onRightTextChange = { next ->
        isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null
        rightText = next
        if (isLrChained) leftText = next
      },
      onToggleLrChain = {
        localError = null
        if (isLrChained) {
          isLrChained = false
        } else {
          isLrChained = true
          resolveChainSyncFormatted(leftText, rightText, state.reactiveDimension)?.let { formatted ->
            if (leftText != formatted || rightText != formatted) {
              isReactiveManual = true; editedReactive = true; unpinReactive = false
              leftText = formatted; rightText = formatted
            }
          }
        }
      },
      onToggleLrSplit = { onEvent(SetEntryUiEvent.ToggleLrSplit(state.setId)) },
      isReactiveManual = isReactiveManual,
      onResetReactiveToEffort = {
        isReactiveManual = false
        editedReactive = false
        unpinReactive = true
        localError = null
        if (isTier0Uncalibrated || currentState.isWarmup) {
          reactiveText = currentState.initialReactiveText
          leftText = currentState.initialReactiveLeftText
          rightText = currentState.initialReactiveRightText
        } else {
          dispatchEffortPreview(anchorText, anchorManual = isAnchorManual, reactiveManual = false)
        }
      },
    )

    if (state.showTargetZoneSelector) {
      CardioTargetZoneRow(
        selectedZone = selectedZone,
        onSelectZone = { nextZone ->
          selectedZone = nextZone
          onEvent(SetEntryUiEvent.UpdateTargetZone(state.setId, nextZone))
        },
      )
    }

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
            modifier = Modifier.fillMaxWidth().testTag("entry_field_pinned_${dim.key}"),
          )
        }
      }
    }
  }
}
