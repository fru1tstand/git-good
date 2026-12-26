package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
  onStep: (Double) -> Unit,
  onAnchorTextChange: (String) -> Unit,
  onToggleAnchorSign: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val stepLabel = NumpadValidator.formatNumber(state.incrementStep)
  val anchorFocusRequester = remember { FocusRequester() }

  ObsidianCard(
    modifier = modifier.fillMaxWidth(),
    containerColor = colors.card,
    borderColor = colors.border,
    borderWidth = 1.dp,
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
          style = typography.monoLabelSm.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        if (state.isBodyweightRelative || state.allowNegativeAnchor) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (state.isBodyweightRelative) {
              Text(
                text = "BW = Bodyweight",
                style = typography.monoMicro,
                color = colors.inkMuted,
              )
            }
            if (state.allowNegativeAnchor) {
              CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Surface(
                  onClick = onToggleAnchorSign,
                  shape = RoundedCornerShape(GitGoodRadii.xs),
                  color = colors.interactive,
                  border = BorderStroke(1.dp, colors.borderStrong),
                  modifier = Modifier
                    .heightIn(min = 26.dp)
                    .testTag("entry_load_sign_toggle"),
                ) {
                  Text(
                    text = "±",
                    style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                    color = colors.inkPrimary,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
            }
          }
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
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
            ) { anchorFocusRequester.requestFocus() }
            .padding(horizontal = 10.dp, vertical = 2.dp),
        ) {
          InlineMetricNumericField(
            value = anchorText,
            onValueChange = onAnchorTextChange,
            keyboardType = KeyboardType.Decimal,
            allowNegative = state.allowNegativeAnchor,
            textStyle = typography.monoDisplayLg.copy(
              fontSize = 32.sp,
              fontWeight = FontWeight.ExtraBold,
            ),
            focusRequester = anchorFocusRequester,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("entry_field_anchor"),
          )
          Text(
            text = state.anchorUnitLabel,
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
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
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("entry_metric_save_target"),
      ) {
        Text(
          text = "Save Target",
          style = typography.bodyMd.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
        )
      }

      val holdLabel = if (isShortfall) "Hold to Log · [F]" else "Hold to Log"
      HoldFillButton(
        onHoldComplete = onHoldToLog,
        holdDurationMs = 400L,
        resetFillOnComplete = true,
        containerColor = colors.commitSoftFill,
        fillColor = colors.commit,
        borderColor = colors.commit.copy(alpha = 0.65f),
        contentColor = colors.commitHi,
        cornerRadius = GitGoodRadii.md,
        holdActionLabel = holdLabel,
        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("entry_metric_hold_to_log"),
      ) {
        Text(
          text = holdLabel,
          style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  } else {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TextButton(
        onClick = onDismiss,
        modifier = Modifier.weight(1f).testTag("entry_metric_cancel"),
      ) { Text("Cancel", style = typography.bodyMd, color = colors.inkSecondary) }
      Button(
        onClick = onSaveCompleted,
        shape = RoundedCornerShape(GitGoodRadii.md),
        colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
        modifier = Modifier.weight(1f).testTag("entry_metric_save"),
      ) { Text("Save", style = typography.titleMd.copy(fontWeight = FontWeight.Bold)) }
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
      style = GitGoodTheme.typography.monoMicro.copy(fontWeight = FontWeight.Bold),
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
  val dim = if (compact) 38.dp else 48.dp
  OutlinedButton(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.md),
    border = BorderStroke(1.dp, colors.borderStrong),
    colors = ButtonDefaults.outlinedButtonColors(
      containerColor = colors.interactive,
      contentColor = colors.inkPrimary,
    ),
    contentPadding = PaddingValues(0.dp),
    modifier = modifier.size(dim),
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.monoTitleMd.copy(
        fontSize = if (compact) 15.sp else 18.sp,
        fontWeight = FontWeight.ExtraBold,
      ),
    )
  }
}
