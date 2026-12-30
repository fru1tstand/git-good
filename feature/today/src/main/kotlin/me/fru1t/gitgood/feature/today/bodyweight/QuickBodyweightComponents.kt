package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.model.WeightUnit
import me.fru1t.gitgood.core.ui.components.InlineNumericInputField
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.rememberResponsiveSquareStepperSize
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun BodyweightInputCard(
  content: QuickBodyweightContent,
  onEvent: (QuickBodyweightUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val buttonSize = rememberResponsiveSquareStepperSize()
  val isCompact = buttonSize < 44.dp
  val unitSuffix = " ${content.selectedUnit.name.lowercase()}"
  val spacing = if (isCompact) 4.dp else 6.dp
  val inputTextStyle = typography.monoTitleLg.copy(
    fontSize = if (isCompact) 19.sp else 22.sp,
    fontWeight = FontWeight.ExtraBold,
  )
  val showXpSticker = content.todayCheckinXpAvailable && !content.isEditMode

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(top = if (showXpSticker) 8.dp else 0.dp),
  ) {
    ObsidianCard(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("bodyweight_weight_card"),
      containerColor = colors.card,
      borderColor = if (content.weightError != null) colors.destructive else colors.border,
      cornerRadius = GitGoodRadii.md,
      contentPadding = PaddingValues(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UnitToggleRow(
          selectedUnit = content.selectedUnit,
          enabled = !content.isSaving,
          onSelectUnit = { onEvent(QuickBodyweightUiEvent.UnitChanged(it)) },
        )

        Row(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("bodyweight_steppers"),
          horizontalArrangement = Arrangement.spacedBy(spacing),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          BodyweightStepperSquareButton(
            label = "−1",
            enabled = !content.isSaving,
            buttonSize = buttonSize,
            compact = isCompact,
            tag = "bodyweight_step_minus_1",
            onClick = { onEvent(QuickBodyweightUiEvent.StepWeight(-1.0)) },
          )
          BodyweightStepperSquareButton(
            label = "−0.1",
            enabled = !content.isSaving,
            buttonSize = buttonSize,
            compact = isCompact,
            tag = "bodyweight_step_minus_0_1",
            onClick = { onEvent(QuickBodyweightUiEvent.StepWeight(-0.1)) },
          )
          Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
          ) {
            InlineNumericInputField(
              value = content.weightInput,
              onValueChange = { onEvent(QuickBodyweightUiEvent.WeightInputChanged(it)) },
              keyboardType = KeyboardType.Decimal,
              textStyle = inputTextStyle,
              placeholder = if (content.selectedUnit == WeightUnit.KG) "79.0" else "174.0",
              isError = content.weightError != null,
              suffix = unitSuffix,
              suffixColor = colors.inkSecondary,
              modifier = Modifier
                .fillMaxWidth()
                .testTag("bodyweight_weight_input"),
            )
          }
          BodyweightStepperSquareButton(
            label = "+0.1",
            enabled = !content.isSaving,
            buttonSize = buttonSize,
            compact = isCompact,
            tag = "bodyweight_step_plus_0_1",
            onClick = { onEvent(QuickBodyweightUiEvent.StepWeight(0.1)) },
          )
          BodyweightStepperSquareButton(
            label = "+1",
            enabled = !content.isSaving,
            buttonSize = buttonSize,
            compact = isCompact,
            tag = "bodyweight_step_plus_1",
            onClick = { onEvent(QuickBodyweightUiEvent.StepWeight(1.0)) },
          )
        }
      }
    }

    if (showXpSticker) {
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
internal fun BodyweightStepperSquareButton(
  label: String,
  enabled: Boolean,
  buttonSize: Dp,
  compact: Boolean,
  tag: String,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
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
        .size(buttonSize)
        .testTag(tag),
    ) {
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(horizontal = if (compact) 2.dp else 4.dp),
      ) {
        Text(
          text = label,
          style = typography.monoLabelSm.copy(
            fontSize = if (compact && label.length > 2) 10.5.sp else 12.sp,
            fontWeight = FontWeight.Bold,
          ),
          color = if (enabled) colors.inkPrimary else colors.inkMuted,
          maxLines = 1,
          softWrap = false,
        )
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
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = { onSelectUnit(unit) },
          enabled = enabled,
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = if (selected) colors.xpSoftFill else colors.canvas,
          border = if (selected) BorderStroke(1.dp, colors.xpSoftBorder) else null,
          modifier = Modifier
            .weight(1f)
            .height(40.dp)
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
}
