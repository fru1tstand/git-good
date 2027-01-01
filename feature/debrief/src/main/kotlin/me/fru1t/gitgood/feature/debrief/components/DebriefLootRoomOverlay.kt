package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.model.LevelTrack

internal val ROOM_EASE = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal val ROOM_SLAM_EASE = CubicBezierEasing(0.18f, 0.89f, 0.32f, 1.15f)

/**
 * Full-screen Loot Room Takeover with camera-pullback window clip, measured card-origin coin
 * fountains, glowing XP HUD bars, and uniform-scale shared-element card nestle on Continue.
 */
@Composable
internal fun DebriefLootRoomOverlay(
  loot: LootChestSummary,
  seasonLabel: String = "Season",
  seasonProgressBefore: Float,
  seasonProgressAfter: Float,
  lifetimeProgressBefore: Float? = null,
  lifetimeProgressAfter: Float,
  onClose: () -> Unit,
  onClosingStarted: () -> Unit = {},
  portalBounds: Rect? = null,
  summaryCardsBounds: Rect? = null,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val allItems = remember(loot) { resolveLootRoomItems(loot) }
  val hasSeasonLevelUp = remember(loot, seasonProgressBefore, seasonProgressAfter) {
    (loot.seasonAthleteProgress?.leveledUp == true) ||
      loot.levelUps.any { it.track == LevelTrack.SEASONAL_ATHLETE } ||
      seasonProgressAfter < seasonProgressBefore
  }

  var isClosing by remember(loot) { mutableStateOf(false) }
  var overlayOriginInRoot by remember(loot) { mutableStateOf(Offset.Zero) }
  var feedSlotBoundsInOverlay by remember(loot) { mutableStateOf<Rect?>(null) }
  var feedBoundsInOverlay by remember(loot) { mutableStateOf<Rect?>(null) }
  var frozenFeedBounds by remember(loot) { mutableStateOf<Rect?>(null) }
  var seasonBarCenterYPx by remember(loot) { mutableStateOf<Float?>(null) }
  val cardBoundsByIndex = remember(loot) { mutableMapOf<Int, Rect>() }

  val listState = rememberLazyListState()
  val feedEdgeFade by rememberLazyListEdgeFade(listState = listState, rampDistance = 36.dp)

  val openPortalBounds = remember(loot) { portalBounds?.takeIf { it.width > 1f && it.height > 1f } }
  val closeTargetBounds = portalBounds?.takeIf { it.width > 1f && it.height > 1f } ?: openPortalBounds
  val activePortalBounds = if (isClosing) closeTargetBounds else openPortalBounds

  val windowProgress = remember(loot) { Animatable(0f) }
  val overlayAlpha = remember(loot) { Animatable(0f) }
  val chromeAlpha = remember(loot) { Animatable(1f) }
  val closeNestleProgress = remember(loot) { Animatable(0f) }
  val closeScope = rememberCoroutineScope()
  val currentOnClose by rememberUpdatedState(onClose)
  val currentSummaryBounds by rememberUpdatedState(summaryCardsBounds)

  LaunchedEffect(loot) {
    if (openPortalBounds != null) {
      launch { overlayAlpha.animateTo(1f, tween(140)) }
      launch { windowProgress.animateTo(1f, tween(OPEN_FLIP_MS, easing = ROOM_EASE)) }
    } else {
      launch { overlayAlpha.animateTo(1f, tween(260)) }
      launch { windowProgress.animateTo(1f, tween(420, easing = ROOM_EASE)) }
    }
  }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .onGloballyPositioned { overlayOriginInRoot = it.positionInRoot() }
      .testTag("debrief_loot_room_overlay"),
  ) {
    val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val maxH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val roomHeightDp = maxHeight.value
    val portalCornerPx = with(density) { 20.dp.toPx() }
    val coinTopOffsetPx = with(density) { 8.dp.toPx() }

    val defaultFeedTopPx = with(density) { 48.dp.toPx() }
    val defaultFeedHeightPx = (
      maxH - with(density) { (300.dp + computeLootChestTopClearanceDp(roomHeightDp).dp).toPx() }
      ).coerceAtLeast(120f)
    val slotTopPx = frozenFeedBounds?.top ?: feedSlotBoundsInOverlay?.top ?: defaultFeedTopPx
    val slotHeightPx = frozenFeedBounds?.height ?: feedSlotBoundsInOverlay?.height ?: defaultFeedHeightPx
    val resolvedCoinTargetYPx = seasonBarCenterYPx ?: (maxH - with(density) { 74.dp.toPx() })

    val playback = rememberLootRoomPlaybackState(
      loot = loot,
      allItems = allItems,
      hasSeasonLevelUp = hasSeasonLevelUp,
      listState = listState,
      cardBoundsProvider = { idx -> cardBoundsByIndex[idx] },
      feedBoundsProvider = { feedBoundsInOverlay ?: feedSlotBoundsInOverlay },
      defaultSpawnXPx = maxW * 0.5f,
      defaultSpawnYPx = slotTopPx + with(density) { 24.dp.toPx() },
      coinTopOffsetPx = coinTopOffsetPx,
    )

    fun triggerClose() {
      if (isClosing) return
      isClosing = true
      playback.coinWaves.clear()
      val capturedFeed = feedBoundsInOverlay ?: feedSlotBoundsInOverlay
      frozenFeedBounds = capturedFeed
      val validCardTarget = computeCardNestleTransform(0f, capturedFeed, currentSummaryBounds, maxH).validTarget
      val closeDuration = if (closeTargetBounds != null || validCardTarget) CLOSE_FLIP_MS else FALLBACK_CLOSE_MS

      onClosingStarted()
      closeScope.launch {
        runLootRoomCloseTransition(
          listState = listState,
          validCardTarget = validCardTarget,
          hasPortalBounds = closeTargetBounds != null,
          closeDuration = closeDuration,
          chromeAlpha = chromeAlpha,
          closeNestleProgress = closeNestleProgress,
          overlayAlpha = overlayAlpha,
          windowProgress = windowProgress,
        )
        currentOnClose()
      }
    }

    val resolvedLifetimeBefore = lifetimeProgressBefore
      ?: (lifetimeProgressAfter - 0.06f).coerceIn(0.05f, 0.95f)
    val totalPositiveXp = allItems.sumOf { it.xpAmount.coerceAtLeast(0) }.coerceAtLeast(1)
    val xpProgressRatio = (playback.creditedXp.toFloat() / totalPositiveXp).coerceIn(0f, 1f)
    val liveSeasonFraction = computeLiveSeasonFraction(
      playback.lvUpStage, hasSeasonLevelUp, seasonProgressBefore, seasonProgressAfter, xpProgressRatio,
    )
    val liveLifetimeFraction = computeLiveLifetimeFraction(
      resolvedLifetimeBefore, lifetimeProgressAfter, xpProgressRatio,
    )
    val seasonBeforeHud = if (playback.lvUpStage == RoomLevelUpStage.REPLACED) 0f else seasonProgressBefore
    val (seasonLevelLabel, lifetimeLevelLabel) = resolveRoomLevelLabels(loot, playback.lvUpStage)

    val (windowRect, windowCornerPx) = computeWindowPullbackRect(
      windowProgress.value, activePortalBounds, maxW, maxH, portalCornerPx,
    )
    val windowShape = remember(windowRect, windowCornerPx) { PortalWindowClipShape(windowRect, windowCornerPx) }
    val windowZoom = if (activePortalBounds != null) {
      if (isClosing) 0.86f + 0.14f * windowProgress.value else 0.88f + 0.12f * windowProgress.value
    } else {
      0.90f + 0.10f * windowProgress.value
    }

    // Layer 1: Camera-pullback Room Window (backdrop, floor, chest, HUD, Continue)
    Box(
      modifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
          if (activePortalBounds != null && windowProgress.value < 0.999f) {
            shape = windowShape
            clip = true
          } else {
            clip = false
          }
          alpha = overlayAlpha.value
        }
        .drawWithContent {
          drawContent()
          if (activePortalBounds != null && windowProgress.value < 0.99f) {
            drawRoundRect(
              color = Color(0xFF7DD3FC).copy(alpha = 0.45f),
              topLeft = windowRect.topLeft,
              size = windowRect.size,
              cornerRadius = CornerRadius(windowCornerPx, windowCornerPx),
              style = Stroke(width = 1.dp.toPx()),
            )
          }
        },
    ) {
      Box(
        modifier = Modifier.fillMaxSize().graphicsLayer {
          scaleX = windowZoom
          scaleY = windowZoom
          alpha = chromeAlpha.value
        },
      ) {
        DebriefLootRoomBackdrop(modifier = Modifier.fillMaxSize())
        LootRoomChromeStage(
          loot = loot,
          seasonLabel = seasonLabel,
          roomHeightDp = roomHeightDp,
          playback = playback,
          isClosing = isClosing,
          liveSeasonFraction = liveSeasonFraction,
          liveLifetimeFraction = liveLifetimeFraction,
          seasonBeforeFraction = seasonBeforeHud,
          lifetimeBeforeFraction = resolvedLifetimeBefore,
          seasonLevelLabel = seasonLevelLabel,
          lifetimeLevelLabel = lifetimeLevelLabel,
          onFeedSlotPositioned = { rectInRoot ->
            if (!isClosing) {
              val local = rectInRoot.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
              feedSlotBoundsInOverlay = unzoomCenterRect(local, maxW, maxH, windowZoom)
            }
          },
          onSeasonBarPositioned = { rectInRoot ->
            if (!isClosing) {
              val local = rectInRoot.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
              if (local.height > 0f) {
                seasonBarCenterYPx = unzoomCenterRect(local, maxW, maxH, windowZoom).center.y
              }
            }
          },
          onSkip = { playback.skipped = true },
          onContinue = { triggerClose() },
        )
      }
    }

    // Layer 2: Non-squashed Shared-Element Reward Feed (nestles to summaryCardsBounds on Continue)
    val closeNestle = if (isClosing) {
      computeCardNestleTransform(closeNestleProgress.value, frozenFeedBounds, currentSummaryBounds, maxH)
    } else {
      null
    }
    val clipFeedToWindow = activePortalBounds != null && windowProgress.value < 0.999f && closeNestle?.validTarget != true

    Box(
      modifier = Modifier.fillMaxSize().graphicsLayer {
        if (clipFeedToWindow) {
          shape = windowShape
          clip = true
        } else {
          clip = false
        }
      },
    ) {
      LootRoomCardFeedLayer(
        allItems = allItems,
        visibleCardCount = playback.visibleCardCount,
        skipped = playback.skipped,
        roomDone = playback.roomDone,
        listState = listState,
        feedEdgeFade = feedEdgeFade,
        feedTopPx = slotTopPx,
        feedHeightPx = slotHeightPx,
        isClosing = isClosing,
        nestle = closeNestle,
        fallbackAlpha = { chromeAlpha.value * overlayAlpha.value },
        onFeedMeasured = { rectInRoot ->
          if (!isClosing && windowProgress.value >= 0.99f) {
            feedBoundsInOverlay = rectInRoot.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
          }
        },
        onCardPositioned = { idx, rectInRoot ->
          if (!isClosing) {
            val local = rectInRoot.translate(-overlayOriginInRoot.x, -overlayOriginInRoot.y)
            if (local.width > 0f && local.height > 0f) cardBoundsByIndex[idx] = local
          }
        },
      )
    }

    // Layer 3: Full-Room Non-Clipping Fountain Coin Layer
    playback.coinWaves.forEach { wave ->
      key(wave.id) {
        CoinFountainWaveLayer(
          wave = wave,
          targetYPx = resolvedCoinTargetYPx,
          onFinished = { finishedId -> playback.coinWaves.removeAll { it.id == finishedId } },
        )
      }
    }
  }
}
