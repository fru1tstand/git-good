package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.SuffixVisualTransformation
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val MAX_DECIMAL_LENGTH = 8
private const val MAX_INTEGER_LENGTH = 4
private const val MAX_TIME_LENGTH = 8

/**
 * Sanitizes decimal load text while preserving intermediate editing states
 * (`""`, `"-"`, `"."`, `"0."`, `"-."`) so typing or backspacing never fights the user.
 */
internal fun sanitizeDecimalInput(raw: String, allowNegative: Boolean): String {
  val sb = StringBuilder(raw.length.coerceAtMost(MAX_DECIMAL_LENGTH))
  var seenDot = false
  for (ch in raw) {
    if (sb.length >= MAX_DECIMAL_LENGTH) break
    when {
      ch == '-' && allowNegative && sb.isEmpty() -> sb.append(ch)
      ch == '.' && !seenDot -> {
        seenDot = true
        sb.append(ch)
      }
      ch in '0'..'9' -> sb.append(ch)
    }
  }
  return sb.toString()
}

/** Sanitizes whole-number reactive text (`0-9` only, allowing empty while editing). */
internal fun sanitizeIntegerInput(raw: String): String =
  raw.filter { it in '0'..'9' }.take(MAX_INTEGER_LENGTH)

/** Sanitizes `mm:ss` / `h:mm:ss` duration or pace text (`0-9` and up to two `:` separators). */
internal fun sanitizeTimeInput(raw: String): String {
  val sb = StringBuilder(raw.length.coerceAtMost(MAX_TIME_LENGTH))
  var colons = 0
  for (ch in raw) {
    if (sb.length >= MAX_TIME_LENGTH) break
    when {
      ch in '0'..'9' -> sb.append(ch)
      ch == ':' && colons < 2 -> {
        colons++
        sb.append(ch)
      }
    }
  }
  return sb.toString()
}

/**
 * Inline numeric IME [BasicTextField] with select-all-on-focus, tap-caret overwrite protection,
 * no auto-focus on mount, and focus-only callback guarding so tapping never flips touched flags.
 */
@Composable
internal fun InlineMetricNumericField(
  value: String,
  onValueChange: (String) -> Unit,
  keyboardType: KeyboardType,
  allowNegative: Boolean = false,
  allowColonTime: Boolean = false,
  textStyle: TextStyle,
  placeholder: String = "—",
  modifier: Modifier = Modifier,
  focusRequester: FocusRequester = remember { FocusRequester() },
  onDone: () -> Unit = {},
  suffix: String? = null,
  suffixColor: Color = GitGoodTheme.colors.inkSecondary,
  visualTransformation: VisualTransformation? = null,
) {
  val colors = GitGoodTheme.colors
  val focusManager = LocalFocusManager.current
  val shape = RoundedCornerShape(GitGoodRadii.sm)

  var textFieldValue by remember {
    mutableStateOf(TextFieldValue(text = value, selection = TextRange(value.length)))
  }
  var isFocused by remember { mutableStateOf(false) }
  var pendingSelectAll by remember { mutableStateOf(false) }

  val currentValue = if (textFieldValue.text == value) {
    textFieldValue
  } else {
    TextFieldValue(text = value, selection = TextRange(value.length))
  }

  SideEffect {
    if (textFieldValue.text != value) {
      textFieldValue = currentValue
    }
  }

  // Fallback select-all after 1 frame when focus was triggered via FocusRequester (e.g. unit label tap).
  LaunchedEffect(isFocused) {
    if (isFocused && pendingSelectAll) {
      withFrameNanos { }
      if (isFocused && pendingSelectAll) {
        pendingSelectAll = false
        textFieldValue = textFieldValue.copy(selection = TextRange(0, textFieldValue.text.length))
      }
    }
  }

  BasicTextField(
    value = currentValue,
    onValueChange = { incoming ->
      val sanitized = when {
        allowColonTime -> sanitizeTimeInput(incoming.text)
        keyboardType == KeyboardType.Decimal ->
          sanitizeDecimalInput(incoming.text, allowNegative = allowNegative)
        else -> sanitizeIntegerInput(incoming.text)
      }
      if (incoming.text == textFieldValue.text) {
        val nextSelection = if (pendingSelectAll) {
          pendingSelectAll = false
          TextRange(0, incoming.text.length)
        } else {
          incoming.selection
        }
        textFieldValue = incoming.copy(selection = nextSelection)
      } else {
        pendingSelectAll = false
        val clampedSelection = TextRange(
          incoming.selection.start.coerceIn(0, sanitized.length),
          incoming.selection.end.coerceIn(0, sanitized.length),
        )
        textFieldValue = TextFieldValue(text = sanitized, selection = clampedSelection)
        if (sanitized != value) {
          onValueChange(sanitized)
        }
      }
    },
    singleLine = true,
    visualTransformation = visualTransformation ?: remember(suffix, suffixColor) {
      if (suffix.isNullOrEmpty()) {
        VisualTransformation.None
      } else {
        SuffixVisualTransformation(suffix = suffix, suffixColor = suffixColor)
      }
    },
    cursorBrush = SolidColor(colors.xp),
    textStyle = textStyle.copy(color = colors.inkPrimary, textAlign = TextAlign.Center),
    keyboardOptions = KeyboardOptions(
      keyboardType = if (allowColonTime) KeyboardType.Text else keyboardType,
      imeAction = ImeAction.Done,
    ),
    keyboardActions = KeyboardActions(
      onDone = {
        focusManager.clearFocus()
        onDone()
      },
    ),
    modifier = modifier
      .focusRequester(focusRequester)
      .onFocusChanged { focusState ->
        val becameFocused = focusState.isFocused && !isFocused
        isFocused = focusState.isFocused
        if (becameFocused) {
          pendingSelectAll = true
          textFieldValue = currentValue.copy(selection = TextRange(0, currentValue.text.length))
        } else if (!focusState.isFocused) {
          pendingSelectAll = false
        }
      },
    decorationBox = { innerTextField ->
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
          .background(
            color = if (isFocused) colors.canvas else Color.Transparent,
            shape = shape,
          )
          .then(
            if (isFocused) {
              Modifier.border(width = 1.dp, color = colors.xp, shape = shape)
            } else {
              Modifier.drawBehind {
                val strokePx = 1.dp.toPx()
                val y = size.height - strokePx / 2f
                drawLine(
                  color = colors.border.copy(alpha = 0.45f),
                  start = Offset(x = 6.dp.toPx(), y = y),
                  end = Offset(x = size.width - 6.dp.toPx(), y = y),
                  strokeWidth = strokePx,
                )
              }
            },
          )
          .padding(
            horizontal = if (suffix.isNullOrEmpty() && visualTransformation == null) 8.dp else 3.dp,
            vertical = 4.dp,
          ),
      ) {
        if (currentValue.text.isEmpty()) {
          val effectivePlaceholder = if (
            !suffix.isNullOrEmpty() && placeholder != "—" && !placeholder.endsWith(suffix)
          ) {
            "$placeholder$suffix"
          } else {
            placeholder
          }
          Text(
            text = effectivePlaceholder,
            style = textStyle.copy(color = colors.inkMuted, textAlign = TextAlign.Center),
          )
        }
        innerTextField()
      }
    },
  )
}
