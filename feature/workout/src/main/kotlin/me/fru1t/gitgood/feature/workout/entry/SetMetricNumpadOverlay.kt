package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.PaceUnit
import me.fru1t.gitgood.core.ui.SweatyThumbNumpad
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun MetricNumpadHost(
  target: ActiveNumpadTarget,
  state: SetEntryOverlayState.MetricEditor,
  anchorText: String,
  reactiveText: String,
  leftText: String,
  rightText: String,
  paceUnit: PaceUnit,
  onPaceUnitChanged: (PaceUnit) -> Unit,
  onDismiss: () -> Unit,
  onValueConfirmed: (ActiveNumpadTarget, Double) -> Unit,
) {
  val isAnchor = target == ActiveNumpadTarget.ANCHOR
  val mode = if (isAnchor) {
    SetEntryValidator.anchorNumpadMode(state.anchorDimension)
  } else {
    SetEntryValidator.reactiveNumpadMode(state.reactiveDimension)
  }
  val initial = when (target) {
    ActiveNumpadTarget.ANCHOR -> anchorText
    ActiveNumpadTarget.REACTIVE -> reactiveText
    ActiveNumpadTarget.LEFT_REACTIVE -> leftText
    ActiveNumpadTarget.RIGHT_REACTIVE -> rightText
  }
  val step = if (isAnchor) {
    when (state.anchorDimension) {
      AnchorDimension.SPEED -> 5.0
      AnchorDimension.DURATION -> 15.0
      else -> state.incrementStep
    }
  } else if (state.reactiveDimension == ReactiveDimension.DURATION) {
    15.0
  } else {
    1.0
  }
  val largeStep = if (isAnchor) {
    when (state.anchorDimension) {
      AnchorDimension.SPEED -> 30.0
      AnchorDimension.DURATION -> 60.0
      else -> state.largeIncrementStep
    }
  } else if (state.reactiveDimension == ReactiveDimension.DURATION) {
    60.0
  } else {
    null
  }
  SweatyThumbNumpad(
    mode = mode,
    initialText = initial,
    incrementStep = step,
    largeIncrementStep = largeStep,
    allowNegativeLoad = isAnchor && state.allowNegativeAnchor,
    unitLabel = if (isAnchor && state.anchorDimension != AnchorDimension.SPEED) state.anchorUnitLabel else null,
    initialPaceUnit = paceUnit,
    onPaceUnitChanged = onPaceUnitChanged,
    onDismiss = onDismiss,
    onConfirm = { value -> onValueConfirmed(target, value) },
    modifier = Modifier.testTag("entry_metric_numpad"),
  )
}

@Composable
internal fun CardioTargetZoneRow(
  selectedZone: CardioZone?,
  onSelectZone: (CardioZone?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  ObsidianCard(
    modifier = modifier.fillMaxWidth().testTag("entry_cardio_zone_card"),
    containerColor = colors.card,
    borderColor = colors.border,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "ZONE",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = colors.inkSecondary,
      )
      val options = listOf<Pair<CardioZone?, String>>(
        null to "Auto",
        CardioZone.ZONE_2 to CardioZone.ZONE_2.shortLabel(),
        CardioZone.ZONE_3_4 to CardioZone.ZONE_3_4.shortLabel(),
        CardioZone.ZONE_5 to CardioZone.ZONE_5.shortLabel(),
      )
      options.forEach { (zone, label) ->
        val selected = selectedZone == zone
        CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
          Surface(
            onClick = {
              focusManager.clearFocus()
              keyboardController?.hide()
              onSelectZone(zone)
            },
            shape = RoundedCornerShape(GitGoodRadii.full),
            color = if (selected) colors.cardioSoftFill else colors.interactive,
            border = BorderStroke(1.dp, if (selected) colors.cardio else colors.border),
            modifier = Modifier
              .weight(1f)
              .testTag("entry_zone_chip_${zone?.name ?: "AUTO"}"),
          ) {
            Text(
              text = label,
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
              color = if (selected) colors.cardio else colors.inkSecondary,
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            )
          }
        }
      }
    }
  }
}

@Composable
internal fun SmallChipButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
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
      shape = RoundedCornerShape(GitGoodRadii.xs),
      color = colors.interactive,
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = modifier.heightIn(min = 26.dp),
    ) {
      Text(
        text = label,
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      )
    }
  }
}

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
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = onSaveTarget,
        shape = RoundedCornerShape(GitGoodRadii.md),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.interactive, contentColor = colors.inkPrimary),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
        modifier = Modifier.heightIn(min = 48.dp).testTag("entry_metric_save_target"),
      ) {
        Text("Save Target", style = typography.bodyMd.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold))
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
      ) { Text(holdLabel, style = typography.titleMd.copy(fontWeight = FontWeight.Bold)) }
    }
  } else {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      TextButton(onClick = onDismiss, modifier = Modifier.weight(1f).testTag("entry_metric_cancel")) {
        Text("Cancel", style = typography.bodyMd, color = colors.inkSecondary)
      }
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
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val dim = if (compact) 38.dp else 48.dp
  OutlinedButton(
    onClick = {
      focusManager.clearFocus()
      keyboardController?.hide()
      onClick()
    },
    shape = RoundedCornerShape(GitGoodRadii.md),
    border = BorderStroke(1.dp, colors.borderStrong),
    colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.interactive, contentColor = colors.inkPrimary),
    contentPadding = PaddingValues(0.dp),
    modifier = modifier.size(dim),
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.monoTitleMd.copy(
        fontSize = if (compact) 13.sp else 17.sp,
        fontWeight = FontWeight.ExtraBold,
      ),
      maxLines = 1,
    )
  }
}
