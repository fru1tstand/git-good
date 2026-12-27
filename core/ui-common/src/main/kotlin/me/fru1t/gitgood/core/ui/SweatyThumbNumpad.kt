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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Obsidian Forge numeric keypad with fine (`incrementStep`) + optional large (`largeIncrementStep`)
 * equipment steppers, `mm:ss` duration mode, and `m:ss` pace mode with unit toggle.
 */
@Composable
fun SweatyThumbNumpad(
  mode: NumpadMode,
  onConfirm: (Double) -> Unit,
  modifier: Modifier = Modifier,
  initialText: String = "",
  incrementStep: Double = defaultNumpadStep(mode),
  largeIncrementStep: Double? = null,
  allowNegativeLoad: Boolean = false,
  unitLabel: String? = null,
  initialPaceUnit: PaceUnit = PaceUnit.MIN_PER_MILE,
  onPaceUnitChanged: ((PaceUnit) -> Unit)? = null,
  confirmLabel: String = "Confirm",
  onDismiss: (() -> Unit)? = null,
  onValueTextChanged: ((String) -> Unit)? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var text by remember(initialText, mode, allowNegativeLoad) { mutableStateOf(initialText) }
  var paceUnit by remember(mode, initialPaceUnit) { mutableStateOf(initialPaceUnit) }

  val validation = NumpadValidator.validate(text, mode, allowNegativeLoad, paceUnit)
  val showDecimal = mode == NumpadMode.ANCHOR_DECIMAL
  val showColon = mode == NumpadMode.DURATION_MM_SS || mode == NumpadMode.PACE_MM_SS
  val showSignToggle = mode == NumpadMode.ANCHOR_DECIMAL && allowNegativeLoad
  val isTimeBased = showColon

  fun updateText(updated: String) {
    text = updated
    onValueTextChanged?.invoke(updated)
  }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    val activeUnitSuffix = when {
      mode == NumpadMode.PACE_MM_SS -> paceUnit.shortLabel
      unitLabel != null -> unitLabel
      else -> null
    }
    val displayText = when {
      text.isEmpty() -> "—"
      activeUnitSuffix != null -> "$text $activeUnitSuffix"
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
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        if (mode == NumpadMode.PACE_MM_SS) {
          PaceUnitToggleRow(
            selectedUnit = paceUnit,
            onSelectUnit = { newUnit ->
              if (newUnit != paceUnit) {
                val currentValid = NumpadValidator.validate(text, mode, allowNegativeLoad, paceUnit)
                if (currentValid is NumpadValidationResult.Valid && currentValid.value > 0.0) {
                  updateText(NumpadValidator.paceInputFromSpeedMps(currentValid.value, newUnit))
                }
                paceUnit = newUnit
                onPaceUnitChanged?.invoke(newUnit)
              }
            },
            modifier = Modifier.align(Alignment.Start),
          )
        }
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

    NumpadStepperRow(
      incrementStep = incrementStep,
      largeIncrementStep = largeIncrementStep,
      isTimeBased = isTimeBased,
      onStep = { delta ->
        updateText(NumpadValidator.step(text, delta, mode, allowNegativeLoad))
      },
    )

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
      when {
        showDecimal -> NumpadKey(
          label = ".",
          onClick = { updateText(NumpadValidator.appendDecimal(text, mode)) },
          modifier = Modifier.weight(1f).testTag("numpad_key_decimal"),
        )
        showColon -> NumpadKey(
          label = ":",
          onClick = { updateText(NumpadValidator.appendColon(text, mode)) },
          modifier = Modifier.weight(1f).testTag("numpad_key_colon"),
        )
        else -> NumpadKey(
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
      if (showDecimal || showColon) {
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

private fun defaultNumpadStep(mode: NumpadMode): Double = when (mode) {
  NumpadMode.REACTIVE_INTEGER -> 1.0
  NumpadMode.ANCHOR_DECIMAL -> 2.5
  NumpadMode.DURATION_MM_SS -> 15.0
  NumpadMode.PACE_MM_SS -> 5.0
}
