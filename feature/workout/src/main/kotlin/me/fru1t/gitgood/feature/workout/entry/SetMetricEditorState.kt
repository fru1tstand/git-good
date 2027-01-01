package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator

@Stable
internal class SetMetricEditorFormState(
  state: SetEntryOverlayState.MetricEditor,
  private val onEvent: (SetEntryUiEvent) -> Unit,
) {
  var currentState by mutableStateOf(state)
  var anchorText by mutableStateOf(state.initialAnchorText)
  var reactiveText by mutableStateOf(state.initialReactiveText)
  var leftText by mutableStateOf(state.initialReactiveLeftText)
  var rightText by mutableStateOf(state.initialReactiveRightText)
  var reactiveMinText by mutableStateOf(state.initialReactiveMinText)
  var reactiveMaxText by mutableStateOf(state.initialReactiveMaxText)
  var speedUnit by mutableStateOf(state.defaultSpeedUnit)
  var selectedZone by mutableStateOf<CardioZone?>(state.targetZone)
  var isAnchorManual by mutableStateOf(state.isAnchorPinned)
  var isReactiveManual by mutableStateOf(state.isReactivePinned)
  var editedAnchor by mutableStateOf(false)
  var editedReactive by mutableStateOf(false)
  var unpinAnchor by mutableStateOf(false)
  var unpinReactive by mutableStateOf(false)
  var previewRequestId by mutableIntStateOf(0)
  var previewAnchorValue by mutableStateOf(state.plannedAnchor)
  var previewBaseReactive by mutableStateOf(state.plannedReactive)
  val pinnedTexts = mutableStateMapOf<MetricDimension, String>().apply { putAll(state.initialPinnedValues) }
  var localError by mutableStateOf(state.validationError)
  var validationErrorCount by mutableIntStateOf(0)
  var isLrChained by mutableStateOf(state.initialReactiveLeftText == state.initialReactiveRightText)

  val isTier0Uncalibrated: Boolean get() = currentState.predictionTier == 0 && currentState.plannedAnchor == null
  val effectivePlannedReactive: Int? get() = previewBaseReactive ?: currentState.plannedReactive
  val isShortfall: Boolean
    get() = computeMetricShortfall(currentState, effectivePlannedReactive, reactiveText, leftText, rightText)

  val effortPreviewLine: String?
    get() = if (!currentState.isCompleted && !currentState.isWarmup && !currentState.isEffortLocked && !isReactiveManual) {
      formatPreLockEffortPreviewLine(
        currentState, isAnchorManual, anchorText, previewAnchorValue, effectivePlannedReactive, speedUnit,
      )
    } else {
      null
    }

  fun applyEffortPreview(preview: MetricEffortPreviewUi) {
    if (preview.requestId != previewRequestId) return
    if (!isAnchorManual && preview.anchor != null) {
      previewAnchorValue = preview.anchor
      anchorText = formatAnchorValueForInput(preview.anchor, currentState.anchorDimension, speedUnit)
    }
    if (!isReactiveManual) {
      preview.reactive?.let { r ->
        reactiveText = formatReactiveValueForInput(r, currentState.reactiveDimension)
        previewBaseReactive = r
      }
      if (currentState.isUnilateralSplit) {
        (preview.leftReactive ?: preview.reactive)?.let {
          leftText = formatReactiveValueForInput(it, currentState.reactiveDimension)
        }
        (preview.rightReactive ?: preview.reactive)?.let {
          rightText = formatReactiveValueForInput(it, currentState.reactiveDimension)
        }
      }
    }
  }

  fun dispatchEffortPreview(
    nextAnchorText: String = anchorText,
    anchorManual: Boolean = isAnchorManual,
    reactiveManual: Boolean = isReactiveManual,
    nextReactiveText: String = reactiveText,
    nextLeftText: String = leftText,
    nextRightText: String = rightText,
    nextMinText: String = reactiveMinText,
    nextMaxText: String = reactiveMaxText,
  ) {
    val req = buildEffortPreviewRequestEvent(
      currentState, previewRequestId + 1, nextAnchorText, nextReactiveText, nextLeftText, nextRightText,
      speedUnit, anchorManual, reactiveManual, nextMinText, nextMaxText,
    ) ?: return
    previewRequestId = req.requestId
    onEvent(req)
  }

  fun onAnchorEdited(nextText: String) {
    anchorText = nextText; isAnchorManual = true; editedAnchor = true; unpinAnchor = false; localError = null
    if (!isReactiveManual) dispatchEffortPreview(nextAnchorText = nextText, anchorManual = true, reactiveManual = false)
  }

  fun stepAnchor(delta: Double) {
    val mode = SetEntryValidator.anchorNumpadMode(currentState.anchorDimension, speedUnit)
    var next = NumpadValidator.step(anchorText, delta, mode, currentState.allowNegativeAnchor)
    if (currentState.anchorDimension == AnchorDimension.SPEED && !speedUnit.isInversePace) {
      val parsed = next.toDoubleOrNull() ?: 0.0
      val rounded = (parsed.coerceAtLeast(0.1) * 10.0).roundToInt() / 10.0
      next = NumpadValidator.formatNumber(rounded)
    }
    onAnchorEdited(next)
  }

  fun stepReactiveText(current: String, delta: Int): String =
    NumpadValidator.step(current, delta.toDouble(), SetEntryValidator.reactiveNumpadMode(currentState.reactiveDimension), false)

  fun onDiscreteReactiveEdited(
    nextReactive: String = reactiveText,
    nextLeft: String = leftText,
    nextRight: String = rightText,
  ) {
    reactiveText = nextReactive; leftText = nextLeft; rightText = nextRight
    isReactiveManual = true; editedReactive = true; unpinReactive = false; localError = null
    if (!currentState.isEffortLocked && !isAnchorManual) {
      dispatchEffortPreview(
        anchorManual = false, reactiveManual = true,
        nextReactiveText = nextReactive, nextLeftText = nextLeft, nextRightText = nextRight,
      )
    }
  }

  fun onSpeedUnitChanged(newUnit: SpeedDisplayUnit) {
    if (newUnit == speedUnit) return
    val valid = NumpadValidator.validateSpeed(anchorText, speedUnit)
    if (valid is NumpadValidationResult.Valid && valid.value > 0.0) {
      anchorText = NumpadValidator.speedInputFromMps(valid.value, newUnit)
    }
    speedUnit = newUnit
  }

  fun onSelectAnchorEffort() {
    if (!isAnchorManual) return
    isAnchorManual = false; editedAnchor = false; unpinAnchor = true; localError = null
    if (isTier0Uncalibrated || currentState.isWarmup) {
      anchorText = currentState.initialAnchorText; previewAnchorValue = currentState.plannedAnchor
    } else {
      dispatchEffortPreview(anchorManual = false, reactiveManual = isReactiveManual)
    }
  }

  fun onSelectAnchorManual() {
    if (!isAnchorManual) { isAnchorManual = true; editedAnchor = true; unpinAnchor = false; localError = null }
  }

  fun onSelectReactiveEffort() {
    if (!isReactiveManual) return
    isReactiveManual = false; editedReactive = false; unpinReactive = true; localError = null
    if (isTier0Uncalibrated || currentState.isWarmup) {
      reactiveText = currentState.initialReactiveText
      leftText = currentState.initialReactiveLeftText; rightText = currentState.initialReactiveRightText
    } else {
      dispatchEffortPreview(anchorManual = isAnchorManual, reactiveManual = false)
    }
  }

  fun onSelectReactiveManual() {
    if (isReactiveManual) return
    val seeded = if (!currentState.isEffortLocked) {
      val mid = ((currentState.targetReactiveMin ?: 8) + (currentState.targetReactiveMax ?: 12)) / 2
      formatReactiveValueForInput(effectivePlannedReactive ?: mid, currentState.reactiveDimension)
    } else {
      reactiveText
    }
    val nextLeft = if (!currentState.isEffortLocked && currentState.isUnilateralSplit) seeded else leftText
    val nextRight = if (!currentState.isEffortLocked && currentState.isUnilateralSplit) seeded else rightText
    onDiscreteReactiveEdited(nextReactive = seeded, nextLeft = nextLeft, nextRight = nextRight)
  }

  fun onToggleLrChain() {
    localError = null
    if (isLrChained) {
      isLrChained = false
    } else {
      isLrChained = true
      resolveChainSyncFormatted(leftText, rightText, currentState.reactiveDimension)?.let { formatted ->
        if (leftText != formatted || rightText != formatted) {
          onDiscreteReactiveEdited(nextLeft = formatted, nextRight = formatted)
        }
      }
    }
  }

  fun submitMetrics(forceCompletion: Boolean) {
    when (
      val parsed = SetEntryValidator.validateAndBuildMetricSave(
        currentState, anchorText, reactiveText, leftText, rightText, pinnedTexts,
        speedUnit = speedUnit, targetZone = selectedZone, forceCustomCompletion = forceCompletion,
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
        speedUnit = speedUnit, isReactiveManual = isReactiveManual,
        reactiveMinText = reactiveMinText, reactiveMaxText = reactiveMaxText,
      )
    ) {
      is SetEntryValidator.ParsedPlannedTarget.Valid -> { localError = null; onEvent(parsed.event) }
      is SetEntryValidator.ParsedPlannedTarget.Invalid -> { localError = parsed.error; validationErrorCount++ }
    }
  }
}

