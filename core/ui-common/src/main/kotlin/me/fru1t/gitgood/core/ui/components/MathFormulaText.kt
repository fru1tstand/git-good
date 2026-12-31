package me.fru1t.gitgood.core.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.isSpecified

private const val SUBSCRIPT_SCALE = 0.72f
private const val SUPERSCRIPT_SUB_SCALE = 0.56f
private val SUPERSCRIPT_SUB_SHIFT = BaselineShift(0.22f)

private val MATH_TOKEN_REGEX = Regex(
  """(?<=[A-Za-z0-9)\]])(\^\{([^}]+)\}|\^\(([^)]+)\)|\^([A-Za-z0-9+-]+)|_\{([^}]+)\}|_([A-Za-z0-9]+))""",
)

private val NESTED_SUB_REGEX = Regex("""_\{([^}]+)\}|_([A-Za-z0-9]+)""")

/**
 * Builds an [AnnotatedString] for a single mathematical [base] symbol with optional [subscript]
 * and [superscript] segments using Compose [BaselineShift] rather than Unicode subscript glyphs.
 */
fun buildMathSymbol(
  base: String,
  subscript: String? = null,
  superscript: String? = null,
  baseFontSize: TextUnit,
  subscriptColor: Color? = null,
): AnnotatedString = buildAnnotatedString {
  append(base)
  if (!subscript.isNullOrEmpty()) {
    withStyle(
      SpanStyle(
        fontSize = scaledTextUnit(baseFontSize, SUBSCRIPT_SCALE),
        baselineShift = BaselineShift.Subscript,
        color = subscriptColor ?: Color.Unspecified,
      ),
    ) {
      append(subscript)
    }
  }
  if (!superscript.isNullOrEmpty()) {
    appendSuperscriptSegment(
      rawSuperscript = superscript,
      baseFontSize = baseFontSize,
      subscriptColor = subscriptColor,
    )
  }
}

/**
 * Parses inline math markup (`A_{1,e}`, `A_1`, `k_e`, `s_{e,m}`, `s_{e,Legs}`, `s_em`,
 * `MSI_{chest}`, `R^{-k_e}`, `R^(-k_e)`) into an [AnnotatedString] with true typographic
 * subscripts and superscripts and zero raw `_` or `{}` characters.
 */
fun formatMathFormulaText(
  raw: String,
  baseFontSize: TextUnit,
  subscriptColor: Color? = null,
): AnnotatedString {
  val matches = MATH_TOKEN_REGEX.findAll(raw).toList()
  if (matches.isEmpty()) return AnnotatedString(raw)

  return buildAnnotatedString {
    var cursor = 0
    for (match in matches) {
      if (match.range.first > cursor) {
        append(raw.substring(cursor, match.range.first))
      }
      val superscriptRaw = match.groups[2]?.value
        ?: match.groups[3]?.value
        ?: match.groups[4]?.value
      val subscriptRaw = match.groups[5]?.value ?: match.groups[6]?.value

      when {
        superscriptRaw != null -> appendSuperscriptSegment(
          rawSuperscript = superscriptRaw,
          baseFontSize = baseFontSize,
          subscriptColor = subscriptColor,
        )
        subscriptRaw != null -> withStyle(
          SpanStyle(
            fontSize = scaledTextUnit(baseFontSize, SUBSCRIPT_SCALE),
            baselineShift = BaselineShift.Subscript,
            color = subscriptColor ?: Color.Unspecified,
          ),
        ) {
          append(subscriptRaw)
        }
      }
      cursor = match.range.last + 1
    }
    if (cursor < raw.length) {
      append(raw.substring(cursor))
    }
  }
}

/**
 * Renders [text] with typographic subscripts and superscripts parsed by [formatMathFormulaText].
 */
@Composable
fun MathFormulaText(
  text: String,
  style: TextStyle = LocalTextStyle.current,
  color: Color = Color.Unspecified,
  subscriptColor: Color? = null,
  modifier: Modifier = Modifier,
  maxLines: Int = Int.MAX_VALUE,
  overflow: TextOverflow = TextOverflow.Clip,
) {
  val fallbackSize = LocalTextStyle.current.fontSize
  val effectiveFontSize = if (style.fontSize.isSpecified) style.fontSize else fallbackSize
  val formatted = remember(text, effectiveFontSize, subscriptColor) {
    formatMathFormulaText(
      raw = text,
      baseFontSize = effectiveFontSize,
      subscriptColor = subscriptColor,
    )
  }
  Text(
    text = formatted,
    style = style,
    color = color,
    modifier = modifier,
    maxLines = maxLines,
    overflow = overflow,
  )
}

private fun AnnotatedString.Builder.appendSuperscriptSegment(
  rawSuperscript: String,
  baseFontSize: TextUnit,
  subscriptColor: Color?,
) {
  val nestedSubs = NESTED_SUB_REGEX.findAll(rawSuperscript).toList()
  val superStyle = SpanStyle(
    fontSize = scaledTextUnit(baseFontSize, SUBSCRIPT_SCALE),
    baselineShift = BaselineShift.Superscript,
  )
  if (nestedSubs.isEmpty()) {
    withStyle(superStyle) {
      append(rawSuperscript)
    }
    return
  }

  var cursor = 0
  for (sub in nestedSubs) {
    if (sub.range.first > cursor) {
      withStyle(superStyle) {
        append(rawSuperscript.substring(cursor, sub.range.first))
      }
    }
    val subText = sub.groups[1]?.value ?: sub.groups[2]?.value.orEmpty()
    withStyle(
      SpanStyle(
        fontSize = scaledTextUnit(baseFontSize, SUPERSCRIPT_SUB_SCALE),
        baselineShift = SUPERSCRIPT_SUB_SHIFT,
        color = subscriptColor ?: Color.Unspecified,
      ),
    ) {
      append(subText)
    }
    cursor = sub.range.last + 1
  }
  if (cursor < rawSuperscript.length) {
    withStyle(superStyle) {
      append(rawSuperscript.substring(cursor))
    }
  }
}

private fun scaledTextUnit(baseFontSize: TextUnit, scale: Float): TextUnit =
  if (baseFontSize.isSpecified) baseFontSize * scale else scale.em
