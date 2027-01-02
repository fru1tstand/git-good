package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** View 8 — Obsidian Forge setup card (`Rest Timer`, `Station`, `Setup Notes`) + `Edit Exercise` & `Cut Short`. */
@Composable
internal fun ScrimHeaderControlsSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var notesHadFocus by remember { mutableStateOf(false) }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_header_controls"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (content.needsStationDefaultPrompt) {
      ObsidianCard(
        onClick = { onEvent(ExerciseScrimUiEvent.OpenStationPickerClicked) },
        containerColor = colors.legendarySoftFill,
        borderColor = colors.legendarySoftBorder,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier.fillMaxWidth().testTag("scrim_station_prompt_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.WARNING,
            contentDescription = null,
            tint = colors.legendaryHi,
            size = 16.dp,
          )
          Text(
            text = "Default station removed — Pick station",
            style = typography.labelSm,
            color = colors.legendaryHi,
            modifier = Modifier.weight(1f),
          )
          Surface(
            onClick = { onEvent(ExerciseScrimUiEvent.OpenStationPickerClicked) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.interactive,
            border = BorderStroke(1.dp, colors.legendarySoftBorder),
            modifier = Modifier.testTag("scrim_station_prompt_button"),
          ) {
            Text(
              text = "Pick station",
              style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
              color = colors.legendaryHi,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
      }
    }

    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.border,
      contentPadding = PaddingValues(0.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      ScrimRestStepperBlock(content = content, onEvent = onEvent)

      HorizontalDivider(color = colors.border)

      Column(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("scrim_station_badge")
          .clickable { onEvent(ExerciseScrimUiEvent.OpenStationSheet) }
          .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = "STATION",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = content.stationLabel,
            style = typography.monoBodyMd,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
          GitGoodIcon(
            icon = GitGoodIconType.SETTINGS,
            contentDescription = null,
            size = 18.dp,
            tint = colors.xpHi,
          )
        }
      }

      HorizontalDivider(color = colors.border)

      Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "SETUP NOTES",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
        )
        OutlinedTextField(
          value = content.setupNotesInput,
          onValueChange = { onEvent(ExerciseScrimUiEvent.SetupNotesChanged(it)) },
          textStyle = typography.bodyMd.copy(color = colors.inkPrimary),
          placeholder = {
            Text(
              text = "Rack pin, seat height, grip cue...",
              style = typography.bodyMd,
              color = colors.inkMuted,
            )
          },
          minLines = 2,
          maxLines = 4,
          modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focusState ->
              if (focusState.isFocused) {
                notesHadFocus = true
              } else if (notesHadFocus) {
                notesHadFocus = false
                onEvent(ExerciseScrimUiEvent.SaveSetupNotes)
              }
            }
            .testTag("scrim_setup_notes_input"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
        ) {
          TextButton(
            onClick = { onEvent(ExerciseScrimUiEvent.SaveSetupNotes) },
            enabled = !content.isSavingNotes,
            modifier = Modifier.testTag("scrim_save_notes_button"),
          ) {
            Text(
              text = content.setupNotesStatus ?: "Save Notes",
              style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
              color = colors.xpHi,
            )
          }
        }
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      OutlinedButton(
        onClick = { onEvent(ExerciseScrimUiEvent.OpenEditExercise) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
        ),
        modifier = Modifier.testTag("scrim_edit_exercise_button"),
      ) {
        Text(
          text = "Edit Exercise",
          style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
        )
      }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Cut Short",
          style = typography.bodyMd.copy(fontWeight = FontWeight.Medium),
          color = colors.inkSecondary,
        )
        Switch(
          checked = content.isCutShort,
          onCheckedChange = { onEvent(ExerciseScrimUiEvent.ToggleCutShort) },
          colors = SwitchDefaults.colors(
            checkedThumbColor = colors.inkInverse,
            checkedTrackColor = colors.resume,
            uncheckedTrackColor = colors.interactive,
          ),
          modifier = Modifier.testTag("scrim_cut_short_toggle"),
        )
      }
    }
  }
}
