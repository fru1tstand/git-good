package me.fru1t.gitgood.feature.workout.scrim

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.GhostOverloadPreview
import me.fru1t.gitgood.core.contracts.workout.QuickAddPill
import me.fru1t.gitgood.core.contracts.workout.QuickAddPillType
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.NumpadMode
import me.fru1t.gitgood.core.ui.NumpadValidationResult
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.UnitFormatters
import me.fru1t.gitgood.feature.workout.entry.SetEntryUiMapper
import me.fru1t.gitgood.feature.workout.entry.SetEntryValidator

internal object ScrimInputAndPreviewMapper {

  fun mapGhostPreview(
    preview: GhostOverloadPreview?,
    profile: MeasurementProfile,
    inputUnit: InputUnit,
    unitSystem: UnitSystem,
    defaultFatigue: Double,
    defaultTier: Int,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): ScrimGhostPreviewUi {
    if (preview == null) {
      return ScrimGhostPreviewUi(
        fatigueLabel = String.format(Locale.US, "%.2fx", defaultFatigue),
        tierLabel = "Tier $defaultTier",
      )
    }
    val anchorStr = preview.ghostAnchor?.let {
      UnitFormatters.formatAnchorValue(it, profile, inputUnit, unitSystem, preferredSpeedUnit)
    } ?: "—"
    val reactiveDim = profile.reactiveDimension
    val reactiveStr = when {
      preview.isReactiveInfinity -> "∞"
      preview.ghostReactive != null && reactiveDim == ReactiveDimension.DURATION ->
        UnitFormatters.formatDurationMmSs(preview.ghostReactive!!)
      preview.ghostReactive != null ->
        "${preview.ghostReactive} ${ExerciseScrimContextMapper.reactiveUnitShort(reactiveDim)}"
      else -> "—"
    }
    val overloadStr = preview.overloadDeltaPct?.let { pct ->
      val sign = if (pct >= 0.0) "+" else ""
      String.format(Locale.US, "%s%.1f%%", sign, pct)
    } ?: if (preview.predictionTier == 0) "N/A (Tier 0)" else "—"

    return ScrimGhostPreviewUi(
      suggestedTargetLabel = "$anchorStr × $reactiveStr",
      overloadDeltaLabel = overloadStr,
      isReactiveInfinity = preview.isReactiveInfinity,
      fatigueLabel = String.format(Locale.US, "%.2fx", preview.intraSessionFatigue),
      tierLabel = "Tier ${preview.predictionTier}",
      isComputing = false,
    )
  }

  fun validateManualInput(
    anchorText: String,
    reactiveText: String,
    isBodyweightRelative: Boolean,
    profile: MeasurementProfile,
    unitSystem: UnitSystem,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): ExerciseScrimUiMapper.ManualInputValidation {
    val trimmedAnchor = anchorText.trim()
    val trimmedReactive = reactiveText.trim()
    if (trimmedAnchor.isEmpty() && trimmedReactive.isEmpty()) {
      return ExerciseScrimUiMapper.ManualInputValidation(null, null, error = null, isAddEnabled = false)
    }

    var parsedAnchor: Double? = null
    if (trimmedAnchor.isNotEmpty()) {
      val speedUnit = UnitFormatters.defaultSpeedUnit(unitSystem, preferredSpeedUnit)
      val anchorMode = SetEntryValidator.anchorNumpadMode(profile.anchorDimension, speedUnit)
      val res = if (profile.anchorDimension == AnchorDimension.SPEED) {
        NumpadValidator.validateSpeed(trimmedAnchor, speedUnit)
      } else {
        NumpadValidator.validate(
          rawText = trimmedAnchor,
          mode = anchorMode,
          allowNegativeLoad = isBodyweightRelative && profile.anchorDimension == AnchorDimension.WEIGHT,
          speedUnit = speedUnit,
        )
      }
      when (res) {
        is NumpadValidationResult.Valid -> parsedAnchor = res.value
        is NumpadValidationResult.Invalid -> {
          val msg = if (anchorMode == NumpadMode.ANCHOR_DECIMAL && !isBodyweightRelative && trimmedAnchor.startsWith("-")) {
            "Load cannot be negative unless bodyweight-relative."
          } else {
            res.reason
          }
          return ExerciseScrimUiMapper.ManualInputValidation(null, null, error = msg, isAddEnabled = false)
        }
      }
    }

    var parsedReactive: Int? = null
    if (trimmedReactive.isNotEmpty()) {
      val r = SetEntryValidator.parseReactiveValue(trimmedReactive, profile.reactiveDimension)
      if (r == null) {
        val reason = if (profile.reactiveDimension == ReactiveDimension.DURATION) {
          "Enter valid duration (mm:ss or seconds)."
        } else {
          "Enter a whole number >= 0 for reps/reactive."
        }
        return ExerciseScrimUiMapper.ManualInputValidation(null, null, error = reason, isAddEnabled = false)
      }
      parsedReactive = r
    }

    return ExerciseScrimUiMapper.ManualInputValidation(parsedAnchor, parsedReactive, error = null, isAddEnabled = parsedAnchor != null && parsedReactive != null)
  }

