package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Itemized Bucket A/B XP reward cards, Level-Up callouts, Achievements, and XP track bars. */
@Composable
internal fun LootChestItemizedBreakdown(
  loot: LootChestSummary,
  seasonProgressBefore: Float,
  seasonProgressAfter: Float,
  lifetimeProgressAfter: Float,
  animateFilled: Boolean,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val receiptScrollState = rememberScrollState()
  val receiptEdgeFade by rememberScrollEdgeFade(
    scrollState = receiptScrollState,
    rampDistance = 28.dp,
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_loot_items_container"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Compact scrollable receipt window (matches prototype max-h-[196px]) with tight edge fade.
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 196.dp)
        .verticalEdgeFadeMask(
          topFade = receiptEdgeFade.first,
          bottomFade = receiptEdgeFade.second,
          maxBandFraction = 0.16f,
          maxBandHeight = 26.dp,
        )
        .verticalScroll(receiptScrollState)
        .testTag("debrief_loot_receipt_scroll"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
    loot.deltaNote?.let { note ->
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.xpSoftFill,
        border = BorderStroke(1.dp, colors.xpSoftBorder),
        modifier = Modifier
          .fillMaxWidth()
          .testTag("debrief_loot_delta_note"),
      ) {
        Text(
          text = note,
          style = typography.monoLabelSm,
          color = colors.xpHi,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        )
      }
    }

    if (loot.bucketA.isNotEmpty()) {
      Column(
        modifier = Modifier.testTag("debrief_loot_bucket_a"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "BUCKET A · MUSCLE & EFFORT STIMULUS",
          style = typography.monoMicro,
          color = colors.inkMuted,
        )
        loot.bucketA.forEach { item -> LootRewardCardRow(item = item) }
      }
    }

    if (loot.bucketB.isNotEmpty()) {
      Column(
        modifier = Modifier.testTag("debrief_loot_bucket_b"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = "BUCKET B · STREAK, CYCLE & MASTERY",
          style = typography.monoMicro,
          color = colors.inkMuted,
        )
        loot.bucketB.forEach { item -> LootRewardCardRow(item = item) }
      }
    }

    if (loot.levelUps.isNotEmpty()) {
      Column(
        modifier = Modifier.testTag("debrief_loot_level_ups"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(text = "LEVEL-UPS", style = typography.monoMicro, color = colors.legendaryHi)
        loot.levelUps.forEach { levelUp ->
          val trackLabel = DebriefUiMapper.levelTrackLabel(levelUp.track)
          val muscleSuffix = levelUp.muscleId?.let { " · ${DebriefUiMapper.muscleLabel(it)}" }.orEmpty()
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.legendarySoftFill,
            border = BorderStroke(1.dp, colors.legendarySoftBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "★ $trackLabel$muscleSuffix",
                style = typography.labelSm,
                color = colors.legendaryHi,
                modifier = Modifier.weight(1f),
              )
              Text(
                text = "Lv ${levelUp.previousLevel} → Lv ${levelUp.newLevel}",
                style = typography.monoLabelSm,
                color = colors.inkPrimary,
              )
            }
          }
        }
      }
    }

    if (loot.unlockedAchievements.isNotEmpty()) {
      Column(
        modifier = Modifier.testTag("debrief_loot_achievements"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(text = "UNLOCKED ACHIEVEMENTS", style = typography.monoMicro, color = colors.legendaryHi)
        loot.unlockedAchievements.forEach { achievementId ->
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.canvas,
            border = BorderStroke(1.dp, colors.legendarySoftBorder),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              text = "🏆 ${DebriefUiMapper.achievementTitle(achievementId)}",
              style = typography.labelSm,
              color = colors.legendaryHi,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            )
          }
        }
      }
    }

    }

    LootXpProgressBars(
      totalXpDelta = loot.totalXpDelta,
      seasonTarget = if (animateFilled) seasonProgressAfter else seasonProgressBefore,
      lifetimeTarget = if (animateFilled) lifetimeProgressAfter else (lifetimeProgressAfter - 0.06f).coerceAtLeast(0.1f),
    )
  }
}

@Composable
private fun LootRewardCardRow(item: LootLineItem) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val accent = resolveLootItemAccent(item.category)
  val musclePrefix = item.muscleId?.let { "${DebriefUiMapper.muscleLabel(it)} · " }.orEmpty()

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = colors.canvas,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 10.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        item.muscleId?.let { muscle -> MuscleIcon(muscle = muscle, tint = accent, size = 16.dp) }
        Text(text = "$musclePrefix${item.label}", style = typography.bodyMd, color = colors.inkPrimary)
      }
      Text(text = formatLootXpSigned(item.xpAmount), style = typography.monoLabelSm, color = accent)
    }
  }
}

@Composable
private fun resolveLootItemAccent(category: LootItemCategory): Color {
  val colors = GitGoodTheme.colors
  return when (category) {
    LootItemCategory.CRIT_PR,
    LootItemCategory.CRIT_CAPACITY_HIGH,
    LootItemCategory.ACHIEVEMENT,
    -> colors.legendaryHi
    LootItemCategory.EXERCISE_BONUS,
    LootItemCategory.TEMPLATE_COMPLETION,
    LootItemCategory.CYCLE_COMPLETION,
    -> colors.commitHi
    LootItemCategory.MULTIPLIER,
    LootItemCategory.STREAK,
    LootItemCategory.CONSISTENCY,
    -> colors.failure
    else -> colors.xpHi
  }
}

internal fun formatLootXpSigned(xp: Int): String = if (xp > 0) "+$xp XP" else "$xp XP"
