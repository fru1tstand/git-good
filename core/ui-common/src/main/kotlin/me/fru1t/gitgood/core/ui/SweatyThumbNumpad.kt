package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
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

/**
 * Structural numeric keypad with `±` equipment-increment steppers for sweaty-thumb set entry.
 */
@Composable
fun SweatyThumbNumpad(
  mode: NumpadMode,
  onConfirm: (Double) -> Unit,
  modifier: Modifier = Modifier,
  initialText: String = "",
  incrementStep: Double = if (mode == NumpadMode.REACTIVE_INTEGER) 1.0 else 2.5,
  allowNegativeLoad: Boolean = false,
  unitLabel: String? = null,
  confirmLabel: String = "Confirm",
  onDismiss: (() -> Unit)? = null,
  onValueTextChanged: ((String) -> Unit)? = null,
) {
  var text by remember(initialText, mode, allowNegativeLoad) { mutableStateOf(initialText) }
  val validation = NumpadValidator.validate(text, mode, allowNegativeLoad)
  val showDecimal = mode == NumpadMode.ANCHOR_DECIMAL
  val showSignToggle = mode == NumpadMode.ANCHOR_DECIMAL && allowNegativeLoad
  val stepLabel = NumpadValidator.formatNumber(incrementStep)

  fun updateText(updated: String) {
    text = updated
    onValueTextChanged?.invoke(updated)
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val displayText = when {
      text.isEmpty() -> "—"
      unitLabel != null -> "$text $unitLabel"
      else -> text
    }
    Text(
      text = displayText,
      modifier = Modifier
        .align(Alignment.End)
        .testTag("numpad_display"),
    )
    if (text.isNotEmpty() && validation is NumpadValidationResult.Invalid) {
      Text(
        text = validation.reason,
        modifier = Modifier.testTag("numpad_error"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = {
          updateText(NumpadValidator.step(text, -incrementStep, mode, allowNegativeLoad))
        },
        modifier = Modifier.weight(1f).testTag("numpad_step_minus"),
      ) { Text(text = "-$stepLabel") }
      OutlinedButton(
        onClick = {
          updateText(NumpadValidator.step(text, incrementStep, mode, allowNegativeLoad))
        },
        modifier = Modifier.weight(1f).testTag("numpad_step_plus"),
      ) { Text(text = "+$stepLabel") }
    }

    listOf(listOf('7', '8', '9'), listOf('4', '5', '6'), listOf('1', '2', '3')).forEach { row ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        row.forEach { digit ->
          OutlinedButton(
            onClick = { updateText(NumpadValidator.appendDigit(text, digit)) },
            modifier = Modifier.weight(1f).testTag("numpad_key_$digit"),
          ) { Text(text = digit.toString()) }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (showDecimal) {
        OutlinedButton(
          onClick = { updateText(NumpadValidator.appendDecimal(text, mode)) },
          modifier = Modifier.weight(1f).testTag("numpad_key_decimal"),
        ) { Text(text = ".") }
      } else {
        OutlinedButton(
          onClick = { updateText(NumpadValidator.clear()) },
          modifier = Modifier.weight(1f).testTag("numpad_clear"),
        ) { Text(text = "Clear") }
      }
      OutlinedButton(
        onClick = { updateText(NumpadValidator.appendDigit(text, '0')) },
        modifier = Modifier.weight(1f).testTag("numpad_key_0"),
      ) { Text(text = "0") }
      OutlinedButton(
        onClick = { updateText(NumpadValidator.backspace(text)) },
        modifier = Modifier.weight(1f).testTag("numpad_backspace"),
      ) { Text(text = "⌫") }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (showSignToggle) {
        OutlinedButton(
          onClick = { updateText(NumpadValidator.toggleSign(text, mode, allowNegativeLoad)) },
          modifier = Modifier.weight(1f).testTag("numpad_sign"),
        ) { Text(text = "±") }
      }
      if (showDecimal) {
        OutlinedButton(
          onClick = { updateText(NumpadValidator.clear()) },
          modifier = Modifier.weight(1f).testTag("numpad_clear"),
        ) { Text(text = "Clear") }
      }
      if (onDismiss != null) {
        TextButton(
          onClick = onDismiss,
          modifier = Modifier.weight(1f).testTag("numpad_dismiss"),
        ) { Text(text = "Cancel") }
      }
      Button(
        onClick = { if (validation is NumpadValidationResult.Valid) onConfirm(validation.value) },
        enabled = validation is NumpadValidationResult.Valid,
        modifier = Modifier.weight(1f).testTag("numpad_confirm"),
      ) { Text(text = confirmLabel) }
    }
  }
}
