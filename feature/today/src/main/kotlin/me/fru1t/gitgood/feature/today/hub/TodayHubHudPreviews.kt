package me.fru1t.gitgood.feature.today.hub

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import me.fru1t.gitgood.core.model.MajorMuscleGroup

private const val HUD_PREVIEW_BG = 0xFF0B0E14

@Preview(
  name = "Holo Card Nonagon HUD (390dp)",
  widthDp = 390,
  showBackground = true,
  backgroundColor = HUD_PREVIEW_BG,
)
@Composable
private fun TodayCharacterNonagonHudPreview() = TodayCharacterCardPreviewShell(
  level = 15,
  balance = 94,
  cardio = 92,
  peakFresh = true,
  todayCheckinLogged = false,
  initialHudMode = HudFocusMode.NONAGON,
)

@Preview(
  name = "Holo Card Chest Skill HUD (390dp)",
  widthDp = 390,
  showBackground = true,
  backgroundColor = HUD_PREVIEW_BG,
)
@Composable
private fun TodayCharacterChestSkillHudPreview() = TodayCharacterCardPreviewShell(
  level = 15,
  balance = 94,
  cardio = 92,
  peakFresh = true,
  todayCheckinLogged = false,
  initialHudMode = HudFocusMode.SKILL,
  initialSelection = HudSelection.Single(MajorMuscleGroup.CHEST),
)

@Preview(
  name = "Holo Card Legs Skill HUD Folded (344dp)",
  widthDp = 344,
  showBackground = true,
  backgroundColor = HUD_PREVIEW_BG,
)
@Composable
private fun TodayCharacterLegsSkillHudFoldedPreview() = TodayCharacterCardPreviewShell(
  level = 15,
  balance = 94,
  cardio = 92,
  peakFresh = true,
  todayCheckinLogged = false,
  initialHudMode = HudFocusMode.SKILL,
  initialSelection = HudSelection.Single(MajorMuscleGroup.LEGS),
)
