package me.fru1t.gitgood.core.ui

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
