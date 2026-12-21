package me.fru1t.gitgood.feature.workout.entry

import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator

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

  fun validateAndBuildMetricSave(
    state: SetEntryOverlayState.MetricEditor,
    anchorText: String,
    reactiveText: String,
    leftText: String,
    rightText: String,
    pinnedTexts: Map<MetricDimension, String>,
    forceCustomCompletion: Boolean = state.isCustomAchievedCompletion,
  ): ParsedMetricSave {
    val parsedAnchor: Double? = if (anchorText.isBlank()) {
      null
    } else {
      when (
        val res = NumpadValidator.validate(
          rawText = anchorText,
          mode = NumpadMode.ANCHOR_DECIMAL,
          allowNegativeLoad = state.allowNegativeAnchor,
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
      val leftVal = parseReactiveInt(leftText)
        ?: return ParsedMetricSave.Invalid("Enter valid Left ${state.reactiveUnitLabel} (>= 0)")
      val rightVal = parseReactiveInt(rightText)
        ?: return ParsedMetricSave.Invalid("Enter valid Right ${state.reactiveUnitLabel} (>= 0)")
      parsedLeft = leftVal
      parsedRight = rightVal
      parsedReactive = minOf(leftVal, rightVal)
    } else {
      if (reactiveText.isBlank()) {
        return ParsedMetricSave.Invalid("Enter ${state.reactiveUnitLabel} (>= 0)")
      }
      val rVal = parseReactiveInt(reactiveText)
        ?: return ParsedMetricSave.Invalid("Enter valid ${state.reactiveUnitLabel} (>= 0)")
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
          val v = raw.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
            ?: return ParsedMetricSave.Invalid("Invalid ${SetEntryUiMapper.pinnedDimensionLabel(dim)}")
          map[dim] = v
        }
      }
      map
    }

    return ParsedMetricSave.Valid(
      SetEntryUiEvent.SaveMetrics(
        setId = state.setId,
        isCustomAchievedCompletion = forceCustomCompletion,
        anchorValue = parsedAnchor,
        reactiveValue = parsedReactive,
        leftReactive = parsedLeft,
        rightReactive = parsedRight,
        pinnedValues = parsedPinned,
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
  ): ParsedPlannedTarget {
    return when (
      val parsed = validateAndBuildMetricSave(
        state = state,
        anchorText = anchorText,
        reactiveText = reactiveText,
        leftText = leftText,
        rightText = rightText,
        pinnedTexts = pinnedTexts,
        forceCustomCompletion = false,
      )
    ) {
      is ParsedMetricSave.Invalid -> ParsedPlannedTarget.Invalid(parsed.error)
      is ParsedMetricSave.Valid -> {
        val m = parsed.event
        val anchorChanged = m.anchorValue != state.plannedAnchor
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

  private fun parseReactiveInt(raw: String): Int? =
    when (NumpadValidator.validate(raw, NumpadMode.REACTIVE_INTEGER, allowNegativeLoad = false)) {
      is NumpadValidationResult.Valid -> raw.trim().toIntOrNull()?.takeIf { it >= 0 }
      is NumpadValidationResult.Invalid -> null
    }
}
