package me.fru1t.gitgood.feature.library.hub

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import me.fru1t.gitgood.core.contracts.nav.LibraryTab
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

@Preview(name = "Library Rotations Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryRotationsFoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.ROTATIONS),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Rotations Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryRotationsPhonePreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.ROTATIONS),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Rotations Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryRotationsUnfoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.ROTATIONS),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Rotations Empty (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryRotationsEmptyFoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.ROTATIONS, empty = true),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Workouts Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryWorkoutsFoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.WORKOUTS),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Workouts Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryWorkoutsPhonePreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.WORKOUTS),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Workouts Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryWorkoutsUnfoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.WORKOUTS),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Exercises Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryExercisesFoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.EXERCISES),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Exercises Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryExercisesPhonePreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.EXERCISES),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Library Exercises Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LibraryExercisesUnfoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.EXERCISES),
      exerciseState = previewExercisesState(),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}

@Preview(name = "Measurement Profiles Sheet (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun MeasurementProfilesSheetFoldedPreview() {
  GitGoodTheme {
    LibraryScreenContent(
      hubState = previewHubState(LibraryTab.EXERCISES),
      exerciseState = previewExercisesState(isProfilesSheetOpen = true),
      onHubEvent = {},
      onExerciseEvent = {},
    )
  }
}
