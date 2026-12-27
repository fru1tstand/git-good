package me.fru1t.gitgood.core.ui

import java.math.BigDecimal
import java.math.RoundingMode
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import me.fru1t.gitgood.core.model.SiConversions

/** Input grammar mode for [SweatyThumbNumpad] and [NumpadValidator]. */
enum class NumpadMode {
  /** Non-negative integer input (`0`, `1..30`, `31`, `100+`). Rejects negatives and decimals. */
  REACTIVE_INTEGER,

  /** Decimal load/anchor input. Allows negative values only when `allowNegativeLoad = true`. */
  ANCHOR_DECIMAL,

  /** Duration entry (`mm:ss`, `h:mm:ss`, or integer seconds) validating to total seconds. */
  DURATION_MM_SS,

  /** Pace entry (`m:ss` per mi / km / 500m) validating to canonical `m/s` speed. */
  PACE_MM_SS,
}

/** Display/input unit for [NumpadMode.PACE_MM_SS]. */
enum class PaceUnit(
  val label: String,
  val shortLabel: String,
  val metersPerUnit: Double,
) {
  MIN_PER_MILE(label = "min/mi", shortLabel = "/mi", metersPerUnit = SiConversions.METERS_PER_MILE),
  MIN_PER_KM(label = "min/km", shortLabel = "/km", metersPerUnit = SiConversions.METERS_PER_KM),
  MIN_PER_500M(label = "min/500m", shortLabel = "/500m", metersPerUnit = SiConversions.METERS_PER_500M);

  fun speedMpsToPaceSeconds(speedMps: Double): Double =
    if (speedMps > 0.0 && speedMps.isFinite()) metersPerUnit / speedMps else 0.0

  fun paceSecondsToSpeedMps(paceSeconds: Double): Double =
    if (paceSeconds > 0.0 && paceSeconds.isFinite()) metersPerUnit / paceSeconds else 0.0
}

/** Result of validating raw numpad text against [NumpadMode] rules. */
sealed interface NumpadValidationResult {
  data class Valid(val value: Double) : NumpadValidationResult

  data class Invalid(val reason: String) : NumpadValidationResult
}

/** Pure input editing, stepping, and validation helper for [SweatyThumbNumpad]. */
object NumpadValidator {
  private val decimalRegex = Regex("^-?(?:\\d+(?:\\.\\d*)?|\\.\\d+)$")

