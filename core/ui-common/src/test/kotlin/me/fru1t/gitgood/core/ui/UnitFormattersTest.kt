package me.fru1t.gitgood.core.ui

import me.fru1t.gitgood.core.model.AchievementCatalog
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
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
  fun formatDistance_andShortDistance_localizeImperialAndMetric() {
    val fiveMilesMeters = SiConversions.milesToMeters(5.0)
    assertEquals("5 mi", UnitFormatters.formatDistance(fiveMilesMeters, UnitSystem.IMPERIAL))
    assertEquals("8.05 km", UnitFormatters.formatDistance(fiveMilesMeters, UnitSystem.METRIC))
    assertEquals("10 km", UnitFormatters.formatDistance(10_000.0, UnitSystem.METRIC))

    assertEquals("131 ft", UnitFormatters.formatShortDistance(40.0, UnitSystem.IMPERIAL))
    assertEquals("40 m", UnitFormatters.formatShortDistance(40.0, UnitSystem.METRIC))
  }

  @Test
  fun formatDurationAndMmSs_formatsMinutesSecondsAndHours() {
    assertEquals("00:00", UnitFormatters.formatDuration(0))
    assertEquals("00:45", UnitFormatters.formatDurationMmSs(45))
    assertEquals("01:30", UnitFormatters.formatDurationMmSs(90))
    assertEquals("12:00", UnitFormatters.formatDurationMmSs(720L))
    assertEquals("1:05:09", UnitFormatters.formatDuration(3909))
    assertEquals("02:00", UnitFormatters.formatDurationMs(120_500L))
  }

  @Test
  fun formatPace_formatsMileKmAnd500mPaces() {
    val eightFifteenMileMps = SiConversions.paceSecPerMileToSpeedMps(495.0)
    assertEquals("8:15 /mi", UnitFormatters.formatPace(eightFifteenMileMps, UnitSystem.IMPERIAL))
    assertEquals("5:08 /km", UnitFormatters.formatPace(eightFifteenMileMps, UnitSystem.METRIC))

    val twoOhFiveErgMps = SiConversions.paceSecPer500mToSpeedMps(125.0)
    assertEquals(
      "2:05 /500m",
      UnitFormatters.formatPace(twoOhFiveErgMps, UnitSystem.IMPERIAL, is500mErg = true),
    )
    assertEquals("—", UnitFormatters.formatPace(0.0, UnitSystem.IMPERIAL))
    assertEquals("—", UnitFormatters.formatPace(Double.NaN, UnitSystem.METRIC))
  }

  @Test
  fun formatInputValue_handlesAllStationInputUnits() {
    assertEquals("135 lb", UnitFormatters.formatInputValue(135.0, InputUnit.LB))
    assertEquals("60 kg", UnitFormatters.formatInputValue(60.0, InputUnit.KG))
    assertEquals("25.5 psi", UnitFormatters.formatInputValue(25.5, InputUnit.PSI))
    assertEquals("Int 8", UnitFormatters.formatInputValue(8.0, InputUnit.INTENSITY))
  }

  @Test
  fun formatAnchorValue_handlesAllMeasurementProfilesWithoutWeightLeakage() {
    assertEquals(
      "135 lb",
      UnitFormatters.formatAnchorValue(135.0, MeasurementProfile.P01, InputUnit.LB, UnitSystem.IMPERIAL),
    )
    assertEquals(
      "24 psi",
      UnitFormatters.formatAnchorValue(24.0, MeasurementProfile.P04, InputUnit.PSI, UnitSystem.IMPERIAL),
    )
    assertEquals(
      "01:00",
      UnitFormatters.formatAnchorValue(60.0, MeasurementProfile.P05, InputUnit.LB, UnitSystem.IMPERIAL),
    )
    val paceMps = SiConversions.paceSecPerMileToSpeedMps(495.0)
    assertEquals(
      "8:15 /mi",
      UnitFormatters.formatAnchorValue(
        paceMps,
        MeasurementProfile.P06,
        InputUnit.LB,
        UnitSystem.IMPERIAL,
        EquipmentType.TREADMILL,
      ),
    )
    assertEquals(
      "2:05 /500m",
      UnitFormatters.formatAnchorValue(
        SiConversions.paceSecPer500mToSpeedMps(125.0),
        MeasurementProfile.P08,
        InputUnit.LB,
        UnitSystem.IMPERIAL,
        EquipmentType.ROWING_MACHINE,
      ),
    )
    assertEquals(
      "Int 12",
      UnitFormatters.formatAnchorValue(12.0, MeasurementProfile.P07, InputUnit.INTENSITY, UnitSystem.IMPERIAL),
    )
    assertEquals(
      "5 km",
      UnitFormatters.formatAnchorValue(5000.0, MeasurementProfile.P10, InputUnit.KG, UnitSystem.METRIC),
    )
  }

  @Test
  fun formatAnchorByUnitClass_andReactiveValue_formatCleanly() {
    assertEquals(
      "Int 7",
      UnitFormatters.formatAnchorByUnitClass(7.0, AnchorUnitClass.INTENSITY_DIAL, UnitSystem.IMPERIAL),
    )
    assertEquals(
      "2:05 /500m",
      UnitFormatters.formatAnchorByUnitClass(
        SiConversions.paceSecPer500mToSpeedMps(125.0),
        AnchorUnitClass.SPEED_MPS,
        UnitSystem.METRIC,
        EquipmentType.SKI_MACHINE,
      ),
    )
    assertEquals("8 reps", UnitFormatters.formatReactiveValue(8, ReactiveDimension.REPS))
    assertEquals("12:00", UnitFormatters.formatReactiveValue(720, ReactiveDimension.DURATION))
    assertEquals(
      "40 m",
      UnitFormatters.formatReactiveValue(40, ReactiveDimension.DISTANCE, UnitSystem.METRIC, isShortDistance = true),
    )
    assertEquals("3 cycles", UnitFormatters.formatReactiveValue(3, ReactiveDimension.CYCLES))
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
    assertEquals("lb", UnitFormatters.anchorUnitLabel(AnchorDimension.WEIGHT, InputUnit.LB))
    assertEquals("kg", UnitFormatters.anchorUnitLabel(AnchorDimension.WEIGHT, InputUnit.KG))
    assertEquals("psi", UnitFormatters.anchorUnitLabel(AnchorDimension.PRESSURE, InputUnit.PSI))
    assertEquals("Intensity", UnitFormatters.anchorUnitLabel(AnchorDimension.INTENSITY, InputUnit.INTENSITY))
    assertEquals("mi", UnitFormatters.anchorUnitLabel(AnchorDimension.DISTANCE, InputUnit.LB, UnitSystem.IMPERIAL))
    assertEquals("km", UnitFormatters.anchorUnitLabel(AnchorDimension.DISTANCE, InputUnit.KG, UnitSystem.METRIC))
    assertEquals("/mi", UnitFormatters.anchorUnitLabel(AnchorDimension.SPEED, InputUnit.LB, UnitSystem.IMPERIAL))
    assertEquals("/km", UnitFormatters.anchorUnitLabel(AnchorDimension.SPEED, InputUnit.KG, UnitSystem.METRIC))
    assertEquals(
      "/500m",
      UnitFormatters.anchorUnitLabel(AnchorDimension.SPEED, InputUnit.LB, UnitSystem.IMPERIAL, is500mErg = true),
    )
    assertEquals("reps", UnitFormatters.reactiveUnitLabel(ReactiveDimension.REPS))
    assertEquals("s", UnitFormatters.reactiveUnitLabel(ReactiveDimension.DURATION))
    assertEquals("mi", UnitFormatters.reactiveUnitLabel(ReactiveDimension.DISTANCE, UnitSystem.IMPERIAL))
    assertEquals("ft", UnitFormatters.reactiveUnitLabel(ReactiveDimension.DISTANCE, UnitSystem.IMPERIAL, isShortDistance = true))
    assertEquals("cycles", UnitFormatters.reactiveUnitLabel(ReactiveDimension.CYCLES))
  }
}
