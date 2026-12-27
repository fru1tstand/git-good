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
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure validation, Dual EffectiveLoad preview, `stepsByUnit`, and Plate Calculator helpers. */
internal object StationPresetUiMapper {

  private val LB_PLATES = listOf(45.0, 35.0, 25.0, 10.0, 5.0, 2.5)
  private val KG_PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

  val LB_BAR_OPTIONS: List<Pair<Double, String>> = listOf(
    45.0 to "45 lb Bar",
    35.0 to "35 lb Bar",
    20.0 to "20 lb EZ",
    0.0 to "0 (Sled/Machine)",
  )

  val KG_BAR_OPTIONS: List<Pair<Double, String>> = listOf(
    20.0 to "20 kg Bar",
    15.0 to "15 kg Bar",
    10.0 to "10 kg EZ",
    0.0 to "0 (Sled/Machine)",
  )

  fun defaultBarWeight(unit: InputUnit): Double = when (unit) {
    InputUnit.LB -> 45.0
    InputUnit.KG -> 20.0
    InputUnit.PSI, InputUnit.INTENSITY -> 0.0
  }

  fun barOptionsFor(unit: InputUnit): List<Pair<Double, String>> = when (unit) {
    InputUnit.LB -> LB_BAR_OPTIONS
    InputUnit.KG -> KG_BAR_OPTIONS
    InputUnit.PSI, InputUnit.INTENSITY -> emptyList()
  }

  data class StationFormValidation(
    val pulleyRatio: Double?,
    val baseWeight: Double?,
    val incrementStep: Double?,
    val largeIncrementStep: Double?,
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
    val perSideEffectiveLoadSi: Double,
    val effectiveLoadDisplay: String,
    val perSideEffectiveLoadDisplay: String,
    val isClampedToZero: Boolean,
    val previewRawError: String?,
  )

  fun validateStationForm(
    pulleyRatioText: String,
    baseWeightText: String,
    incrementStepText: String,
    largeIncrementStepText: String = "",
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

    val largeStep = largeIncrementStepText.trim().takeIf { it.isNotEmpty() }
      ?.toDoubleOrNull()
      ?.takeIf { it.isFinite() && it > 0.0 }

    return StationFormValidation(pulley, base, step, largeStep, pulleyErr, baseErr, stepErr)
  }

