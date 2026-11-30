package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Structural Loot Chest reveal card displaying Bucket A/B XP, level-ups, and achievements. */
@Composable
internal fun DebriefLootChestCard(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val loot = content.lootChest ?: return
  val showRevealControls = !content.lootboxOpened && !content.lootRevealExpanded
  val showItems = content.lootboxOpened || content.lootRevealExpanded || content.isReadOnlyHistory

  Surface(
    tonalElevation = 2.dp,
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_loot_chest_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(text = "XP Loot Chest")
        Text(
          text = formatXpSigned(loot.totalXpDelta),
          modifier = Modifier.testTag("debrief_loot_total_xp"),
        )
      }

      if (showRevealControls) {
        Text(
          text = if (content.isReadOnlyHistory) {
            "Unopened Loot Chest (Read-Only Replay)"
          } else {
            "Loot Chest Ready"
          },
          modifier = Modifier.testTag("debrief_loot_pending_label"),
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Button(
            onClick = { onEvent(DebriefUiEvent.RevealLootChest) },
            enabled = !content.isMarkingLootbox,
            modifier = Modifier
              .weight(1f)
              .testTag("debrief_loot_reveal_button"),
          ) {
            Text(text = "Reveal Loot Chest")
          }
          OutlinedButton(
            onClick = { onEvent(DebriefUiEvent.SkipLootChest) },
            enabled = !content.isMarkingLootbox,
            modifier = Modifier
              .weight(1f)
              .testTag("debrief_loot_skip_button"),
          ) {
            Text(text = "Skip")
          }
        }
      }

      if (showItems) {
        LootChestItemizedBreakdown(loot = loot)
      }
    }
  }
}

@Composable
private fun LootChestItemizedBreakdown(loot: LootChestSummary) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_loot_items_container"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    loot.deltaNote?.let { note ->
      Text(
        text = note,
        modifier = Modifier.testTag("debrief_loot_delta_note"),
      )
    }

    if (loot.bucketA.isNotEmpty()) {
      HorizontalDivider()
      Text(text = "Bucket A — Muscle & Effort XP")
      Column(
        modifier = Modifier.testTag("debrief_loot_bucket_a"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        loot.bucketA.forEach { item -> LootLineRow(item = item) }
      }
    }

    if (loot.bucketB.isNotEmpty()) {
      HorizontalDivider()
      Text(text = "Bucket B — Consistency & Mastery XP")
      Column(
        modifier = Modifier.testTag("debrief_loot_bucket_b"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        loot.bucketB.forEach { item -> LootLineRow(item = item) }
      }
    }

    if (loot.levelUps.isNotEmpty()) {
      HorizontalDivider()
      Column(
        modifier = Modifier.testTag("debrief_loot_level_ups"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = "Level-Ups")
        loot.levelUps.forEach { levelUp ->
          val trackLabel = DebriefUiMapper.levelTrackLabel(levelUp.track)
          val muscleSuffix = levelUp.muscleId?.let { " (${DebriefUiMapper.muscleLabel(it)})" }.orEmpty()
          Text(
            text = "$trackLabel$muscleSuffix: Lv ${levelUp.previousLevel} -> Lv ${levelUp.newLevel}",
          )
        }
      }
    }

    if (loot.unlockedAchievements.isNotEmpty()) {
      HorizontalDivider()
      Column(
        modifier = Modifier.testTag("debrief_loot_achievements"),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(text = "Unlocked Achievements")
        loot.unlockedAchievements.forEach { achievementId ->
          Text(text = "• ${DebriefUiMapper.achievementTitle(achievementId)}")
        }
      }
    }
  }
}

@Composable
private fun LootLineRow(item: LootLineItem) {
  val musclePrefix = item.muscleId?.let { "[${DebriefUiMapper.muscleLabel(it)}] " }.orEmpty()
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Text(
      text = "$musclePrefix${item.label}",
      modifier = Modifier.weight(1f),
    )
    Text(text = formatXpSigned(item.xpAmount))
  }
}

private fun formatXpSigned(xp: Int): String =
  if (xp > 0) "+$xp XP" else "$xp XP"
