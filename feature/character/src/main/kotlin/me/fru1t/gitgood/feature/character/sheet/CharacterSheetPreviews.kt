package me.fru1t.gitgood.feature.character.sheet

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import me.fru1t.gitgood.core.contracts.character.StreakStatus
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.model.SeasonId
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val CANVAS_BG = 0xFF0B0E14

@Preview(name = "Character Sheet Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CharacterSheetFoldedPreview() {
  GitGoodTheme {
    CharacterSheetContentView(
      state = previewCharacterSheetState(),
      onEvent = {},
      onNavigateBack = {},
    )
  }
}

@Preview(name = "Character Sheet Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun CharacterSheetPhonePreview() {
  GitGoodTheme {
    CharacterSheetContentView(
      state = previewCharacterSheetState(),
      onEvent = {},
      onNavigateBack = {},
    )
  }
}

private fun previewCharacterSheetState(): CharacterSheetUiState = CharacterSheetUiState(
  loadState = UiLoadState.Success(
    CharacterSheetContent(
      athleteHero = AthleteHeroUi(
        currentSeasonId = SeasonId.of(2026, 1),
        seasonalLevel = 12,
        seasonalXpLabel = "1,420 / 1,800 XP",
        seasonalProgressFraction = 0.79f,
        lifetimeLevel = 27,
        lifetimeXpLabel = "3,150 / 4,500 XP",
        lifetimeProgressFraction = 0.70f,
        strengthTrackSummary = "840 XP · 12 lifts",
        consistencyTrackSummary = "580 XP · 6d streak",
        streakLabel = "6d",
        streakStatus = StreakStatus.ACTIVE,
        freeRestLabel = "2 rest tokens",
        multiplierLabel = "1.20x Streak · 1.00x Balance",
        cardioStaminaLabel = "76 / 100",
      ),
      muscleSkillGrid = MajorMuscleGroup.entries.mapIndexed { idx, group ->
        MuscleSkillUi(
          muscleId = group,
          label = group.name.lowercase().replaceFirstChar { it.uppercase() },
          seasonalLevel = 8 + idx,
          seasonalXpLabel = "320 / 500 XP",
          lifetimeLevel = 16 + idx,
          lifetimeXpLabel = "920 / 1,200 XP",
          capacityLabel = "Cap ${12 + idx}.0",
          freshnessLabel = "${78 + idx}%",
          neglectState = NeglectState.NONE,
          isColdStart = false,
          isInjuryFlagged = false,
          activeThresholdMet = true,
        )
      },
      bodyweightEffLabel = "176.4 lb",
      bodyweightEffSourceLabel = "7-day avg",
      todayCheckinLogged = true,
      emptyRewindsMessage = "Your first Quarterly Rewind unlocks at the end of 2026-Q1",
    ),
  ),
)
