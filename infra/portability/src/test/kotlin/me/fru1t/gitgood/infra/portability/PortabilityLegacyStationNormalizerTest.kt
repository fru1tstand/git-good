package me.fru1t.gitgood.infra.portability

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import me.fru1t.gitgood.core.contracts.common.AppResult
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.StationEquipmentCategory
import me.fru1t.gitgood.core.testing.common.FakeClockProvider
import me.fru1t.gitgood.core.testing.common.FakeDispatcherProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PortabilityLegacyStationNormalizerTest {

  @get:Rule
  val tempFolder = TemporaryFolder()

  private lateinit var gateway: DataFilePortabilityGatewayImpl

  @Before
  fun setUp() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    gateway = DataFilePortabilityGatewayImpl(
      context = context,
      dispatcherProvider = FakeDispatcherProvider(),
      clockProvider = FakeClockProvider(),
    )
  }

  @Test
  fun legacyV1BackupWithImplementSplitPresets_restoresCleanlyAndInfersImplementCount() = runTest {
    val legacyJson = """
      {
        "schemaVersion": 1,
        "exportedAtUtc": 1768478400000,
        "appVersion": "1.0.0",
        "stationPresets": [
          {
            "id": "preset_dumbbell_pair",
            "name": "Dumbbell Pair (Enter 1 DB)",
            "pulleyRatio": 1.0,
            "implementCount": 2,
            "baseWeightSi": 0.0,
            "stepsByUnit": { "LB": { "fine": 2.5, "large": 5.0 } }
          },
          {
            "id": "preset_dumbbell_single",
            "name": "Single Dumbbell",
            "pulleyRatio": 1.0,
            "implementCount": 1,
            "baseWeightSi": 0.0,
            "stepsByUnit": { "LB": { "fine": 2.5, "large": 5.0 } }
          },
          {
            "id": "preset_dual_cable",
            "name": "Dual Cable (2:1 Pulley, Enter 1 Stack)",
            "pulleyRatio": 0.5,
            "implementCount": 2,
            "baseWeightSi": 0.0,
            "stepsByUnit": { "LB": { "fine": 2.5, "large": 10.0 } }
          }
        ],
        "exerciseFamilies": [
          {
            "id": "fam_chest",
            "name": "Chest Press",
            "primaryMuscle": "CHEST",
            "reactiveDimension": "REPS",
            "defaultSubRegionShares": { "MID_CHEST": 1.0 }
          }
        ],
        "exercises": [
          {
            "uuid": "ex_db_press",
            "canonicalName": "Dumbbell Bench Press",
            "activeVersionId": "ex_db_press_v1",
            "movementVerb": "PRESS",
            "equipmentType": "DUMBBELL",
            "defaultLoadMode": "SYMMETRIC_PER_SIDE",
            "defaultStationPresetId": "preset_dumbbell_pair",
            "createdAtUtc": 1768478400000
          },
          {
            "uuid": "ex_cable_press",
            "canonicalName": "Cable Chest Press",
            "activeVersionId": "ex_cable_press_v1",
            "movementVerb": "PRESS",
            "equipmentType": "CABLE",
            "defaultLoadMode": "SYMMETRIC_PER_SIDE",
            "defaultStationPresetId": "preset_dual_cable",
            "createdAtUtc": 1768478400000
          }
        ],
        "exerciseVersions": [
          {
            "id": "ex_db_press_v1",
            "exerciseId": "ex_db_press",
            "versionNum": 1,
            "majorSubregionRatios": { "majorWeights": { "CHEST": 1.0 }, "subRegionShares": { "CHEST": { "MID_CHEST": 1.0 } } },
            "measurementProfile": { "id": "P01", "name": "Weight x Reps", "anchorDimension": "WEIGHT", "anchorUnitClass": "MASS_KG", "reactiveDimension": "REPS" },
            "familyId": "fam_chest",
            "systemicCostFactor": 1.0,
            "createdAtUtc": 1768478400000
          },
          {
            "id": "ex_cable_press_v1",
            "exerciseId": "ex_cable_press",
            "versionNum": 1,
            "majorSubregionRatios": { "majorWeights": { "CHEST": 1.0 }, "subRegionShares": { "CHEST": { "MID_CHEST": 1.0 } } },
            "measurementProfile": { "id": "P01", "name": "Weight x Reps", "anchorDimension": "WEIGHT", "anchorUnitClass": "MASS_KG", "reactiveDimension": "REPS" },
            "familyId": "fam_chest",
            "systemicCostFactor": 1.0,
            "createdAtUtc": 1768478400000
          }
        ],
        "workoutTemplates": [
          { "id": "tpl_1", "name": "Push", "createdAtUtc": 1768478400000, "updatedAtUtc": 1768478400000 }
        ],
        "templateItems": [
          {
            "id": "ti_1",
            "templateId": "tpl_1",
            "sortOrder": 0,
            "itemType": "EXACT_EXERCISE",
            "exerciseId": "ex_db_press",
            "targetSetCount": 3,
            "reactiveGoalMin": 8,
            "reactiveGoalMax": 12,
            "stationPresetOverrideId": "preset_dumbbell_pair"
          }
        ]
      }
    """.trimIndent()

    val file = tempFolder.newFile("legacy_v1_stations.json")
    file.writeText(legacyJson, Charsets.UTF_8)

    val result = gateway.readAndMigrateDataFile(Uri.fromFile(file).toString())
    assertTrue("Expected Ok snapshot, got $result", result is AppResult.Ok)
    val snapshot = (result as AppResult.Ok).value

    assertEquals(listOf("preset_dumbbell", "preset_cable_2to1"), snapshot.stationPresets.map { it.id })
    val dbPreset = snapshot.stationPresets.first { it.id == "preset_dumbbell" }
    assertEquals(StationEquipmentCategory.DUMBBELLS, dbPreset.equipmentCategory)
    assertTrue(EquipmentType.DUMBBELL in dbPreset.supportedEquipmentTypes)

    val cablePreset = snapshot.stationPresets.first { it.id == "preset_cable_2to1" }
    assertEquals(StationEquipmentCategory.CABLES, cablePreset.equipmentCategory)
    assertEquals(setOf(EquipmentType.CABLE), cablePreset.supportedEquipmentTypes)

    val dbEx = snapshot.exercises.first { it.uuid == "ex_db_press" }
    assertEquals("preset_dumbbell", dbEx.defaultStationPresetId)
    assertEquals(2, dbEx.defaultImplementCount)

    val cableEx = snapshot.exercises.first { it.uuid == "ex_cable_press" }
    assertEquals("preset_cable_2to1", cableEx.defaultStationPresetId)
    assertEquals(2, cableEx.defaultImplementCount)

    assertEquals("preset_dumbbell", snapshot.templateItems.single().stationPresetOverrideId)
  }
}
