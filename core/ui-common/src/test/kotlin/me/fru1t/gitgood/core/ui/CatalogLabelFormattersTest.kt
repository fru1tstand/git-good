package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.FixtureTag
import me.fru1t.gitgood.core.model.LoadMode
import me.fru1t.gitgood.core.model.MuscleCreditTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogLabelFormattersTest {

  @Test
  fun equipmentType_displayLabel_coversAll24ValuesWithoutRawUnderscores() {
    assertEquals(24, EquipmentType.entries.size)
    EquipmentType.entries.forEach { equipment ->
      val label = equipment.displayLabel()
      assertTrue("Expected non-blank label for $equipment", label.isNotBlank())
      assertFalse("Expected no raw underscores in '$label'", label.contains('_'))
    }
    assertEquals("Pin-Stack Machine", EquipmentType.PIN_STACK_MACHINE.displayLabel())
    assertEquals("Plate-Loaded Machine", EquipmentType.PLATE_LOADED_MACHINE.displayLabel())
    assertEquals("Pneumatic Machine", EquipmentType.PNEUMATIC_MACHINE.displayLabel())
    assertEquals("Rowing Machine", EquipmentType.ROWING_MACHINE.displayLabel())
    assertEquals("Ski Machine", EquipmentType.SKI_MACHINE.displayLabel())
    assertEquals("Stationary Bike", EquipmentType.STATIONARY_BIKE.displayLabel())
    assertEquals("Air Bike", EquipmentType.AIR_BIKE.displayLabel())
    assertEquals("Stair Climber", EquipmentType.STAIR_CLIMBER.displayLabel())
    assertTrue(EquipmentType.ROWING_MACHINE.is500mErgDefault())
    assertTrue(EquipmentType.SKI_MACHINE.is500mErgDefault())
    assertFalse(EquipmentType.TREADMILL.is500mErgDefault())
  }

  @Test
  fun fixtureTag_loadMode_cardioZone_andMuscleCreditTier_labelsAreHumanFriendly() {
    assertEquals(9, FixtureTag.entries.size)
    FixtureTag.entries.forEach { tag ->
      val label = tag.displayLabel()
      assertTrue(label.isNotBlank())
      assertFalse(label.contains('_'))
    }
    assertEquals("Pull-Up Bar", FixtureTag.PULL_UP_BAR.displayLabel())
    assertEquals("Back Extension Bench", FixtureTag.BACK_EXTENSION_BENCH.displayLabel())

    assertEquals("Combined Bilateral", LoadMode.COMBINED_BILATERAL.displayLabel())
    assertEquals("Symmetric (Per Side)", LoadMode.SYMMETRIC_PER_SIDE.displayLabel())
    assertEquals("Independent (L/R)", LoadMode.INDEPENDENT_PER_SIDE.displayLabel())
    assertEquals("Whole Body", LoadMode.WHOLE_BODY.displayLabel())

    assertEquals("Zone 2 (Aerobic)", CardioZone.ZONE_2.displayLabel())
    assertEquals("Z2", CardioZone.ZONE_2.shortLabel())
    assertEquals("Z3–Z4", CardioZone.ZONE_3_4.shortLabel())
    assertEquals("Z5", CardioZone.ZONE_5.shortLabel())

    assertEquals("Primary - 1.0x", MuscleCreditTier.PRIMARY.displayLabel())
    assertEquals("Synergist - 0.5x", MuscleCreditTier.SYNERGIST.displayLabel())
    assertEquals("Stabilizer - 0.25x", MuscleCreditTier.STABILIZER.displayLabel())
  }

  @Test
  fun deriveVariantChipLabel_stripsFamilyWordsAndPreservesQualifiers() {
    assertEquals(
      "Plate-Loaded",
      deriveVariantChipLabel("Incline Plate-Loaded Chest Press", "Incline Chest Press"),
    )
    assertEquals(
      "Dumbbell (1-hand)",
      deriveVariantChipLabel("Dumbbell Row (1-hand)", "Horizontal Row"),
    )
    assertEquals(
      "Standing (1-leg)",
      deriveVariantChipLabel("Standing Calf Raise (1-leg)", "Calf Raise"),
    )
    assertEquals(
      "Cable (1-hand)",
      deriveVariantChipLabel("Cable Rear Delt Fly (1-hand)", "Rear Delt Fly"),
    )
    assertEquals("Squat", deriveVariantChipLabel("Squat", "Squat"))
    assertEquals("Pull-Up", deriveVariantChipLabel("Pull-Up", "Vertical Pull"))
    assertEquals("", deriveVariantChipLabel("", "Squat"))
  }
}
