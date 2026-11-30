package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.ModalScrimScaffold

/**
 * View 6 — Active Session Footer Drawer exposing the 0–10 Effort Slider (commits on release),
 * Rest Countdown / Stopwatch mode toggle & controls, Pause & Return to Hub, Finish Workout Early,
 * and Discard Workout.
 */
@Composable
fun ActiveSessionFooterDrawer(
  state: FooterUiState,
  onEvent: (FooterUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  var sliderPosition by remember(state.effortSlider) {
    mutableFloatStateOf(state.effortSlider.toFloat())
  }

  ModalScrimScaffold(
    title = "Session Controls",
    onDismiss = { onEvent(FooterUiEvent.CloseDrawer) },
    modifier = modifier.testTag("workout_footer_drawer"),
  ) {
    Text(
      text = "Session Effort: ${sliderPosition.roundToInt()} / 10 (updates uncompleted sets on release)",
      modifier = Modifier.testTag("footer_drawer_effort_label"),
    )
    Slider(
      value = sliderPosition,
      onValueChange = { sliderPosition = it },
      valueRange = 0f..10f,
      steps = 9,
      onValueChangeFinished = {
        onEvent(FooterUiEvent.EffortSliderCommitted(sliderPosition.roundToInt().coerceIn(0, 10)))
      },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("footer_drawer_effort_slider"),
    )

    HorizontalDivider()
    Text(text = "Secondary Timer Mode")
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      val restSelected = state.timerMode == TimerMode.REST_COUNTDOWN
      if (restSelected) {
        Button(
          onClick = { onEvent(FooterUiEvent.SelectTimerMode(TimerMode.REST_COUNTDOWN)) },
          modifier = Modifier.weight(1f).testTag("footer_drawer_mode_rest"),
        ) { Text("Rest Timer") }
        OutlinedButton(
          onClick = { onEvent(FooterUiEvent.SelectTimerMode(TimerMode.STOPWATCH)) },
          modifier = Modifier.weight(1f).testTag("footer_drawer_mode_stopwatch"),
        ) { Text("Stopwatch") }
      } else {
        OutlinedButton(
          onClick = { onEvent(FooterUiEvent.SelectTimerMode(TimerMode.REST_COUNTDOWN)) },
          modifier = Modifier.weight(1f).testTag("footer_drawer_mode_rest"),
        ) { Text("Rest Timer") }
        Button(
          onClick = { onEvent(FooterUiEvent.SelectTimerMode(TimerMode.STOPWATCH)) },
          modifier = Modifier.weight(1f).testTag("footer_drawer_mode_stopwatch"),
        ) { Text("Stopwatch") }
      }
    }

    if (state.timerMode == TimerMode.REST_COUNTDOWN) {
      val restActive = state.restRemainingMs != null
      Text(
        text = if (restActive) "Rest Remaining: ${state.restRemainingFormatted}" else "Rest Timer: 00:00 (Idle)",
        modifier = Modifier.testTag("footer_drawer_rest_readout"),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(FooterUiEvent.AdjustRestSeconds(-30)) },
          enabled = restActive,
          modifier = Modifier.weight(1f).testTag("footer_drawer_rest_minus_30"),
        ) { Text("-30s") }
        OutlinedButton(
          onClick = { onEvent(FooterUiEvent.AdjustRestSeconds(30)) },
          enabled = restActive,
          modifier = Modifier.weight(1f).testTag("footer_drawer_rest_plus_30"),
        ) { Text("+30s") }
        OutlinedButton(
          onClick = { onEvent(FooterUiEvent.SkipRest) },
          enabled = restActive,
          modifier = Modifier.weight(1f).testTag("footer_drawer_rest_skip"),
        ) { Text("Skip") }
      }
      if (!restActive) {
        OutlinedButton(
          onClick = { onEvent(FooterUiEvent.StartManualRest) },
          modifier = Modifier.fillMaxWidth().testTag("footer_drawer_rest_start"),
        ) { Text("Start Manual Rest") }
      }
    } else {
      Text(
        text = "Stopwatch: ${state.stopwatchFormatted}",
        modifier = Modifier.testTag("footer_drawer_stopwatch_readout"),
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Button(
          onClick = { onEvent(FooterUiEvent.ToggleStopwatch) },
          modifier = Modifier.weight(1f).testTag("footer_drawer_stopwatch_toggle"),
        ) {
          Text(if (state.stopwatchRunning) "Pause" else "Start")
        }
        OutlinedButton(
          onClick = { onEvent(FooterUiEvent.ResetStopwatch) },
          modifier = Modifier.weight(1f).testTag("footer_drawer_stopwatch_reset"),
        ) {
          Text("Reset")
        }
      }
    }

    HorizontalDivider()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      OutlinedButton(
        onClick = { onEvent(FooterUiEvent.PauseAndReturnToHub) },
        modifier = Modifier.fillMaxWidth().testTag("footer_drawer_pause_hub"),
      ) {
        Text("Pause & Return to Hub")
      }
      Button(
        onClick = { onEvent(FooterUiEvent.FinishEarlyClicked) },
        enabled = state.canFinishEarly && !state.isCommitting,
        modifier = Modifier.fillMaxWidth().testTag("footer_drawer_finish_early"),
      ) {
        Text(if (state.isCommitting) "Committing..." else "Finish Workout Early")
      }
      if (!state.canFinishEarly) {
        Text(
          text = "Complete at least 1 set to finish early (or Pause / Discard instead).",
          modifier = Modifier.testTag("footer_drawer_finish_hint"),
        )
      }
      OutlinedButton(
        onClick = { onEvent(FooterUiEvent.RequestDiscardWorkout) },
        modifier = Modifier.fillMaxWidth().testTag("footer_drawer_discard"),
      ) {
        Text("Discard Workout")
      }
    }
  }
}

/** View 6 Back-Navigation Pause Confirmation Dialog intercepted on system Back press. */
@Composable
fun BackPauseConfirmationDialog(
  onConfirmPause: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ConfirmationDialog(
    title = "Pause & return to Hub?",
    body = "Your active draft is preserved. If a rest timer is running, the workout clock pauses when rest reaches 0:00.",
    onConfirm = onConfirmPause,
    onDismiss = onDismiss,
    confirmLabel = "Pause & Exit",
    dismissLabel = "Cancel",
    tagPrefix = "workout_back_pause_dialog",
    modifier = modifier,
  )
}

/** Destructive confirmation dialog before permanently discarding the uncommitted workout draft. */
@Composable
fun DiscardWorkoutConfirmationDialog(
  onConfirmDiscard: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ConfirmationDialog(
    title = "Discard Workout?",
    body = "All logged and planned sets in this uncommitted draft will be permanently deleted.",
    onConfirm = onConfirmDiscard,
    onDismiss = onDismiss,
    confirmLabel = "Discard",
    dismissLabel = "Cancel",
    isDestructive = true,
    tagPrefix = "workout_discard_dialog",
    modifier = modifier,
  )
}
