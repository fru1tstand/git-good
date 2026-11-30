package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.TimerMode

/**
 * Structural Pinned Floating Footer displayed at the bottom of View 5 (Active Workout Canvas).
 * Tapping the body opens View 6 (Session Controls Drawer). Exposes the reversible `DONE!`
 * button strictly when `state.showDoneButton == true`.
 */
@Composable
fun PinnedWorkoutFooterBar(
  state: FooterUiState,
  onEvent: (FooterUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_footer_bar")
      .clickable { onEvent(FooterUiEvent.OpenDrawer) },
    tonalElevation = 4.dp,
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HorizontalDivider()
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
              text = "Elapsed: ${state.elapsedFormatted}",
              modifier = Modifier.testTag("workout_footer_elapsed"),
            )
            val secondaryLabel = when (state.timerMode) {
              TimerMode.REST_COUNTDOWN -> if (state.restRemainingMs != null) {
                "Rest: ${state.restRemainingFormatted}"
              } else {
                "Rest: Idle"
              }
              TimerMode.STOPWATCH -> "Stopwatch: ${state.stopwatchFormatted}"
            }
            Text(
              text = secondaryLabel,
              modifier = Modifier.testTag("workout_footer_secondary_timer"),
            )
          }
          Text(
            text = "${state.completedExercises} ex · ${state.completedSets}/${state.totalSets} sets · ${state.completedReps} reps · Effort ${state.effortSlider}/10",
            modifier = Modifier.testTag("workout_footer_progress"),
          )
        }

        if (state.showDoneButton) {
          Button(
            onClick = { onEvent(FooterUiEvent.DoneClicked) },
            enabled = !state.isCommitting,
            modifier = Modifier.testTag("workout_footer_done_button"),
          ) {
            Text(text = if (state.isCommitting) "Saving..." else "DONE!")
          }
        }
      }
    }
  }
}
