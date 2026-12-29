package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.platform.testTag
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
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusRequester = remember { FocusRequester() }
  val buttonDim = if (compact) 36.dp else 44.dp
  val spacing = if (compact) 4.dp else 6.dp
  val inputStyle = if (compact) {
    typography.monoTitleMd.copy(fontWeight = FontWeight.ExtraBold)
  } else {
    typography.monoTitleLg.copy(fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
  }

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
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(spacing),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      StepperSquareButton(
        label = decrementLabel,
        enabled = decrementEnabled,
        minSize = buttonDim,
        compact = compact,
        onClick = onDecrement,
        tag = minusTestTag,
      )
      Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.Center,
        modifier = Modifier
          .weight(1f)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
          ) { focusRequester.requestFocus() },
      ) {
        InlineNumericInputField(
          value = value,
          onValueChange = onValueChange,
          keyboardType = keyboardType,
          allowColonTime = allowColonTime,
          textStyle = inputStyle,
          placeholder = placeholder,
          isError = isError,
          focusRequester = focusRequester,
          onDone = onDone,
          modifier = Modifier
            .weight(1f, fill = false)
            .widthIn(min = if (compact) 36.dp else 48.dp, max = 96.dp)
            .then(if (inputTestTag != null) Modifier.testTag(inputTestTag) else Modifier),
        )
        if (suffix != null) {
          Text(
            text = suffix,
            style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.inkSecondary,
            modifier = Modifier.padding(start = 2.dp, bottom = 4.dp),
          )
        }
      }
      StepperSquareButton(
        label = incrementLabel,
        enabled = incrementEnabled,
        minSize = buttonDim,
        compact = compact,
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
  onClick: () -> Unit,
  tag: String?,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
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
          style = (if (compact) typography.monoBodyMd else typography.monoTitleMd)
            .copy(fontWeight = FontWeight.ExtraBold),
          color = if (enabled) colors.inkPrimary else colors.inkMuted,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}
