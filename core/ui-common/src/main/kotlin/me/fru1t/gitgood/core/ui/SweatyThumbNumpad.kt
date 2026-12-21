package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Obsidian Forge numeric keypad with `±` equipment-increment steppers for sweaty-thumb set entry.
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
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
    Surface(
      modifier = Modifier.fillMaxWidth(),
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.canvas,
      border = BorderStroke(
        width = 1.dp,
        color = if (text.isNotEmpty() && validation is NumpadValidationResult.Invalid) {
          colors.destructive
        } else {
          colors.borderStrong
        },
      ),
    ) {
      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.End,
      ) {
        Text(
          text = displayText,
          style = typography.monoDisplayLg,
          color = if (text.isEmpty()) colors.inkMuted else colors.inkPrimary,
          modifier = Modifier.testTag("numpad_display"),
        )
        if (text.isNotEmpty() && validation is NumpadValidationResult.Invalid) {
          Text(
            text = validation.reason,
            style = typography.labelSm,
            color = colors.destructive,
            modifier = Modifier.testTag("numpad_error"),
          )
        }
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      NumpadKey(
        label = "-$stepLabel",
        onClick = { updateText(NumpadValidator.step(text, -incrementStep, mode, allowNegativeLoad)) },
        containerColor = colors.xpSoftFill,
        borderColor = colors.xpSoftBorder,
        contentColor = colors.xpHi,
        modifier = Modifier.weight(1f).testTag("numpad_step_minus"),
      )
      NumpadKey(
        label = "+$stepLabel",
        onClick = { updateText(NumpadValidator.step(text, incrementStep, mode, allowNegativeLoad)) },
        containerColor = colors.xpSoftFill,
        borderColor = colors.xpSoftBorder,
        contentColor = colors.xpHi,
        modifier = Modifier.weight(1f).testTag("numpad_step_plus"),
      )
    }

    listOf(listOf('7', '8', '9'), listOf('4', '5', '6'), listOf('1', '2', '3')).forEach { row ->
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        row.forEach { digit ->
          NumpadKey(
            label = digit.toString(),
            onClick = { updateText(NumpadValidator.appendDigit(text, digit)) },
            modifier = Modifier.weight(1f).testTag("numpad_key_$digit"),
          )
        }
      }
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (showDecimal) {
        NumpadKey(
          label = ".",
          onClick = { updateText(NumpadValidator.appendDecimal(text, mode)) },
          modifier = Modifier.weight(1f).testTag("numpad_key_decimal"),
        )
      } else {
        NumpadKey(
          label = "Clear",
          onClick = { updateText(NumpadValidator.clear()) },
          contentColor = colors.inkSecondary,
          modifier = Modifier.weight(1f).testTag("numpad_clear"),
        )
      }
      NumpadKey(
        label = "0",
        onClick = { updateText(NumpadValidator.appendDigit(text, '0')) },
        modifier = Modifier.weight(1f).testTag("numpad_key_0"),
      )
      NumpadKey(
        label = "⌫",
        onClick = { updateText(NumpadValidator.backspace(text)) },
        contentColor = colors.inkSecondary,
        modifier = Modifier.weight(1f).testTag("numpad_backspace"),
      )
    }

    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      if (showSignToggle) {
        NumpadKey(
          label = "±",
          onClick = { updateText(NumpadValidator.toggleSign(text, mode, allowNegativeLoad)) },
          contentColor = colors.xpHi,
          modifier = Modifier.weight(1f).testTag("numpad_sign"),
        )
      }
      if (showDecimal) {
        NumpadKey(
          label = "Clear",
          onClick = { updateText(NumpadValidator.clear()) },
          contentColor = colors.inkSecondary,
          modifier = Modifier.weight(1f).testTag("numpad_clear"),
        )
      }
      if (onDismiss != null) {
        TextButton(
          onClick = onDismiss,
          colors = ButtonDefaults.textButtonColors(contentColor = colors.inkSecondary),
          modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("numpad_dismiss"),
        ) { Text(text = "Cancel", style = typography.labelSm) }
      }
      Button(
        onClick = { if (validation is NumpadValidationResult.Valid) onConfirm(validation.value) },
        enabled = validation is NumpadValidationResult.Valid,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
          disabledContainerColor = colors.interactive,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("numpad_confirm"),
      ) { Text(text = confirmLabel, style = typography.titleMd) }
    }
  }
}

@Composable
private fun NumpadKey(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  containerColor: Color = GitGoodTheme.colors.interactive,
  borderColor: Color = GitGoodTheme.colors.border,
  contentColor: Color = GitGoodTheme.colors.inkPrimary,
) {
  OutlinedButton(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    border = BorderStroke(1.dp, borderColor),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = containerColor,
      contentColor = contentColor,
    ),
    modifier = modifier.heightIn(min = 48.dp),
  ) {
    Text(text = label, style = GitGoodTheme.typography.monoTitleMd)
  }
}
