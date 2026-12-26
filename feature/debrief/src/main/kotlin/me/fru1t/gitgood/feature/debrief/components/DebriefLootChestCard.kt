package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent

/**
 * Futuristic 3D Hologram Loot Box Portal Card (`ObsidianCard`):
 * - Unopened: renders ONLY [LootChestPortalStage] inside a `20.dp` dark portal gradient card
 *   with zero pre-open header, pill, hint, or skip chrome; unfolds vertically during intro.
 * - Opened / Read-only history: renders the summary header (`XP Loot Box` + `+TOTAL XP`) and
 *   [LootChestItemizedBreakdown] + Season/Lifetime XP bars cleanly without double-rendering.
 */
@Composable
internal fun DebriefLootChestCard(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  portalHatchOpen: Boolean = true,
  forceUnopenedForReplay: Boolean = false,
  hideReceiptCardsForNestle: Boolean = false,
  onPortalBoundsChanged: (Rect) -> Unit = {},
  onSummaryCardsBoundsChanged: (Rect) -> Unit = {},
  onLaunchLootRoom: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val loot = content.lootChest ?: return
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  val showRevealControls = forceUnopenedForReplay ||
    (!content.lootboxOpened && !content.lootRevealExpanded && !content.isReadOnlyHistory)
  val showItems = !showRevealControls

  val lidAnim = remember(content.segmentId, showRevealControls) { Animatable(0f) }
  var primed by remember(content.segmentId, showRevealControls) { mutableStateOf(false) }

  val shape = RoundedCornerShape(GitGoodRadii.lg)
  val borderColor = when {
    !showRevealControls -> colors.xpSoftBorder
    primed -> Color.White.copy(alpha = 0.92f)
    lidAnim.value > 0.05f -> Color(0xFFBAE6FD).copy(alpha = 0.78f)
    else -> colors.xp.copy(alpha = 0.48f)
  }

  AnimatedVisibility(
    visible = portalHatchOpen || !showRevealControls,
    enter = expandVertically(tween(480, easing = SKILL_EASE), expandFrom = Alignment.Top) +
      fadeIn(tween(360)),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .onGloballyPositioned { coords ->
          val bounds = coords.boundsInRoot()
          if (bounds.width > 0f && bounds.height > 0f) {
            onPortalBoundsChanged(bounds)
          }
        }
        .animateContentSize(animationSpec = tween(280))
        .clip(shape)
        .background(
          Brush.verticalGradient(
            colors = listOf(Color(0xFF111728), Color(0xFF0E1322), Color(0xFF080B14)),
          ),
        )
        .border(if (showRevealControls) 1.5.dp else 1.dp, borderColor, shape)
        .then(if (showRevealControls) Modifier else Modifier.padding(14.dp))
        .testTag("debrief_loot_chest_card"),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      if (showRevealControls) {
        LootChestPortalStage(
          lidAnim = lidAnim,
          primed = primed,
          onPrimedChange = { primed = it },
          enabled = !content.isMarkingLootbox,
          onReveal = {
            if (forceUnopenedForReplay) {
              onLaunchLootRoom()
            } else {
              onEvent(DebriefUiEvent.RevealLootChest)
            }
          },
        )
      }

      if (showItems) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = "XP Loot Box", style = typography.titleMd, color = colors.inkPrimary)
            Text(
              text = "Rewards banked to Season & Lifetime tracks",
              style = typography.monoMicro,
              color = colors.inkSecondary,
              modifier = Modifier.testTag("debrief_loot_pending_label"),
            )
          }
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = if (loot.totalXpDelta > 0) colors.legendarySoftFill else colors.roughDaySurface,
            border = BorderStroke(
              1.dp,
              if (loot.totalXpDelta > 0) {
                colors.legendarySoftBorder
              } else {
                colors.roughDayBorder.copy(alpha = 0.45f)
              },
            ),
          ) {
            Text(
              text = formatLootXpSigned(loot.totalXpDelta),
              style = typography.monoTitleMd,
              color = if (loot.totalXpDelta > 0) colors.legendaryHi else colors.roughDayInk,
              modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 5.dp)
                .testTag("debrief_loot_total_xp"),
            )
          }
        }

        val lifetimeBefore = content.lifetimeTrackProgress?.beforeFraction
          ?: (content.lifetimeXpProgressAfter - 0.06f).coerceIn(0.05f, 0.95f)
        LootChestItemizedBreakdown(
          loot = loot,
          seasonProgressBefore = content.seasonXpProgressBefore,
          seasonProgressAfter = content.seasonXpProgressAfter,
          lifetimeProgressAfter = content.lifetimeXpProgressAfter,
          animateFilled = content.lootboxOpened || content.lootRevealExpanded || content.isReadOnlyHistory,
          seasonLabel = content.seasonLabel,
          seasonTrackProgress = content.seasonTrackProgress,
          lifetimeTrackProgress = content.lifetimeTrackProgress,
          lifetimeProgressBefore = lifetimeBefore,
          hideReceiptCardsForNestle = hideReceiptCardsForNestle,
          onSummaryCardsBoundsChanged = onSummaryCardsBoundsChanged,
        )
      }
    }
  }
}
