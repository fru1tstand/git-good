package me.fru1t.gitgood.feature.workout.station

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.floor
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure validation, EffectiveLoad preview, and Plate Calculator helpers for View 9 (`station/`). */
internal object StationPresetUiMapper {

  private val LB_PLATES = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5)
  private val KG_PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

  data class StationFormValidation(
    val pulleyRatio: Double?,
    val baseWeight: Double?,
    val incrementStep: Double?,
    val pulleyRatioError: String?,
    val baseWeightError: String?,
    val incrementStepError: String?,
  ) {
    val isValid: Boolean
      get() = pulleyRatio != null && baseWeight != null && incrementStep != null &&
        pulleyRatioError == null && baseWeightError == null && incrementStepError == null
  }

  data class EffectiveLoadPreviewResult(
    val effectiveLoadSi: Double,
    val effectiveLoadDisplay: String,
    val isClampedToZero: Boolean,
    val previewRawError: String?,
  )

  fun validateStationForm(
    pulleyRatioText: String,
    baseWeightText: String,
    incrementStepText: String,
  ): StationFormValidation {
    val pulley = pulleyRatioText.trim().toDoubleOrNull()
    val pulleyErr = if (pulley == null || !pulley.isFinite() || pulley <= 0.0) {
      "Pulley ratio must be > 0"
    } else {
      null
    }

    val base = baseWeightText.trim().toDoubleOrNull()
    val baseErr = if (base == null || !base.isFinite() || base < 0.0) {
      "Base weight must be >= 0"
    } else {
      null
    }

    val step = incrementStepText.trim().toDoubleOrNull()
    val stepErr = if (step == null || !step.isFinite() || step <= 0.0) {
      "Increment step must be > 0"
    } else {
      null
    }

    return StationFormValidation(pulley, base, step, pulleyErr, baseErr, stepErr)
  }

  fun computeEffectiveLoadPreview(
    previewRawText: String,
    pulleyRatio: Double,
    baseWeight: Double,
    loadMode: LoadMode,
    inputUnit: InputUnit,
    isBodyweightRelative: Boolean,
    bwEffKg: Double?,
    unitSystem: UnitSystem,
  ): EffectiveLoadPreviewResult {
    val parsedRaw = previewRawText.trim().toDoubleOrNull()
    if (parsedRaw == null || !parsedRaw.isFinite()) {
      return EffectiveLoadPreviewResult(
        effectiveLoadSi = 0.0,
        effectiveLoadDisplay = "—",
        isClampedToZero = false,
        previewRawError = "Enter a valid number",
      )
    }
    if (!isBodyweightRelative && parsedRaw < 0.0) {
      return EffectiveLoadPreviewResult(
        effectiveLoadSi = 0.0,
        effectiveLoadDisplay = "—",
        isClampedToZero = false,
        previewRawError = "Raw input must be >= 0",
      )
    }

    val rawInputSi = SiConversions.inputToSi(parsedRaw, inputUnit)
    val baseWeightSi = SiConversions.inputToSi(baseWeight, inputUnit)
    val modeMult = if (loadMode == LoadMode.PER_HAND) 2.0 else 1.0
    val bwComponent = if (isBodyweightRelative) (bwEffKg ?: 0.0) else 0.0
    val unclamped = (rawInputSi * pulleyRatio + baseWeightSi) * modeMult + bwComponent
    val effectiveSi = EffectiveLoad.compute(
      rawInputSi = rawInputSi,
      pulleyRatio = pulleyRatio,
      baseWeightSi = baseWeightSi,
      loadMode = loadMode,
      isBodyweightRelative = isBodyweightRelative,
      bwEffKg = bwEffKg,
    )
    val display = when (inputUnit) {
      InputUnit.LB, InputUnit.KG -> UnitFormatters.formatWeight(effectiveSi, unitSystem)
      InputUnit.PSI, InputUnit.LEVEL -> UnitFormatters.formatInputValue(effectiveSi, inputUnit)
    }
    return EffectiveLoadPreviewResult(
      effectiveLoadSi = effectiveSi,
      effectiveLoadDisplay = display,
      isClampedToZero = unclamped < 0.0,
      previewRawError = null,
    )
  }

  fun computePlateBreakdown(
    previewRawText: String,
    baseWeightText: String,
    inputUnit: InputUnit,
  ): PlateBreakdownUi {
    val plates = when (inputUnit) {
      InputUnit.LB -> LB_PLATES
      InputUnit.KG -> KG_PLATES
      InputUnit.PSI, InputUnit.LEVEL -> {
        return PlateBreakdownUi(
          isSupported = false,
          message = "Plate calculator applies to LB / KG stations.",
        )
      }
    }
    val raw = previewRawText.trim().toDoubleOrNull()
    val base = baseWeightText.trim().toDoubleOrNull() ?: 0.0
    if (raw == null || !raw.isFinite()) {
      return PlateBreakdownUi(isSupported = true, message = "Enter a valid preview load.")
    }
    val net = raw - base
    if (net < 0.0) {
      return PlateBreakdownUi(
        isSupported = true,
        message = "Preview input is below base weight (${formatDecimal(base)} ${inputUnit.name.lowercase()}).",
      )
    }
    val perSide = net / 2.0
    var remaining = perSide
    val counts = ArrayList<Pair<String, Int>>()
    for (plate in plates) {
      val qty = floor((remaining + 1e-6) / plate).toInt()
      if (qty > 0) {
        counts.add(formatDecimal(plate) to qty)
        remaining -= qty * plate
      }
    }
    val unitSuffix = inputUnit.name.lowercase()
    val remLabel = if (remaining > 0.01) "${formatDecimal(remaining)} $unitSuffix" else null
    return PlateBreakdownUi(
      isSupported = true,
      perSidePlates = counts,
      perSideTotalLabel = "${formatDecimal(perSide)} $unitSuffix / side",
      remainderLabel = remLabel,
    )
  }

  fun mapPresetRow(preset: StationPreset, selectedId: String?): StationPresetRowUi {
    val modeLabel = when (preset.loadMode) {
      LoadMode.TOTAL -> "Total"
      LoadMode.PER_HAND -> "Per-Hand"
      LoadMode.UNILATERAL -> "Unilateral"
    }
    val ratioLabel = String.format(Locale.US, "%.2gx", preset.pulleyRatio)
    val baseLabel = formatDecimal(preset.baseWeight)
    val stepLabel = formatDecimal(preset.incrementStep)
    return StationPresetRowUi(
      id = preset.id,
      name = preset.name,
      summaryLabel = "$modeLabel · $ratioLabel · base $baseLabel · step $stepLabel ${preset.inputUnit.name}",
      isSelected = preset.id == selectedId,
    )
  }

  fun buildSnapshot(
    presetId: String?,
    presetName: String?,
    pulleyRatio: Double,
    loadMode: LoadMode,
    baseWeight: Double,
    incrementStep: Double,
    inputUnit: InputUnit,
  ): StationSnapshot = StationSnapshot(
    presetId = presetId,
    presetName = presetName?.trim()?.takeIf { it.isNotEmpty() },
    pulleyRatio = pulleyRatio,
    loadMode = loadMode,
    baseWeightSi = SiConversions.inputToSi(baseWeight, inputUnit),
    incrementStep = incrementStep,
    inputUnit = inputUnit,
  )

  fun formatDecimal(value: Double): String {
    if (!value.isFinite()) return "0"
    val scaled = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP).stripTrailingZeros()
    return if (scaled.compareTo(BigDecimal.ZERO) == 0) "0" else scaled.toPlainString()
  }

  fun formatAppError(error: AppError): String = when (error) {
    is AppError.ValidationError -> error.reason
    is AppError.InvariantBlocked -> error.reason
    is AppError.NotFound -> "${error.entity} not found."
    else -> "Unable to apply station settings."
  }
}