  fun validate(
    rawText: String,
    mode: NumpadMode,
    allowNegativeLoad: Boolean = false,
    paceUnit: PaceUnit = PaceUnit.MIN_PER_MILE,
  ): NumpadValidationResult {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty() || trimmed == "-" || trimmed == "." || trimmed == "-.") {
      return NumpadValidationResult.Invalid("Enter a value")
    }
    return when (mode) {
      NumpadMode.REACTIVE_INTEGER -> validateInteger(trimmed)
      NumpadMode.ANCHOR_DECIMAL -> validateDecimal(trimmed, allowNegativeLoad)
      NumpadMode.DURATION_MM_SS -> validateDuration(trimmed)
      NumpadMode.PACE_MM_SS -> validatePace(trimmed, paceUnit)
    }
  }

  private fun validateInteger(trimmed: String): NumpadValidationResult {
    if (trimmed.contains('.')) {
      return NumpadValidationResult.Invalid("Decimals are not allowed")
    }
    val parsed = trimmed.toLongOrNull()
      ?: return NumpadValidationResult.Invalid("Invalid whole number")
    if (parsed < 0L) {
      return NumpadValidationResult.Invalid("Value cannot be negative")
    }
    return NumpadValidationResult.Valid(parsed.toDouble())
  }

  private fun validateDecimal(trimmed: String, allowNegativeLoad: Boolean): NumpadValidationResult {
    if (!decimalRegex.matches(trimmed)) {
      return NumpadValidationResult.Invalid("Invalid number")
    }
    val parsed = trimmed.toDoubleOrNull()
      ?.takeIf { it.isFinite() }
      ?: return NumpadValidationResult.Invalid("Invalid number")
    if (!allowNegativeLoad && parsed < 0.0) {
      return NumpadValidationResult.Invalid("Negative load is not allowed")
    }
    return NumpadValidationResult.Valid(if (parsed == 0.0) 0.0 else parsed)
  }

  private fun validateDuration(trimmed: String): NumpadValidationResult {
    val seconds = parseDurationSeconds(trimmed)
      ?: return NumpadValidationResult.Invalid(durationErrorReason(trimmed))
    return NumpadValidationResult.Valid(seconds.toDouble())
  }

  private fun validatePace(trimmed: String, paceUnit: PaceUnit): NumpadValidationResult {
    if (!trimmed.contains(':')) {
      return NumpadValidationResult.Invalid("Use m:ss format (e.g. 8:15)")
    }
    val parts = trimmed.split(':')
    if (parts.size != 2) {
      return NumpadValidationResult.Invalid("Use m:ss format (e.g. 8:15)")
    }
    val minutesPart = parts[0]
    val secondsPart = parts[1]
    if (minutesPart.isEmpty() || secondsPart.isEmpty()) {
      return NumpadValidationResult.Invalid("Enter minutes and seconds")
    }
    if (!minutesPart.all { it.isDigit() } || !secondsPart.all { it.isDigit() }) {
      return NumpadValidationResult.Invalid("Use digits and : only")
    }
    if (secondsPart.length > 2) {
      return NumpadValidationResult.Invalid("Seconds must be 00–59")
    }
    val minutes = minutesPart.toLongOrNull()
      ?: return NumpadValidationResult.Invalid("Invalid minutes")
    val seconds = secondsPart.toLongOrNull()
      ?: return NumpadValidationResult.Invalid("Invalid seconds")
    if (seconds !in 0L..59L) {
      return NumpadValidationResult.Invalid("Seconds must be 00–59")
    }
    val totalSeconds = minutes * 60L + seconds
    if (totalSeconds <= 0L) {
      return NumpadValidationResult.Invalid("Pace must be greater than 0:00")
    }
    return NumpadValidationResult.Valid(paceUnit.paceSecondsToSpeedMps(totalSeconds.toDouble()))
  }

  fun parseDurationSeconds(rawText: String): Long? {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split(':')
    return when (parts.size) {
      1 -> {
        val part = parts[0]
        if (!part.all { it.isDigit() }) return null
        part.toLongOrNull()?.takeIf { it >= 0L }
      }
      2 -> {
        val mins = parts[0]
        val secs = parts[1]
        if (mins.isEmpty() || secs.isEmpty() || secs.length > 2) return null
        if (!mins.all { it.isDigit() } || !secs.all { it.isDigit() }) return null
        val m = mins.toLongOrNull() ?: return null
        val s = secs.toLongOrNull() ?: return null
        if (s !in 0L..59L) return null
        m * 60L + s
      }
      3 -> {
        val hrs = parts[0]
        val mins = parts[1]
        val secs = parts[2]
        if (hrs.isEmpty() || mins.isEmpty() || secs.isEmpty()) return null
        if (mins.length > 2 || secs.length > 2) return null
        if (!hrs.all { it.isDigit() } || !mins.all { it.isDigit() } || !secs.all { it.isDigit() }) {
          return null
        }
        val h = hrs.toLongOrNull() ?: return null
        val m = mins.toLongOrNull() ?: return null
        val s = secs.toLongOrNull() ?: return null
        if (m !in 0L..59L || s !in 0L..59L) return null
        h * 3600L + m * 60L + s
      }
      else -> null
    }
  }

  private fun durationErrorReason(trimmed: String): String {
    if (trimmed.contains('.') || trimmed.startsWith('-')) {
      return "Use whole seconds or mm:ss"
    }
    val parts = trimmed.split(':')
    if (parts.size == 2 && (parts[1].length > 2 || (parts[1].toLongOrNull() ?: 0L) > 59L)) {
      return "Seconds must be 00–59"
    }
    return "Use mm:ss or whole seconds"
  }

  fun appendDigit(current: String, digit: Char): String {
    require(digit in '0'..'9') { "Expected digit '0'..'9', got '$digit'" }
    return when (current) {
      "0" -> digit.toString()
      "-0" -> "-$digit"
      else -> current + digit
    }
  }

  fun appendDecimal(current: String, mode: NumpadMode): String {
    if (mode != NumpadMode.ANCHOR_DECIMAL || current.contains('.')) return current
    return when (current) {
      "" -> "0."
      "-" -> "-0."
      else -> "$current."
    }
  }

  fun appendColon(current: String, mode: NumpadMode): String {
    if (mode != NumpadMode.DURATION_MM_SS && mode != NumpadMode.PACE_MM_SS) return current
    if (current.contains(':')) return current
    return if (current.isEmpty()) "0:" else "$current:"
  }

  fun toggleSign(current: String, mode: NumpadMode, allowNegativeLoad: Boolean): String {
    if (mode != NumpadMode.ANCHOR_DECIMAL || !allowNegativeLoad) return current
    return if (current.startsWith("-")) current.drop(1) else "-$current"
  }

  fun backspace(current: String): String =
    if (current.isEmpty()) "" else current.dropLast(1)

  fun clear(): String = ""

  fun step(
    current: String,
    delta: Double,
    mode: NumpadMode,
    allowNegativeLoad: Boolean = false,
  ): String = when (mode) {
    NumpadMode.REACTIVE_INTEGER -> {
      val base = (validate(current, mode) as? NumpadValidationResult.Valid)?.value ?: 0.0
      max(0L, (base + delta).roundToLong()).toString()
    }
    NumpadMode.ANCHOR_DECIMAL -> {
      val base = (validate(current, mode, allowNegativeLoad = true) as? NumpadValidationResult.Valid)
        ?.value ?: 0.0
      val next = base + delta
      formatNumber(if (allowNegativeLoad) next else max(0.0, next))
    }
    NumpadMode.DURATION_MM_SS -> {
      val baseSeconds = parseDurationSeconds(current) ?: 0L
      val nextSeconds = max(0L, baseSeconds + delta.roundToLong())
      formatDurationMmSs(nextSeconds)
    }
    NumpadMode.PACE_MM_SS -> {
      val baseSeconds = parsePaceSecondsOrZero(current)
      val nextSeconds = max(1L, baseSeconds + delta.roundToLong())
      formatPaceMmSs(nextSeconds)
    }
  }

  private fun parsePaceSecondsOrZero(current: String): Long {
    val trimmed = current.trim()
    if (!trimmed.contains(':')) return 0L
    val parts = trimmed.split(':')
    if (parts.size != 2) return 0L
    val m = parts[0].toLongOrNull() ?: return 0L
    val s = parts[1].toLongOrNull() ?: return 0L
    if (m < 0L || s !in 0L..59L) return 0L
    return m * 60L + s
  }

  fun formatDurationMmSs(totalSeconds: Long): String {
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

  fun formatPaceMmSs(totalSeconds: Long): String {
    val safe = totalSeconds.coerceAtLeast(0L)
    val minutes = safe / 60L
    val seconds = safe % 60L
    return String.format(Locale.US, "%d:%02d", minutes, seconds)
  }

  fun paceInputFromSpeedMps(speedMps: Double, paceUnit: PaceUnit): String {
    if (!speedMps.isFinite() || speedMps <= 0.0) return ""
    val seconds = paceUnit.speedMpsToPaceSeconds(speedMps).roundToInt().coerceAtLeast(1)
    return formatPaceMmSs(seconds.toLong())
  }

  fun durationInputFromSeconds(totalSeconds: Int?): String =
    totalSeconds?.let { formatDurationMmSs(it.toLong()) }.orEmpty()

  fun formatNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    val normalized = BigDecimal.valueOf(value)
      .setScale(4, RoundingMode.HALF_UP)
      .stripTrailingZeros()
    return if (normalized.compareTo(BigDecimal.ZERO) == 0) "0" else normalized.toPlainString()
  }
}
