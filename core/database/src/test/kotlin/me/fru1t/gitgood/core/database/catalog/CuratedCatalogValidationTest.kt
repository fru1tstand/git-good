package me.fru1t.gitgood.core.database.catalog

import java.io.File
import java.util.UUID
import kotlin.math.abs
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MajorSubregionRatios
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.StationPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure-JVM schema and domain-invariant validator for `curated_exercises.json`. */
class CuratedCatalogValidationTest {

  private val json = Json { ignoreUnknownKeys = false }

  @Test
  fun catalogSatisfiesSchemaAndDomainInvariants() {
    val catalog = loadCatalog()
    assertEquals(1, catalog.catalogVersion)
    assertTrue("Expected station presets", catalog.stationPresets.isNotEmpty())
    assertTrue("Expected exercise families", catalog.families.isNotEmpty())
    assertTrue(
      "Expected 200..250 exercises, found ${catalog.exercises.size}",
      catalog.exercises.size in 200..250,
    )

    val presetIds = catalog.stationPresets.map { it.id }.toSet()
    assertEquals("Station preset IDs must be unique", catalog.stationPresets.size, presetIds.size)
    catalog.stationPresets.forEach { preset ->
      assertTrue("Preset ${preset.id} pulleyRatio > 0", preset.pulleyRatio > 0.0)
      assertTrue("Preset ${preset.id} incrementStep > 0", preset.incrementStep > 0.0)
    }

    val familiesById = catalog.families.associateBy { it.id }
    assertEquals("Family IDs must be unique", catalog.families.size, familiesById.size)

    validateExercises(catalog.exercises, familiesById, presetIds)
    validateCoverageAndDefaults(catalog.exercises)
  }

  private fun validateExercises(
    exercises: List<SeedExerciseDto>,
    familiesById: Map<String, ExerciseFamily>,
    presetIds: Set<String>,
  ) {
    val uuids = HashSet<UUID>(exercises.size)
    val names = HashSet<String>(exercises.size)

    exercises.forEach { ex ->
      val parsedUuid = UUID.fromString(ex.uuid)
      assertTrue("Duplicate UUID: ${ex.uuid}", uuids.add(parsedUuid))

      val normalizedName = ex.canonicalName.trim().lowercase()
      assertTrue("Blank canonicalName for ${ex.uuid}", normalizedName.isNotEmpty())
      assertTrue("Duplicate canonicalName: ${ex.canonicalName}", names.add(normalizedName))

      val family = familiesById[ex.familyId]
      assertTrue("Unknown familyId ${ex.familyId} on ${ex.canonicalName}", family != null)
      assertEquals(
        "ReactiveDimension mismatch on ${ex.canonicalName}",
        family!!.reactiveDimension,
        ex.measurementProfile.reactiveDimension,
      )

      ex.defaultStationPresetId?.let { presetId ->
        assertTrue("Unknown presetId $presetId on ${ex.canonicalName}", presetId in presetIds)
      }

      assertTrue(
        "systemicCostFactor out of 0.5..2.0 on ${ex.canonicalName}: ${ex.systemicCostFactor}",
        ex.systemicCostFactor in 0.5..2.0,
      )

      assertTrue(
        "Invalid majorSubregionRatios on ${ex.canonicalName}",
        ex.majorSubregionRatios.isValid(),
      )
      assertEquals(
        "Every credited major muscle must declare subRegionShares on ${ex.canonicalName}",
        ex.majorSubregionRatios.majorWeights.keys,
        ex.majorSubregionRatios.subRegionShares.keys,
      )
    }
  }

