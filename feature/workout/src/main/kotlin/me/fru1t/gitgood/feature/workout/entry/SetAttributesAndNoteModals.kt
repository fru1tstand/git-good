package me.fru1t.gitgood.feature.workout.entry

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.SetAttribute
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * View 7 — Obsidian Forge Set Attributes sheet exposing multi-select toggles for `[W]`, `[D]`,
 * `[F]` (`#C084FC` non-red), `Finisher`, `[RP]`, and `Cut Short` with effect summaries.
 */
@Composable
fun SetAttributesPopover(
  state: SetEntryOverlayState.AttributesPopover,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ModalScrimScaffold(
    title = "Set Attributes — ${state.exerciseName}",
    onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
    dismissBehavior = ScrimDismissBehavior.SAVE,
    modifier = modifier.testTag("entry_attributes_popover"),
  ) {
    state.options.forEach { option ->
      val tag = "entry_attr_${option.attribute.name.lowercase()}"
      val accent = when (option.attribute) {
        SetAttribute.WARMUP -> colors.warmup
        SetAttribute.DROP_SET -> colors.dropset
        SetAttribute.FAILURE -> colors.failure
        SetAttribute.FINISHER, SetAttribute.REST_PAUSE -> colors.modifier
      }
      AttributeToggleRow(
        code = option.code,
        title = option.title,
        summary = option.effectSummary,
        accent = accent,
        checked = option.checked,
        tag = tag,
        onToggle = { onEvent(SetEntryUiEvent.ToggleAttribute(state.setId, option.attribute)) },
      )
    }

    HorizontalDivider(color = colors.border)

    AttributeToggleRow(
      code = "CUT",
      title = "Cut Short (Exercise)",
      summary = "Marks exercise stopped early; suppresses remaining auto-failure & PR check",
      accent = colors.resume,
      checked = state.isCutShort,
      tag = "entry_attr_cut_short",
      onToggle = { onEvent(SetEntryUiEvent.ToggleCutShort(state.draftExerciseId, !state.isCutShort)) },
    )
  }
}

@Composable
private fun AttributeToggleRow(
  code: String,
  title: String,
  summary: String,
  accent: Color,
  checked: Boolean,
  tag: String,
  onToggle: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    onClick = onToggle,
    containerColor = if (checked) colors.softFill(accent, alpha = 0.10f) else colors.card,
    borderColor = if (checked) colors.softBorder(accent, alpha = 0.45f) else colors.border,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    modifier = Modifier.fillMaxWidth().testTag(tag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f).padding(end = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.softFill(accent, alpha = 0.18f),
            border = BorderStroke(1.dp, colors.softBorder(accent, alpha = 0.50f)),
          ) {
            Text(
              text = code,
              style = typography.monoMicro,
              color = accent,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
          Text(text = title, style = typography.titleMd, color = colors.inkPrimary)
        }
        Text(text = summary, style = typography.labelSm, color = colors.inkSecondary)
      }
      Switch(
        checked = checked,
        onCheckedChange = { onToggle() },
        colors = SwitchDefaults.colors(
          checkedThumbColor = colors.inkInverse,
          checkedTrackColor = accent,
          uncheckedThumbColor = colors.inkSecondary,
          uncheckedTrackColor = colors.interactive,
          uncheckedBorderColor = colors.borderStrong,
        ),
        modifier = Modifier.testTag("${tag}_switch"),
      )
    }
  }
}

/**
 * View 7 — Obsidian Forge Per-Set Freeform Note Modal with Clear and Save actions.
 */
@Composable
fun SetNoteModal(
  state: SetEntryOverlayState.NoteEditor,
  onEvent: (SetEntryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var noteText by remember(state.setId, state.initialNote) {
    mutableStateOf(state.initialNote)
  }

  ModalScrimScaffold(
    title = "Set Note — ${state.exerciseName}",
    onDismiss = { onEvent(SetEntryUiEvent.Dismiss) },
    dismissBehavior = ScrimDismissBehavior.CANCEL,
    modifier = modifier.testTag("entry_note_modal"),
    footer = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { noteText = "" },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          border = BorderStroke(1.dp, colors.borderStrong),
          colors = ButtonDefaults.outlinedButtonColors(
            containerColor = colors.interactive,
            contentColor = colors.inkSecondary,
          ),
          modifier = Modifier.weight(1f).testTag("entry_note_clear"),
        ) { Text("Clear", style = typography.labelSm) }
        TextButton(
          onClick = { onEvent(SetEntryUiEvent.Dismiss) },
          modifier = Modifier.weight(1f).testTag("entry_note_cancel"),
        ) { Text("Cancel", style = typography.labelSm, color = colors.inkSecondary) }
        Button(
          onClick = {
            onEvent(SetEntryUiEvent.SaveNote(state.setId, noteText.trim().ifEmpty { null }))
          },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.xp,
            contentColor = colors.inkInverse,
          ),
          modifier = Modifier.weight(1f).testTag("entry_note_save"),
        ) { Text("Save", style = typography.labelSm) }
      }
    },
  ) {
    OutlinedTextField(
      value = noteText,
      onValueChange = { noteText = it },
      label = { Text("Per-set note") },
      placeholder = { Text("Add form cues, pain notes, or station details...") },
      minLines = 3,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("entry_note_input"),
    )
  }
}
