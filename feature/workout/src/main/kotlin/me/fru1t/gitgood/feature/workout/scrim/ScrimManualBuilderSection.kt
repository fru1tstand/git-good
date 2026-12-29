package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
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

/** Manual target inputs, debounced ghost overload preview, and warmup/add-set controls for View 8. */
@Composable
internal fun ScrimManualBuilderSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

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
      label = { Text(content.anchorInputLabel, style = typography.labelSm) },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier.weight(1f).testTag("scrim_manual_anchor_input"),
    )
    OutlinedTextField(
      value = content.manualReactiveInput,
      onValueChange = { onEvent(ExerciseScrimUiEvent.ManualReactiveChanged(it)) },
      textStyle = typography.monoBodyMd.copy(color = colors.inkPrimary),
      label = { Text(content.reactiveInputLabel, style = typography.labelSm) },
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
