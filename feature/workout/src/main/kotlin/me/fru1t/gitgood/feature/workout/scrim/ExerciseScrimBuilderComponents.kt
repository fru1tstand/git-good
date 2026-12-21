package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("scrim_missing_bw_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            "Bodyweight missing for relative load.",
            style = typography.labelSm,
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
          ) { Text("Log Bodyweight", style = typography.labelSm) }
        }
      }
    } else if (content.isBodyweightRelative && content.bwEffLabel != null) {
      Text(
        "Bodyweight_eff: ${content.bwEffLabel}",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("scrim_bw_eff_label"),
      )
    }

    if (content.showTier0Notice) {
      Text(
        text = "No baseline yet — log Set 1 to calibrate",
        style = typography.labelSm,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("scrim_tier0_notice"),
      )
    }

    if (completedSets.isNotEmpty()) {
      Text(
        text = "COMPLETED (${completedSets.size})",
        style = typography.monoMicro,
        color = colors.inkMuted,
      )
      completedSets.forEach { setUi ->
        ScrimTodaySetRow(setUi = setUi, onEvent = onEvent)
      }
    }

    Text(
      text = "INCOMPLETE (${incompleteSets.size})",
      style = typography.monoMicro,
      color = colors.xp,
    )
    if (incompleteSets.isEmpty()) {
      ObsidianCard(
        containerColor = colors.card.copy(alpha = 0.65f),
        borderColor = colors.border,
        contentPadding = PaddingValues(10.dp),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(
          text = "All sets completed — add more below if needed.",
          style = typography.labelSm,
          color = colors.inkSecondary,
        )
      }
    } else {
      incompleteSets.forEach { setUi ->
        ScrimTodaySetRow(setUi = setUi, onEvent = onEvent)
      }
    }

    Text(text = "QUICK-ADD SETS", style = typography.monoMicro, color = colors.inkSecondary)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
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
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
          modifier = Modifier.testTag("scrim_quick_add_${pill.type.name}"),
        ) {
          Text("${pill.label} (${pill.previewSummary})", style = typography.monoLabelSm)
        }
      }
    }

    HorizontalDivider(color = colors.border)

    Text(text = "MANUAL TARGET", style = typography.monoMicro, color = colors.inkSecondary)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedTextField(
        value = content.manualAnchorInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.ManualAnchorChanged(it)) },
        label = { Text("Load (${content.stationSnapshot.inputUnit.name})") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.weight(1f).testTag("scrim_manual_anchor_input"),
      )
      OutlinedTextField(
        value = content.manualReactiveInput,
        onValueChange = { onEvent(ExerciseScrimUiEvent.ManualReactiveChanged(it)) },
        label = { Text("Reps / Target") },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = Modifier.weight(1f).testTag("scrim_manual_reactive_input"),
      )
    }

    content.manualInputError?.let {
      Text(
        text = it,
        style = typography.labelSm,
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
      contentPadding = PaddingValues(10.dp),
      modifier = Modifier.fillMaxWidth().testTag("scrim_ghost_preview"),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text = "Ghost: ${content.ghostPreview.suggestedTargetLabel} · Overload: ${content.ghostPreview.overloadDeltaLabel}",
          style = typography.monoLabelSm,
          color = overloadColor,
          modifier = Modifier.testTag("scrim_ghost_summary"),
        )
        Text(
          text = "${content.ghostPreview.tierLabel} · Fatigue ${content.ghostPreview.fatigueLabel}",
          style = typography.monoMicro,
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
        Text("Warmup [W]", style = typography.monoLabelSm, color = colors.warmup)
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
      ) { Text("+ Add Set", style = typography.labelSm) }
    }
  }
}
