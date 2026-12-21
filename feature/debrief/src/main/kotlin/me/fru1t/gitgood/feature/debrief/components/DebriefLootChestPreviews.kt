package me.fru1t.gitgood.feature.debrief.components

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
import me.fru1t.gitgood.core.contracts.debrief.LevelUpEvent
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent

private const val CANVAS_BG = 0xFF0B0E14

internal class LootChestCardPreviewProvider : PreviewParameterProvider<DebriefContent> {
  override val values: Sequence<DebriefContent> = sequenceOf(
    lootCardUnopened(),
    lootCardOpened(),
    lootCardLevelUp(),
  )
}

@Preview(name = "Loot Chest Card States (390dp)", widthDp = 390, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LootChestCardPhonePreview(
  @PreviewParameter(LootChestCardPreviewProvider::class) content: DebriefContent,
) {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas)
        .padding(16.dp),
    ) {
      DebriefLootChestCard(
        content = content,
        onEvent = {},
        portalHatchOpen = true,
        forceUnopenedForReplay = !content.lootboxOpened,
      )
    }
  }
}

@Preview(name = "Loot Chest Unopened Folded (344dp)", widthDp = 344, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LootChestUnopenedFoldedPreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas)
        .padding(16.dp),
    ) {
      DebriefLootChestCard(
        content = lootCardUnopened(),
        onEvent = {},
        portalHatchOpen = true,
        forceUnopenedForReplay = true,
      )
    }
  }
}

@Preview(name = "Loot Chest Level-Up Unfolded (674dp)", widthDp = 674, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LootChestLevelUpUnfoldedPreview() {
  GitGoodTheme {
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .background(GitGoodTheme.colors.canvas)
        .padding(16.dp),
    ) {
      DebriefLootChestCard(
        content = lootCardLevelUp(),
        onEvent = {},
        portalHatchOpen = true,
      )
    }
  }
}

private fun lootCardUnopened(): DebriefContent = baseLootContent(opened = false, withLevelUp = false)

private fun lootCardOpened(): DebriefContent = baseLootContent(opened = true, withLevelUp = false)

private fun lootCardLevelUp(): DebriefContent = baseLootContent(opened = true, withLevelUp = true)

private fun baseLootContent(opened: Boolean, withLevelUp: Boolean): DebriefContent = DebriefContent(
  commitId = "cm_loot",
  segmentId = "seg_loot",
  segmentDisplayNumber = 1,
  totalSegmentsInCommit = 1,
  availableSegmentIds = listOf("seg_loot"),
  localDateLabel = "Wed · Mar 18, 2026",
  originType = OriginType.TEMPLATE,
  launchMode = if (opened) DebriefLaunchMode.LIVE else DebriefLaunchMode.PENDING_LOOTBOX,
  isReadOnlyHistory = false,
  finalizationStatus = FinalizationStatus.FINALIZED,
  lootboxOpened = opened,
  elapsedDurationLabel = "44:10",
  workingSetsCount = 12,
  totalCompletedReps = 96,
  isSoleZeroRepCommit = false,
  lootRevealExpanded = opened,
  lootChest = LootChestSummary(
    totalXpDelta = if (withLevelUp) 340 else 215,
    bucketA = listOf(
      LootLineItem("Chest Stimulus", 82, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS),
      LootLineItem("PR Crit Bonus", 45, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.CRIT_PR),
    ),
    bucketB = listOf(
      LootLineItem("Template Complete", 50, XpBucket.B, null, LootItemCategory.TEMPLATE_COMPLETION),
      LootLineItem("Consistency Streak", 38, XpBucket.B, null, LootItemCategory.STREAK),
    ),
    levelUps = if (withLevelUp) listOf(LevelUpEvent(LevelTrack.SEASONAL_ATHLETE, null, 12, 13)) else emptyList(),
    unlockedAchievements = if (withLevelUp) listOf(AchievementId.FIRST_PR) else emptyList(),
  ),
  seasonXpProgressBefore = if (withLevelUp) 0.88f else 0.62f,
  seasonXpProgressAfter = if (withLevelUp) 0.16f else 0.78f,
  lifetimeXpProgressAfter = 0.74f,
)
