package me.fru1t.gitgood.infra.fitnotes

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import me.fru1t.gitgood.core.model.DistanceUnit
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

internal data class ResolvedTrainingLogMetrics(
  val rawWeight: Double?,
  val weightUnit: WeightUnit?,
  val reps: Int?,
  val distance: Double?,
  val distanceUnit: DistanceUnit?,
  val durationSeconds: Int?,
)

internal object FitNotesParseHelpers {
  private val SHORT_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm[:ss]")
  private const val METERS_PER_YARD = 0.9144

  fun parseLocalDate(raw: String?): LocalDate? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return try {
      LocalDate.parse(trimmed)
    } catch (_: DateTimeParseException) {
      if (trimmed.length >= 10 && (trimmed.length == 10 || trimmed[10] == ' ' || trimmed[10] == 'T')) {
        try {
          LocalDate.parse(trimmed.substring(0, 10))
        } catch (_: DateTimeParseException) {
          null
        }
      } else {
        null
      }
    }
  }

  fun parseWorkoutTimestampUtc(raw: String?): Long? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return runCatching { OffsetDateTime.parse(trimmed).toInstant().toEpochMilli() }.getOrNull()
      ?: runCatching { Instant.parse(trimmed).toEpochMilli() }.getOrNull()
      ?: runCatching { LocalDateTime.parse(trimmed).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()
      ?: trimmed.toLongOrNull()
  }

  fun parseTimeToUtcOnDate(date: LocalDate, rawTime: String?): Long? {
    val trimmed = rawTime?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    val localTime = runCatching { LocalTime.parse(trimmed) }.getOrNull()
      ?: runCatching { LocalTime.parse(trimmed, SHORT_TIME_FORMATTER) }.getOrNull()
      ?: return null
    return date.atTime(localTime).toInstant(ZoneOffset.UTC).toEpochMilli()
  }

  fun parseDurationSeconds(raw: String?): Int? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    if (trimmed.all { it.isDigit() }) {
      return trimmed.toIntOrNull()?.takeIf { it >= 0 }
    }
    val parts = trimmed.split(':')
    return when (parts.size) {
      2 -> {
        val minutes = parts[0].toIntOrNull() ?: return null
        val seconds = parts[1].toIntOrNull() ?: return null
        if (minutes < 0 || seconds !in 0..59) null else minutes * 60 + seconds
      }
      3 -> {
        val hours = parts[0].toIntOrNull() ?: return null
        val minutes = parts[1].toIntOrNull() ?: return null
        val seconds = parts[2].toIntOrNull() ?: return null
        if (hours < 0 || minutes !in 0..59 || seconds !in 0..59) null
        else hours * 3600 + minutes * 60 + seconds
      }
      else -> null
    }
  }

  fun normalizeDistanceToKm(value: Double, unitToken: String?): Double {
    val token = unitToken?.trim()?.lowercase().orEmpty()
    return when {
      token in setOf("mi", "mile", "miles") ->
        SiConversions.milesToMeters(value) / SiConversions.METERS_PER_KM
      token in setOf("ft", "foot", "feet") ->
        SiConversions.feetToMeters(value) / SiConversions.METERS_PER_KM
      token in setOf("yd", "yard", "yards") ->
        (value * METERS_PER_YARD) / SiConversions.METERS_PER_KM
      token in setOf("m", "meter", "meters", "metre", "metres") ->
        value / SiConversions.METERS_PER_KM
      else -> value
    }
  }

  fun isBodyweightMeasurementName(name: String): Boolean {
    val normalized = name.trim().lowercase()
      .replace(" ", "")
      .replace("_", "")
      .replace("-", "")
    return normalized == "bodyweight"
  }

  fun parseWeightUnitToken(token: String?): WeightUnit? {
    val lower = token?.trim()?.lowercase().orEmpty()
    if (lower.isEmpty()) return null
    return when {
      lower.contains("lb") || lower.contains("pound") -> WeightUnit.LB
      lower.contains("kg") || lower.contains("kilogram") -> WeightUnit.KG
      else -> null
    }
  }

  fun mapSqliteDistance(rawDistance: Double, unitCode: Int): Pair<Double, DistanceUnit> =
    when (unitCode) {
      1 -> (rawDistance / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      2, 0 -> rawDistance to DistanceUnit.KM
      3 -> (SiConversions.milesToMeters(rawDistance) / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      4 -> (SiConversions.feetToMeters(rawDistance) / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      else -> rawDistance to DistanceUnit.KM
    }

  /**
   * Resolves FitNotes `training_log` metrics using `exercise.exercise_type_id` when present
   * (`0`=Weight&Reps, `1`=Distance&Time, `3`=Weight&Time, `5`=Reps&Time, `7`=Reps, `9`=Time).
   */
  fun resolveTrainingLogMetrics(
    exerciseTypeId: Int?,
    metricWeight: Double,
    rawReps: Int,
    unitCode: Int,
    rawDistance: Double,
    rawDuration: Int,
  ): ResolvedTrainingLogMetrics {
    val hasDistance = rawDistance > 0.0
    val hasDuration = rawDuration > 0
    val (resolvedDistance, resolvedDistanceUnit) = if (hasDistance) {
      mapSqliteDistance(rawDistance, unitCode)
    } else {
      null to null
    }
    val resolvedDuration = rawDuration.takeIf { it > 0 }

    return when (exerciseTypeId) {
      0 -> ResolvedTrainingLogMetrics(
        rawWeight = metricWeight,
        weightUnit = WeightUnit.KG,
        reps = rawReps,
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      1 -> ResolvedTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps.takeIf { it > 0 },
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      3 -> ResolvedTrainingLogMetrics(
        rawWeight = metricWeight,
        weightUnit = WeightUnit.KG,
        reps = rawReps.takeIf { it > 0 },
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      5 -> ResolvedTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps,
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      7 -> ResolvedTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps,
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      9 -> ResolvedTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps.takeIf { it > 0 },
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      else -> {
        val hasWeightOrReps = metricWeight > 0.0 || rawReps > 0 || (!hasDistance && !hasDuration)
        ResolvedTrainingLogMetrics(
          rawWeight = if (hasWeightOrReps) metricWeight else null,
          weightUnit = if (hasWeightOrReps) WeightUnit.KG else null,
          reps = if (rawReps > 0 || (!hasDistance && !hasDuration)) rawReps else null,
          distance = resolvedDistance,
          distanceUnit = resolvedDistanceUnit,
          durationSeconds = resolvedDuration,
        )
      }
    }
  }
}
