package me.fru1t.gitgood.infra.fitnotes

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import me.fru1t.gitgood.core.model.SiConversions
import me.fru1t.gitgood.core.model.WeightUnit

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
}
