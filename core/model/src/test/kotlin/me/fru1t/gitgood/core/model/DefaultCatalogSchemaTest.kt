package me.fru1t.gitgood.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultCatalogSchemaTest {

  @Test
  fun standardMeasurementProfilesExposeP01ThroughP12WithValidHelpers() {
    assertEquals(12, MeasurementProfile.STANDARD_PROFILES.size)
    for (i in 1..12) {
      val id = "P${i.toString().padStart(2, '0')}"
      val prof = MeasurementProfile.byId(id)
      assertNotNull("Expected profile $id", prof)
      assertEquals(id, prof!!.id)
    }
    assertTrue(MeasurementProfile.P06.isSteadyStateCardio)
    assertTrue(MeasurementProfile.P07.isSteadyStateCardio)
    assertTrue(MeasurementProfile.P08.isSteadyStateCardio)
    assertTrue(MeasurementProfile.P09.isSteadyStateCardio)
    assertTrue(MeasurementProfile.P10.isSteadyStateCardio)
    assertFalse(MeasurementProfile.P01.isSteadyStateCardio)
    assertFalse(MeasurementProfile.P05.isSteadyStateCardio)
    assertTrue(MeasurementProfile.P05.isCycleConditioning)
  }

  @Test
  fun defaultCatalogParserDecodesSyntheticCatalogAndStarterPlans() {
    val catalogJson = """
      {
        "schemaVersion": 3,
        "stationPresets": [
          {
            "id": "preset_barbell_standard",
            "name": "Barbell Standard",
            "pulleyRatio": 1.0,
            "baseWeightSi": 0.0,
            "equipmentCategory": "BARBELLS",
            "supportedEquipmentTypes": ["BARBELL", "TRAP_BAR"],
            "stepsByUnit": {
              "LB": { "fine": 5.0, "large": 50.0 },
              "KG": { "fine": 2.5, "large": 20.0 }
            }
          }
        ],
        "measurementProfiles": [
          {
            "id": "P01",
            "name": "Weight × Reps",
            "anchorDimension": "WEIGHT",
            "anchorUnitClass": "MASS_KG",
            "reactiveDimension": "REPS",
            "pinnedTrackedDimensions": []
          }
        ],
        "exerciseFamilies": [
          {
            "id": "fam_horizontal_chest_press",
            "name": "Chest Press",
            "primaryMuscle": "CHEST",
            "reactiveDimension": "REPS",
            "defaultSubRegionShares": {
              "MID_CHEST": 0.65,
              "UPPER_CHEST": 0.2,
              "LOWER_CHEST": 0.15
            }
          }
        ],
        "exercises": [
          {
            "id": "ex_barbell_bench_press",
            "uuid": "00000000-0000-4000-8000-000000000003",
            "canonicalName": "Barbell Bench Press",
            "familyId": "fam_horizontal_chest_press",
            "measurementProfileId": "P01",
            "equipmentType": "BARBELL",
            "defaultStationPresetId": "preset_barbell_standard",
            "defaultLoadMode": "COMBINED_BILATERAL",
            "bodyweightFraction": 0.0,
            "fixtures": ["FLAT_BENCH"],
            "movementVerb": "PRESS",
            "muscleCredits": { "CHEST": 1.0, "SHOULDERS": 0.5, "TRICEPS": 0.5 },
            "subRegionOverrides": null,
            "setupNotes": "Synthetic cue",
            "defaultRestSeconds": 120,
            "systemicCostFactor": 1.4,
            "enabledByDefault": true,
            "aliases": ["Flat Bench Press"],
            "defaultImplementCount": 1
          }
        ]
      }
    """.trimIndent()

    val catalog = DefaultCatalogParser.parseCatalog(catalogJson)
    assertEquals(3, catalog.schemaVersion)
    val preset = catalog.stationPresets.single().toDomain()
    assertEquals(5.0, preset.stepsFor(InputUnit.LB).fine, 1e-9)
    assertEquals(50.0, preset.stepsFor(InputUnit.LB).large!!, 1e-9)
    assertEquals(StationEquipmentCategory.BARBELLS, preset.equipmentCategory)
    assertTrue(preset.supportsEquipment(EquipmentType.BARBELL))
    assertFalse(preset.supportsEquipment(EquipmentType.DUMBBELL))
    val family = catalog.exerciseFamilies.single().toDomain()
    val (ex, ver) = catalog.exercises.single().toExerciseAndVersion(
      family = family,
      profile = catalog.measurementProfiles.single(),
      createdAtUtc = 1_700_000_000_000L,
    )
    assertEquals("ex_barbell_bench_press", ex.catalogSlug)
    assertEquals(listOf(FixtureTag.FLAT_BENCH), ex.fixtures)
    assertEquals(1, ex.defaultImplementCount)
    assertTrue(ver.majorSubregionRatios.isValid())

    val plansJson = """
      {
        "schemaVersion": 1,
        "workouts": [
          {
            "id": "wkt_1",
            "name": "Synthetic Workout",
            "items": [
              {
                "itemType": "EXACT_EXERCISE",
                "exerciseSlug": "ex_barbell_bench_press",
                "targetSetCount": 4,
                "reactiveGoalMin": 6,
                "reactiveGoalMax": 8,
                "warmupSetCount": 1,
                "restSecondsOverride": 120,
                "supersetGroupId": null,
                "targetZone": null
              }
            ]
          }
        ],
        "rotations": [
          {
            "id": "rot_1",
            "name": "Synthetic Rotation",
            "perMuscleFocusOverrides": {},
            "workoutIds": ["wkt_1"],
            "enabledByDefault": true
          }
        ]
      }
    """.trimIndent()

    val plans = DefaultCatalogParser.parseStarterPlans(plansJson)
    assertEquals(1, plans.schemaVersion)
    assertEquals(1, plans.workouts.size)
    assertEquals(1, plans.rotations.size)
  }
}
