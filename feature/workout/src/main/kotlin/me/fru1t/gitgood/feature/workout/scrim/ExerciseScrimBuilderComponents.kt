package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScrimSetBuilderSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val completedSets = content.todaySets.filter { it.isCompleted }
  val incompleteSets = content.todaySets.filter { !it.isCompleted }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_set_builder"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (content.missingBodyweight) {
      ObsidianCard(
        containerColor = colors.legendarySoftFill,
        borderColor = colors.legendarySoftBorder,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxWidth().testTag("scrim_missing_bw_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Bodyweight missing for relative load.",
            style = typography.bodyMd,
            color = colors.legendaryHi,
            modifier = Modifier.weight(1f),
          )
          Button(
            onClick = { onEvent(ExerciseScrimUiEvent.OpenQuickBodyweight) },
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.legendary,
              contentColor = colors.inkInverse,
            ),
            modifier = Modifier.testTag("scrim_log_bodyweight_button"),
          ) {
            Text(
              text = "Log Bodyweight",
              style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
            )
          }
        }
      }
    } else if (content.isBodyweightRelative && content.bwEffLabel != null) {
      Text(
        text = "Bodyweight_eff: ${content.bwEffLabel}",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("scrim_bw_eff_label"),
      )
    }

    if (content.showTier0Notice) {
      Text(
        text = "No baseline yet — log Set 1 to calibrate",
        style = typography.bodyMd,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("scrim_tier0_notice"),
      )
    }

    if (completedSets.isNotEmpty()) {
      Text(
        text = "COMPLETED (${completedSets.size})",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = colors.inkMuted,
      )
      completedSets.forEach { setUi ->
        ScrimTodaySetRow(setUi = setUi, onEvent = onEvent)
      }
    }

    Text(
      text = "INCOMPLETE (${incompleteSets.size})",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.xp,
    )
    if (incompleteSets.isEmpty()) {
      ObsidianCard(
        containerColor = colors.card.copy(alpha = 0.65f),
        borderColor = colors.border,
        contentPadding = PaddingValues(12.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "All sets completed — add more below if needed.",
          style = typography.bodyMd,
          color = colors.inkSecondary,
        )
      }
    } else {
      incompleteSets.forEach { setUi ->
        ScrimTodaySetRow(setUi = setUi, onEvent = onEvent)
      }
    }

    Text(
      text = "QUICK-ADD SETS",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.inkSecondary,
    )
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.testTag("scrim_quick_add_row"),
    ) {
      content.quickAddPills.filter { it.visible }.forEach { pill ->
        OutlinedButton(
          onClick = { onEvent(ExerciseScrimUiEvent.QuickAddClicked(pill.type)) },
          enabled = pill.enabled,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          border = BorderStroke(1.dp, colors.borderStrong),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.interactive,
            contentColor = colors.inkPrimary,
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .heightIn(min = 38.dp)
            .testTag("scrim_quick_add_${pill.type.name}"),
        ) {
          Text(
            text = "${pill.label} (${pill.previewSummary})",
            style = typography.monoBodyMd.copy(fontWeight = FontWeight.SemiBold),
          )
        }
      }
    }

    HorizontalDivider(color = colors.border)

    Text(
      text = "MANUAL TARGET",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.inkSecondary,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = content.manualAnchorInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.ManualAnchorChanged(it)) },
        textStyle = typography.monoBodyMd.copy(color = colors.inkPrimary),
        label = { Text("Load (${content.stationSnapshot.inputUnit.name})", style = typography.labelSm) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("scrim_manual_anchor_input"),
      )
      OutlinedTextField(
        value = content.manualReactiveInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.ManualReactiveChanged(it)) },
        textStyle = typography.monoBodyMd.copy(color = colors.inkPrimary),
        label = { Text("Reps / Target", style = typography.labelSm) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.weight(1f).testTag("scrim_manual_reactive_input"),
      )
    }

    content.manualInputError?.let {
      Text(
        text = it,
        style = typography.bodyMd,
        color = colors.destructive,
        modifier = Modifier.testTag("scrim_manual_input_error"),
      )
    }

    val overloadColor = when {
      content.ghostPreview.isReactiveInfinity -> colors.legendaryHi
      content.ghostPreview.overloadDeltaLabel.startsWith("+") -> colors.commitHi
      else -> colors.xpHi
    }
    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.borderStrong,
      contentPadding = PaddingValues(12.dp),
      modifier = Modifier.fillMaxWidth().testTag("scrim_ghost_preview"),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Ghost: ${content.ghostPreview.suggestedTargetLabel} · Overload: ${content.ghostPreview.overloadDeltaLabel}",
          style = typography.monoBodyMd.copy(fontWeight = FontWeight.SemiBold),
          color = overloadColor,
          modifier = Modifier.testTag("scrim_ghost_summary"),
        )
        Text(
          text = "${content.ghostPreview.tierLabel} · Fatigue ${content.ghostPreview.fatigueLabel}",
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          modifier = Modifier.testTag("scrim_ghost_meta"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
          checked = content.manualWarmupChecked,
          onCheckedChange = { onEvent(ExerciseScrimUiEvent.ManualWarmupToggled(it)) },
          modifier = Modifier.testTag("scrim_manual_warmup_checkbox"),
        )
        Text("Warmup [W]", style = typography.monoBodyMd, color = colors.warmup)
      }
      Button(
        onClick = { onEvent(ExerciseScrimUiEvent.AddManualSetClicked) },
        enabled = content.isAddSetEnabled,
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(
          containerColor = colors.commit,
          contentColor = colors.inkInverse,
          disabledContainerColor = colors.interactive,
          disabledContentColor = colors.inkMuted,
        ),
        modifier = Modifier.testTag("scrim_add_set_button"),
      ) {
        Text(
          text = "+ Add Set",
          style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
        )
      }
    }
  }
}
