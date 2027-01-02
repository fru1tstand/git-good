package me.fru1t.gitgood.feature.workout.station

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.common.AppError
import me.fru1t.gitgood.core.model.EffectiveLoad
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.StationSnapshot
import me.fru1t.gitgood.core.model.UnitIncrementSteps
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.model.defaultStationCategory
import me.fru1t.gitgood.core.ui.UnitFormatters

/** Pure validation, Dual EffectiveLoad preview, equipment grouping, and badge mapping for View 9. */
internal object StationPresetUiMapper {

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
    return EffectiveLoadPreviewResult(
      effectiveLoadSi = dual.totalEffectiveLoadSi,
      perSideEffectiveLoadSi = dual.perSideEffectiveLoadSi,
      effectiveLoadDisplay = formatPreviewLoad(dual.totalEffectiveLoadSi, inputUnit, unitSystem),
      perSideEffectiveLoadDisplay = formatPreviewLoad(dual.perSideEffectiveLoadSi, inputUnit, unitSystem),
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

  fun preferredInputUnit(preset: StationPreset, unitSystem: UnitSystem): InputUnit {
    val preferred = if (unitSystem == UnitSystem.METRIC) InputUnit.KG else InputUnit.LB
    return if (preferred in preset.stepsByUnit) {
      preferred
    } else {
      preset.stepsByUnit.keys.firstOrNull() ?: preferred
    }
  }

  fun buildEquipmentGroups(
    presets: List<StationPreset>,
    activeView: StationSheetView,
    equipmentType: EquipmentType?,
    showHidden: Boolean,
    selectedPresetId: String?,
    unitSystem: UnitSystem,
  ): List<StationEquipmentGroupUi> {
    val filtered = when (activeView) {
      StationSheetView.MANAGE -> presets.filter { showHidden || !it.isHidden }
      StationSheetView.PICKER,
      StationSheetView.EDITOR -> presets.filter {
        !it.isHidden && (equipmentType == null || it.supportsEquipment(equipmentType))
      }
    }
    val byCategory = filtered.groupBy { it.equipmentCategory }
    return StationEquipmentCategory.entries.mapNotNull { category ->
      val groupPresets = byCategory[category]
        ?.sortedWith(compareBy<StationPreset> { it.name.lowercase() }.thenBy { it.id })
        ?.map { mapPresetRow(it, selectedPresetId, unitSystem) }
        ?: return@mapNotNull null
      if (groupPresets.isEmpty()) null else StationEquipmentGroupUi(category, groupPresets)
    }
  }

  fun mapPresetRow(
    preset: StationPreset,
    selectedId: String?,
    unitSystem: UnitSystem,
  ): StationPresetRowUi {
    val primaryUnit = preferredInputUnit(preset, unitSystem)
    val steps = preset.stepsFor(primaryUnit)
    val badges = buildList {
      if (preset.equipmentCategory == StationEquipmentCategory.CABLES ||
        abs(preset.pulleyRatio - 1.0) > 0.001
      ) {
        val isOneToOne = abs(preset.pulleyRatio - 1.0) <= 0.001
        val label = when {
          isOneToOne -> "1:1"
          abs(preset.pulleyRatio - 0.5) <= 0.001 -> "2:1"
          else -> "${formatDecimal(preset.pulleyRatio)}×"
        }
        add(
          StationHardwareBadgeUi(
            kind = if (isOneToOne) StationBadgeKind.PULLEY_1X else StationBadgeKind.PULLEY_HALF,
            label = label,
          ),
        )
      }
      val largeSuffix = steps.large?.let { "/${formatDecimal(it)}" }.orEmpty()
      add(
        StationHardwareBadgeUi(
          kind = StationBadgeKind.STEP_INCREMENT,
          label = "${formatDecimal(steps.fine)}$largeSuffix ${primaryUnit.name}",
        ),
      )
      if (abs(preset.baseWeightSi) >= 0.001) {
        val baseInUnit = SiConversions.siToInput(preset.baseWeightSi, primaryUnit)
        add(
          StationHardwareBadgeUi(
            kind = StationBadgeKind.BASE_WEIGHT,
            label = "${formatDecimal(baseInUnit)} ${primaryUnit.name}",
          ),
        )
      }
    }
    return StationPresetRowUi(
      id = preset.id,
      name = preset.name,
      equipmentCategory = preset.equipmentCategory,
      badges = badges,
      isSelected = preset.id == selectedId,
      isHidden = preset.isHidden,
    )
  }

  fun equipmentTypesForCategory(category: StationEquipmentCategory): Set<EquipmentType> =
    EquipmentType.entries.filterTo(LinkedHashSet()) { it.defaultStationCategory() == category }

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
