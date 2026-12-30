package me.fru1t.gitgood.core.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.InputUnit

/**
 * Formats bodyweight-involved anchor loads without parens (`BW`, `BW + 25`, `BW - 30`,
 * `65% BW`, `65% BW + 25`, `65% BW - 30`, `30% BW`), returning `null` when
 * [bodyweightFraction] <= 0.0 or inputs are non-finite.
 */
internal object BodyweightAnchorFormatters {

  private const val ZERO_EPSILON = 0.005
  private val NARROW_SPACE_STYLE = SpanStyle(fontSize = 5.sp)

  fun formatValue(
    rawAnchor: Double,
    bodyweightFraction: Double,
  ): String? {
    if (!bodyweightFraction.isFinite() || bodyweightFraction <= 0.0 || !rawAnchor.isFinite()) {
      return null
    }
    val prefix = if (bodyweightFraction >= 0.999) {
      "BW"
    } else {
      val pct = (bodyweightFraction * 100.0).roundToInt().coerceIn(1, 99)
      "$pct% BW"
    }
    if (abs(rawAnchor) < ZERO_EPSILON) return prefix
    val magnitude = NumpadValidator.formatNumber(abs(rawAnchor))
    val sign = if (rawAnchor > 0.0) "+" else "-"
    return "$prefix $sign $magnitude"
  }

  fun formatAnnotatedValue(
    rawAnchor: Double,
    bodyweightFraction: Double,
  ): AnnotatedString? = formatValue(rawAnchor, bodyweightFraction)?.let(::withNarrowOperatorSpaces)

  fun withNarrowOperatorSpaces(formatted: String): AnnotatedString = buildAnnotatedString {
    val plusIdx = formatted.indexOf(" + ")
    val minusIdx = formatted.indexOf(" - ")
    val opIdx = when {
      plusIdx >= 0 -> plusIdx
      minusIdx >= 0 -> minusIdx
      else -> -1
    }
    if (opIdx < 0) {
      append(formatted)
    } else {
      append(formatted.substring(0, opIdx))
      withStyle(NARROW_SPACE_STYLE) { append(" ") }
      append(formatted[opIdx + 1])
      withStyle(NARROW_SPACE_STYLE) { append(" ") }
      append(formatted.substring(opIdx + 3))
    }
  }

  fun formatFull(
    rawAnchor: Double,
    bodyweightFraction: Double,
    inputUnit: InputUnit,
  ): String? {
    val value = formatValue(rawAnchor, bodyweightFraction) ?: return null
    if (abs(rawAnchor) < ZERO_EPSILON) return value
    return when (inputUnit) {
      InputUnit.LB -> "$value lb"
      InputUnit.KG -> "$value kg"
      InputUnit.PSI -> "$value psi"
      InputUnit.INTENSITY -> "$value Int"
    }
  }
}
