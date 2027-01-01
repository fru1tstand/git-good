package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Layer 1 Loot Room chrome: Skip button, measured feed slot, open 3D chest, HUD bars, Continue. */
@Composable
internal fun LootRoomChromeStage(
  loot: LootChestSummary,
  seasonLabel: String,
  roomHeightDp: Float,
  playback: LootRoomPlaybackState,
  isClosing: Boolean,
  liveSeasonFraction: Float,
  liveLifetimeFraction: Float,
  seasonBeforeFraction: Float,
  lifetimeBeforeFraction: Float,
  seasonLevelLabel: String?,
  lifetimeLevelLabel: String?,
  onFeedSlotPositioned: (Rect) -> Unit,
  onSeasonBarPositioned: (Rect) -> Unit = {},
  onSkip: () -> Unit,
  onContinue: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().height(34.dp),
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
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = "Skip", style = typography.monoMicro, color = colors.inkPrimary)
            GitGoodIcon(GitGoodIconType.SKIP_NEXT, contentDescription = null, tint = colors.inkPrimary, size = 12.dp)
          }
        }
      }
    }

    // Reserves and measures the exact vertical feed window for Layer 2's shared-element cards.
    Spacer(
      modifier = Modifier
        .fillMaxWidth()
        .weight(1f)
        .onGloballyPositioned { coords ->
          onFeedSlotPositioned(coords.boundsInRoot())
        }
        .testTag("debrief_loot_room_feed_slot"),
    )

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("debrief_loot_room_chest_stage")
        .padding(top = computeLootChestTopClearanceDp(roomHeightDp).dp, bottom = 10.dp),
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
        val totalXpText = if (totalRollup > 0) "+$totalRollup XP" else "$totalRollup XP"
        Box(
          modifier = Modifier
            .height(28.dp)
            .graphicsLayer { alpha = if (playback.roomDone) 1f else 0f },
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = totalXpText,
            style = typography.monoDisplayLg.copy(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold),
            color = if (loot.totalXpDelta >= 0) colors.legendaryHi else colors.xpHi,
          )
        }
      }
    }

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(top = 6.dp),
    ) {
      RoomBottomXpHud(
        seasonLabel = seasonLabel,
        seasonFraction = liveSeasonFraction,
        lifetimeFraction = liveLifetimeFraction,
        seasonBeforeFraction = seasonBeforeFraction,
        lifetimeBeforeFraction = lifetimeBeforeFraction,
        hudFlashing = playback.hudFlashing,
        lvUpStage = playback.lvUpStage,
        seasonLevelLabel = seasonLevelLabel,
        lifetimeLevelLabel = lifetimeLevelLabel,
        skipAnimations = playback.skipped,
        onSeasonBarPositioned = onSeasonBarPositioned,
      )

      AnimatedVisibility(
        visible = playback.roomDone,
        enter = expandVertically(tween(380, easing = ROOM_EASE), expandFrom = Alignment.Bottom) +
          slideInVertically(tween(380, easing = ROOM_EASE)) { it } +
          fadeIn(tween(300)),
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
            .padding(top = 10.dp)
            .height(48.dp)
            .testTag("debrief_loot_room_continue"),
        ) {
          Text(text = "Continue", style = typography.titleMd)
        }
      }
    }
  }
}

internal val LOOT_FEED_BOTTOM_HEADROOM_DP = 56.dp

/**
 * Layer 2 independent card feed matching `DebriefLootChestCard`'s `30.dp` horizontal inset
 * and `6.dp` spacing so close-time FLIP nestling aligns 1:1 with the resting receipt.
 */
@Composable
internal fun LootRoomCardFeedLayer(
  allItems: List<LootLineItem>,
  visibleCardCount: Int,
  skipped: Boolean,
  roomDone: Boolean = true,
  listState: LazyListState,
  feedEdgeFade: Pair<Float, Float>,
  feedTopPx: Float,
  feedHeightPx: Float,
  isClosing: Boolean,
  nestle: CardNestleTransform?,
  fallbackAlpha: () -> Float,
  onFeedMeasured: (Rect) -> Unit,
  onCardPositioned: (Int, Rect) -> Unit,
) {
  val density = LocalDensity.current
  val validNestle = nestle?.takeIf { it.validTarget }
  val horizontalInsetPx = with(density) { 30.dp.toPx() }
  val bottomHeadroomDp = if (validNestle == null) LOOT_FEED_BOTTOM_HEADROOM_DP else 0.dp
  val bottomHeadroomPx = with(density) { bottomHeadroomDp.toPx() }
  val activeHeightPx = if (validNestle != null) {
    (validNestle.clipHeightPx / validNestle.uniformScale).coerceAtLeast(1f)
  } else {
    (feedHeightPx + bottomHeadroomPx).coerceAtLeast(1f)
  }

  Box(
    modifier = Modifier
      .offset { IntOffset(0, feedTopPx.roundToInt()) }
      .fillMaxWidth()
      .graphicsLayer {
        if (validNestle != null) {
          transformOrigin = TransformOrigin(0f, 0f)
          translationX = computeCardNestleBoxTranslationX(validNestle, horizontalInsetPx)
          translationY = validNestle.translationY
          scaleX = validNestle.uniformScale
          scaleY = validNestle.uniformScale
        } else if (isClosing) {
          alpha = fallbackAlpha()
        }
      }
      .height(with(density) { activeHeightPx.toDp() }),
  ) {
    val applyEdgeFade = !isClosing || validNestle != null
    val feedList = LazyColumn(
      state = listState,
      modifier = Modifier
        .fillMaxSize()
        .testTag("debrief_loot_room_feed_list")
        .onGloballyPositioned { coords ->
          onFeedMeasured(insetFeedRect(coords.boundsInRoot(), horizontalInsetPx, bottomHeadroomPx))
        }
        .verticalEdgeFadeMask(
          topFade = if (applyEdgeFade) feedEdgeFade.first else 0f,
          bottomFade = if (applyEdgeFade && roomDone) feedEdgeFade.second else 0f,
          maxBandFraction = 0.14f,
          maxBandHeight = 28.dp,
        ),
      contentPadding = PaddingValues(bottom = bottomHeadroomDp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      itemsIndexed(items = allItems.take(visibleCardCount), key = { idx, it -> "${it.label}_$idx" }) { idx, item ->
        SlammingLootRewardCard(
          item = item,
          instant = skipped,
          restingBlend = validNestle?.borderRestingBlend ?: 0f,
          horizontalInset = 30.dp,
          onCardPositioned = { onCardPositioned(idx, it) },
          modifier = Modifier.testTag("debrief_loot_slam_item_$idx"),
        )
      }
    }
  }
}
