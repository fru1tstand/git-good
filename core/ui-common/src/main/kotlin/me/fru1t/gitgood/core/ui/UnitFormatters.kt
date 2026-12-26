package me.fru1t.gitgood.core.ui

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AchievementDefinition
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.AchievementMetricUnit
import me.fru1t.gitgood.core.model.AchievementProgress
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.UnitSystem

/** Pure SI-to-display unit formatting helpers for `IMPERIAL` (`lb`, `mi`) and `METRIC` (`kg`, `km`). */
object UnitFormatters {

  fun weightUnitLabel(unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "lb"
    UnitSystem.METRIC -> "kg"
  }

  fun distanceUnitLabel(unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "mi"
    UnitSystem.METRIC -> "km"
  }

  /** Display unit label for an exercise's [AnchorDimension], localized via [inputUnit] / [unitSystem]. */
  fun anchorUnitLabel(
    dimension: AnchorDimension,
    inputUnit: InputUnit,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): String = when (dimension) {
    AnchorDimension.LOAD -> when (inputUnit) {
      InputUnit.LB -> "lb"
      InputUnit.KG -> "kg"
      InputUnit.PSI -> "psi"
      InputUnit.LEVEL -> "Level"
    }
    AnchorDimension.DURATION -> "s"
    AnchorDimension.DISTANCE -> distanceUnitLabel(unitSystem)
    AnchorDimension.SPEED -> when (unitSystem) {
      UnitSystem.IMPERIAL -> "mph"
      UnitSystem.METRIC -> "km/h"
    }
    AnchorDimension.INCLINE -> "%"
    AnchorDimension.LEVEL -> "Level"
    AnchorDimension.RESISTANCE_PSI -> "psi"
    AnchorDimension.TEMPO -> "s"
    AnchorDimension.REPS -> "reps"
  }

  /** Display unit label for an exercise's [ReactiveDimension]. */
  fun reactiveUnitLabel(
    dimension: ReactiveDimension,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  ): String = when (dimension) {
    ReactiveDimension.REPS -> "reps"
    ReactiveDimension.DURATION -> "s"
    ReactiveDimension.DISTANCE -> distanceUnitLabel(unitSystem)
    ReactiveDimension.CYCLES -> "cycles"
  }

  fun formatWeightValue(kg: Double, unitSystem: UnitSystem, decimals: Int = 1): String {
    val localized = when (unitSystem) {
      UnitSystem.IMPERIAL -> SiConversions.kgToLb(kg)
      UnitSystem.METRIC -> kg
    }
    return formatDecimal(localized, decimals)
  }

  fun formatWeight(kg: Double, unitSystem: UnitSystem, decimals: Int = 1): String =
    "${formatWeightValue(kg, unitSystem, decimals)} ${weightUnitLabel(unitSystem)}"

  fun formatDistanceValue(meters: Double, unitSystem: UnitSystem, decimals: Int = 2): String {
    val localized = when (unitSystem) {
      UnitSystem.IMPERIAL -> SiConversions.metersToMiles(meters)
      UnitSystem.METRIC -> SiConversions.metersToKm(meters)
    }
    return formatDecimal(localized, decimals)
  }

  fun formatDistance(meters: Double, unitSystem: UnitSystem, decimals: Int = 2): String =
    "${formatDistanceValue(meters, unitSystem, decimals)} ${distanceUnitLabel(unitSystem)}"

  fun formatInputValue(value: Double, inputUnit: InputUnit, decimals: Int = 1): String {
    val formatted = formatDecimal(value, decimals)
    return when (inputUnit) {
      InputUnit.LB -> "$formatted lb"
      InputUnit.KG -> "$formatted kg"
      InputUnit.PSI -> "$formatted psi"
      InputUnit.LEVEL -> "Level $formatted"
    }
  }

  /** Formats seconds as `mm:ss` (`< 1h`) or `h:mm:ss` (`>= 1h`). */
  fun formatDuration(totalSeconds: Int): String = formatDuration(totalSeconds.toLong())

  /** Formats seconds as `mm:ss` (`< 1h`) or `h:mm:ss` (`>= 1h`). */
  fun formatDuration(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val seconds = safe % 60L
    return if (hours > 0L) {
      String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
      String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
  }

  fun formatDurationMs(millis: Long): String =
    formatDuration((millis.coerceAtLeast(0L)) / 1000L)

  fun formatCompactMass(kg: Double, unitSystem: UnitSystem): String {
    val localized = when (unitSystem) {
      UnitSystem.IMPERIAL -> SiConversions.kgToLb(kg)
      UnitSystem.METRIC -> kg
    }
    val unit = weightUnitLabel(unitSystem)
    return when {
      abs(localized) >= 10_000.0 -> "${(localized / 1_000.0).roundToInt()}k $unit"
      abs(localized) >= 1_000.0 -> "${formatDecimal(localized / 1_000.0, 1)}k $unit"
      else -> "${formatDecimal(localized, 1)} $unit"
    }
  }

  fun formatAchievementDescription(
    definition: AchievementDefinition,
    unitSystem: UnitSystem,
  ): String = when (definition.id) {
    AchievementId.HEAVY_HAULER -> when (unitSystem) {
      UnitSystem.IMPERIAL -> "Move 100k lb of quarterly effective tonnage."
      UnitSystem.METRIC -> "Move 45k kg of quarterly effective tonnage."
    }

    AchievementId.IM_GONNA_BE -> when (unitSystem) {
      UnitSystem.IMPERIAL -> "Log 500 mi of cardio distance."
      UnitSystem.METRIC -> "Log 800 km of cardio distance."
    }

    else -> definition.description
  }

  fun formatAchievementProgress(
    progress: AchievementProgress,
    definition: AchievementDefinition,
    unitSystem: UnitSystem,
  ): String = when (definition.metricUnit) {
    AchievementMetricUnit.COUNT ->
      "${progress.currentSiProgress.roundToInt()} / ${progress.nextSiTarget.roundToInt()}"

    AchievementMetricUnit.MASS_KG ->
      "${formatCompactMass(progress.currentSiProgress, unitSystem)} / " +
        formatCompactMass(progress.nextSiTarget, unitSystem)

    AchievementMetricUnit.DISTANCE_M ->
      "${formatDistance(progress.currentSiProgress, unitSystem, decimals = 1)} / " +
        formatDistance(progress.nextSiTarget, unitSystem, decimals = 0)
  }

  private fun formatDecimal(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "0"
    val scaled = BigDecimal.valueOf(value)
      .setScale(decimals.coerceAtLeast(0), RoundingMode.HALF_UP)
      .stripTrailingZeros()
    return if (scaled.compareTo(BigDecimal.ZERO) == 0) "0" else scaled.toPlainString()
  }
}
