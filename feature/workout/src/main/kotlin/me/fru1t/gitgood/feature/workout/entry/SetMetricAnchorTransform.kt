package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.AnchorDimension

internal data class AnchorFontSizing(
  val numberSp: TextUnit,
  val bwPrefixSp: TextUnit,
  val unitSp: TextUnit,
)

/**
 * Preserves the base `26–30sp` input font size when text fits and smoothly scales down only when
 * wide bodyweight-offset strings (e.g. `BW + 135.5 lb`) would clip on narrow `344dp` viewports.
 */
internal fun resolveAnchorFontSizing(
  anchorText: String,
  isBodyweightRelative: Boolean,
  bodyweightFraction: Double,
  isWeightDimension: Boolean,
  unitDisplay: String,
  availableWidthDp: Float,
): AnchorFontSizing {
  val baseNum = if (anchorText.length >= 5) 26f else 30f
  val baseBw = 20f
  val baseUnit = 16f
  if (anchorText.isEmpty() || availableWidthDp <= 0f) {
    return AnchorFontSizing(baseNum.sp, baseBw.sp, baseUnit.sp)
  }
  val usableDp = (availableWidthDp - 10f).coerceAtLeast(56f)
  val estDp = if (isBodyweightRelative && isWeightDimension) {
    val bwPrefix = if (bodyweightFraction >= 0.999) {
      "BW"
    } else {
      "${(bodyweightFraction * 100.0).roundToInt().coerceIn(1, 99)}% BW"
    }
    if (anchorText == "0") {
      bwPrefix.length * baseNum * 0.64f
    } else {
      val magLen = anchorText.removePrefix("-").length
      val unitChars = if (unitDisplay.isEmpty()) 0 else unitDisplay.length + 1
      (bwPrefix.length + 1) * baseBw * 0.64f + 5f + magLen * baseNum * 0.64f + unitChars * baseUnit * 0.64f
    }
  } else {
    val unitChars = if (unitDisplay.isEmpty()) 0 else unitDisplay.length + 1
    anchorText.length * baseNum * 0.64f + unitChars * baseUnit * 0.64f
  }
  val scale = if (estDp > usableDp) (usableDp / estDp).coerceIn(0.55f, 1f) else 1f
  return AnchorFontSizing(
    numberSp = (baseNum * scale).sp,
    bwPrefixSp = (baseBw * scale).sp,
    unitSp = (baseUnit * scale).sp,
  )
}

/**
 * Formats anchor input text inline with its unit (`40 lb`, `BW + 25 lb`, `BW - 30 lb`, `BW`)
 * while preserving exact cursor & selection mapping back to the raw editable string.
 */
internal class AnchorUnitVisualTransformation(
  private val isBodyweightRelative: Boolean,
  private val bodyweightFraction: Double,
  private val anchorDimension: AnchorDimension,
  private val unitDisplay: String,
  private val unitColor: Color,
  private val bwPrefixFontSize: TextUnit = 20.sp,
  private val unitFontSize: TextUnit = 16.sp,
) : VisualTransformation {

  override fun filter(text: AnnotatedString): TransformedText {
    if (text.isEmpty()) {
      return TransformedText(text, OffsetMapping.Identity)
    }
    if (isBodyweightRelative && anchorDimension == AnchorDimension.WEIGHT) {
      return filterBodyweight(text.text)
    }
    if (anchorDimension == AnchorDimension.DURATION) {
      return TransformedText(text, OffsetMapping.Identity)
    }
    val suffix = when (anchorDimension) {
      AnchorDimension.INCLINE -> "%"
      else -> if (unitDisplay.isEmpty()) "" else " $unitDisplay"
    }
    if (suffix.isEmpty()) {
      return TransformedText(text, OffsetMapping.Identity)
    }
    val transformed = buildAnnotatedString {
      append(text)
      withStyle(SpanStyle(color = unitColor, fontSize = unitFontSize)) {
        append(suffix)
      }
    }
    val len = text.length
    val mapping = object : OffsetMapping {
      override fun originalToTransformed(offset: Int): Int = offset.coerceIn(0, len)
      override fun transformedToOriginal(offset: Int): Int = offset.coerceIn(0, len)
    }
    return TransformedText(transformed, mapping)
  }

  private fun filterBodyweight(raw: String): TransformedText {
    val bwPrefix = if (bodyweightFraction >= 0.999) {
      "BW"
    } else {
      val pct = (bodyweightFraction * 100.0).roundToInt().coerceIn(1, 99)
      "$pct% BW"
    }
    if (raw == "0") {
      val transformed = AnnotatedString(bwPrefix)
      val mapping = object : OffsetMapping {
        override fun originalToTransformed(offset: Int): Int =
          if (offset <= 0) 0 else bwPrefix.length

        override fun transformedToOriginal(offset: Int): Int =
          if (offset <= 0) 0 else 1
      }
      return TransformedText(transformed, mapping)
    }

    val isNegative = raw.startsWith("-")
    val magnitude = if (isNegative) raw.substring(1) else raw
    val op = if (isNegative) "-" else "+"
    val prefixStyle = SpanStyle(color = unitColor, fontSize = bwPrefixFontSize)
    val narrowSpace = SpanStyle(color = unitColor, fontSize = 5.sp)
    val transformed = buildAnnotatedString {
      withStyle(prefixStyle) { append(bwPrefix) }
      withStyle(narrowSpace) { append(" ") }
      withStyle(prefixStyle) { append(op) }
      withStyle(narrowSpace) { append(" ") }
      append(magnitude)
      if (magnitude.isNotEmpty() && unitDisplay.isNotEmpty()) {
        withStyle(SpanStyle(color = unitColor, fontSize = unitFontSize)) {
          append(" $unitDisplay")
        }
      }
    }
    val prefixLen = bwPrefix.length + 3
    val maxTrans = prefixLen + magnitude.length
    val mapping = object : OffsetMapping {
      override fun originalToTransformed(offset: Int): Int = if (isNegative) {
        if (offset <= 0) 0 else (prefixLen + (offset - 1)).coerceIn(0, maxTrans)
      } else {
        (prefixLen + offset).coerceIn(prefixLen, maxTrans)
      }

      override fun transformedToOriginal(offset: Int): Int = if (isNegative) {
        if (offset < prefixLen) {
          if (offset <= 0) 0 else 1
        } else {
          (1 + (offset - prefixLen)).coerceIn(0, raw.length)
        }
      } else {
        (offset - prefixLen).coerceIn(0, raw.length)
      }
    }
    return TransformedText(transformed, mapping)
  }

  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is AnchorUnitVisualTransformation) return false
    return isBodyweightRelative == other.isBodyweightRelative &&
      bodyweightFraction == other.bodyweightFraction &&
      anchorDimension == other.anchorDimension &&
      unitDisplay == other.unitDisplay &&
      unitColor == other.unitColor &&
      bwPrefixFontSize == other.bwPrefixFontSize &&
      unitFontSize == other.unitFontSize
  }

  override fun hashCode(): Int {
    var result = isBodyweightRelative.hashCode()
    result = 31 * result + bodyweightFraction.hashCode()
    result = 31 * result + anchorDimension.hashCode()
    result = 31 * result + unitDisplay.hashCode()
    result = 31 * result + unitColor.hashCode()
    result = 31 * result + bwPrefixFontSize.hashCode()
    result = 31 * result + unitFontSize.hashCode()
    return result
  }
}
