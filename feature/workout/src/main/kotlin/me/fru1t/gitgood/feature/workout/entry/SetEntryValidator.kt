package me.fru1t.gitgood.feature.workout.entry

import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.PaceUnit

/** Pure input parsing and validation for View 7 Metric Editor saves and implicit pinning. */
internal object SetEntryValidator {

  sealed interface ParsedMetricSave {
    data class Valid(val event: SetEntryUiEvent.SaveMetrics) : ParsedMetricSave
    data class Invalid(val error: String) : ParsedMetricSave
  }

  sealed interface ParsedPlannedTarget {
    data class Valid(val event: SetEntryUiEvent.SavePlannedTarget) : ParsedPlannedTarget
    data class Invalid(val error: String) : ParsedPlannedTarget
  }

  fun anchorNumpadMode(dimension: AnchorDimension): NumpadMode = when (dimension) {
    AnchorDimension.SPEED -> NumpadMode.PACE_MM_SS
    AnchorDimension.DURATION -> NumpadMode.DURATION_MM_SS
    else -> NumpadMode.ANCHOR_DECIMAL
  }

  fun reactiveNumpadMode(dimension: ReactiveDimension): NumpadMode = when (dimension) {
    ReactiveDimension.DURATION -> NumpadMode.DURATION_MM_SS
    else -> NumpadMode.REACTIVE_INTEGER
  }

  fun validateAndBuildMetricSave(
    state: SetEntryOverlayState.MetricEditor,
    anchorText: String,
    reactiveText: String,
    leftText: String,
    rightText: String,
    pinnedTexts: Map<MetricDimension, String>,
    paceUnit: PaceUnit = state.defaultPaceUnit,
    targetZone: CardioZone? = state.targetZone,
    forceCustomCompletion: Boolean = state.isCustomAchievedCompletion,
  ): ParsedMetricSave {
    val parsedAnchor: Double? = if (anchorText.isBlank()) {
      null
    } else {
      val anchorMode = anchorNumpadMode(state.anchorDimension)
      when (
        val res = NumpadValidator.validate(
          rawText = anchorText,
          mode = anchorMode,
          allowNegativeLoad = state.allowNegativeAnchor,
          paceUnit = paceUnit,
        )
      ) {
        is NumpadValidationResult.Valid -> res.value
        is NumpadValidationResult.Invalid -> return ParsedMetricSave.Invalid(res.reason)
      }
    }

    val parsedReactive: Int?
    val parsedLeft: Int?
    val parsedRight: Int?
    if (state.isUnilateralSplit) {
      val leftVal = parseReactiveValue(leftText, state.reactiveDimension)
        ?: return ParsedMetricSave.Invalid("Enter valid Left ${state.reactiveUnitLabel}")
      val rightVal = parseReactiveValue(rightText, state.reactiveDimension)
        ?: return ParsedMetricSave.Invalid("Enter valid Right ${state.reactiveUnitLabel}")
      parsedLeft = leftVal
      parsedRight = rightVal
      parsedReactive = minOf(leftVal, rightVal)
    } else {
      if (reactiveText.isBlank()) {
        return ParsedMetricSave.Invalid("Enter ${state.reactiveUnitLabel}")
      }
      val rVal = parseReactiveValue(reactiveText, state.reactiveDimension)
        ?: return ParsedMetricSave.Invalid("Enter valid ${state.reactiveUnitLabel}")
      parsedReactive = rVal
      parsedLeft = null
      parsedRight = null
    }

    val parsedPinned: Map<MetricDimension, Double>? = if (state.pinnedDimensions.isEmpty()) {
      null
    } else {
      val map = LinkedHashMap<MetricDimension, Double>()
      for (dim in state.pinnedDimensions) {
        val raw = pinnedTexts[dim].orEmpty()
        if (raw.isNotBlank()) {
          val v = if (dim == MetricDimension.DURATION) {
            NumpadValidator.parseDurationSeconds(raw)?.toDouble()
          } else {
            raw.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
          } ?: return ParsedMetricSave.Invalid("Invalid ${SetEntryUiMapper.pinnedDimensionLabel(dim)}")
          map[dim] = v
        }
      }
      map
    }

    val clearZone = state.showTargetZoneSelector && targetZone == null && state.targetZone != null
    return ParsedMetricSave.Valid(
      SetEntryUiEvent.SaveMetrics(
        setId = state.setId,
        isCustomAchievedCompletion = forceCustomCompletion,
        anchorValue = parsedAnchor,
        reactiveValue = parsedReactive,
        leftReactive = parsedLeft,
        rightReactive = parsedRight,
        pinnedValues = parsedPinned,
        targetZone = if (state.showTargetZoneSelector) targetZone else null,
        clearTargetZone = clearZone,
      ),
    )
  }

  fun validateAndBuildPlannedTarget(
    state: SetEntryOverlayState.MetricEditor,
    anchorText: String,
    reactiveText: String,
    leftText: String,
    rightText: String,
    pinnedTexts: Map<MetricDimension, String>,
    touchedAnchor: Boolean,
    touchedReactive: Boolean,
    paceUnit: PaceUnit = state.defaultPaceUnit,
  ): ParsedPlannedTarget {
    return when (
      val parsed = validateAndBuildMetricSave(
        state = state,
        anchorText = anchorText,
        reactiveText = reactiveText,
        leftText = leftText,
        rightText = rightText,
        pinnedTexts = pinnedTexts,
        paceUnit = paceUnit,
        forceCustomCompletion = false,
      )
    ) {
      is ParsedMetricSave.Invalid -> ParsedPlannedTarget.Invalid(parsed.error)
      is ParsedMetricSave.Valid -> {
        val m = parsed.event
        val anchorChanged = when {
          m.anchorValue == null && state.plannedAnchor == null -> false
          m.anchorValue == null || state.plannedAnchor == null -> true
          state.anchorDimension == AnchorDimension.SPEED ->
            abs(m.anchorValue - state.plannedAnchor) > 1e-4
          else -> m.anchorValue != state.plannedAnchor
        }
        val reactiveChanged = if (state.isUnilateralSplit) {
          m.leftReactive != state.plannedReactiveLeft || m.rightReactive != state.plannedReactiveRight
        } else {
          m.reactiveValue != state.plannedReactive
        }
        ParsedPlannedTarget.Valid(
          SetEntryUiEvent.SavePlannedTarget(
            setId = state.setId,
            anchorValue = m.anchorValue,
            reactiveValue = m.reactiveValue,
            leftReactive = m.leftReactive,
            rightReactive = m.rightReactive,
            pinAnchor = touchedAnchor || anchorChanged,
            pinReactive = touchedReactive || reactiveChanged,
            pinnedValues = m.pinnedValues,
          ),
        )
      }
    }
  }

  fun parseReactiveValue(raw: String, dimension: ReactiveDimension): Int? {
    val mode = reactiveNumpadMode(dimension)
    return when (val res = NumpadValidator.validate(raw, mode, allowNegativeLoad = false)) {
      is NumpadValidationResult.Valid -> res.value.roundToInt().takeIf { it >= 0 }
      is NumpadValidationResult.Invalid -> null
    }
  }
}
