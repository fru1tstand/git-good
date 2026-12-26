package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import me.fru1t.gitgood.core.contracts.debrief.TrackXpProgress
import me.fru1t.gitgood.core.contracts.nav.DebriefLaunchMode
import me.fru1t.gitgood.core.model.AchievementId
import me.fru1t.gitgood.core.model.FinalizationStatus
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.TrackXpProgressUi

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

@Preview(name = "Loot Room Folded (344dp)", widthDp = 344, heightDp = 760, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LootRoomFoldedPreview() {
  LootRoomPreviewFrame()
}

@Preview(name = "Loot Room Phone (390dp)", widthDp = 390, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LootRoomPhonePreview() {
  LootRoomPreviewFrame()
}

@Preview(name = "Loot Room Unfolded (674dp)", widthDp = 674, heightDp = 844, showBackground = true, backgroundColor = CANVAS_BG)
@Composable
private fun LootRoomUnfoldedPreview() {
  LootRoomPreviewFrame()
}

@Composable
private fun LootRoomPreviewFrame() {
  GitGoodTheme {
    Box(modifier = Modifier.fillMaxSize().background(GitGoodTheme.colors.canvas)) {
      DebriefLootRoomOverlay(
        loot = denseLootRoomSummary(),
        seasonLabel = "Season: S2026Q4",
        seasonProgressBefore = 0.62f,
        seasonProgressAfter = 0.24f,
        lifetimeProgressBefore = 0.66f,
        lifetimeProgressAfter = 0.74f,
        onClose = {},
      )
    }
  }
}

private fun denseLootRoomSummary(): LootChestSummary = LootChestSummary(
  totalXpDelta = 465,
  bucketA = listOf(
    LootLineItem("Chest Base Stimulus", 82, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS, "4 working sets · Synthetic Bench Press"),
    LootLineItem("Back Base Stimulus", 76, XpBucket.A, MajorMuscleGroup.BACK, LootItemCategory.BASE_STIMULUS, "4 working sets · Synthetic Row"),
    LootLineItem("Shoulders Base Stimulus", 54, XpBucket.A, MajorMuscleGroup.SHOULDERS, LootItemCategory.BASE_STIMULUS, "3 working sets · Synthetic Press"),
    LootLineItem("Biceps Base Stimulus", 38, XpBucket.A, MajorMuscleGroup.BICEPS, LootItemCategory.BASE_STIMULUS, "3 working sets · Synthetic Curl"),
    LootLineItem("Bench Beat Target", 35, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.EXERCISE_BONUS, "Exercise Success Outcome"),
    LootLineItem("PR Crit Bonus", 45, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.CRIT_PR, "Overload & PR Crit"),
  ),
  bucketB = listOf(
    LootLineItem("Template Complete", 50, XpBucket.B, null, LootItemCategory.TEMPLATE_COMPLETION, "Synthetic Upper A completed"),
    LootLineItem("Consistency Streak", 35, XpBucket.B, null, LootItemCategory.STREAK, "Daily training cadence"),
    LootLineItem("Weekly Cadence", 25, XpBucket.B, null, LootItemCategory.STREAK, "4 sessions this week"),
    LootLineItem("Volume Milestone", 25, XpBucket.B, null, LootItemCategory.TEMPLATE_COMPLETION, "Session volume banked"),
  ),
  levelUps = listOf(LevelUpEvent(LevelTrack.SEASONAL_ATHLETE, null, 12, 13)),
  seasonAthleteProgress = TrackXpProgress(12, 13, 310, 500, 120, 550),
  lifetimeAthleteProgress = TrackXpProgress(28, 28, 1320, 2000, 1535, 2000),
)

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
      LootLineItem("Chest Base Stimulus", 82, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.BASE_STIMULUS, "4 working sets · Barbell Bench Press"),
      LootLineItem("PR Crit Bonus", 45, XpBucket.A, MajorMuscleGroup.CHEST, LootItemCategory.CRIT_PR, "Overload & PR Crit"),
    ),
    bucketB = listOf(
      LootLineItem("Template Complete", 50, XpBucket.B, null, LootItemCategory.TEMPLATE_COMPLETION, "Upper A completed"),
      LootLineItem("Consistency Streak", 38, XpBucket.B, null, LootItemCategory.STREAK, "Daily training cadence"),
    ),
    levelUps = if (withLevelUp) listOf(LevelUpEvent(LevelTrack.SEASONAL_ATHLETE, null, 12, 13)) else emptyList(),
    unlockedAchievements = if (withLevelUp) listOf(AchievementId.FIRST_PR) else emptyList(),
    seasonAthleteProgress = TrackXpProgress(
      levelBefore = 12,
      levelAfter = if (withLevelUp) 13 else 12,
      xpIntoLevelBefore = if (withLevelUp) 440 else 310,
      xpToNextLevelBefore = 500,
      xpIntoLevelAfter = if (withLevelUp) 88 else 390,
      xpToNextLevelAfter = if (withLevelUp) 550 else 500,
    ),
    lifetimeAthleteProgress = TrackXpProgress(28, 28, 1320, 2000, 1535, 2000),
  ),
  seasonLabel = "Season: S2026Q4",
  seasonTrackProgress = TrackXpProgressUi(
    levelBefore = 12,
    levelAfter = if (withLevelUp) 13 else 12,
    beforeFraction = if (withLevelUp) 0.88f else 0.62f,
    afterFraction = if (withLevelUp) 0.16f else 0.78f,
    xpIntoAfter = if (withLevelUp) 88 else 390,
    xpToNextAfter = if (withLevelUp) 550 else 500,
    leveledUp = withLevelUp,
  ),
  lifetimeTrackProgress = TrackXpProgressUi(28, 28, 0.66f, 0.74f, 1535, 2000, false),
  seasonXpProgressBefore = if (withLevelUp) 0.88f else 0.62f,
  seasonXpProgressAfter = if (withLevelUp) 0.16f else 0.78f,
  lifetimeXpProgressAfter = 0.74f,
)