  private fun validateCoverageAndDefaults(exercises: List<SeedExerciseDto>) {
    val coveredPrimaryMuscles = mutableSetOf<MajorMuscleGroup>()
    val coveredSubRegions = mutableSetOf<MuscleSubRegion>()
    val coveredVerbs = mutableSetOf<MovementVerb>()
    val coveredEquipment = mutableSetOf<EquipmentType>()
    val coveredReactive = mutableSetOf<ReactiveDimension>()
    val enabledPrimaryCounts = MajorMuscleGroup.entries.associateWith { 0 }.toMutableMap()

    exercises.forEach { ex ->
      coveredVerbs += ex.movementVerb
      coveredEquipment += ex.equipmentType
      coveredReactive += ex.measurementProfile.reactiveDimension

      ex.majorSubregionRatios.majorWeights.forEach { (muscle, weight) ->
        if (abs(weight - MajorSubregionRatios.PRIMARY_WEIGHT) <= MajorSubregionRatios.DEFAULT_EPSILON) {
          coveredPrimaryMuscles += muscle
          if (!ex.isHidden) {
            enabledPrimaryCounts[muscle] = enabledPrimaryCounts.getValue(muscle) + 1
          }
        }
      }
      ex.majorSubregionRatios.subRegionShares.values.forEach { shares ->
        shares.forEach { (subRegion, share) ->
          if (share > 0.0) coveredSubRegions += subRegion
        }
      }
    }

    assertEquals("All 9 MajorMuscleGroups must have primary exercises", MajorMuscleGroup.entries.toSet(), coveredPrimaryMuscles)

    val requiredSubRegions = MuscleSubRegion.entries.filter { it.defaultShare > 0.0 }.toSet()
    val missingSubRegions = requiredSubRegions - coveredSubRegions
    assertTrue("Missing required sub-regions: $missingSubRegions", missingSubRegions.isEmpty())

    assertEquals("All MovementVerbs must be covered", MovementVerb.entries.toSet(), coveredVerbs)

    val requiredEquipment = setOf(
      EquipmentType.BARBELL, EquipmentType.DUMBBELL, EquipmentType.CABLE, EquipmentType.MACHINE,
      EquipmentType.BODYWEIGHT, EquipmentType.KETTLEBELL, EquipmentType.SMITH_MACHINE,
      EquipmentType.EZ_BAR, EquipmentType.TRAP_BAR, EquipmentType.BAND, EquipmentType.CARDIO_MACHINE,
      EquipmentType.SLED, EquipmentType.SANDBAG, EquipmentType.SUSPENSION,
    )
    assertTrue("Missing equipment types: ${requiredEquipment - coveredEquipment}", coveredEquipment.containsAll(requiredEquipment))

    assertEquals("All 4 ReactiveDimensions must be covered", ReactiveDimension.entries.toSet(), coveredReactive)
    assertTrue("Expected bodyweight-relative exercises", exercises.any { it.isBodyweightRelative })
    assertTrue("Expected pneumatic PSI exercises", exercises.any { it.measurementProfile.anchorUnitClass == AnchorUnitClass.PRESSURE_PSI })
    assertTrue("Expected pinned-tuple exercises", exercises.any { it.measurementProfile.pinnedTrackedDimensions.isNotEmpty() })

    MajorMuscleGroup.entries.forEach { muscle ->
      val enabledCount = enabledPrimaryCounts.getValue(muscle)
      assertTrue(
        "Enabled primary count for $muscle must be in 5..10, was $enabledCount",
        enabledCount in 5..10,
      )
    }

    val allSearchTerms = exercises.flatMap { listOf(it.canonicalName) + it.synonyms }.toSet()
    listOf(
      "Flat Barbell Bench Press",
      "Lat Pulldown",
      "Pull Up",
      "Chin Up",
      "Overhead Press",
      "Barbell Row",
      "Romanian Deadlift",
      "Running (Outdoor)",
    ).forEach { expectedTerm ->
      assertTrue("Missing FitNotes-friendly term: $expectedTerm", expectedTerm in allSearchTerms)
    }
  }

  private fun loadCatalog(): SeedCatalogDto {
    val candidates = listOf(
      File("src/main/assets/catalog/curated_exercises.json"),
      File("core/database/src/main/assets/catalog/curated_exercises.json"),
    )
    val file = candidates.firstOrNull { it.exists() }
      ?: error("Could not find curated_exercises.json in ${candidates.map { it.absolutePath }}")
    return json.decodeFromString(SeedCatalogDto.serializer(), file.readText(Charsets.UTF_8))
  }

  @Serializable
  private data class SeedCatalogDto(
    val catalogVersion: Int,
    val stationPresets: List<StationPreset>,
    val families: List<ExerciseFamily>,
    val exercises: List<SeedExerciseDto>,
  )

  @Serializable
  private data class SeedExerciseDto(
    val uuid: String,
    val canonicalName: String,
    val synonyms: List<String>,
    val familyId: String,
    val movementVerb: MovementVerb,
    val equipmentType: EquipmentType,
    val isHidden: Boolean,
    val isBodyweightRelative: Boolean,
    val setupNotes: String? = null,
    val defaultRestSeconds: Int? = null,
    val defaultStationPresetId: String? = null,
    val systemicCostFactor: Double,
    val measurementProfile: MeasurementProfile,
    val majorSubregionRatios: MajorSubregionRatios,
  )
}
