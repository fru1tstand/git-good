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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.TrackXpProgressUi
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Itemized Bucket A/B XP reward cards, Level-Up callouts, Achievements, and XP track bars. */
@Composable
internal fun LootChestItemizedBreakdown(
  loot: LootChestSummary,
  seasonProgressBefore: Float,
  seasonProgressAfter: Float,
  lifetimeProgressAfter: Float,
  animateFilled: Boolean,
  seasonLabel: String = "Season",
  seasonTrackProgress: TrackXpProgressUi? = null,
  lifetimeTrackProgress: TrackXpProgressUi? = null,
  lifetimeProgressBefore: Float = lifetimeTrackProgress?.beforeFraction
    ?: (lifetimeProgressAfter - 0.06f).coerceIn(0.05f, 0.95f),
  hideReceiptCardsForNestle: Boolean = false,
  onSummaryCardsBoundsChanged: (Rect) -> Unit = {},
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
    // Compact scrollable receipt window (`196.dp`) with shared 2-line LootRewardCards matching Loot Room 1:1.
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(max = 196.dp)
        .onGloballyPositioned { coords ->
          val bounds = coords.boundsInRoot()
          if (bounds.width > 0f && bounds.height > 0f) {
            onSummaryCardsBoundsChanged(bounds)
          }
        }
        .graphicsLayer { alpha = if (hideReceiptCardsForNestle) 0f else 1f }
        .verticalEdgeFadeMask(
          topFade = receiptEdgeFade.first,
          bottomFade = receiptEdgeFade.second,
          maxBandFraction = 0.16f,
          maxBandHeight = 26.dp,
        )
        .verticalScroll(receiptScrollState)
        .testTag("debrief_loot_receipt_scroll"),
      verticalArrangement = Arrangement.spacedBy(6.dp),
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
          loot.bucketA.forEach { item ->
            LootRewardCard(item = item, restingBlend = 1f)
          }
        }
      }

      if (loot.bucketB.isNotEmpty()) {
        Column(
          modifier = Modifier.testTag("debrief_loot_bucket_b"),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          loot.bucketB.forEach { item ->
            LootRewardCard(item = item, restingBlend = 1f)
          }
        }
      }

      if (loot.levelUps.isNotEmpty()) {
        Column(
          modifier = Modifier.testTag("debrief_loot_level_ups"),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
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
                Row(
                  modifier = Modifier.weight(1f),
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  GitGoodIcon(
                    icon = GitGoodIconType.STAR,
                    contentDescription = null,
                    tint = colors.legendaryHi,
                    size = 12.dp,
                  )
                  Text(
                    text = "$trackLabel$muscleSuffix",
                    style = typography.labelSm,
                    color = colors.legendaryHi,
                  )
                }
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
          loot.unlockedAchievements.forEach { achievementId ->
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = colors.canvas,
              border = BorderStroke(1.dp, colors.legendarySoftBorder),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                GitGoodIcon(
                  icon = GitGoodIconType.STAR,
                  contentDescription = null,
                  tint = colors.legendaryHi,
                  size = 12.dp,
                )
                Text(
                  text = DebriefUiMapper.achievementTitle(achievementId),
                  style = typography.labelSm,
                  color = colors.legendaryHi,
                )
              }
            }
          }
        }
      }
    }

    LootXpProgressBars(
      seasonTarget = if (animateFilled) seasonProgressAfter else seasonProgressBefore,
      lifetimeTarget = if (animateFilled) lifetimeProgressAfter else lifetimeProgressBefore,
      seasonBefore = seasonProgressBefore,
      lifetimeBefore = lifetimeProgressBefore,
      seasonLabel = seasonLabel,
      seasonTrackProgress = seasonTrackProgress,
      lifetimeTrackProgress = lifetimeTrackProgress,
    )
  }
}

internal fun formatLootXpSigned(xp: Int): String = if (xp > 0) "+$xp XP" else "$xp XP"
