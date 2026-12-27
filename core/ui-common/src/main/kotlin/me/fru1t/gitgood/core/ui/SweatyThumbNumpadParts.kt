package me.fru1t.gitgood.core.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun NumpadStepperRow(
  incrementStep: Double,
  largeIncrementStep: Double?,
  isTimeBased: Boolean,
  onStep: (Double) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val stepSuffix = if (isTimeBased) "s" else ""
  val fineLabel = "${NumpadValidator.formatNumber(incrementStep)}$stepSuffix"
  val hasLarge = largeIncrementStep != null &&
    largeIncrementStep > 0.0 &&
    largeIncrementStep != incrementStep

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (hasLarge) {
      val largeLabel = "${NumpadValidator.formatNumber(largeIncrementStep)}$stepSuffix"
      NumpadKey(
        label = "-$largeLabel",
        onClick = { onStep(-largeIncrementStep) },
        containerColor = colors.interactive,
        borderColor = colors.borderStrong,
        contentColor = colors.inkPrimary,
        modifier = Modifier.weight(1f).testTag("numpad_step_large_minus"),
      )
    }
    NumpadKey(
      label = "-$fineLabel",
      onClick = { onStep(-incrementStep) },
      containerColor = colors.xpSoftFill,
      borderColor = colors.xpSoftBorder,
      contentColor = colors.xpHi,
      modifier = Modifier.weight(1f).testTag("numpad_step_minus"),
    )
    NumpadKey(
      label = "+$fineLabel",
      onClick = { onStep(incrementStep) },
      containerColor = colors.xpSoftFill,
      borderColor = colors.xpSoftBorder,
      contentColor = colors.xpHi,
      modifier = Modifier.weight(1f).testTag("numpad_step_plus"),
    )
    if (hasLarge) {
      val largeLabel = "${NumpadValidator.formatNumber(largeIncrementStep)}$stepSuffix"
      NumpadKey(
        label = "+$largeLabel",
        onClick = { onStep(largeIncrementStep) },
        containerColor = colors.interactive,
        borderColor = colors.borderStrong,
        contentColor = colors.inkPrimary,
        modifier = Modifier.weight(1f).testTag("numpad_step_large_plus"),
      )
    }
  }
}

@Composable
internal fun PaceUnitToggleRow(
  selectedUnit: PaceUnit,
  onSelectUnit: (PaceUnit) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    PaceUnit.entries.forEach { unit ->
      val selected = unit == selectedUnit
      Surface(
        onClick = { onSelectUnit(unit) },
        shape = RoundedCornerShape(GitGoodRadii.full),
        color = if (selected) colors.xpSoftFill else colors.interactive,
        border = BorderStroke(1.dp, if (selected) colors.xp else colors.border),
        modifier = Modifier.testTag("numpad_pace_unit_${unit.name}"),
      ) {
        Text(
          text = unit.label,
          style = typography.monoLabelSm,
          color = if (selected) colors.xpHi else colors.inkSecondary,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
internal fun NumpadKey(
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
    Text(text = label, style = GitGoodTheme.typography.monoTitleMd, maxLines = 1)
  }
}
