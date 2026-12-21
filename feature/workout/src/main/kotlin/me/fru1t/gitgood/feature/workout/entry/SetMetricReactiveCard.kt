package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Flanked Reps (or paired L/R) card with quick presets and auto-`[F]` shortfall indicator. */
@Composable
internal fun MetricReactiveStepperCard(
  state: SetEntryOverlayState.MetricEditor,
  reactiveText: String,
  leftText: String,
  rightText: String,
  activeField: MetricTargetField,
  isShortfall: Boolean,
  onSelectField: (MetricTargetField) -> Unit,
  onStepSingle: (Int) -> Unit,
  onSelectPreset: (Int) -> Unit,
  onStepLeft: (Int) -> Unit,
  onStepRight: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  if (state.isUnilateralSplit) {
    Row(
      modifier = modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      UnilateralSideCard(
        label = "LEFT ${state.reactiveUnitLabel.uppercase()}",
        valueText = leftText,
        selected = activeField == MetricTargetField.LEFT_REACTIVE,
        onSelect = { onSelectField(MetricTargetField.LEFT_REACTIVE) },
        onStep = onStepLeft,
        fieldTag = "entry_field_left",
        modifier = Modifier.weight(1f),
      )
      UnilateralSideCard(
        label = "RIGHT ${state.reactiveUnitLabel.uppercase()}",
        valueText = rightText,
        selected = activeField == MetricTargetField.RIGHT_REACTIVE,
        onSelect = { onSelectField(MetricTargetField.RIGHT_REACTIVE) },
        onStep = onStepRight,
        fieldTag = "entry_field_right",
        modifier = Modifier.weight(1f),
      )
    }
    if (isShortfall) AutoFailureShortfallBadge()
    return
  }

  val selected = activeField == MetricTargetField.REACTIVE
  ObsidianCard(
    modifier = modifier.fillMaxWidth(),
    containerColor = colors.card,
    borderColor = if (selected) colors.xp else colors.border,
    borderWidth = if (selected) 1.5.dp else 1.dp,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = state.reactiveUnitLabel.uppercase(), style = typography.monoMicro, color = colors.inkSecondary)
        if (isShortfall) AutoFailureShortfallBadge()
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StepperSquareButton(
          label = "−",
          onClick = { onStepSingle(-1) },
          modifier = Modifier.testTag("entry_reps_minus"),
        )
        Row(
          verticalAlignment = Alignment.Bottom,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          modifier = Modifier
            .testTag("entry_field_reactive")
            .clickable { onSelectField(MetricTargetField.REACTIVE) }
            .padding(horizontal = 12.dp, vertical = 4.dp),
        ) {
          Text(
            text = reactiveText.ifEmpty { "—" },
            style = typography.monoDisplayLg,
            color = colors.inkPrimary,
          )
          if (state.plannedReactive != null) {
            Text(text = "/ ${state.plannedReactive}", style = typography.monoBodyMd, color = colors.inkMuted)
          }
        }
        StepperSquareButton(
          label = "+",
          onClick = { onStepSingle(1) },
          modifier = Modifier.testTag("entry_reps_plus"),
        )
      }

      val base = (state.plannedReactive ?: reactiveText.toIntOrNull() ?: 8).coerceAtLeast(1)
      val presets = listOf(0, (base - 2).coerceAtLeast(1), (base - 1).coerceAtLeast(1), base, base + 2)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        val currentVal = reactiveText.toIntOrNull()
        presets.forEachIndexed { idx, preset ->
          val active = currentVal == preset
          Surface(
            onClick = { onSelectPreset(preset) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = if (active) colors.xpSoftFill else colors.interactive,
            border = BorderStroke(1.dp, if (active) colors.xp else colors.border),
            modifier = Modifier.weight(1f).testTag("entry_rep_preset_$idx"),
          ) {
            Text(
              text = preset.toString(),
              style = typography.monoLabelSm,
              color = if (active) colors.xpHi else colors.inkSecondary,
              modifier = Modifier.padding(vertical = 7.dp).align(Alignment.CenterVertically),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun UnilateralSideCard(
  label: String,
  valueText: String,
  selected: Boolean,
  onSelect: () -> Unit,
  onStep: (Int) -> Unit,
  fieldTag: String,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    modifier = modifier,
    containerColor = colors.card,
    borderColor = if (selected) colors.xp else colors.border,
    borderWidth = if (selected) 1.5.dp else 1.dp,
    contentPadding = PaddingValues(10.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(text = label, style = typography.monoMicro, color = colors.inkSecondary)
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StepperSquareButton(label = "−", onClick = { onStep(-1) }, compact = true)
        Text(
          text = valueText.ifEmpty { "—" },
          style = typography.monoTitleLg,
          color = colors.inkPrimary,
          modifier = Modifier.testTag(fieldTag).clickable(onClick = onSelect).padding(horizontal = 6.dp, vertical = 4.dp),
        )
        StepperSquareButton(label = "+", onClick = { onStep(1) }, compact = true)
      }
    }
  }
}
