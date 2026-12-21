package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.debrief.LootChestSummary
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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

    allItems.forEachIndexed { idx, item ->
      state.spitKey++
      state.visibleCardCount = idx + 1
      launch { listState.animateScrollToItem(idx) }

      val itemAccent = roomItemAccent(item.category, colors)
      launch {
        delay(160L)
        val wave = if (item.xpAmount > 0) {
          CoinWaveState(
            id = idx + 1,
            color = itemAccent,
            spawnYFrac = (0.18f + (idx.coerceAtMost(4) * 0.08f)).coerceAtMost(0.46f),
          ).also { state.coinWaves.add(it) }
        } else {
          null
        }
        delay(560L)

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

        delay(260L)
        if (wave != null) state.coinWaves.remove(wave)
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

internal fun computeLiveSeasonFraction(
  lvUpStage: RoomLevelUpStage,
  hasSeasonLevelUp: Boolean,
  seasonProgressBefore: Float,
  seasonProgressAfter: Float,
  xpProgressRatio: Float,
): Float = when (lvUpStage) {
  RoomLevelUpStage.NORMAL -> {
    val end = if (hasSeasonLevelUp) 1f else seasonProgressAfter.coerceIn(0.08f, 1f)
    seasonProgressBefore.coerceIn(0.05f, 0.95f) + (end - seasonProgressBefore.coerceIn(0.05f, 0.95f)) * xpProgressRatio
  }
  RoomLevelUpStage.CHARGING_MAX, RoomLevelUpStage.EXPLODING -> 1f
  RoomLevelUpStage.REPLACED -> seasonProgressAfter.coerceIn(0.10f, 1f)
}

internal fun computeLiveLifetimeFraction(
  lifetimeProgressAfter: Float,
  xpProgressRatio: Float,
): Float {
  val liveLifetimeStart = (lifetimeProgressAfter - 0.06f).coerceIn(0.08f, 0.95f)
  return liveLifetimeStart + (lifetimeProgressAfter.coerceIn(0.1f, 1f) - liveLifetimeStart) * xpProgressRatio
}
