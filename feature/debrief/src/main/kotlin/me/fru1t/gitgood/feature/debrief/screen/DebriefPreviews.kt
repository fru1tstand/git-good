package me.fru1t.gitgood.feature.debrief.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.components.DebriefPredictionEngineCard
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiState

private const val CANVAS_BG = 0xFF0B0E14

internal class DebriefPreviewProvider : PreviewParameterProvider<DebriefUiState> {
  override val values: Sequence<DebriefUiState> = sequenceOf(
    DebriefPreviewFixtures.emptyState(),
    DebriefPreviewFixtures.normalPendingState(),
    DebriefPreviewFixtures.denseFinalizedState(),
    DebriefPreviewFixtures.prReadyState(),
    DebriefPreviewFixtures.lootboxState(),
  )
}

@Preview(name = "Debrief States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefStatesPhonePreview(
  @PreviewParameter(DebriefPreviewProvider::class) state: DebriefUiState,
) {
  GitGoodTheme { DebriefScreen(state = state, onEvent = {}) }
}

@Preview(name = "Debrief Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefFoldedPreview() {
  GitGoodTheme { DebriefScreen(state = DebriefPreviewFixtures.denseFinalizedState(), onEvent = {}) }
}

@Preview(name = "Debrief Pending Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefPendingFoldedPreview() {
  GitGoodTheme { DebriefScreen(state = DebriefPreviewFixtures.normalPendingState(), onEvent = {}) }
}

@Preview(name = "Debrief Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefUnfoldedPreview() {
  GitGoodTheme { DebriefScreen(state = DebriefPreviewFixtures.prReadyState(), onEvent = {}) }
}

@Preview(name = "Debrief Lootbox Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefLootboxFoldedPreview() {
  GitGoodTheme { DebriefScreen(state = DebriefPreviewFixtures.lootboxState(), onEvent = {}) }
}

@Preview(name = "Debrief Prediction Engine (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun DebriefPredictionEnginePreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .background(GitGoodTheme.colors.canvas)
        .padding(12.dp),
    ) {
      DebriefPredictionEngineCard(
        content = DebriefPreviewFixtures.denseFinalizedContent(),
        onEvent = {},
      )
    }
  }
}