@Composable
internal fun rememberSetMetricEditorFormState(
  state: SetEntryOverlayState.MetricEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
): SetMetricEditorFormState {
  val currentOnEvent by rememberUpdatedState(onEvent)
  val form = remember(
    state.setId,
    state.defaultSpeedUnit,
    state.initialAnchorText,
    state.initialReactiveText,
    state.initialReactiveLeftText,
    state.initialReactiveRightText,
    state.initialReactiveMinText,
    state.initialReactiveMaxText,
    state.isAnchorPinned,
    state.isReactivePinned,
    state.isUnilateralSplit,
  ) {
    SetMetricEditorFormState(state) { currentOnEvent(it) }
  }
  form.currentState = state
  LaunchedEffect(state.validationError) { form.localError = state.validationError }
  LaunchedEffect(state.effortPreview) { state.effortPreview?.let(form::applyEffortPreview) }
  return form
}

internal fun computeLiveEffectiveLoadLabel(
  state: SetEntryOverlayState.MetricEditor,
  anchorText: String,
): String? {
  if (!state.isBodyweightRelative || state.bwEffKg == null || state.anchorDimension != AnchorDimension.WEIGHT) {
    return null
  }
  val raw = if (anchorText.isBlank()) {
    0.0
  } else {
    parseAnchorInputValue(anchorText, state.anchorDimension, state.allowNegativeAnchor, state.defaultSpeedUnit)
  } ?: return null
  val effKg = me.fru1t.gitgood.core.model.EffectiveLoad.computeTotal(
    rawInputSi = me.fru1t.gitgood.core.model.SiConversions.inputToSi(raw, state.stationSnapshot.inputUnit),
    pulleyRatio = state.stationSnapshot.pulleyRatio,
    implementCount = state.stationSnapshot.implementCount,
    baseWeightSi = state.stationSnapshot.baseWeightSi,
    bodyweightFraction = state.bodyweightFraction,
    bwEffKg = state.bwEffKg,
  )
  return "(${me.fru1t.gitgood.core.ui.UnitFormatters.formatWeight(effKg, state.unitSystem)})"
}
