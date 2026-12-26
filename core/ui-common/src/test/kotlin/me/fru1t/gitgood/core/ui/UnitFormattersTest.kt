package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.UnitSystem
import org.junit.Assert.assertEquals
import org.junit.Test

class UnitFormattersTest {

  @Test
  fun formatWeight_localizesImperialAndMetric() {
    val kg = SiConversions.lbToKg(135.0)
    assertEquals("135 lb", UnitFormatters.formatWeight(kg, UnitSystem.IMPERIAL))
    assertEquals("61.2 kg", UnitFormatters.formatWeight(kg, UnitSystem.METRIC))
    assertEquals("100 kg", UnitFormatters.formatWeight(100.0, UnitSystem.METRIC))
  }

  @Test
  fun formatDistance_localizesImperialAndMetric() {
    val fiveMilesMeters = SiConversions.milesToMeters(5.0)
    assertEquals("5 mi", UnitFormatters.formatDistance(fiveMilesMeters, UnitSystem.IMPERIAL))
    assertEquals("8.05 km", UnitFormatters.formatDistance(fiveMilesMeters, UnitSystem.METRIC))
    assertEquals("10 km", UnitFormatters.formatDistance(10_000.0, UnitSystem.METRIC))
  }

  @Test
  fun formatDuration_formatsMinutesSecondsAndHours() {
    assertEquals("00:00", UnitFormatters.formatDuration(0))
    assertEquals("00:45", UnitFormatters.formatDuration(45))
    assertEquals("01:30", UnitFormatters.formatDuration(90))
    assertEquals("1:05:09", UnitFormatters.formatDuration(3909))
    assertEquals("02:00", UnitFormatters.formatDurationMs(120_500L))
  }

  @Test
  fun formatInputValue_handlesAllStationInputUnits() {
    assertEquals("135 lb", UnitFormatters.formatInputValue(135.0, InputUnit.LB))
    assertEquals("60 kg", UnitFormatters.formatInputValue(60.0, InputUnit.KG))
    assertEquals("25.5 psi", UnitFormatters.formatInputValue(25.5, InputUnit.PSI))
    assertEquals("Level 8", UnitFormatters.formatInputValue(8.0, InputUnit.LEVEL))
  }

  @Test
  fun formatAchievementDescription_localizesMassAndDistanceAchievements() {
    val heavyHauler = AchievementCatalog.byId(AchievementId.HEAVY_HAULER)
    assertEquals(
      "Move 100k lb of quarterly effective tonnage.",
      UnitFormatters.formatAchievementDescription(heavyHauler, UnitSystem.IMPERIAL),
    )
    assertEquals(
      "Move 45k kg of quarterly effective tonnage.",
      UnitFormatters.formatAchievementDescription(heavyHauler, UnitSystem.METRIC),
    )

    val imGonnaBe = AchievementCatalog.byId(AchievementId.IM_GONNA_BE)
    assertEquals(
      "Log 500 mi of cardio distance.",
      UnitFormatters.formatAchievementDescription(imGonnaBe, UnitSystem.IMPERIAL),
    )
    assertEquals(
      "Log 800 km of cardio distance.",
      UnitFormatters.formatAchievementDescription(imGonnaBe, UnitSystem.METRIC),
    )

    val firstCommit = AchievementCatalog.byId(AchievementId.FIRST_COMMIT)
    assertEquals(
      firstCommit.description,
      UnitFormatters.formatAchievementDescription(firstCommit, UnitSystem.IMPERIAL),
    )
  }

  @Test
  fun anchorAndReactiveUnitLabels_mapAllDimensions() {
    assertEquals("lb", UnitFormatters.anchorUnitLabel(AnchorDimension.LOAD, InputUnit.LB))
    assertEquals("kg", UnitFormatters.anchorUnitLabel(AnchorDimension.LOAD, InputUnit.KG))
    assertEquals("psi", UnitFormatters.anchorUnitLabel(AnchorDimension.RESISTANCE_PSI, InputUnit.PSI))
    assertEquals("Level", UnitFormatters.anchorUnitLabel(AnchorDimension.LEVEL, InputUnit.LEVEL))
    assertEquals("mi", UnitFormatters.anchorUnitLabel(AnchorDimension.DISTANCE, InputUnit.LB, UnitSystem.IMPERIAL))
    assertEquals("km", UnitFormatters.anchorUnitLabel(AnchorDimension.DISTANCE, InputUnit.KG, UnitSystem.METRIC))
    assertEquals("mph", UnitFormatters.anchorUnitLabel(AnchorDimension.SPEED, InputUnit.LB, UnitSystem.IMPERIAL))
    assertEquals("km/h", UnitFormatters.anchorUnitLabel(AnchorDimension.SPEED, InputUnit.KG, UnitSystem.METRIC))
    assertEquals("reps", UnitFormatters.reactiveUnitLabel(ReactiveDimension.REPS))
    assertEquals("s", UnitFormatters.reactiveUnitLabel(ReactiveDimension.DURATION))
    assertEquals("mi", UnitFormatters.reactiveUnitLabel(ReactiveDimension.DISTANCE, UnitSystem.IMPERIAL))
    assertEquals("cycles", UnitFormatters.reactiveUnitLabel(ReactiveDimension.CYCLES))
  }
}
