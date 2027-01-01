package me.fru1t.gitgood.core.ui

import androidx.compose.ui.text.AnnotatedString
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
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.model.UnitSystem

/** Pure SI-to-display unit formatting helpers for `IMPERIAL` (`lb`, `mi`, `ft`) and `METRIC` (`kg`, `km`, `m`). */
object UnitFormatters {

  fun weightUnitLabel(unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "lb"
    UnitSystem.METRIC -> "kg"
  }

  fun distanceUnitLabel(unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "mi"
    UnitSystem.METRIC -> "km"
  }

  fun shortDistanceUnitLabel(unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "ft"
    UnitSystem.METRIC -> "m"
  }

  fun speedUnitLabel(unitSystem: UnitSystem, preferred: SpeedDisplayUnit? = null): String =
    defaultSpeedUnit(unitSystem, preferred).shortLabel

  fun defaultSpeedUnit(unitSystem: UnitSystem, preferred: SpeedDisplayUnit? = null): SpeedDisplayUnit =
    preferred ?: if (unitSystem == UnitSystem.IMPERIAL) SpeedDisplayUnit.MIN_PER_MILE else SpeedDisplayUnit.MIN_PER_KM

  /** Display unit label for an exercise's [AnchorDimension], localized via [inputUnit] / [unitSystem]. */
  fun anchorUnitLabel(
    dimension: AnchorDimension,
    inputUnit: InputUnit,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): String = when (dimension) {
    AnchorDimension.WEIGHT -> when (inputUnit) {
      InputUnit.LB -> "lb"
      InputUnit.KG -> "kg"
      InputUnit.PSI -> "psi"
      InputUnit.INTENSITY -> "Int"
    }
    AnchorDimension.PRESSURE -> "psi"
    AnchorDimension.INTENSITY -> "Intensity"
    AnchorDimension.DURATION -> "s"
    AnchorDimension.DISTANCE -> distanceUnitLabel(unitSystem)
    AnchorDimension.SPEED -> defaultSpeedUnit(unitSystem, preferredSpeedUnit).shortLabel
    AnchorDimension.INCLINE -> "%"
    AnchorDimension.TEMPO -> "s"
    AnchorDimension.REPS -> "reps"
  }

