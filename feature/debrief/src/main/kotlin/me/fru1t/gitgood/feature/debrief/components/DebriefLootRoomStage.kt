package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun LootRoomStageContent(
  loot: LootChestSummary,
  allItems: List<LootLineItem>,
  listState: LazyListState,
  feedEdgeFade: Pair<Float, Float>,
  playback: LootRoomPlaybackState,
  isClosing: Boolean,
  chromeAlpha: () -> Float,
  liveSeasonFraction: Float,
  liveLifetimeFraction: Float,
  seasonLevelLabel: String,
  onSkip: () -> Unit,
  onContinue: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxSize()
      .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    // Top-right Skip button while animating
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .height(34.dp)
        .graphicsLayer { alpha = chromeAlpha() },
      horizontalArrangement = Arrangement.End,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (!playback.roomDone && !isClosing) {
        Surface(
          onClick = onSkip,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = Color.White.copy(alpha = 0.10f),
          border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
          modifier = Modifier.testTag("debrief_loot_room_skip"),
        ) {
          Text(
            text = "Skip ⏭",
            style = typography.monoMicro,
            color = colors.inkPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }

    // Upper Scrollable Reward Card Feed (Z-Axis Slamming XP Cards + tight edge fade)
    LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .verticalEdgeFadeMask(
          topFade = if (isClosing) 0f else feedEdgeFade.first,
          bottomFade = if (isClosing) 0f else feedEdgeFade.second,
          maxBandFraction = 0.14f,
          maxBandHeight = 28.dp,
        ),
      contentPadding = PaddingValues(vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      itemsIndexed(
        items = allItems.take(playback.visibleCardCount),
        key = { idx, it -> "${it.label}_$idx" },
      ) { _, item ->
        SlammingLootRewardCard(item = item, instant = playback.skipped)
      }
    }

    // Vault Floor Centerpiece: Open 3D Chest + Total "+XP" Rollup
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 6.dp)
        .graphicsLayer { alpha = chromeAlpha() },
      contentAlignment = Alignment.BottomCenter,
    ) {
      if (playback.ejectingCards) {
        ExplosiveCardEjectionBurst()
      }
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        DebriefLootChest3D(
          lidOpenAmt = 1f,
          primed = false,
          size = 136.dp,
          spitKey = if (playback.roomDone) 0 else playback.spitKey,
        )
        val totalRollup by animateIntAsState(
          targetValue = if (playback.roomDone) loot.totalXpDelta else 0,
          animationSpec = tween(520, easing = ROOM_EASE),
          label = "room_total_xp_rollup",
        )
        Box(
          modifier = Modifier
            .height(28.dp)
            .graphicsLayer { alpha = if (playback.roomDone) 1f else 0f },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = formatLootXpSigned(totalRollup),
            style = typography.monoDisplayLg.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
            color = if (loot.totalXpDelta >= 0) colors.legendaryHi else colors.xpHi,
          )
        }
      }
    }

    // Bottom Borderless Impact-Driven Season & Lifetime XP HUD Bars + Sliding Continue CTA
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 6.dp)
        .graphicsLayer { alpha = chromeAlpha() },
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      RoomBottomXpHud(
        seasonFraction = liveSeasonFraction,
        lifetimeFraction = liveLifetimeFraction,
        creditedXp = playback.creditedXp,
        hudFlashing = playback.hudFlashing,
        lvUpStage = playback.lvUpStage,
        seasonLevelLabel = seasonLevelLabel,
        skipAnimations = playback.skipped,
      )

      AnimatedVisibility(
        visible = playback.roomDone,
        enter = slideInVertically(tween(380, easing = ROOM_EASE)) { it } + fadeIn(tween(300)),
      ) {
        Button(
          onClick = onContinue,
          enabled = !isClosing,
          shape = RoundedCornerShape(GitGoodRadii.lg),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.commit,
            contentColor = colors.inkInverse,
          ),
          modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("debrief_loot_room_continue"),
        ) {
          Text(text = "Continue", style = typography.titleMd)
        }
      }
    }
  }
}
