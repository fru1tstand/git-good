package me.fru1t.gitgood.core.model

import java.math.BigDecimal

/**
 * Canonical formatter and parser for `PinnedTupleKey` strings used consistently across
 * Sets, PRs, Calibration, and Custom Charts.
 *
 * Format: sorted `"dimension=siValue"` pairs joined by `"|"` (e.g., `"distance_m=4.572|duration_s=60"`),
 * or `""` when empty.
 */
object PinnedTupleKey {
  private const val PAIR_SEPARATOR = "|"
  private const val KEY_VALUE_SEPARATOR = "="

  /** Formats [values] into a deterministic canonical `PinnedTupleKey` string. */
  fun format(values: Map<MetricDimension, Double>): String {
    if (values.isEmpty()) return ""
    return values.entries
      .sortedBy { it.key.key }
      .joinToString(separator = PAIR_SEPARATOR) { (dimension, rawValue) ->
        require(rawValue.isFinite()) {
          "Pinned metric '${dimension.key}' value must be finite, was $rawValue."
        }
        "${dimension.key}$KEY_VALUE_SEPARATOR${formatNumber(rawValue)}"
      }
  }

  /**
   * Parses a canonical [raw] `PinnedTupleKey` string into a `Map<MetricDimension, Double>`.
   * Throws [IllegalArgumentException] on malformed delimiters, unknown dimensions, duplicates, or non-finite values.
   */
  fun parse(raw: String): Map<MetricDimension, Double> {
    if (raw.isEmpty()) return emptyMap()
    val segments = raw.split(PAIR_SEPARATOR)
    val result = LinkedHashMap<MetricDimension, Double>(segments.size)
    for (segment in segments) {
      require(segment.isNotEmpty()) {
        "Malformed PinnedTupleKey '$raw': empty segment."
      }
      val parts = segment.split(KEY_VALUE_SEPARATOR)
      require(parts.size == 2) {
        "Malformed PinnedTupleKey segment '$segment' in '$raw': expected exactly one '='."
      }
      val key = parts[0]
      val rawNum = parts[1]
      require(key.isNotEmpty() && key == key.trim()) {
        "Malformed PinnedTupleKey key '$key' in '$raw'."
      }
      require(rawNum.isNotEmpty() && rawNum == rawNum.trim()) {
        "Malformed PinnedTupleKey numeric value '$rawNum' in '$raw'."
      }
      val dimension = MetricDimension.fromKey(key)
        ?: throw IllegalArgumentException("Unknown MetricDimension key '$key' in '$raw'.")
      require(dimension !in result) {
        "Duplicate MetricDimension '${dimension.key}' in '$raw'."
      }
      val parsed = rawNum.toDoubleOrNull()
      require(parsed != null && parsed.isFinite()) {
        "Invalid finite number '$rawNum' for '${dimension.key}' in '$raw'."
      }
      result[dimension] = if (parsed == 0.0) 0.0 else parsed
    }
    return result
  }

  /** Safely parses [raw], returning `null` if malformed instead of throwing. */
  fun parseOrNull(raw: String): Map<MetricDimension, Double>? =
    try {
      parse(raw)
    } catch (_: IllegalArgumentException) {
      null
    }

  /** Normalizes [raw] through parse + format; throws [IllegalArgumentException] if invalid. */
  fun canonicalize(raw: String): String = format(parse(raw))

  private fun formatNumber(value: Double): String {
    val normalizedZero = if (value == 0.0) 0.0 else value
    if (normalizedZero == 0.0) return "0"
    return BigDecimal.valueOf(normalizedZero)
      .stripTrailingZeros()
      .toPlainString()
  }
}
