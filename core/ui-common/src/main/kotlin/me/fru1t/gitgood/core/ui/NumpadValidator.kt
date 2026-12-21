package me.fru1t.gitgood.core.ui

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.max
import kotlin.math.roundToLong

/** Input grammar mode for [SweatyThumbNumpad] and [NumpadValidator]. */
enum class NumpadMode {
  /** Non-negative integer input (`0`, `1..30`, `31`, `100+`). Rejects negatives and decimals. */
  REACTIVE_INTEGER,

  /** Decimal load/anchor input. Allows negative values only when `allowNegativeLoad = true`. */
  ANCHOR_DECIMAL,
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
  ): NumpadValidationResult {
    val trimmed = rawText.trim()
    if (trimmed.isEmpty() || trimmed == "-" || trimmed == "." || trimmed == "-.") {
      return NumpadValidationResult.Invalid("Enter a value")
    }
    return when (mode) {
      NumpadMode.REACTIVE_INTEGER -> {
        if (trimmed.contains('.')) {
          return NumpadValidationResult.Invalid("Decimals are not allowed")
        }
        val parsed = trimmed.toLongOrNull()
          ?: return NumpadValidationResult.Invalid("Invalid whole number")
        if (parsed < 0L) {
          return NumpadValidationResult.Invalid("Value cannot be negative")
        }
        NumpadValidationResult.Valid(parsed.toDouble())
      }

      NumpadMode.ANCHOR_DECIMAL -> {
        if (!decimalRegex.matches(trimmed)) {
          return NumpadValidationResult.Invalid("Invalid number")
        }
        val parsed = trimmed.toDoubleOrNull()
          ?.takeIf { it.isFinite() }
          ?: return NumpadValidationResult.Invalid("Invalid number")
        if (!allowNegativeLoad && parsed < 0.0) {
          return NumpadValidationResult.Invalid("Negative load is not allowed")
        }
        NumpadValidationResult.Valid(if (parsed == 0.0) 0.0 else parsed)
      }
    }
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
  ): String {
    val base = when (val result = validate(current, mode, allowNegativeLoad = true)) {
      is NumpadValidationResult.Valid -> result.value
      is NumpadValidationResult.Invalid -> 0.0
    }
    val next = base + delta
    return when (mode) {
      NumpadMode.REACTIVE_INTEGER -> max(0L, next.roundToLong()).toString()
      NumpadMode.ANCHOR_DECIMAL -> {
        val clamped = if (allowNegativeLoad) next else max(0.0, next)
        formatNumber(clamped)
      }
    }
  }

  fun formatNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    val normalized = BigDecimal.valueOf(value)
      .setScale(4, RoundingMode.HALF_UP)
      .stripTrailingZeros()
    return if (normalized.compareTo(BigDecimal.ZERO) == 0) "0" else normalized.toPlainString()
  }
}
