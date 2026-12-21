package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent

/**
 * Unified Phase A `Effort` card (`ObsidianCard`):
 * - Full-width 3-column per-exercise RIR pill selectors (`Easy 4+`, `Med ~2`, `Hard 0–1`)
 * - 5-tier `Rough → Dialed` overall sentiment selector with non-punitive `roughDay` framing
 * - Debrief session note input with immediate persistence & focus-loss flush
 */
@Composable
internal fun DebriefEffortCard(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_effort_card"),
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Effort",
          style = typography.titleMd,
          color = colors.inkPrimary,
        )
        Text(
          text = "OPTIONAL · AUTO-SAVED",
          style = typography.monoMicro,
          color = colors.inkMuted,
        )
      }

      if (content.unansweredRirExercises.isNotEmpty()) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("debrief_rir_section"),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          content.unansweredRirExercises.forEachIndexed { index, item ->
            if (index > 0) {
              HorizontalDivider(color = colors.border.copy(alpha = 0.65f))
            }
            ExerciseRirSelectorRow(
              item = item,
              onSelectRir = { rir ->
                onEvent(DebriefUiEvent.SelectExerciseRir(item.commitExerciseId, rir))
              },
            )
          }
        }
        HorizontalDivider(color = colors.border)
      }

      SentimentFiveTierSelector(
        selectedSentiment = content.overallSentiment,
        onSelectSentiment = { onEvent(DebriefUiEvent.SelectSentiment(it)) },
      )

      HorizontalDivider(color = colors.border)

      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          text = "Session Note",
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
        )
        OutlinedTextField(
          value = content.debriefNote,
          onValueChange = { onEvent(DebriefUiEvent.DebriefNoteChanged(it)) },
          placeholder = {
            Text(
              text = "How did warmups, joints, or pacing feel? (optional)",
              style = typography.bodyMd,
              color = colors.inkMuted,
            )
          },
          textStyle = typography.bodyMd.copy(color = colors.inkPrimary),
          shape = RoundedCornerShape(GitGoodRadii.sm),
          colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.canvas,
            unfocusedContainerColor = colors.canvas,
            focusedBorderColor = colors.xp,
            unfocusedBorderColor = colors.border,
            cursorColor = colors.xp,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("debrief_note_input")
            .onFocusChanged { focusState ->
              if (!focusState.isFocused) {
                onEvent(DebriefUiEvent.SaveDebriefNote)
              }
            },
          minLines = 2,
          maxLines = 4,
        )
      }
    }
  }
}
