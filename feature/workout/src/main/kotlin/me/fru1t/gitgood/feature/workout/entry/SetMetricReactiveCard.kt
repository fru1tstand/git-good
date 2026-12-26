package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Flanked Achieved Reps (or paired L/R) card with centered bold presets and auto-`[F]` badge. */
@Composable
internal fun MetricReactiveStepperCard(
  state: SetEntryOverlayState.MetricEditor,
  reactiveText: String,
  leftText: String,
  rightText: String,
  isShortfall: Boolean,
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
        onStep = onStepLeft,
        fieldTag = "entry_field_left",
        stepMinusTag = "entry_left_minus",
        stepPlusTag = "entry_left_plus",
        modifier = Modifier.weight(1f),
      )
      UnilateralSideCard(
        label = "RIGHT ${state.reactiveUnitLabel.uppercase()}",
        valueText = rightText,
        onStep = onStepRight,
        fieldTag = "entry_field_right",
        stepMinusTag = "entry_right_minus",
        stepPlusTag = "entry_right_plus",
        modifier = Modifier.weight(1f),
      )
    }
    if (isShortfall) AutoFailureShortfallBadge()
    return
  }

  ObsidianCard(
    modifier = modifier.fillMaxWidth(),
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "ACHIEVED ${state.reactiveUnitLabel.uppercase()}",
          style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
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
            .semantics(mergeDescendants = true) {}
            .testTag("entry_field_reactive")
            .padding(horizontal = 12.dp, vertical = 2.dp),
        ) {
          Text(
            text = reactiveText.ifEmpty { "—" },
            style = typography.monoDisplayLg.copy(fontSize = 32.sp, fontWeight = FontWeight.ExtraBold),
            color = colors.inkPrimary,
          )
          if (state.plannedReactive != null) {
            Text(
              text = "/ ${state.plannedReactive}",
              style = typography.monoBodyMd,
              color = colors.inkMuted,
            )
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
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Surface(
              onClick = { onSelectPreset(preset) },
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = if (active) colors.xpSoftFill else colors.interactive.copy(alpha = 0.7f),
              border = BorderStroke(1.dp, if (active) colors.xp else colors.border),
              modifier = Modifier
                .weight(1f)
                .heightIn(min = 36.dp)
                .testTag("entry_rep_preset_$idx"),
            ) {
              Box(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = preset.toString(),
                  style = typography.monoBodyMd.copy(fontWeight = FontWeight.ExtraBold),
                  color = if (active) colors.xpHi else colors.inkSecondary,
                )
              }
            }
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
  onStep: (Int) -> Unit,
  fieldTag: String,
  stepMinusTag: String,
  stepPlusTag: String,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    modifier = modifier,
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
    contentPadding = PaddingValues(10.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        text = label,
        style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
        color = colors.inkSecondary,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StepperSquareButton(
          label = "−",
          onClick = { onStep(-1) },
          compact = true,
          modifier = Modifier.testTag(stepMinusTag),
        )
        Text(
          text = valueText.ifEmpty { "—" },
          style = typography.monoTitleLg.copy(fontWeight = FontWeight.ExtraBold),
          color = colors.inkPrimary,
          modifier = Modifier.testTag(fieldTag).padding(horizontal = 6.dp, vertical = 2.dp),
        )
        StepperSquareButton(
          label = "+",
          onClick = { onStep(1) },
          compact = true,
          modifier = Modifier.testTag(stepPlusTag),
        )
      }
    }
  }
}