  fun parseStepsByUnit(
    stepsByUnit: Map<InputUnit, UnitStepInputs>,
    activeUnit: InputUnit,
    activeFine: Double,
    activeLarge: Double?,
  ): Map<InputUnit, UnitIncrementSteps> {
    val out = LinkedHashMap<InputUnit, UnitIncrementSteps>()
    stepsByUnit.forEach { (unit, inputs) ->
      val fine = inputs.fineInput.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
      val large = inputs.largeInput.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 }
      if (fine != null) {
        out[unit] = UnitIncrementSteps(fine = fine, large = large)
      }
    }
    out[activeUnit] = UnitIncrementSteps(fine = activeFine, large = activeLarge)
    return out
  }

  fun computeEffectiveLoadPreview(
    previewRawText: String,
    pulleyRatio: Double,
    implementCount: Int,
    baseWeight: Double,
    loadMode: LoadMode,
    inputUnit: InputUnit,
    bodyweightFraction: Double,
    bwEffKg: Double?,
    unitSystem: UnitSystem,
  ): EffectiveLoadPreviewResult {
    val parsedRaw = previewRawText.trim().toDoubleOrNull()
    if (parsedRaw == null || !parsedRaw.isFinite()) {
      return EffectiveLoadPreviewResult(
        effectiveLoadSi = 0.0,
        perSideEffectiveLoadSi = 0.0,
        effectiveLoadDisplay = "—",
        perSideEffectiveLoadDisplay = "—",
        isClampedToZero = false,
        previewRawError = "Enter a valid number",
      )
    }
    val bwRelative = bodyweightFraction > 0.0
    if (!bwRelative && parsedRaw < 0.0) {
      return EffectiveLoadPreviewResult(
        effectiveLoadSi = 0.0,
        perSideEffectiveLoadSi = 0.0,
        effectiveLoadDisplay = "—",
        perSideEffectiveLoadDisplay = "—",
        isClampedToZero = false,
        previewRawError = "Raw input must be >= 0",
      )
    }

    val rawInputSi = SiConversions.inputToSi(parsedRaw, inputUnit)
    val baseWeightSi = SiConversions.inputToSi(baseWeight, inputUnit)
    val bwComponent = (bwEffKg ?: 0.0) * bodyweightFraction
    val unclamped = rawInputSi * pulleyRatio * implementCount + baseWeightSi + bwComponent
    val dual = EffectiveLoad.computeDual(
      rawInputSi = rawInputSi,
      pulleyRatio = pulleyRatio,
      implementCount = implementCount,
      baseWeightSi = baseWeightSi,
      loadMode = loadMode,
      bodyweightFraction = bodyweightFraction,
      bwEffKg = bwEffKg,
    )
    val totalDisplay = formatPreviewLoad(dual.totalEffectiveLoadSi, inputUnit, unitSystem)
    val perSideDisplay = formatPreviewLoad(dual.perSideEffectiveLoadSi, inputUnit, unitSystem)
    return EffectiveLoadPreviewResult(
      effectiveLoadSi = dual.totalEffectiveLoadSi,
      perSideEffectiveLoadSi = dual.perSideEffectiveLoadSi,
      effectiveLoadDisplay = totalDisplay,
      perSideEffectiveLoadDisplay = perSideDisplay,
      isClampedToZero = unclamped < 0.0,
      previewRawError = null,
    )
  }

  private fun formatPreviewLoad(
    valueSi: Double,
    inputUnit: InputUnit,
    unitSystem: UnitSystem,
  ): String = when (inputUnit) {
    InputUnit.LB, InputUnit.KG -> UnitFormatters.formatWeight(valueSi, unitSystem)
    InputUnit.PSI, InputUnit.INTENSITY -> UnitFormatters.formatInputValue(valueSi, inputUnit)
  }

  fun computePlateBreakdown(
    previewRawText: String,
    baseWeightText: String,
    selectedBarWeight: Double,
    inputUnit: InputUnit,
  ): PlateBreakdownUi {
    val plates = when (inputUnit) {
      InputUnit.LB -> LB_PLATES
      InputUnit.KG -> KG_PLATES
      InputUnit.PSI, InputUnit.INTENSITY -> {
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
    val totalTare = base + selectedBarWeight
    val net = raw - totalTare
    val unitSuffix = inputUnit.name.lowercase()
    if (net < 0.0) {
      return PlateBreakdownUi(
        isSupported = true,
        barWeightLabel = "${formatDecimal(selectedBarWeight)} $unitSuffix bar",
        message = "Preview input is below bar/base tare (${formatDecimal(totalTare)} $unitSuffix).",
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
    val remLabel = if (remaining > 0.01) "${formatDecimal(remaining)} $unitSuffix" else null
    return PlateBreakdownUi(
      isSupported = true,
      perSidePlates = counts,
      perSideTotalLabel = "${formatDecimal(perSide)} $unitSuffix / side",
      barWeightLabel = if (selectedBarWeight > 0.0) "${formatDecimal(selectedBarWeight)} $unitSuffix bar" else "No bar tare",
      remainderLabel = remLabel,
    )
  }

  fun mapPresetRow(preset: StationPreset, selectedId: String?): StationPresetRowUi {
    val primaryUnit = preset.stepsByUnit.keys.firstOrNull() ?: InputUnit.LB
    val steps = preset.stepsFor(primaryUnit)
    val implLabel = if (preset.implementCount > 1) "${preset.implementCount}× Pair" else "1× Single"
    val ratioLabel = String.format(Locale.US, "%.2gx", preset.pulleyRatio)
    val baseLabel = formatDecimal(SiConversions.siToInput(preset.baseWeightSi, primaryUnit))
    val largeSuffix = steps.large?.let { "/${formatDecimal(it)}" }.orEmpty()
    val stepLabel = "${formatDecimal(steps.fine)}$largeSuffix ${primaryUnit.name}"
    return StationPresetRowUi(
      id = preset.id,
      name = preset.name,
      summaryLabel = "$implLabel · $ratioLabel · base $baseLabel · step $stepLabel",
      isSelected = preset.id == selectedId,
    )
  }

  fun buildSnapshot(
    presetId: String?,
    presetName: String?,
    pulleyRatio: Double,
    implementCount: Int,
    loadMode: LoadMode,
    bodyweightFraction: Double,
    baseWeight: Double,
    incrementStep: Double,
    largeIncrementStep: Double?,
    inputUnit: InputUnit,
  ): StationSnapshot = StationSnapshot(
    presetId = presetId,
    presetName = presetName?.trim()?.takeIf { it.isNotEmpty() },
    pulleyRatio = pulleyRatio,
    implementCount = implementCount.coerceIn(1, 2),
    loadMode = loadMode,
    bodyweightFraction = bodyweightFraction,
    baseWeightSi = SiConversions.inputToSi(baseWeight, inputUnit),
    incrementStep = incrementStep,
    largeIncrementStep = largeIncrementStep,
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
