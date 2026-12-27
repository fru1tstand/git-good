package me.fru1t.gitgood.tools.sim

import java.io.File
import java.io.FileInputStream
import java.nio.charset.StandardCharsets
import java.sql.ResultSet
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

internal data class ResolvedJvmTrainingLogMetrics(
  val rawWeight: Double?,
  val weightUnit: WeightUnit?,
  val reps: Int?,
  val distance: Double?,
  val distanceUnit: DistanceUnit?,
  val durationSeconds: Int?,
)

/** Pure-JVM date, time, unit, and JDBC cursor helpers mirroring `:infra:fitnotes`. */
internal object FitNotesJvmParseHelpers {
  private val SHORT_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("H:mm[:ss]")
  private val SQLITE_MAGIC_BYTES: ByteArray = "SQLite format 3\u0000".toByteArray(StandardCharsets.US_ASCII)

  fun hasSqliteMagicHeader(file: File): Boolean {
    if (!file.isFile || file.length() < SQLITE_MAGIC_BYTES.size) return false
    val header = ByteArray(SQLITE_MAGIC_BYTES.size)
    val bytesRead = FileInputStream(file).use { it.read(header) }
    return bytesRead == SQLITE_MAGIC_BYTES.size && header.contentEquals(SQLITE_MAGIC_BYTES)
  }

  fun mapSqliteDistance(rawDistance: Double, unitCode: Int): Pair<Double, DistanceUnit> =
    when (unitCode) {
      1 -> (rawDistance / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      2, 0 -> rawDistance to DistanceUnit.KM
      3 -> (SiConversions.milesToMeters(rawDistance) / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      4 -> (SiConversions.feetToMeters(rawDistance) / SiConversions.METERS_PER_KM) to DistanceUnit.KM
      else -> rawDistance to DistanceUnit.KM
    }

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
  ): ResolvedJvmTrainingLogMetrics {
    val hasDistance = rawDistance > 0.0
    val hasDuration = rawDuration > 0
    val (resolvedDistance, resolvedDistanceUnit) = if (hasDistance) {
      mapSqliteDistance(rawDistance, unitCode)
    } else {
      null to null
    }
    val resolvedDuration = rawDuration.takeIf { it > 0 }

    return when (exerciseTypeId) {
      0 -> ResolvedJvmTrainingLogMetrics(
        rawWeight = metricWeight,
        weightUnit = WeightUnit.KG,
        reps = rawReps,
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      1 -> ResolvedJvmTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps.takeIf { it > 0 },
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      3 -> ResolvedJvmTrainingLogMetrics(
        rawWeight = metricWeight,
        weightUnit = WeightUnit.KG,
        reps = rawReps.takeIf { it > 0 },
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      5 -> ResolvedJvmTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps,
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      7 -> ResolvedJvmTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps,
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      9 -> ResolvedJvmTrainingLogMetrics(
        rawWeight = metricWeight.takeIf { it > 0.0 },
        weightUnit = if (metricWeight > 0.0) WeightUnit.KG else null,
        reps = rawReps.takeIf { it > 0 },
        distance = resolvedDistance,
        distanceUnit = resolvedDistanceUnit,
        durationSeconds = resolvedDuration,
      )
      else -> {
        val hasWeightOrReps = metricWeight > 0.0 || rawReps > 0 || (!hasDistance && !hasDuration)
        ResolvedJvmTrainingLogMetrics(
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

internal fun ResultSet.columnIndexOrNull(name: String): Int? {
  val meta = metaData
  for (i in 1..meta.columnCount) {
    if (meta.getColumnName(i).equals(name, ignoreCase = true)) return i
  }
  return null
}

internal fun ResultSet.getStringOrNull(colIndex: Int?): String? {
  if (colIndex == null) return null
  val value = getString(colIndex)
  return if (wasNull()) null else value
}

internal fun ResultSet.getDoubleOrNull(colIndex: Int?): Double? {
  if (colIndex == null) return null
  val value = getDouble(colIndex)
  return if (wasNull()) null else value
}

internal fun ResultSet.getIntOrNull(colIndex: Int?): Int? {
  if (colIndex == null) return null
  val value = getInt(colIndex)
  return if (wasNull()) null else value
}

internal fun ResultSet.getLongOrNull(colIndex: Int?): Long? {
  if (colIndex == null) return null
  val value = getLong(colIndex)
  return if (wasNull()) null else value
}
