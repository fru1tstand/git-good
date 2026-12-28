package me.fru1t.gitgood.feature.workout.footer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.TimerMode
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class WorkoutFooterPreviewProvider : PreviewParameterProvider<FooterUiState> {
  override val values: Sequence<FooterUiState> = sequenceOf(
    footerIdleState(),
    footerActiveRestState(),
    footerPrReadyState(),
    footerPausedStopwatchState(),
  )
}

@Preview(name = "Workout Footer States (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutFooterStatesPhonePreview(
  @PreviewParameter(WorkoutFooterPreviewProvider::class) state: FooterUiState,
) {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas),
    ) {
      PinnedWorkoutFooterBar(state = state, onEvent = {})
    }
  }
}

@Preview(name = "Workout Footer Rest Folded (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutFooterRestFoldedPreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas),
    ) {
      PinnedWorkoutFooterBar(state = footerActiveRestState(), onEvent = {})
    }
  }
}

@Preview(name = "Workout Footer PR Ready Folded (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutFooterPrReadyFoldedPreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas),
    ) {
      PinnedWorkoutFooterBar(state = footerPrReadyState(), onEvent = {})
    }
  }
}

@Preview(name = "Workout Footer Unfolded (674dp)", widthDp = 674, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun WorkoutFooterUnfoldedPreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas),
    ) {
      PinnedWorkoutFooterBar(state = footerPrReadyState(), onEvent = {})
    }
  }
}

@Preview(name = "Pause Or Finish Dialog Folded (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun BackPauseDialogFoldedPreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas)
        .padding(16.dp),
    ) {
      BackPauseConfirmationDialogContent(
        onConfirmPause = {},
        onConfirmComplete = {},
        onDismiss = {},
        isCommitting = false,
      )
    }
  }
}

@Preview(name = "Pause Or Finish Dialog Phone (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun BackPauseDialogPhonePreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas)
        .padding(16.dp),
    ) {
      BackPauseConfirmationDialogContent(
        onConfirmPause = {},
        onConfirmComplete = {},
        onDismiss = {},
        isCommitting = false,
      )
    }
  }
}

private fun footerIdleState(): FooterUiState = FooterUiState(
  elapsedFormatted = "02:14",
  timerMode = TimerMode.REST_COUNTDOWN,
  restRemainingMs = null,
  restRemainingFormatted = "00:00",
  restDurationFormatted = "01:30",
  completedSets = 0,
  totalSets = 12,
  completedReps = 0,
)

private fun footerActiveRestState(): FooterUiState = FooterUiState(
  elapsedFormatted = "24:09",
  timerMode = TimerMode.REST_COUNTDOWN,
  restRemainingMs = 68_000L,
  restRemainingFormatted = "01:08",
  restDurationFormatted = "02:00",
  completedExercises = 2,
  completedSets = 7,
  totalSets = 14,
  completedReps = 62,
  canFinishEarly = true,
)

private fun footerPrReadyState(): FooterUiState = FooterUiState(
  elapsedFormatted = "46:52",
  timerMode = TimerMode.REST_COUNTDOWN,
  restRemainingMs = null,
  restRemainingFormatted = "00:00",
  completedExercises = 4,
  completedSets = 14,
  totalSets = 14,
  completedReps = 118,
  showDoneButton = true,
)

private fun footerPausedStopwatchState(): FooterUiState = FooterUiState(
  elapsedFormatted = "31:05",
  timerMode = TimerMode.STOPWATCH,
  stopwatchMs = 94_000L,
  stopwatchFormatted = "01:34",
  stopwatchRunning = false,
  isPaused = true,
  completedExercises = 2,
  completedSets = 8,
  totalSets = 12,
  completedReps = 70,
  showDoneButton = true,
)
