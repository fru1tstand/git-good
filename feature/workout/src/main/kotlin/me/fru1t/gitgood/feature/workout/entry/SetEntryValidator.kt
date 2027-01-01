package me.fru1t.gitgood.feature.workout.entry

import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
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

  fun anchorNumpadMode(
    dimension: AnchorDimension,
    speedUnit: SpeedDisplayUnit = SpeedDisplayUnit.MIN_PER_MILE,
  ): NumpadMode = when (dimension) {
    AnchorDimension.SPEED -> if (speedUnit.isInversePace) NumpadMode.PACE_MM_SS else NumpadMode.ANCHOR_DECIMAL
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
    speedUnit: SpeedDisplayUnit = state.defaultSpeedUnit,
    targetZone: CardioZone? = state.targetZone,
    forceCustomCompletion: Boolean = state.isCustomAchievedCompletion,
  ): ParsedMetricSave {
    val parsedAnchor: Double? = if (anchorText.isBlank()) {
      null
    } else {
      val res = if (state.anchorDimension == AnchorDimension.SPEED) {
        NumpadValidator.validateSpeed(anchorText, speedUnit)
      } else {
        NumpadValidator.validate(
          rawText = anchorText,
          mode = anchorNumpadMode(state.anchorDimension, speedUnit),
          allowNegativeLoad = state.allowNegativeAnchor,
          speedUnit = speedUnit,
        )
      }
      when (res) {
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
    val selectedSpeed = if (state.anchorDimension == AnchorDimension.SPEED && speedUnit != state.defaultSpeedUnit) {
      speedUnit
    } else {
      null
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
        targetZone = if (state.showTargetZoneSelector) targetZone else null,
        clearTargetZone = clearZone,
        selectedSpeedUnit = selectedSpeed,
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
    pinAnchor: Boolean,
    pinReactive: Boolean,
    unpinAnchor: Boolean = false,
    unpinReactive: Boolean = false,
    speedUnit: SpeedDisplayUnit = state.defaultSpeedUnit,
    isReactiveManual: Boolean = true,
    reactiveMinText: String = "",
    reactiveMaxText: String = "",
  ): ParsedPlannedTarget {
    val selectedSpeed = if (state.anchorDimension == AnchorDimension.SPEED && speedUnit != state.defaultSpeedUnit) {
      speedUnit
    } else {
      null
    }
    if (!state.isCompleted && !state.isWarmup && !state.isEffortLocked && !isReactiveManual) {
      val parsedAnchor = parseOptionalAnchor(state, anchorText, speedUnit)
        ?: return ParsedPlannedTarget.Invalid("Invalid ${state.anchorDimension.name.lowercase()}")
      val parsedMin = parseReactiveValue(reactiveMinText, state.reactiveDimension)?.takeIf { it >= 1 }
        ?: return ParsedPlannedTarget.Invalid("Enter valid min ${state.reactiveUnitLabel}")
      val parsedMax = parseReactiveValue(reactiveMaxText, state.reactiveDimension)?.takeIf { it >= 1 }
        ?: return ParsedPlannedTarget.Invalid("Enter valid max ${state.reactiveUnitLabel}")
      if (parsedMin > parsedMax) {
        return ParsedPlannedTarget.Invalid("Min ${state.reactiveUnitLabel} must be <= Max")
      }
      val parsedPinned = parsePinnedDimensions(state, pinnedTexts)
        ?: return ParsedPlannedTarget.Invalid("Invalid pinned metric value")
      return ParsedPlannedTarget.Valid(
        SetEntryUiEvent.SavePlannedTarget(
          setId = state.setId,
          anchorValue = parsedAnchor.value,
          reactiveValue = state.plannedReactive,
          leftReactive = if (state.isUnilateralSplit) state.plannedReactiveLeft else null,
          rightReactive = if (state.isUnilateralSplit) state.plannedReactiveRight else null,
          pinAnchor = pinAnchor,
          pinReactive = false,
          unpinAnchor = unpinAnchor,
          unpinReactive = unpinReactive,
          pinnedValues = parsedPinned.value,
          targetReactiveMin = parsedMin,
          targetReactiveMax = parsedMax,
          selectedSpeedUnit = selectedSpeed,
        ),
      )
    }
    return when (
      val parsed = validateAndBuildMetricSave(
        state = state,
        anchorText = anchorText,
        reactiveText = reactiveText,
        leftText = leftText,
        rightText = rightText,
        pinnedTexts = pinnedTexts,
        speedUnit = speedUnit,
        forceCustomCompletion = false,
      )
    ) {
      is ParsedMetricSave.Invalid -> ParsedPlannedTarget.Invalid(parsed.error)
      is ParsedMetricSave.Valid -> {
        val m = parsed.event
        ParsedPlannedTarget.Valid(
          SetEntryUiEvent.SavePlannedTarget(
            setId = state.setId,
            anchorValue = m.anchorValue,
            reactiveValue = m.reactiveValue,
            leftReactive = m.leftReactive,
            rightReactive = m.rightReactive,
            pinAnchor = pinAnchor,
            pinReactive = pinReactive,
            unpinAnchor = unpinAnchor,
            unpinReactive = unpinReactive,
            pinnedValues = m.pinnedValues,
            selectedSpeedUnit = selectedSpeed,
          ),
        )
      }
    }
  }

  private data class OptionalAnchorHolder(val value: Double?)
  private data class OptionalPinnedHolder(val value: Map<MetricDimension, Double>?)

  private fun parseOptionalAnchor(
    state: SetEntryOverlayState.MetricEditor,
    anchorText: String,
    speedUnit: SpeedDisplayUnit,
  ): OptionalAnchorHolder? {
    if (anchorText.isBlank()) return OptionalAnchorHolder(null)
    val res = if (state.anchorDimension == AnchorDimension.SPEED) {
      NumpadValidator.validateSpeed(anchorText, speedUnit)
    } else {
      NumpadValidator.validate(
        rawText = anchorText,
        mode = anchorNumpadMode(state.anchorDimension, speedUnit),
        allowNegativeLoad = state.allowNegativeAnchor,
        speedUnit = speedUnit,
      )
    }
    return when (res) {
      is NumpadValidationResult.Valid -> OptionalAnchorHolder(res.value)
      is NumpadValidationResult.Invalid -> null
    }
  }

  private fun parsePinnedDimensions(
    state: SetEntryOverlayState.MetricEditor,
    pinnedTexts: Map<MetricDimension, String>,
  ): OptionalPinnedHolder? {
    if (state.pinnedDimensions.isEmpty()) return OptionalPinnedHolder(null)
    val map = LinkedHashMap<MetricDimension, Double>()
    for (dim in state.pinnedDimensions) {
      val raw = pinnedTexts[dim].orEmpty()
      if (raw.isNotBlank()) {
        val v = if (dim == MetricDimension.DURATION) {
          NumpadValidator.parseDurationSeconds(raw)?.toDouble()
        } else {
          raw.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 }
        } ?: return null
        map[dim] = v
      }
    }
    return OptionalPinnedHolder(map)
  }

  fun parseReactiveValue(raw: String, dimension: ReactiveDimension): Int? {
    val mode = reactiveNumpadMode(dimension)
    return when (val res = NumpadValidator.validate(raw, mode, allowNegativeLoad = false)) {
      is NumpadValidationResult.Valid -> res.value.roundToInt().takeIf { it >= 0 }
      is NumpadValidationResult.Invalid -> null
    }
  }
}
