package me.fru1t.gitgood.infra.portability

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import me.fru1t.gitgood.core.contracts.settings.FullDataSnapshot
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.LegacyStationPresetMigration
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.model.StationPreset
import me.fru1t.gitgood.core.model.defaultStationCategory

/**
 * Normalizes legacy v1/v2 station preset IDs (`16 -> 12`), infers [Exercise.defaultImplementCount],
 * and backfills [StationEquipmentCategory] / [StationPreset.supportedEquipmentTypes] on imported
 * [FullDataSnapshot]s strictly prior to [SnapshotIntegrityValidator.validate].
 */
internal object PortabilityLegacyStationNormalizer {

  private data class BuiltInPresetMeta(
    val canonicalName: String,
    val category: StationEquipmentCategory,
    val supportedTypes: Set<EquipmentType>,
  )

  private val builtInPresetMeta: Map<String, BuiltInPresetMeta> = mapOf(
    "preset_barbell_standard" to BuiltInPresetMeta(
      canonicalName = "Barbell Standard",
      category = StationEquipmentCategory.BARBELLS,
      supportedTypes = setOf(EquipmentType.BARBELL, EquipmentType.TRAP_BAR, EquipmentType.OTHER),
    ),
    "preset_barbell_landmine" to BuiltInPresetMeta(
      canonicalName = "Barbell Landmine / Sleeve",
      category = StationEquipmentCategory.BARBELLS,
      supportedTypes = setOf(EquipmentType.BARBELL),
    ),
    "preset_ez_bar_standard" to BuiltInPresetMeta(
      canonicalName = "EZ-Bar Standard",
      category = StationEquipmentCategory.BARBELLS,
      supportedTypes = setOf(EquipmentType.EZ_BAR),
    ),
    "preset_dumbbell" to BuiltInPresetMeta(
      canonicalName = "Dumbbell",
      category = StationEquipmentCategory.DUMBBELLS,
      supportedTypes = setOf(EquipmentType.DUMBBELL, EquipmentType.OTHER),
    ),
    "preset_kettlebell" to BuiltInPresetMeta(
      canonicalName = "Kettlebell",
      category = StationEquipmentCategory.KETTLEBELLS,
      supportedTypes = setOf(EquipmentType.KETTLEBELL),
    ),
    "preset_cable_stack" to BuiltInPresetMeta(
      canonicalName = "Cable Stack (1:1 Pulley)",
      category = StationEquipmentCategory.CABLES,
      supportedTypes = setOf(EquipmentType.CABLE),
    ),
    "preset_cable_2to1" to BuiltInPresetMeta(
      canonicalName = "Cable (2:1 Pulley)",
      category = StationEquipmentCategory.CABLES,
      supportedTypes = setOf(EquipmentType.CABLE),
    ),
    "preset_pin_stack_machine" to BuiltInPresetMeta(
      canonicalName = "Pin-Stack Machine",
      category = StationEquipmentCategory.MACHINES,
      supportedTypes = setOf(EquipmentType.PIN_STACK_MACHINE),
    ),
    "preset_plate_loaded_machine" to BuiltInPresetMeta(
      canonicalName = "Plate-Loaded Machine / Sled",
      category = StationEquipmentCategory.MACHINES,
      supportedTypes = setOf(EquipmentType.PLATE_LOADED_MACHINE, EquipmentType.SLED),
    ),
    "preset_smith_machine" to BuiltInPresetMeta(
      canonicalName = "Smith Machine",
      category = StationEquipmentCategory.MACHINES,
      supportedTypes = setOf(EquipmentType.SMITH_MACHINE),
    ),
    "preset_plate_belt" to BuiltInPresetMeta(
      canonicalName = "Plate / Weight Belt (\u00B1 Added Load)",
      category = StationEquipmentCategory.BODYWEIGHT_BELT,
      supportedTypes = setOf(EquipmentType.BODYWEIGHT, EquipmentType.PLATE, EquipmentType.SUSPENSION),
    ),
    "preset_pneumatic" to BuiltInPresetMeta(
      canonicalName = "Pneumatic Machine (PSI)",
      category = StationEquipmentCategory.PNEUMATIC,
      supportedTypes = setOf(EquipmentType.PNEUMATIC_MACHINE),
    ),
  )

