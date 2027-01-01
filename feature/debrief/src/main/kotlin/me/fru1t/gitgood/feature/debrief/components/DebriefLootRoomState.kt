package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.model.LevelTrack
import me.fru1t.gitgood.core.model.XpBucket
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal const val OPEN_FLIP_MS = 460
internal const val CLOSE_FLIP_MS = 480
internal const val FALLBACK_CLOSE_MS = 260

internal class LootRoomPlaybackState {
  var skipped by mutableStateOf(false)
  var ejectingCards by mutableStateOf(true)
  var visibleCardCount by mutableIntStateOf(0)
  var spitKey by mutableIntStateOf(0)
  var creditedXp by mutableIntStateOf(0)
  var hudFlashing by mutableStateOf(false)
  var lvUpStage by mutableStateOf(RoomLevelUpStage.NORMAL)
  var roomDone by mutableStateOf(false)
  val coinWaves = mutableStateListOf<CoinWaveState>()
}

@Composable
internal fun rememberLootRoomPlaybackState(
  loot: LootChestSummary,
  allItems: List<LootLineItem>,
  hasSeasonLevelUp: Boolean,
  listState: LazyListState,
  cardBoundsProvider: (Int) -> Rect?,
  feedBoundsProvider: () -> Rect?,
  defaultSpawnXPx: Float,
  defaultSpawnYPx: Float,
  coinTopOffsetPx: Float,
): LootRoomPlaybackState {
  val colors = GitGoodTheme.colors
  val state = remember(loot) { LootRoomPlaybackState() }

  LaunchedEffect(loot, state.skipped) {
    if (state.skipped) {
      state.ejectingCards = false
      state.visibleCardCount = allItems.size
      state.coinWaves.clear()
      state.creditedXp = loot.totalXpDelta
      state.lvUpStage = if (hasSeasonLevelUp) RoomLevelUpStage.REPLACED else RoomLevelUpStage.NORMAL
      state.roomDone = true
      if (allItems.isNotEmpty()) listState.scrollToItem(allItems.lastIndex)
      return@LaunchedEffect
    }

    state.ejectingCards = true
    state.visibleCardCount = 0
    state.creditedXp = 0
    state.lvUpStage = RoomLevelUpStage.NORMAL
    state.roomDone = false
    state.coinWaves.clear()

    launch {
      delay(660L)
      state.ejectingCards = false
    }

    delay(580L)
    var runningXp = 0
    val totalPosXp = allItems.sumOf { it.xpAmount.coerceAtLeast(0) }.coerceAtLeast(1)
    var lvTriggered = false
    var nextWaveId = 1
    val spawnedIndices = HashSet<Int>()
    val coinFallbackInsetPx = coinTopOffsetPx * 4f

    allItems.forEachIndexed { idx, item ->
      state.spitKey++
      state.visibleCardCount = idx + 1
      launch {
        withFrameNanos {}
        val layoutInfo = listState.layoutInfo
        val viewportEnd = (layoutInfo.viewportEndOffset - layoutInfo.afterContentPadding)
          .coerceAtLeast(layoutInfo.viewportStartOffset + 1)
        val targetItem = layoutInfo.visibleItemsInfo.firstOrNull { it.index == idx }
        val overflowPx = if (targetItem != null) {
          (targetItem.offset + targetItem.size - viewportEnd).toFloat()
        } else {
          val lastVisible = layoutInfo.visibleItemsInfo.lastOrNull()
          if (lastVisible != null && idx > lastVisible.index) {
            val pastLast = (lastVisible.offset + lastVisible.size - viewportEnd).toFloat()
            val stepPx = (lastVisible.size + layoutInfo.mainAxisItemSpacing).toFloat()
            pastLast + (idx - lastVisible.index) * stepPx
          } else {
            0f
          }
        }
        if (overflowPx > 0.5f) {
          listState.animateScrollBy(overflowPx, tween(280, easing = ROOM_EASE))
        }
      }

      val itemAccent = roomItemAccent(item.category, colors)
      launch {
        delay(160L)
        if (item.xpAmount > 0 && spawnedIndices.add(idx)) {
          val waveId = nextWaveId++
          val cardRect = cardBoundsProvider(idx)
          val prevCardRect = if (idx > 0) cardBoundsProvider(idx - 1) else null
          val feedRect = feedBoundsProvider()
          val rawX = cardRect?.center?.x ?: prevCardRect?.center?.x ?: defaultSpawnXPx
          val rawY = when {
            cardRect != null -> cardRect.top + coinTopOffsetPx
            prevCardRect != null -> prevCardRect.bottom + coinTopOffsetPx
            idx > 0 && feedRect != null -> feedRect.bottom - coinFallbackInsetPx
            else -> defaultSpawnYPx
          }
          val spawnX = feedRect?.takeIf { it.width > 1f }?.let { rawX.coerceIn(it.left, it.right) } ?: rawX
          val spawnY = feedRect?.takeIf { it.height > 1f }?.let { rawY.coerceIn(it.top, it.bottom) } ?: rawY
          state.coinWaves.add(
            CoinWaveState(id = waveId, color = itemAccent, spawnXPx = spawnX, spawnYPx = spawnY),
          )
        }
        delay(COIN_FLIGHT_MS.toLong() - 60L)

        runningXp += item.xpAmount
        state.creditedXp = runningXp
        state.hudFlashing = true
        launch {
          delay(360L)
          state.hudFlashing = false
        }

        val crossedThreshold = hasSeasonLevelUp && !lvTriggered && (runningXp.toFloat() / totalPosXp) >= 0.72f
        if (crossedThreshold) {
          lvTriggered = true
          state.lvUpStage = RoomLevelUpStage.CHARGING_MAX
          delay(280L)
          state.lvUpStage = RoomLevelUpStage.EXPLODING
          delay(620L)
          state.lvUpStage = RoomLevelUpStage.REPLACED
        }
      }

      delay(380L)
    }

    delay(920L)
    state.creditedXp = loot.totalXpDelta
    if (hasSeasonLevelUp && state.lvUpStage != RoomLevelUpStage.REPLACED) {
      state.lvUpStage = RoomLevelUpStage.REPLACED
    }
    state.roomDone = true
  }

  return state
}