  fun mapQuickAddPill(
    pill: QuickAddPill,
    profile: MeasurementProfile,
    inputUnit: InputUnit,
    unitSystem: UnitSystem,
    bodyweightFraction: Double = 0.0,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): ScrimQuickAddPillUi {
    val visible = when (pill.type) {
      QuickAddPillType.LAST_SET, QuickAddPillType.WARMUP_RAMP -> pill.enabled
      else -> true
    }
    val first = pill.previewSets.firstOrNull()
    val rawAnchor = first?.predictedAnchor ?: if (
      first != null && profile.anchorDimension != AnchorDimension.SPEED
    ) {
      0.0
    } else {
      null
    }
    val isBwWeight = bodyweightFraction > 0.0 && profile.anchorDimension == AnchorDimension.WEIGHT
    val anchorValue = when {
      rawAnchor == null -> "—"
      isBwWeight -> UnitFormatters.formatBodyweightAnchorValue(rawAnchor, bodyweightFraction) ?: "BW"
      profile.anchorDimension == AnchorDimension.SPEED -> UnitFormatters.formatSpeedValue(rawAnchor, unitSystem, preferredSpeedUnit)
      profile.anchorDimension == AnchorDimension.DURATION -> UnitFormatters.formatDurationMmSs(rawAnchor.roundToInt())
      else -> NumpadValidator.formatNumber(rawAnchor)
    }
    val anchorUnit = when {
      rawAnchor == null -> ""
      isBwWeight && abs(rawAnchor) < 0.005 -> ""
      else -> UnitFormatters.anchorUnitLabel(profile.anchorDimension, inputUnit, unitSystem, preferredSpeedUnit)
    }
    val reactiveDim = profile.reactiveDimension
    val reactiveValue = when {
      first == null -> "—"
      first.isReactiveInfinity -> "∞"
      first.predictedReactive != null && reactiveDim == ReactiveDimension.DURATION ->
        UnitFormatters.formatDurationMmSs(first.predictedReactive!!)
      first.predictedReactive != null -> first.predictedReactive.toString()
      else -> "—"
    }
    val reactiveUnit = when {
      first == null -> ""
      first.isReactiveInfinity -> "heavier!"
      else -> SetEntryUiMapper.reactiveUnitLabel(reactiveDim)
    }
    val isWarmup = pill.type == QuickAddPillType.WARMUP_SINGLE || pill.type == QuickAddPillType.WARMUP_RAMP
    val countPrefix = if (pill.previewSets.size > 1) "${pill.previewSets.size}×" else null
    val preview = if (first == null) {
      "—"
    } else {
      val a = rawAnchor?.let { anchor ->
        if (isBwWeight) {
          UnitFormatters.formatBodyweightAnchorFull(anchor, bodyweightFraction, inputUnit)
        } else {
          null
        } ?: UnitFormatters.formatAnchorValue(anchor, profile, inputUnit, unitSystem, preferredSpeedUnit)
      }
      val unitShort = if (reactiveDim == ReactiveDimension.REPS) {
        "r"
      } else {
        ExerciseScrimContextMapper.reactiveUnitShort(reactiveDim)
      }
      val r = when {
        first.isReactiveInfinity -> "∞"
        first.predictedReactive != null && reactiveDim == ReactiveDimension.DURATION ->
          UnitFormatters.formatDurationMmSs(first.predictedReactive!!)
        first.predictedReactive != null -> "${first.predictedReactive}$unitShort"
        else -> "—"
      }
      val targetSummary = if (a != null) "$a × $r" else r
      if (pill.previewSets.size > 1) "${pill.previewSets.size}× ($targetSummary)" else targetSummary
    }
    return ScrimQuickAddPillUi(
      type = pill.type,
      label = pill.label,
      previewSummary = preview,
      enabled = pill.enabled,
      visible = visible,
      anchorValue = anchorValue,
      anchorUnit = anchorUnit,
      reactiveValue = reactiveValue,
      reactiveUnit = reactiveUnit,
      isWarmup = isWarmup,
      countPrefix = countPrefix,
    )
  }

  fun mapScatterPoints(
    sets: List<ActiveDraftSetItem>,
    profile: MeasurementProfile,
    unitSystem: UnitSystem,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): List<ScrimScatterPointUi> =
    sets.mapIndexedNotNull { idx, item ->
      val r = if (item.isCompleted) item.actualReactive else item.plannedReactive
      val a = if (item.isCompleted) item.actualAnchor else item.plannedAnchor
      if (r == null || a == null) {
        null
      } else {
        ScrimScatterPointUi(
          setNumber = idx + 1,
          reactive = r,
          anchorLabel = UnitFormatters.formatAnchorValue(
            a,
            profile,
            item.stationSnapshot.inputUnit,
            unitSystem,
            preferredSpeedUnit,
          ),
          isCompleted = item.isCompleted,
          rawAnchorValue = a,
        )
      }
    }
}
