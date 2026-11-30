package me.fru1t.gitgood.feature.datalab.deepdive

import java.util.Locale
import kotlin.math.abs
import me.fru1t.gitgood.core.contracts.datalab.SubRegionBalanceView
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleSubRegion

/** Pure Sub-Region target % validation and formatting helpers (`View 19`). */
internal object MuscleDeepDiveSubRegionHelper {

  private const val SUM_TOLERANCE = 0.01

  fun openEditor(
    muscleId: MajorMuscleGroup,
    balance: SubRegionBalanceView,
    storedShares: Map<MuscleSubRegion, Double>,
  ): SubRegionEditorUi {
    val regions = MuscleSubRegion.forGroup(muscleId)
    val rowShares = balance.rows.associate { it.subRegion to it.targetShare }
    val inputs = regions.map { region ->
      val share = rowShares[region] ?: storedShares[region] ?: region.defaultShare
      SubRegionTargetInputUi(
        subRegion = region,
        label = formatSubRegionName(region),
        pctText = formatDecimal(share * 100.0, 1),
      )
    }
    return validate(inputs)
  }

  fun updateInput(
    editor: SubRegionEditorUi,
    subRegion: MuscleSubRegion,
    pctText: String,
  ): SubRegionEditorUi {
    val updated = editor.inputs.map { input ->
      if (input.subRegion == subRegion) input.copy(pctText = pctText) else input
    }
    return validate(updated)
  }

  fun resetToDefaults(muscleId: MajorMuscleGroup): SubRegionEditorUi {
    val defaults = MuscleSubRegion.defaultSharesForGroup(muscleId)
    val inputs = MuscleSubRegion.forGroup(muscleId).map { region ->
      val share = defaults[region] ?: region.defaultShare
      SubRegionTargetInputUi(
        subRegion = region,
        label = formatSubRegionName(region),
        pctText = formatDecimal(share * 100.0, 1),
      )
    }
    return validate(inputs)
  }

  fun validate(inputs: List<SubRegionTargetInputUi>): SubRegionEditorUi {
    var sum = 0.0
    var hasFieldError = false
    val checked = inputs.map { input ->
      val parsed = input.pctText.trim().toDoubleOrNull()
      when {
        parsed == null || !parsed.isFinite() -> {
          hasFieldError = true
          input.copy(fieldError = "Enter a number (0–100)")
        }
        parsed < 0.0 || parsed > 100.0 -> {
          hasFieldError = true
          input.copy(fieldError = "Must be 0–100%")
        }
        else -> {
          sum += parsed
          input.copy(fieldError = null)
        }
      }
    }
    val sumValid = !hasFieldError && abs(sum - 100.0) <= SUM_TOLERANCE
    val sumError = when {
      hasFieldError -> "Fix invalid percentages before saving."
      !sumValid -> "Total is ${formatDecimal(sum, 1)}% — must equal exactly 100%."
      else -> null
    }
    return SubRegionEditorUi(
      inputs = checked,
      totalPct = sum,
      sumError = sumError,
      canSave = sumValid && checked.isNotEmpty(),
    )
  }

  fun toSharesMapOrNull(editor: SubRegionEditorUi): Map<MuscleSubRegion, Double>? {
    if (!editor.canSave) return null
    val parsed = LinkedHashMap<MuscleSubRegion, Double>(editor.inputs.size)
    for (input in editor.inputs) {
      val value = input.pctText.trim().toDoubleOrNull() ?: return null
      parsed[input.subRegion] = value / 100.0
    }
    val total = parsed.values.sum()
    if (abs(total - 1.0) > 0.001) return null
    return parsed
  }

  fun formatSubRegionName(region: MuscleSubRegion): String = when (region) {
    MuscleSubRegion.ZONE_2 -> "Zone 2"
    MuscleSubRegion.ZONE_3_4 -> "Zone 3–4"
    MuscleSubRegion.ZONE_5 -> "Zone 5"
    else -> region.name.split("_").joinToString(" ") { part ->
      part.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
    }
  }

  private fun formatDecimal(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "0"
    val formatted = String.format(Locale.US, "%.${decimals}f", value)
    return if (decimals > 0) formatted.trimEnd('0').trimEnd('.') else formatted
  }
}