internal fun resolveLootRoomItems(loot: LootChestSummary): List<LootLineItem> {
  val combined = loot.bucketA + loot.bucketB
  return combined.ifEmpty {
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

internal fun resolveRoomLevelLabels(
  loot: LootChestSummary,
  lvUpStage: RoomLevelUpStage,
): Pair<String?, String?> {
  val seasonProg = loot.seasonAthleteProgress
  val seasonLevelUp = loot.levelUps.firstOrNull { it.track == LevelTrack.SEASONAL_ATHLETE }
  val seasonLvBefore = seasonProg?.levelBefore ?: seasonLevelUp?.previousLevel
  val seasonLvAfter = seasonProg?.levelAfter ?: seasonLevelUp?.newLevel
  val seasonLabel = when {
    seasonLvAfter != null &&
      (lvUpStage == RoomLevelUpStage.EXPLODING || lvUpStage == RoomLevelUpStage.REPLACED) ->
      "Lv.$seasonLvAfter"
    seasonLvBefore != null -> "Lv.$seasonLvBefore"
    else -> null
  }
  val lifeProg = loot.lifetimeAthleteProgress
  val lifeLevelUp = loot.levelUps.firstOrNull { it.track == LevelTrack.LIFETIME_ATHLETE }
  val lifetimeLabel = (lifeProg?.levelAfter ?: lifeLevelUp?.newLevel)?.let { "Lv.$it" }
  return seasonLabel to lifetimeLabel
}

internal suspend fun runLootRoomCloseTransition(
  listState: LazyListState,
  validCardTarget: Boolean,
  hasPortalBounds: Boolean,
  closeDuration: Int,
  chromeAlpha: Animatable<Float, AnimationVector1D>,
  closeNestleProgress: Animatable<Float, AnimationVector1D>,
  overlayAlpha: Animatable<Float, AnimationVector1D>,
  windowProgress: Animatable<Float, AnimationVector1D>,
) {
  if (validCardTarget) {
    listState.scrollToItem(0)
  }
  val hasAnyBounds = hasPortalBounds || validCardTarget
  coroutineScope {
    launch {
      chromeAlpha.animateTo(
        targetValue = 0f,
        animationSpec = tween(if (hasAnyBounds) 360 else FALLBACK_CLOSE_MS, easing = ROOM_EASE),
      )
    }
    if (validCardTarget) {
      launch {
        closeNestleProgress.animateTo(1f, tween(CLOSE_FLIP_MS, easing = ROOM_EASE))
      }
    }
    if (hasPortalBounds) {
      val startAlpha = overlayAlpha.value
      launch {
        overlayAlpha.animateTo(
          targetValue = 0f,
          animationSpec = keyframes {
            durationMillis = closeDuration
            startAlpha at 0
            startAlpha at (closeDuration * 0.58f).toInt()
            0f at closeDuration
          },
        )
      }
    } else {
      launch { overlayAlpha.animateTo(0f, tween(closeDuration)) }
    }
    launch {
      windowProgress.animateTo(0f, tween(closeDuration, easing = ROOM_EASE))
    }
  }
}

internal fun computeLiveSeasonFraction(
  lvUpStage: RoomLevelUpStage,
  hasSeasonLevelUp: Boolean,
  seasonProgressBefore: Float,
  seasonProgressAfter: Float,
  xpProgressRatio: Float,
): Float = when (lvUpStage) {
  RoomLevelUpStage.NORMAL -> {
    val start = seasonProgressBefore.coerceIn(0f, 1f)
    val end = if (hasSeasonLevelUp) 1f else seasonProgressAfter.coerceIn(start, 1f)
    start + (end - start) * xpProgressRatio
  }
  RoomLevelUpStage.CHARGING_MAX, RoomLevelUpStage.EXPLODING -> 1f
  RoomLevelUpStage.REPLACED -> seasonProgressAfter.coerceIn(0f, 1f)
}

internal fun computeLiveLifetimeFraction(
  lifetimeProgressBefore: Float,
  lifetimeProgressAfter: Float,
  xpProgressRatio: Float,
): Float {
  val start = lifetimeProgressBefore.coerceIn(0f, 1f)
  val end = lifetimeProgressAfter.coerceIn(start, 1f)
  return start + (end - start) * xpProgressRatio
}
