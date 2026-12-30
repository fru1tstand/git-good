package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Shared flanked `- [input] +` numeric stepper with optional [label] and [suffix].
 * Supports compact `36.dp` buttons for dual-column layouts at `344.dp` folded width.
 */
@Composable
fun FlankedNumericStepper(
  value: String,
  onValueChange: (String) -> Unit,
  onDecrement: () -> Unit,
  onIncrement: () -> Unit,
  modifier: Modifier = Modifier,
  label: String? = null,
  decrementLabel: String = "−",
  incrementLabel: String = "+",
  decrementEnabled: Boolean = true,
  incrementEnabled: Boolean = true,
  suffix: String? = null,
  placeholder: String = "—",
  keyboardType: KeyboardType = KeyboardType.Number,
  allowColonTime: Boolean = false,
  isError: Boolean = false,
  compact: Boolean = false,
  onDone: () -> Unit = {},
  minusTestTag: String? = null,
  plusTestTag: String? = null,
  inputTestTag: String? = null,
  buttonSize: Dp = if (compact) 36.dp else rememberResponsiveSquareStepperSize(),
  inputMinWidth: Dp = if (compact) 34.dp else 42.dp,
  inputMaxWidth: Dp = if (allowColonTime) 72.dp else if (compact) 48.dp else 56.dp,
  fillCenterSpace: Boolean = true,
  inputTextStyle: TextStyle? = null,
  buttonTextStyle: TextStyle? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusRequester = remember { FocusRequester() }
  val spacing = if (compact) 4.dp else 6.dp
  val resolvedInputStyle = inputTextStyle ?: if (compact) {
    typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold)
  } else {
    typography.monoTitleLg.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
  }
  val resolvedButtonStyle = buttonTextStyle ?: (if (compact) typography.monoBodyMd else typography.monoTitleMd)
    .copy(fontWeight = FontWeight.ExtraBold)
  val effectiveInputMaxWidth = if (!suffix.isNullOrEmpty()) inputMaxWidth + 10.dp else inputMaxWidth

  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    if (label != null) {
      Text(
        text = label,
        style = typography.monoMicro,
        color = colors.inkSecondary,
        maxLines = 1,
      )
    }
    Row(
      modifier = if (fillCenterSpace) Modifier.fillMaxWidth() else Modifier,
      horizontalArrangement = Arrangement.spacedBy(spacing),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      StepperSquareButton(
        label = decrementLabel,
        enabled = decrementEnabled,
        minSize = buttonSize,
        compact = compact,
        textStyle = resolvedButtonStyle,
        onClick = onDecrement,
        tag = minusTestTag,
      )
      Box(
        contentAlignment = Alignment.Center,
        modifier = if (fillCenterSpace) Modifier.weight(1f) else Modifier,
      ) {
        InlineNumericInputField(
          value = value,
          onValueChange = onValueChange,
          keyboardType = keyboardType,
          allowColonTime = allowColonTime,
          textStyle = resolvedInputStyle,
          placeholder = placeholder,
          isError = isError,
          focusRequester = focusRequester,
          onDone = onDone,
          suffix = suffix,
          modifier = Modifier
            .widthIn(min = inputMinWidth, max = effectiveInputMaxWidth)
            .then(if (inputTestTag != null) Modifier.testTag(inputTestTag) else Modifier),
        )
      }
      StepperSquareButton(
        label = incrementLabel,
        enabled = incrementEnabled,
        minSize = buttonSize,
        compact = compact,
        textStyle = resolvedButtonStyle,
        onClick = onIncrement,
        tag = plusTestTag,
      )
    }
  }
}

@Composable
private fun StepperSquareButton(
  label: String,
  enabled: Boolean,
  minSize: Dp,
  compact: Boolean,
  textStyle: TextStyle,
  onClick: () -> Unit,
  tag: String?,
) {
  val colors = GitGoodTheme.colors
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = {
        focusManager.clearFocus()
        keyboardController?.hide()
        onClick()
      },
      enabled = enabled,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = if (enabled) colors.interactive else colors.canvas.copy(alpha = 0.65f),
      border = BorderStroke(1.dp, if (enabled) colors.borderStrong else colors.border),
      modifier = Modifier
        .defaultMinSize(minWidth = minSize, minHeight = minSize)
        .then(if (tag != null) Modifier.testTag(tag) else Modifier),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(horizontal = if (compact) 4.dp else 8.dp),
      ) {
        Text(
          text = label,
          style = textStyle,
          color = if (enabled) colors.inkPrimary else colors.inkMuted,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}
