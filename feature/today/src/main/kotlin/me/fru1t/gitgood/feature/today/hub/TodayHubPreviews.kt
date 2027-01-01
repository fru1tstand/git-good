package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.tooling.preview.PreviewParameter
import androidx.compose.ui.tooling.preview.PreviewParameterProvider
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.PlayerVisualMode
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

internal class TodayHubPreviewProvider : PreviewParameterProvider<TodayHubUiState> {
  override val values: Sequence<TodayHubUiState> = sequenceOf(
    todayHubEmptyState(),
    todayHubSparseState(),
    todayHubNormalState(),
    todayHubDenseState(),
    todayHubPrReadyState(),
  )
}

@Preview(name = "Today Hub States (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubStatesPhonePreview(@PreviewParameter(TodayHubPreviewProvider::class) state: TodayHubUiState) {
  GitGoodTheme { TodayHubContentView(state = state, onEvent = {}) }
}

@Preview(name = "Today Hub Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubFoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubDenseState(), onEvent = {}) }

@Preview(name = "Today Hub Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubUnfoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubNormalState(), onEvent = {}) }

@Preview(name = "Today Hub Early Data (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubEarlyDataPhonePreview() = GitGoodTheme { TodayHubContentView(state = todayHubSparseState(), onEvent = {}) }

@Preview(name = "Today Hub PR Ready Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubPrReadyFoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubPrReadyState(), onEvent = {}) }

@Preview(name = "Today Hub Empty Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayHubEmptyUnfoldedPreview() = GitGoodTheme { TodayHubContentView(state = todayHubEmptyState(), onEvent = {}) }

@Preview(name = "Holo Character Card Folded (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterHoloCardFoldedPreview() = TodayCharacterCardPreviewShell(level = 12, balance = 84, cardio = 74, todayCheckinLogged = false)

@Preview(name = "Holo Character Card Phone (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterHoloCardPhonePreview() = TodayCharacterCardPreviewShell(level = 15, balance = 94, cardio = 92, peakFresh = true, todayCheckinLogged = false)

@Preview(name = "Holo Character Card Female (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterFemalePhonePreview() = TodayCharacterCardPreviewShell(level = 15, balance = 94, cardio = 92, peakFresh = true, todayCheckinLogged = false, playerVisualMode = PlayerVisualMode.FEMALE)

@Preview(name = "Holo Character Card Stick (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterStickPhonePreview() = TodayCharacterCardPreviewShell(level = 15, balance = 94, cardio = 92, peakFresh = true, todayCheckinLogged = false, playerVisualMode = PlayerVisualMode.STICK)

@Preview(name = "Holo Character Card Unfolded (674dp)", widthDp = 674, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun TodayCharacterHoloCardUnfoldedPreview() = TodayCharacterCardPreviewShell(level = 19, balance = 91, cardio = 88, includeNeglect = true, todayCheckinLogged = false)

@Composable
internal fun TodayCharacterCardPreviewShell(
  level: Int,
  balance: Int,
  cardio: Int,
  includeNeglect: Boolean = false,
  peakFresh: Boolean = false,
  todayCheckinLogged: Boolean = true,
  initialHudMode: HudFocusMode = HudFocusMode.OVERVIEW,
  initialSelection: HudSelection = HudSelection.Single(MajorMuscleGroup.CHEST),
  playerVisualMode: PlayerVisualMode = PlayerVisualMode.MALE,
) {
  GitGoodTheme {
    Box(modifier = Modifier.padding(12.dp)) {
      UnifiedCharacterCard(
        summary = sampleCharacter(level, 1_840, 2_200, level + 15, 3_420, 4_000, 19, cardio, balance, includeNeglect = includeNeglect, peakFresh = peakFresh, playerVisualMode = playerVisualMode),
        bodyweightCard = BodyweightCardUi("176.2 lb", if (todayCheckinLogged) "EWMA · logged today" else "EWMA · 2d ago", todayCheckinLogged = todayCheckinLogged),
        onBodyweightClick = {},
        onHeaderClick = {},
        onMuscleClick = {},
        initialHudMode = initialHudMode,
        initialSelection = initialSelection,
      )
    }
  }
}
