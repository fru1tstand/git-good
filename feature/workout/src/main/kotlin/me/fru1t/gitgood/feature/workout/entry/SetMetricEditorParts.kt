package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.NumpadValidator
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Flanked Load stepper card for View 7 Metric Editor. */
@Composable
internal fun MetricLoadStepperCard(
  state: SetEntryOverlayState.MetricEditor,
  anchorText: String,
  selected: Boolean,
  onSelect: () -> Unit,
  onStep: (Double) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val stepLabel = NumpadValidator.formatNumber(state.incrementStep)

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
        Text(
          text = "${state.anchorDimension.name} (${state.anchorUnitLabel})",
          style = typography.monoMicro,
          color = colors.inkSecondary,
        )
        if (state.isBodyweightRelative) {
          Text(text = "BW-Relative (±)", style = typography.monoMicro, color = colors.inkMuted)
        }
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StepperSquareButton(
          label = "−$stepLabel",
          onClick = { onStep(-state.incrementStep) },
          modifier = Modifier.testTag("entry_load_minus"),
        )
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier
            .weight(1f)
            .testTag("entry_field_anchor")
            .clickable(onClick = onSelect)
            .padding(vertical = 4.dp),
        ) {
          Text(text = anchorText.ifEmpty { "—" }, style = typography.monoDisplayLg, color = colors.inkPrimary)
          Text(text = state.anchorUnitLabel, style = typography.labelSm, color = colors.inkSecondary)
        }
        StepperSquareButton(
          label = "+$stepLabel",
          onClick = { onStep(state.incrementStep) },
          modifier = Modifier.testTag("entry_load_plus"),
        )
      }
    }
  }
}

/** Dual footer actions for incomplete sets (`Save Target` + `Hold to Log`) or `Save` for completed sets. */
@Composable
internal fun SetMetricEditorFooter(
  isCompleted: Boolean,
  isShortfall: Boolean,
  onSaveTarget: () -> Unit,
  onHoldToLog: () -> Unit,
  onSaveCompleted: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  if (!isCompleted) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = onSaveTarget,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("entry_metric_save_target"),
      ) { Text(text = "Save Target", style = typography.labelSm) }

      val holdLabel = if (isShortfall) "Hold to Log · [F]" else "Hold to Log"
      HoldFillButton(
        onHoldComplete = onHoldToLog,
        holdDurationMs = 400L,
        containerColor = colors.commitSoftFill,
        fillColor = colors.commit,
        borderColor = colors.commit.copy(alpha = 0.65f),
        contentColor = colors.commitHi,
        cornerRadius = GitGoodRadii.sm,
        holdActionLabel = holdLabel,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("entry_metric_hold_to_log"),
      ) { Text(text = holdLabel, style = typography.titleMd) }
    }
  } else {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.weight(1f).testTag("entry_metric_cancel"),
      ) { Text("Cancel", style = typography.labelSm, color = colors.inkSecondary) }
      Button(
        onClick = onSaveCompleted,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
        modifier = Modifier.weight(1f).testTag("entry_metric_save"),
      ) { Text("Save", style = typography.titleMd) }
    }
  }
}

@Composable
internal fun AutoFailureShortfallBadge(modifier: Modifier = Modifier) {
  val colors = GitGoodTheme.colors
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.xs),
    color = colors.softFill(colors.failure, alpha = 0.18f),
    border = BorderStroke(1.dp, colors.softBorder(colors.failure, alpha = 0.45f)),
    modifier = modifier.testTag("entry_auto_failure_badge"),
  ) {
    Text(
      text = "Auto-lights [F]",
      style = GitGoodTheme.typography.monoMicro,
      color = colors.failure,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
    )
  }
}

@Composable
internal fun StepperSquareButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val minDim = if (compact) 36.dp else 48.dp
  OutlinedButton(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    border = BorderStroke(1.dp, colors.borderStrong),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = colors.interactive,
      contentColor = colors.inkPrimary,
    ),
    contentPadding = PaddingValues(horizontal = if (compact) 6.dp else 10.dp, vertical = 6.dp),
    modifier = modifier.widthIn(min = minDim).heightIn(min = minDim),
  ) {
    Text(
      text = label,
      style = if (compact) GitGoodTheme.typography.monoLabelSm else GitGoodTheme.typography.monoTitleMd,
    )
  }
}
