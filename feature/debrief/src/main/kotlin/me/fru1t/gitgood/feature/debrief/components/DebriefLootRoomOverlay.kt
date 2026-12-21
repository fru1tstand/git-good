package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.XpBucket

internal val ROOM_EASE = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal val ROOM_SLAM_EASE = CubicBezierEasing(0.18f, 0.89f, 0.32f, 1.15f)
private const val PORTAL_FLIP_MS = 460
private const val FALLBACK_CLOSE_MS = 260

/**
 * Grand Overwatch-style full-screen Loot Room Takeover:
 * 0) Portal-bounds FLIP expansion from the Loot Chest card on launch (nestles back on Continue)
 * 1) Explosive upward card ejection on chest release
 * 2) Sequential Z-axis slamming XP cards with chest recoil & glow shine
 * 3) Organic fountain XP coins spraying into bottom Season & Lifetime XP HUD bars
 * 4) Impact-driven XP bar fill + 3-stage explosive Level-Up + `+TOTAL XP` finale + `Continue`.
 */
@Composable
internal fun DebriefLootRoomOverlay(
  loot: LootChestSummary,
  seasonProgressBefore: Float,
  seasonProgressAfter: Float,
  lifetimeProgressAfter: Float,
  onClose: () -> Unit,
  portalBounds: Rect? = null,
  modifier: Modifier = Modifier,
) {
  val allItems = remember(loot) {
    val combined = loot.bucketA + loot.bucketB
    if (combined.isNotEmpty()) {
      combined
    } else {
      listOf(
        LootLineItem(
          label = "Session Commit Banked",
          xpAmount = loot.totalXpDelta.coerceAtLeast(0),
          bucket = XpBucket.A,
          category = LootItemCategory.BASE_STIMULUS,
        ),
      )
    }
  }
  val seasonLevelUp = remember(loot) {
    loot.levelUps.firstOrNull { it.track == LevelTrack.SEASONAL_ATHLETE }
  }
  val hasSeasonLevelUp = seasonLevelUp != null || seasonProgressAfter < seasonProgressBefore

  var isClosing by remember(loot) { mutableStateOf(false) }
  val listState = rememberLazyListState()
  val feedEdgeFade by rememberLazyListEdgeFade(listState = listState, rampDistance = 36.dp)
  val playback = rememberLootRoomPlaybackState(
    loot = loot,
    allItems = allItems,
    hasSeasonLevelUp = hasSeasonLevelUp,
    listState = listState,
  )

  val openPortalBounds = remember(loot) {
    portalBounds?.takeIf { it.width > 1f && it.height > 1f }
  }
  val closeTargetBounds = portalBounds?.takeIf { it.width > 1f && it.height > 1f } ?: openPortalBounds
  val activeFlipBounds = if (isClosing) closeTargetBounds else openPortalBounds

  val flipProgress = remember(loot) { Animatable(0f) }
  val overlayAlpha = remember(loot) { Animatable(0f) }
  val chromeAlpha = remember(loot) { Animatable(1f) }
  val closeScope = rememberCoroutineScope()
  val currentOnClose by rememberUpdatedState(onClose)

  LaunchedEffect(loot) {
    if (openPortalBounds != null) {
      launch { overlayAlpha.animateTo(1f, tween(140)) }
      launch { flipProgress.animateTo(1f, tween(PORTAL_FLIP_MS, easing = ROOM_EASE)) }
    } else {
      launch { overlayAlpha.animateTo(1f, tween(260)) }
      launch { flipProgress.animateTo(1f, tween(420, easing = ROOM_EASE)) }
    }
  }

  fun triggerClose() {
    if (isClosing) return
    isClosing = true
    playback.coinWaves.clear()
    closeScope.launch {
      launch { chromeAlpha.animateTo(0f, tween(220, easing = ROOM_EASE)) }
      if (closeTargetBounds != null) {
        val startAlpha = overlayAlpha.value
        launch {
          overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = keyframes {
              durationMillis = PORTAL_FLIP_MS
              startAlpha at 0
              startAlpha at 280
              0f at PORTAL_FLIP_MS
            },
          )
        }
        flipProgress.animateTo(0f, tween(PORTAL_FLIP_MS, easing = ROOM_EASE))
      } else {
        launch { overlayAlpha.animateTo(0f, tween(FALLBACK_CLOSE_MS)) }
        flipProgress.animateTo(0f, tween(FALLBACK_CLOSE_MS, easing = ROOM_EASE))
      }
      currentOnClose()
    }
  }

  val totalPositiveXp = allItems.sumOf { it.xpAmount.coerceAtLeast(0) }.coerceAtLeast(1)
  val xpProgressRatio = (playback.creditedXp.toFloat() / totalPositiveXp).coerceIn(0f, 1f)
  val liveSeasonFraction = computeLiveSeasonFraction(
    lvUpStage = playback.lvUpStage,
    hasSeasonLevelUp = hasSeasonLevelUp,
    seasonProgressBefore = seasonProgressBefore,
    seasonProgressAfter = seasonProgressAfter,
    xpProgressRatio = xpProgressRatio,
  )
  val liveLifetimeFraction = computeLiveLifetimeFraction(
    lifetimeProgressAfter = lifetimeProgressAfter,
    xpProgressRatio = xpProgressRatio,
  )
  val seasonLevelLabel = seasonLevelUp?.let {
    if (playback.lvUpStage == RoomLevelUpStage.EXPLODING || playback.lvUpStage == RoomLevelUpStage.REPLACED) {
      "Lv.${it.newLevel}"
    } else {
      "Lv.${it.previousLevel}"
    }
  } ?: "Season"

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .graphicsLayer {
        val t = computePortalFlipTransform(
          progress = flipProgress.value,
          targetBounds = activeFlipBounds,
          containerWidthPx = size.width,
          containerHeightPx = size.height,
        )
        transformOrigin = t.transformOrigin
        translationX = t.translationX
        translationY = t.translationY
        scaleX = t.scaleX
        scaleY = t.scaleY
        if (t.cornerRadiusDp > 0.25f) {
          shape = RoundedCornerShape(t.cornerRadiusDp.dp)
          clip = true
        } else {
          clip = false
        }
        alpha = overlayAlpha.value
      }
      .drawWithContent {
        drawContent()
        if (!isClosing && activeFlipBounds != null && flipProgress.value < 0.99f) {
          val radiusPx = (20f * (1f - flipProgress.value)).dp.toPx()
          drawRoundRect(
            color = Color(0xFF7DD3FC).copy(alpha = 0.45f),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = 1.dp.toPx()),
          )
        }
      }
      .testTag("debrief_loot_room_overlay"),
  ) {
    val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

    // 1. Dim Sci-Fi Vault Ambient Backdrop (fades cleanly during nestle-back close)
    DebriefLootRoomBackdrop(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer { alpha = chromeAlpha.value },
    )

    // 2. Main Vertical Room Stage
    LootRoomStageContent(
      loot = loot,
      allItems = allItems,
      listState = listState,
      feedEdgeFade = feedEdgeFade,
      playback = playback,
      isClosing = isClosing,
      chromeAlpha = { chromeAlpha.value },
      liveSeasonFraction = liveSeasonFraction,
      liveLifetimeFraction = liveLifetimeFraction,
      seasonLevelLabel = seasonLevelLabel,
      onSkip = { playback.skipped = true },
      onContinue = { triggerClose() },
    )

    // 3. Dedicated Full-Room Non-Clipping Fountain Coin Layer
    playback.coinWaves.forEach { wave ->
      CoinFountainWaveLayer(
        wave = wave,
        roomWidthPx = maxW,
        roomHeightPx = maxH,
      )
    }
  }
}
