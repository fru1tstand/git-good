package me.fru1t.gitgood.core.model

import kotlin.math.roundToLong

/**
 * Normalized hardware-math signature used to deduplicate [StationPreset] creation across
 * active and hidden stations without false positives from floating-point jitter or display names.
 */
data class StationPresetSignature(
  val equipmentCategory: StationEquipmentCategory,
  val supportedEquipmentTypes: Set<EquipmentType>,
  val pulleyRatioTenThousandths: Long,
  val baseWeightGrams: Long,
  val stepsMilliByUnit: Map<InputUnit, Pair<Long, Long?>>,
)

/** Computes the normalized [StationPresetSignature] for this [StationPreset]. */
fun StationPreset.hardwareSignature(): StationPresetSignature = StationPresetSignature(
  equipmentCategory = equipmentCategory,
  supportedEquipmentTypes = supportedEquipmentTypes,
  pulleyRatioTenThousandths = (pulleyRatio * 10_000.0).roundToLong(),
  baseWeightGrams = (baseWeightSi * 1_000.0).roundToLong(),
  stepsMilliByUnit = stepsByUnit.mapValues { (_, steps) ->
    (steps.fine * 1_000.0).roundToLong() to steps.large?.let { (it * 1_000.0).roundToLong() }
  },
)

/**
 * Canonical mapping from legacy v1/v2 implement-split built-in station preset IDs to the
 * 12 pure-hardware presets (`schemaVersion: 3`), shared by `:core:database`,
 * `:infra:portability`, and `:tools:sim`.
 */
object LegacyStationPresetMigration {
  val idRemap: Map<String, String> = mapOf(
    "preset_dumbbell_pair" to "preset_dumbbell",
    "preset_dumbbell_single" to "preset_dumbbell",
    "preset_kettlebell_pair" to "preset_kettlebell",
    "preset_kettlebell_single" to "preset_kettlebell",
    "preset_dual_cable" to "preset_cable_2to1",
    "preset_single_cable" to "preset_cable_2to1",
    "preset_pneumatic_single" to "preset_pneumatic",
    "preset_pneumatic_dual" to "preset_pneumatic",
  )

  val legacyDualPresetIds: Set<String> = setOf(
    "preset_dumbbell_pair",
    "preset_kettlebell_pair",
    "preset_dual_cable",
    "preset_pneumatic_dual",
  )

  fun remapId(presetId: String?): String? = presetId?.let { idRemap[it] ?: it }

  fun inferImplementCount(legacyPresetId: String?, loadMode: LoadMode): Int = when {
    legacyPresetId in legacyDualPresetIds -> 2
    loadMode == LoadMode.SYMMETRIC_PER_SIDE -> 2
    else -> 1
  }
}
