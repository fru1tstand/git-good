package me.fru1t.gitgood.feature.workout.scrim

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** View 8 — Two-column Obsidian setup table (`Rest`, `Station`, wrapping `Setup`) + `Edit Exercise` & `Cut Short`. */
@Composable
internal fun ScrimHeaderControlsSection(
  content: ExerciseScrimContent,
  onEvent: (ExerciseScrimUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var notesHadFocus by remember { mutableStateOf(false) }

  fun adjustRest(deltaSec: Int) {
    val next = (content.draftRestSeconds + deltaSec).coerceIn(15, 360)
    onEvent(ExerciseScrimUiEvent.ConfirmDraftRestOverride(next))
  }

  Column(
    modifier = Modifier.fillMaxWidth().testTag("scrim_header_controls"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.border,
      contentPadding = PaddingValues(0.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      // Row 1: Rest (−30s / −5s / val / +5s / +30s)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "REST",
          style = typography.monoMicro,
          color = colors.inkSecondary,
          modifier = Modifier.width(54.dp),
        )
        Row(
          modifier = Modifier.weight(1f),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          RestStepPill("−30s", onClick = { adjustRest(-30) }, tag = "scrim_rest_minus_30")
          RestStepPill("−5s", onClick = { adjustRest(-5) }, tag = "scrim_rest_minus_5")
          Surface(
            onClick = { onEvent(ExerciseScrimUiEvent.OpenRestPicker) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.canvas,
            border = BorderStroke(1.dp, colors.resumeSoftBorder),
            modifier = Modifier.testTag("scrim_rest_pill"),
          ) {
            Text(
              text = "${content.draftRestSeconds}s",
              style = typography.monoLabelSm,
              color = colors.resume,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            )
          }
          RestStepPill("+5s", onClick = { adjustRest(5) }, tag = "scrim_rest_plus_5")
          RestStepPill("+30s", onClick = { adjustRest(30) }, tag = "scrim_rest_plus_30")
        }
      }

      HorizontalDivider(color = colors.border)

      // Row 2: Station
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("scrim_station_badge")
          .clickable { onEvent(ExerciseScrimUiEvent.OpenStationSheet) }
          .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "STATION",
          style = typography.monoMicro,
          color = colors.inkSecondary,
          modifier = Modifier.width(54.dp),
        )
        Text(
          text = content.stationLabel,
          style = typography.monoLabelSm,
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

      HorizontalDivider(color = colors.border)

      // Row 3: Multi-line wrapping Setup Notes
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Text(
          text = "SETUP",
          style = typography.monoMicro,
          color = colors.inkSecondary,
          modifier = Modifier.width(54.dp).padding(top = 12.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          OutlinedTextField(
            value = content.setupNotesInput,
            onValueChange = { onEvent(ExerciseScrimUiEvent.SetupNotesChanged(it)) },
            placeholder = { Text("Rack pin, seat height, grip cue...", style = typography.labelSm) },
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
                style = typography.monoLabelSm,
                color = colors.xpHi,
              )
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
      OutlinedButton(
        onClick = { onEvent(ExerciseScrimUiEvent.OpenEditExercise) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
        ),
        modifier = Modifier.testTag("scrim_edit_exercise_button"),
      ) { Text("Edit Exercise", style = typography.labelSm) }

      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text("Cut Short", style = typography.labelSm, color = colors.inkSecondary)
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

@Composable
private fun RestStepPill(
  label: String,
  onClick: () -> Unit,
  tag: String,
) {
  val colors = GitGoodTheme.colors
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = colors.interactive,
    border = BorderStroke(1.dp, colors.borderStrong),
    modifier = Modifier.testTag(tag),
  ) {
    Text(
      text = label,
      style = GitGoodTheme.typography.monoMicro,
      color = colors.inkPrimary,
      modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
    )
  }
}
