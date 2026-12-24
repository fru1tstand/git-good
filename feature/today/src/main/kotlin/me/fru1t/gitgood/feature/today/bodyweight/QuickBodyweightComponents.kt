package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun WeightInputWellWithRibbon(
  content: QuickBodyweightContent,
  onInputChange: (String) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val unitSuffix = content.selectedUnit.name.lowercase()

  Box(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
    OutlinedTextField(
      value = content.weightInput,
      onValueChange = onInputChange,
      placeholder = {
        Text(
          text = if (content.selectedUnit == WeightUnit.KG) "79.0" else "174.0",
          style = typography.monoDisplayLg,
          color = colors.inkMuted,
        )
      },
      suffix = {
        Text(
          text = unitSuffix,
          style = typography.monoTitleMd,
          color = colors.inkSecondary,
        )
      },
      textStyle = typography.monoDisplayLg.copy(color = colors.inkPrimary),
      singleLine = true,
      isError = content.weightError != null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      shape = RoundedCornerShape(GitGoodRadii.md),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.canvas,
        unfocusedContainerColor = colors.canvas,
        errorContainerColor = colors.canvas,
        focusedBorderColor = colors.xp,
        unfocusedBorderColor = colors.borderStrong,
        errorBorderColor = colors.destructive,
        cursorColor = colors.xp,
      ),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("bodyweight_weight_input"),
    )

    if (content.todayCheckinXpAvailable && !content.isEditMode) {
      Box(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .zIndex(2f)
          .graphicsLayer {
            rotationZ = 9f
            translationY = -12f
            translationX = -6f
          }
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(Brush.horizontalGradient(listOf(colors.commit, colors.legendaryHi)))
          .border(1.dp, colors.inkPrimary.copy(alpha = 0.65f), RoundedCornerShape(GitGoodRadii.full))
          .padding(horizontal = 10.dp, vertical = 4.dp)
          .testTag("bodyweight_xp_ribbon"),
      ) {
        Text(
          text = "+20 XP!",
          style = typography.monoLabelSm,
          color = colors.inkInverse,
        )
      }
    }
  }
}

@Composable
internal fun BodyweightSteppersRow(
  enabled: Boolean,
  onStep: (Double) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val steps = listOf(
    Triple("−1", -1.0, "bodyweight_step_minus_1"),
    Triple("−0.1", -0.1, "bodyweight_step_minus_0_1"),
    Triple("+0.1", 0.1, "bodyweight_step_plus_0_1"),
    Triple("+1", 1.0, "bodyweight_step_plus_1"),
  )
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("bodyweight_steppers"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    steps.forEach { (label, delta, tag) ->
      Surface(
        onClick = { onStep(delta) },
        enabled = enabled,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.interactive,
        border = BorderStroke(1.dp, colors.borderStrong),
        modifier = Modifier
          .weight(1f)
          .height(48.dp)
          .testTag(tag),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = label,
            style = typography.monoLabelSm,
            color = colors.inkPrimary,
          )
        }
      }
    }
  }
}

@Composable
internal fun UnitToggleRow(
  selectedUnit: WeightUnit,
  enabled: Boolean,
  onSelectUnit: (WeightUnit) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .background(colors.canvas)
      .border(1.dp, colors.border, RoundedCornerShape(GitGoodRadii.sm))
      .padding(3.dp),
    horizontalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    WeightUnit.entries.forEach { unit ->
      val selected = selectedUnit == unit
      Surface(
        onClick = { onSelectUnit(unit) },
        enabled = enabled,
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = if (selected) colors.xpSoftFill else colors.canvas,
        border = if (selected) BorderStroke(1.dp, colors.xpSoftBorder) else null,
        modifier = Modifier
          .weight(1f)
          .height(44.dp)
          .testTag("bodyweight_unit_${unit.name}"),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            text = unit.name,
            style = typography.monoLabelSm,
            color = if (selected) colors.xpHi else colors.inkSecondary,
          )
        }
      }
    }
  }
}

@Composable
internal fun DateControlRow(
  content: QuickBodyweightContent,
  onEvent: (QuickBodyweightUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Surface(
      onClick = { onEvent(QuickBodyweightUiEvent.StepDateBack) },
      enabled = !content.isSaving,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.interactive,
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = Modifier
        .height(48.dp)
        .testTag("bodyweight_date_prev"),
    ) {
      Box(
        modifier = Modifier.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(text = "−1d", style = typography.monoLabelSm, color = colors.inkPrimary)
      }
    }

    OutlinedTextField(
      value = content.dateInputText,
      onValueChange = { onEvent(QuickBodyweightUiEvent.DateInputChanged(it)) },
      label = { Text(text = "Date", style = typography.monoLabelSm) },
      textStyle = typography.monoBodyMd.copy(color = colors.inkPrimary),
      singleLine = true,
      isError = content.dateError != null,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = colors.canvas,
        unfocusedContainerColor = colors.canvas,
        focusedBorderColor = colors.xp,
        unfocusedBorderColor = colors.border,
        errorBorderColor = colors.destructive,
      ),
      modifier = Modifier
        .weight(1f)
        .testTag("bodyweight_date_input"),
    )

    Surface(
      onClick = { onEvent(QuickBodyweightUiEvent.StepDateForward) },
      enabled = !content.isSaving,
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.interactive,
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = Modifier
        .height(48.dp)
        .testTag("bodyweight_date_next"),
    ) {
      Box(
        modifier = Modifier.padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(text = "+1d", style = typography.monoLabelSm, color = colors.inkPrimary)
      }
    }
  }
}
