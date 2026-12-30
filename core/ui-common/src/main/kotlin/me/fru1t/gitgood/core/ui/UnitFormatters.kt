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
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.InputUnit
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SiConversions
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

  fun speedUnitLabel(unitSystem: UnitSystem): String = when (unitSystem) {
    UnitSystem.IMPERIAL -> "mph"
    UnitSystem.METRIC -> "km/h"
  }

  fun paceUnitLabel(unitSystem: UnitSystem, is500mErg: Boolean = false): String = when {
    is500mErg -> "/500m"
    unitSystem == UnitSystem.IMPERIAL -> "/mi"
    else -> "/km"
  }

  fun defaultPaceUnit(unitSystem: UnitSystem, equipmentType: EquipmentType? = null): PaceUnit = when {
    equipmentType?.is500mErgDefault() == true -> PaceUnit.MIN_PER_500M
    unitSystem == UnitSystem.IMPERIAL -> PaceUnit.MIN_PER_MILE
    else -> PaceUnit.MIN_PER_KM
  }

  /** Display unit label for an exercise's [AnchorDimension], localized via [inputUnit] / [unitSystem]. */
  fun anchorUnitLabel(
    dimension: AnchorDimension,
    inputUnit: InputUnit,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    is500mErg: Boolean = false,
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
    AnchorDimension.SPEED -> paceUnitLabel(unitSystem, is500mErg = is500mErg)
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

  /** Formats speed (`m/s`) as pace digits (`"8:15"`, `"5:08"`, `"2:05"`) without unit suffix. */
  fun formatPaceValue(speedMps: Double, unitSystem: UnitSystem, is500mErg: Boolean = false): String {
    if (!speedMps.isFinite() || speedMps <= 0.0) return "—"
    val paceUnit = defaultPaceUnit(unitSystem, if (is500mErg) EquipmentType.ROWING_MACHINE else null)
    val totalSeconds = paceUnit.speedMpsToPaceSeconds(speedMps).roundToInt().coerceAtLeast(1)
    return NumpadValidator.formatPaceMmSs(totalSeconds.toLong())
  }

  /** Formats speed (`m/s`) as localized pace (`"8:15 /mi"`, `"5:08 /km"`, `"2:05 /500m"`). */
  fun formatPace(speedMps: Double, unitSystem: UnitSystem, is500mErg: Boolean = false): String {
    val digits = formatPaceValue(speedMps, unitSystem, is500mErg)
    return if (digits == "—") "—" else "$digits ${paceUnitLabel(unitSystem, is500mErg)}"
  }

  fun formatPace(speedMps: Double, paceUnit: PaceUnit): String {
    if (!speedMps.isFinite() || speedMps <= 0.0) return "—"
    val totalSeconds = paceUnit.speedMpsToPaceSeconds(speedMps).roundToInt().coerceAtLeast(1)
    return "${NumpadValidator.formatPaceMmSs(totalSeconds.toLong())} ${paceUnit.shortLabel}"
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

  fun formatDurationMmSs(totalSeconds: Int): String = formatDuration(totalSeconds)

  fun formatDurationMmSs(totalSeconds: Long): String = formatDuration(totalSeconds)

  fun formatDurationMs(millis: Long): String = formatDuration((millis.coerceAtLeast(0L)) / 1000L)

  /** Formats a raw anchor value according to its [MeasurementProfile] and station/unit context. */
  fun formatAnchorValue(
    rawAnchor: Double,
    profile: MeasurementProfile,
    inputUnit: InputUnit,
    unitSystem: UnitSystem = UnitSystem.IMPERIAL,
    equipmentType: EquipmentType? = null,
  ): String = when (profile.anchorDimension) {
    AnchorDimension.WEIGHT -> formatInputValue(rawAnchor, inputUnit)
    AnchorDimension.PRESSURE -> formatInputValue(rawAnchor, InputUnit.PSI)
    AnchorDimension.INTENSITY -> formatInputValue(rawAnchor, InputUnit.INTENSITY)
    AnchorDimension.SPEED ->
      formatPace(rawAnchor, unitSystem, is500mErg = equipmentType?.is500mErgDefault() == true)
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
    equipmentType: EquipmentType? = null,
  ): String = when (unitClass) {
    AnchorUnitClass.MASS_KG -> formatWeight(valueSi, unitSystem)
    AnchorUnitClass.PRESSURE_PSI -> "${formatDecimal(valueSi, 1)} psi"
    AnchorUnitClass.INTENSITY_DIAL -> "Int ${formatDecimal(valueSi, 1)}"
    AnchorUnitClass.DURATION_S -> formatDurationMmSs(valueSi.roundToInt())
    AnchorUnitClass.DISTANCE_M -> formatDistance(valueSi, unitSystem)
    AnchorUnitClass.SPEED_MPS ->
      formatPace(valueSi, unitSystem, is500mErg = equipmentType?.is500mErgDefault() == true)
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
