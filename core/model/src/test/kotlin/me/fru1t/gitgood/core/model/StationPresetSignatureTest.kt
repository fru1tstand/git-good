package me.fru1t.gitgood.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StationPresetSignatureTest {

  @Test
  fun hardwareSignatureMatchesEquivalentStationsDespiteNameHideOrFpNoise() {
    val base = StationPreset(
      id = "st-1",
      name = "Cable 2:1",
      pulleyRatio = 0.5,
      baseWeightSi = 2.5,
      stepsByUnit = mapOf(
        InputUnit.LB to UnitIncrementSteps(fine = 2.5, large = 10.0),
        InputUnit.KG to UnitIncrementSteps(fine = 1.25, large = 5.0),
      ),
      equipmentCategory = StationEquipmentCategory.CABLES,
      supportedEquipmentTypes = setOf(EquipmentType.CABLE),
      isHidden = false,
    )
    val equivalentHidden = base.copy(
      id = "st-2",
      name = "Renamed Cable Stack",
      pulleyRatio = 0.500001,
      baseWeightSi = 2.5001,
      stepsByUnit = mapOf(
        InputUnit.LB to UnitIncrementSteps(fine = 2.5001, large = 10.0),
        InputUnit.KG to UnitIncrementSteps(fine = 1.25, large = 5.0001),
      ),
      isHidden = true,
    )
    assertEquals(base.hardwareSignature(), equivalentHidden.hardwareSignature())

    val differentPulley = base.copy(pulleyRatio = 1.0)
    val differentBaseWeight = base.copy(baseWeightSi = 5.0)
    val differentStep = base.copy(
      stepsByUnit = base.stepsByUnit + (InputUnit.LB to UnitIncrementSteps(fine = 5.0, large = 10.0)),
    )
    val differentEquip = base.copy(supportedEquipmentTypes = setOf(EquipmentType.CABLE, EquipmentType.OTHER))

    assertNotEquals(base.hardwareSignature(), differentPulley.hardwareSignature())
    assertNotEquals(base.hardwareSignature(), differentBaseWeight.hardwareSignature())
    assertNotEquals(base.hardwareSignature(), differentStep.hardwareSignature())
    assertNotEquals(base.hardwareSignature(), differentEquip.hardwareSignature())
  }

  @Test
  fun supportsEquipmentAndCategoryMappingAreConsistent() {
    assertEquals(StationEquipmentCategory.BARBELLS, EquipmentType.EZ_BAR.defaultStationCategory())
    assertEquals(StationEquipmentCategory.MACHINES, EquipmentType.SLED.defaultStationCategory())
    assertEquals(StationEquipmentCategory.PNEUMATIC, EquipmentType.PNEUMATIC_MACHINE.defaultStationCategory())
    assertEquals(StationEquipmentCategory.BODYWEIGHT_BELT, EquipmentType.SUSPENSION.defaultStationCategory())
    assertEquals(StationEquipmentCategory.OTHER, EquipmentType.TREADMILL.defaultStationCategory())

    val strictPreset = StationPreset(
      id = "st-ez",
      name = "EZ-Bar",
      equipmentCategory = StationEquipmentCategory.BARBELLS,
      supportedEquipmentTypes = setOf(EquipmentType.EZ_BAR),
    )
    assertTrue(strictPreset.supportsEquipment(EquipmentType.EZ_BAR))
    assertFalse(strictPreset.supportsEquipment(EquipmentType.BARBELL))

    val fallbackPreset = StationPreset(
      id = "st-fallback",
      name = "Legacy Barbell",
      equipmentCategory = StationEquipmentCategory.BARBELLS,
      supportedEquipmentTypes = emptySet(),
    )
    assertTrue(fallbackPreset.supportsEquipment(EquipmentType.BARBELL))
    assertFalse(fallbackPreset.supportsEquipment(EquipmentType.DUMBBELL))
  }

  @Test
  fun legacyStationPresetMigrationRemapsAllEightIdsAndInfersImplementCount() {
    assertEquals("preset_dumbbell", LegacyStationPresetMigration.remapId("preset_dumbbell_pair"))
    assertEquals("preset_dumbbell", LegacyStationPresetMigration.remapId("preset_dumbbell_single"))
    assertEquals("preset_kettlebell", LegacyStationPresetMigration.remapId("preset_kettlebell_pair"))
    assertEquals("preset_kettlebell", LegacyStationPresetMigration.remapId("preset_kettlebell_single"))
    assertEquals("preset_cable_2to1", LegacyStationPresetMigration.remapId("preset_dual_cable"))
    assertEquals("preset_cable_2to1", LegacyStationPresetMigration.remapId("preset_single_cable"))
    assertEquals("preset_pneumatic", LegacyStationPresetMigration.remapId("preset_pneumatic_single"))
    assertEquals("preset_pneumatic", LegacyStationPresetMigration.remapId("preset_pneumatic_dual"))
    assertEquals("custom_station", LegacyStationPresetMigration.remapId("custom_station"))
    assertNull(LegacyStationPresetMigration.remapId(null))

    assertEquals(2, LegacyStationPresetMigration.inferImplementCount("preset_dumbbell_pair", LoadMode.INDEPENDENT_PER_SIDE))
    assertEquals(2, LegacyStationPresetMigration.inferImplementCount(null, LoadMode.SYMMETRIC_PER_SIDE))
    assertEquals(1, LegacyStationPresetMigration.inferImplementCount("preset_dumbbell_single", LoadMode.INDEPENDENT_PER_SIDE))
    assertEquals(1, LegacyStationPresetMigration.inferImplementCount("preset_barbell_standard", LoadMode.COMBINED_BILATERAL))
  }
}
