package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.CardioZone
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.HoldFillButton
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.rememberResponsiveSquareStepperSize
import me.fru1t.gitgood.core.ui.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.canvas.PreLockEffortTooltipPopup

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
internal fun SmallChipButton(
  icon: GitGoodIconType,
  contentDescription: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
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
      Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
      ) {
        GitGoodIcon(
          icon = icon,
          contentDescription = contentDescription,
          tint = colors.inkPrimary,
          size = 14.dp,
        )
      }
    }
  }
}

@Composable
internal fun SetMetricEditorFooter(
  isCompleted: Boolean,
  isShortfall: Boolean,
  isEffortLocked: Boolean = true,
  validationErrorCount: Int = 0,
  onSaveTarget: () -> Unit,
  onHoldToLog: () -> Unit,
  onSaveCompleted: () -> Unit,
  onDismiss: () -> Unit,
  onGoToSessionEffort: () -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var showPreLockTooltip by remember(isEffortLocked) { mutableStateOf(false) }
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
      Box(modifier = Modifier.weight(1f)) {
        HoldFillButton(
          onHoldComplete = onHoldToLog,
          onDisabledTap = { showPreLockTooltip = true },
          enabled = isEffortLocked,
          holdDurationMs = 400L,
          resetFillOnComplete = false,
          resetTrigger = validationErrorCount,
          containerColor = colors.commitSoftFill,
          fillColor = colors.commit,
          borderColor = colors.commit.copy(alpha = 0.65f),
          contentColor = colors.commitHi,
          cornerRadius = GitGoodRadii.md,
          holdActionLabel = holdLabel,
          modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("entry_metric_hold_to_log"),
        ) { Text(holdLabel, style = typography.titleMd.copy(fontWeight = FontWeight.Bold)) }
        if (showPreLockTooltip && !isEffortLocked) {
          PreLockEffortTooltipPopup(
            showGoToEffort = true,
            onGoToEffort = {
              showPreLockTooltip = false
              onDismiss()
              onGoToSessionEffort()
            },
            onDismiss = { showPreLockTooltip = false },
            tagPrefix = "entry_prelock_effort",
            caretAlignEnd = false,
          )
        }
      }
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
internal fun StepperSquareButton(
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val buttonSize = rememberResponsiveSquareStepperSize()
  val isSingleSymbol = label == "−" || label == "+"
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    OutlinedButton(
      onClick = {
        focusManager.clearFocus()
        keyboardController?.hide()
        onClick()
      },
      shape = RoundedCornerShape(GitGoodRadii.md),
      border = BorderStroke(1.dp, colors.borderStrong),
      colors = ButtonDefaults.outlinedButtonColors(containerColor = colors.interactive, contentColor = colors.inkPrimary),
      contentPadding = PaddingValues(horizontal = 2.dp),
      modifier = modifier.size(buttonSize),
    ) {
      Text(
        text = label,
        style = GitGoodTheme.typography.monoTitleMd.copy(
          fontSize = if (isSingleSymbol) 16.sp else 13.sp,
          fontWeight = FontWeight.ExtraBold,
        ),
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}