  /** Display unit label for an exercise's [ReactiveDimension]. */
  fun reactiveUnitLabel(
    dimension: ReactiveDimension,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    isShortDistance: Boolean = false,
  ): String = when (dimension) {
    ReactiveDimension.REPS -> "reps"
    ReactiveDimension.DURATION -> "s"
    ReactiveDimension.DISTANCE ->
      if (isShortDistance) shortDistanceUnitLabel(unitSystem) else distanceUnitLabel(unitSystem)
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

  /** Formats short carry/sled/throw distances in `ft` (Imperial) or `m` (Metric). */
  fun formatShortDistance(meters: Double, unitSystem: UnitSystem, decimals: Int = 0): String {
    val localized = when (unitSystem) {
      UnitSystem.IMPERIAL -> SiConversions.metersToFeet(meters)
      UnitSystem.METRIC -> meters
    }
    return "${formatDecimal(localized, decimals)} ${shortDistanceUnitLabel(unitSystem)}"
  }

  fun formatInputValue(value: Double, inputUnit: InputUnit, decimals: Int = 1): String {
    val formatted = formatDecimal(value, decimals)
    return when (inputUnit) {
      InputUnit.LB -> "$formatted lb"
      InputUnit.KG -> "$formatted kg"
      InputUnit.PSI -> "$formatted psi"
      InputUnit.INTENSITY -> "Int $formatted"
    }
  }

  /** Formats speed (`m/s`) without unit suffix (e.g., `"8:15"`, `"6.5"`, `"10.5"`). */
  fun formatSpeedValue(speedMps: Double, speedUnit: SpeedDisplayUnit): String {
    if (!speedMps.isFinite() || speedMps <= 0.0) return "—"
    return if (speedUnit.isInversePace) {
      NumpadValidator.formatPaceMmSs(speedUnit.fromSpeedMps(speedMps).roundToInt().coerceAtLeast(1).toLong())
    } else {
      formatDecimal(speedUnit.fromSpeedMps(speedMps), 1)
    }
  }

  /** Formats speed (`m/s`) without unit suffix using [preferred] or [unitSystem] default. */
  fun formatSpeedValue(speedMps: Double, unitSystem: UnitSystem, preferred: SpeedDisplayUnit? = null): String =
    formatSpeedValue(speedMps, defaultSpeedUnit(unitSystem, preferred))

  /** Formats speed (`m/s`) with unit suffix (e.g., `"8:15 /mi"`, `"6.5 mph"`, `"10.5 km/h"`). */
  fun formatSpeed(speedMps: Double, speedUnit: SpeedDisplayUnit): String =
    formatSpeedValue(speedMps, speedUnit).let { if (it == "—") "—" else "$it ${speedUnit.shortLabel}" }

  /** Formats speed (`m/s`) with unit suffix using [preferred] or [unitSystem] default. */
  fun formatSpeed(speedMps: Double, unitSystem: UnitSystem, preferred: SpeedDisplayUnit? = null): String =
    formatSpeed(speedMps, defaultSpeedUnit(unitSystem, preferred))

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

  fun formatDurationMmSs(totalSeconds: Int): String = formatDuration(totalSeconds)

  fun formatDurationMmSs(totalSeconds: Long): String = formatDuration(totalSeconds)

  fun formatDurationMs(millis: Long): String = formatDuration((millis.coerceAtLeast(0L)) / 1000L)

  /** Formats a raw anchor value according to its [MeasurementProfile] and station/unit context. */
  fun formatAnchorValue(
    rawAnchor: Double,
    profile: MeasurementProfile,
    inputUnit: InputUnit,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): String = when (profile.anchorDimension) {
    AnchorDimension.WEIGHT -> formatInputValue(rawAnchor, inputUnit)
    AnchorDimension.PRESSURE -> formatInputValue(rawAnchor, InputUnit.PSI)
    AnchorDimension.INTENSITY -> formatInputValue(rawAnchor, InputUnit.INTENSITY)
    AnchorDimension.SPEED -> formatSpeed(rawAnchor, unitSystem, preferredSpeedUnit)
    AnchorDimension.DURATION -> formatDurationMmSs(rawAnchor.roundToInt())
    AnchorDimension.DISTANCE -> formatDistance(rawAnchor, unitSystem)
    AnchorDimension.INCLINE -> "${formatDecimal(rawAnchor, 1)}%"
    AnchorDimension.TEMPO -> "${formatDecimal(rawAnchor, 1)}s"
    AnchorDimension.REPS -> "${rawAnchor.roundToInt()} reps"
  }

  /** Formats a canonical SI anchor benchmark by [AnchorUnitClass] for analytics/PR views. */
  fun formatAnchorByUnitClass(
    valueSi: Double,
    unitClass: AnchorUnitClass,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    preferredSpeedUnit: SpeedDisplayUnit? = null,
  ): String = when (unitClass) {
    AnchorUnitClass.MASS_KG -> formatWeight(valueSi, unitSystem)
    AnchorUnitClass.PRESSURE_PSI -> "${formatDecimal(valueSi, 1)} psi"
    AnchorUnitClass.INTENSITY_DIAL -> "Int ${formatDecimal(valueSi, 1)}"
    AnchorUnitClass.DURATION_S -> formatDurationMmSs(valueSi.roundToInt())
    AnchorUnitClass.DISTANCE_M -> formatDistance(valueSi, unitSystem)
    AnchorUnitClass.SPEED_MPS -> formatSpeed(valueSi, unitSystem, preferredSpeedUnit)
    AnchorUnitClass.INCLINE_PCT -> "${formatDecimal(valueSi, 1)}%"
    AnchorUnitClass.REPS_COUNT -> "${valueSi.roundToInt()} reps"
  }

  fun formatReactiveValue(
    rawReactive: Int,
    dimension: ReactiveDimension,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    isShortDistance: Boolean = false,
  ): String = when (dimension) {
    ReactiveDimension.REPS -> "$rawReactive reps"
    ReactiveDimension.DURATION -> formatDurationMmSs(rawReactive)
    ReactiveDimension.DISTANCE ->
      if (isShortDistance) {
        formatShortDistance(rawReactive.toDouble(), unitSystem)
      } else {
        formatDistance(rawReactive.toDouble(), unitSystem)
      }
    ReactiveDimension.CYCLES -> "$rawReactive cycles"
  }

  fun deriveVariantChipLabel(canonicalName: String, familyName: String): String =
    me.fru1t.gitgood.core.ui.deriveVariantChipLabel(canonicalName, familyName)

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
    AchievementId.HEAVY_HAULER -> if (unitSystem == UnitSystem.IMPERIAL) {
      "Move 100k lb of quarterly effective tonnage."
    } else {
      "Move 45k kg of quarterly effective tonnage."
    }
    AchievementId.IM_GONNA_BE -> if (unitSystem == UnitSystem.IMPERIAL) {
      "Log 500 mi of cardio distance."
    } else {
      "Log 800 km of cardio distance."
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
      "${formatCompactMass(progress.currentSiProgress, unitSystem)} / ${formatCompactMass(progress.nextSiTarget, unitSystem)}"
    AchievementMetricUnit.DISTANCE_M ->
      "${formatDistance(progress.currentSiProgress, unitSystem, decimals = 1)} / ${formatDistance(progress.nextSiTarget, unitSystem, decimals = 0)}"
  }

  /** Formats bodyweight-involved anchor loads without parens (`BW`, `BW + 25`, `65% BW`). */
  fun formatBodyweightAnchorValue(
    rawAnchor: Double,
    bodyweightFraction: Double,
  ): String? = BodyweightAnchorFormatters.formatValue(rawAnchor, bodyweightFraction)

  /** Formats bodyweight-involved anchor loads with halved (`5.sp`) operator spacing. */
  fun formatBodyweightAnchorAnnotated(
    rawAnchor: Double,
    bodyweightFraction: Double,
  ): AnnotatedString? = BodyweightAnchorFormatters.formatAnnotatedValue(rawAnchor, bodyweightFraction)

  /** Applies halved (`5.sp`) space padding around `+` / `-` to an already-formatted BW string. */
  fun formatBodyweightSpacing(formatted: String): AnnotatedString =
    BodyweightAnchorFormatters.withNarrowOperatorSpaces(formatted)

  /** Formats bodyweight-involved anchor loads with [inputUnit] when non-zero (`BW`, `BW + 25 lb`). */
  fun formatBodyweightAnchorFull(
    rawAnchor: Double,
    bodyweightFraction: Double,
    inputUnit: InputUnit,
  ): String? = BodyweightAnchorFormatters.formatFull(rawAnchor, bodyweightFraction, inputUnit)

  private fun formatDecimal(value: Double, decimals: Int): String {
    if (!value.isFinite()) return "0"
    val scaled = BigDecimal.valueOf(value)
      .setScale(decimals.coerceAtLeast(0), RoundingMode.HALF_UP)
      .stripTrailingZeros()
    return if (scaled.compareTo(BigDecimal.ZERO) == 0) "0" else scaled.toPlainString()
  }
}