  fun normalize(
    snapshot: FullDataSnapshot,
    migratedJson: JsonObject? = null,
  ): FullDataSnapshot {
    val explicitImplementUuids = extractExercisesWithExplicitImplementCount(migratedJson)

    val normalizedExercises = snapshot.exercises.map { ex ->
      val legacyPresetId = ex.defaultStationPresetId
      val remappedPresetId = LegacyStationPresetMigration.remapId(legacyPresetId)
      val hasExplicitImplementCount = migratedJson != null && ex.uuid in explicitImplementUuids
      val resolvedImplementCount = when {
        legacyPresetId in LegacyStationPresetMigration.legacyDualPresetIds -> 2
        migratedJson != null && !hasExplicitImplementCount ->
          LegacyStationPresetMigration.inferImplementCount(legacyPresetId, ex.defaultLoadMode)
        migratedJson == null && ex.defaultImplementCount == 1 &&
          ex.defaultLoadMode == LoadMode.SYMMETRIC_PER_SIDE -> 2
        else -> ex.defaultImplementCount
      }
      ex.copy(
        defaultStationPresetId = remappedPresetId,
        defaultImplementCount = resolvedImplementCount,
      )
    }

    val normalizedTemplateItems = snapshot.templateItems.map { item ->
      val remappedOverride = LegacyStationPresetMigration.remapId(item.stationPresetOverrideId)
      if (remappedOverride == item.stationPresetOverrideId) {
        item
      } else {
        item.copy(stationPresetOverrideId = remappedOverride)
      }
    }

    val exerciseTypesByPresetId = normalizedExercises
      .mapNotNull { ex -> ex.defaultStationPresetId?.let { it to ex.equipmentType } }
      .groupBy({ it.first }, { it.second })
      .mapValues { (_, list) -> list.toSet() }

    val deduplicatedPresets = LinkedHashMap<String, StationPreset>(snapshot.stationPresets.size)
    for (preset in snapshot.stationPresets) {
      val remappedId = LegacyStationPresetMigration.remapId(preset.id) ?: preset.id
      val normalizedPreset = normalizePreset(
        preset = preset,
        remappedId = remappedId,
        referencedEquipmentTypes = exerciseTypesByPresetId[remappedId].orEmpty(),
      )
      val existing = deduplicatedPresets[remappedId]
      deduplicatedPresets[remappedId] = if (existing == null) {
        normalizedPreset
      } else {
        existing.copy(isHidden = existing.isHidden && normalizedPreset.isHidden)
      }
    }

    return snapshot.copy(
      stationPresets = deduplicatedPresets.values.toList(),
      exercises = normalizedExercises,
      templateItems = normalizedTemplateItems,
    )
  }

  private fun normalizePreset(
    preset: StationPreset,
    remappedId: String,
    referencedEquipmentTypes: Set<EquipmentType>,
  ): StationPreset {
    val builtIn = builtInPresetMeta[remappedId]
    val needsBackfill = preset.supportedEquipmentTypes.isEmpty()
    val resolvedName = if (preset.id != remappedId && builtIn != null) {
      builtIn.canonicalName
    } else {
      preset.name
    }
    if (!needsBackfill) {
      return preset.copy(id = remappedId, name = resolvedName)
    }
    if (builtIn != null) {
      return preset.copy(
        id = remappedId,
        name = resolvedName,
        equipmentCategory = builtIn.category,
        supportedEquipmentTypes = builtIn.supportedTypes,
      )
    }
    val (inferredCategory, inferredTypes) = inferCustomPresetMetadata(
      preset = preset,
      referencedEquipmentTypes = referencedEquipmentTypes,
    )
    return preset.copy(
      id = remappedId,
      name = resolvedName,
      equipmentCategory = inferredCategory,
      supportedEquipmentTypes = inferredTypes,
    )
  }

  private fun inferCustomPresetMetadata(
    preset: StationPreset,
    referencedEquipmentTypes: Set<EquipmentType>,
  ): Pair<StationEquipmentCategory, Set<EquipmentType>> {
    if (InputUnit.PSI in preset.stepsByUnit) {
      return StationEquipmentCategory.PNEUMATIC to setOf(EquipmentType.PNEUMATIC_MACHINE)
    }
    if (referencedEquipmentTypes.isNotEmpty()) {
      val category = if (preset.equipmentCategory != StationEquipmentCategory.OTHER) {
        preset.equipmentCategory
      } else {
        referencedEquipmentTypes.first().defaultStationCategory()
      }
      return category to referencedEquipmentTypes
    }
    val lower = preset.name.lowercase()
    return when {
      "dumbbell" in lower -> StationEquipmentCategory.DUMBBELLS to setOf(EquipmentType.DUMBBELL)
      "kettlebell" in lower -> StationEquipmentCategory.KETTLEBELLS to setOf(EquipmentType.KETTLEBELL)
      "cable" in lower -> StationEquipmentCategory.CABLES to setOf(EquipmentType.CABLE)
      "ez" in lower -> StationEquipmentCategory.BARBELLS to setOf(EquipmentType.EZ_BAR)
      "barbell" in lower -> StationEquipmentCategory.BARBELLS to setOf(EquipmentType.BARBELL, EquipmentType.TRAP_BAR)
      "smith" in lower -> StationEquipmentCategory.MACHINES to setOf(EquipmentType.SMITH_MACHINE)
      "machine" in lower || "sled" in lower ->
        StationEquipmentCategory.MACHINES to setOf(EquipmentType.PIN_STACK_MACHINE, EquipmentType.PLATE_LOADED_MACHINE)
      "belt" in lower || "plate" in lower ->
        StationEquipmentCategory.BODYWEIGHT_BELT to setOf(EquipmentType.BODYWEIGHT, EquipmentType.PLATE, EquipmentType.SUSPENSION)
      else -> preset.equipmentCategory to setOf(EquipmentType.OTHER)
    }
  }

  private fun extractExercisesWithExplicitImplementCount(rawJson: JsonObject?): Set<String> {
    val array = rawJson?.get("exercises") as? JsonArray ?: return emptySet()
    val result = HashSet<String>(array.size)
    for (element in array) {
      val obj = element as? JsonObject ?: continue
      if ("defaultImplementCount" in obj) {
        obj["uuid"]?.jsonPrimitive?.contentOrNull?.let(result::add)
      }
    }
    return result
  }
}
