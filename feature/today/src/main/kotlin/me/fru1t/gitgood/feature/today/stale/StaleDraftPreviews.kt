package me.fru1t.gitgood.feature.today.stale

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class StaleDraftPreviewProvider : PreviewParameterProvider<StaleDraftUiState> {
  override val values: Sequence<StaleDraftUiState> = sequenceOf(
    staleEmptyState(),
    staleNormalState(),
    staleDenseState(),
    staleResolvingState(),
  )
}

@Preview(name = "Stale Draft States (390dp)", widthDp = 390, heightDp = 780, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun StaleDraftStatesPhonePreview(
  @PreviewParameter(StaleDraftPreviewProvider::class) state: StaleDraftUiState,
) {
  GitGoodTheme {
    StaleDraftModalContent(state = state, onEvent = {})
  }
}

@Preview(name = "Stale Draft Folded (344dp)", widthDp = 344, heightDp = 740, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun StaleDraftFoldedPreview() {
  GitGoodTheme {
    StaleDraftModalContent(state = staleDenseState(), onEvent = {})
  }
}

@Preview(name = "Stale Draft Unfolded (674dp)", widthDp = 674, heightDp = 780, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun StaleDraftUnfoldedPreview() {
  GitGoodTheme {
    StaleDraftModalContent(state = staleNormalState(), onEvent = {})
  }
}

private fun staleEmptyState(): StaleDraftUiState = StaleDraftUiState(
  loadState = UiLoadState.Empty(
    message = "No stale draft awaiting resolution.",
    actionLabel = "Back to Hub",
  ),
)

private fun staleNormalState(): StaleDraftUiState = StaleDraftUiState(
  loadState = UiLoadState.Success(
    StaleDraftContent(
      draftId = "draft_stale_1",
      originLocalDateLabel = "Mon · Mar 16, 2026",
      originShortLabel = "2d ago",
      templateName = "Alpha Upper A",
      loggedSetsCount = 6,
      unloggedSetsCount = 6,
      loggedExerciseCount = 2,
      unloggedExerciseCount = 2,
      showCommitAndCopyRemaining = true,
      showCommitLoggedOnly = true,
      showCarryForwardPlan = false,
    ),
  ),
)

private fun staleDenseState(): StaleDraftUiState = StaleDraftUiState(
  loadState = UiLoadState.Success(
    StaleDraftContent(
      draftId = "draft_stale_2",
      originLocalDateLabel = "Sat · Mar 14, 2026",
      originShortLabel = "4d ago",
      templateName = "Full Body Hypertrophy Block",
      loggedSetsCount = 11,
      unloggedSetsCount = 9,
      loggedExerciseCount = 4,
      unloggedExerciseCount = 3,
      showCommitAndCopyRemaining = true,
      showCommitLoggedOnly = true,
      showCarryForwardPlan = true,
      inlineError = "Retry needed: database transaction timed out.",
    ),
  ),
)

private fun staleResolvingState(): StaleDraftUiState = StaleDraftUiState(
  loadState = UiLoadState.Success(
    StaleDraftContent(
      draftId = "draft_stale_3",
      originLocalDateLabel = "Tue · Mar 17, 2026",
      originShortLabel = "1d ago",
      templateName = "Lower B",
      loggedSetsCount = 0,
      unloggedSetsCount = 12,
      loggedExerciseCount = 0,
      unloggedExerciseCount = 4,
      showCommitAndCopyRemaining = false,
      showCommitLoggedOnly = false,
      showCarryForwardPlan = true,
      isResolving = true,
    ),
  ),
)
