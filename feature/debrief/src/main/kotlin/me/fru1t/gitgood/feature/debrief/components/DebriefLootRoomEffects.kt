package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.ui.components.XP_COIN_FLIGHT_MS
import me.fru1t.gitgood.core.ui.components.XpCoinFlightEasing
import me.fru1t.gitgood.core.ui.components.evaluateXpCoinOffset
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal const val COIN_FLIGHT_MS = XP_COIN_FLIGHT_MS
internal const val LOOT_CARD_SLAM_START_SCALE = 1.64f

internal data class CoinWaveState(
  val id: Int,
  val color: Color,
  val spawnXPx: Float,
  val spawnYPx: Float,
)

@Composable
internal fun SlammingLootRewardCard(
  item: LootLineItem,
  instant: Boolean,
  restingBlend: Float = 0f,
  horizontalInset: Dp = 0.dp,
  onCardPositioned: ((Rect) -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val slamScale = remember { Animatable(if (instant) 1f else LOOT_CARD_SLAM_START_SCALE) }
  val slamAlpha = remember { Animatable(if (instant) 1f else 0f) }
  val slamTy = remember { Animatable(if (instant) 0f else 36f) }

  LaunchedEffect(instant) {
    if (instant) {
      slamScale.snapTo(1f)
      slamAlpha.snapTo(1f)
      slamTy.snapTo(0f)
    } else {
      launch { slamAlpha.animateTo(1f, tween(180)) }
      launch { slamScale.animateTo(1f, tween(400, easing = ROOM_SLAM_EASE)) }
      launch { slamTy.animateTo(0f, tween(380, easing = ROOM_SLAM_EASE)) }
    }
  }

  val animatedXp by animateIntAsState(
    targetValue = item.xpAmount,
    animationSpec = tween(if (instant) 1 else 440, easing = ROOM_EASE),
    label = "slam_card_xp",
  )

  // Apply horizontalInset inside full-width item and measure after padding so slamScale extends into gutters unclipped.
  Box(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = horizontalInset)
      .then(
        if (onCardPositioned != null) {
          Modifier.onGloballyPositioned { coords -> onCardPositioned(coords.boundsInRoot()) }
        } else {
          Modifier
        },
      ),
  ) {
    LootRewardCard(
      item = item,
      displayXp = if (instant) item.xpAmount else animatedXp,
      restingBlend = restingBlend,
      modifier = Modifier.graphicsLayer {
        clip = false
        scaleX = slamScale.value
        scaleY = slamScale.value
        translationY = slamTy.value
        alpha = slamAlpha.value
      },
    )
  }
}

@Composable
internal fun ExplosiveCardEjectionBurst() {
  val density = LocalDensity.current
  val progress = remember { Animatable(0f) }
  LaunchedEffect(Unit) {
    progress.animateTo(1f, tween(580, easing = CubicBezierEasing(0.18f, 0.72f, 0.35f, 1f)))
  }
  val cards = remember {
    listOf(
      Triple(-88f, -380f, Color(0xFF22C55E)),
      Triple(74f, -420f, Color(0xFFFBBF24)),
      Triple(-34f, -450f, Color(0xFFC084FC)),
      Triple(24f, -400f, Color(0xFF38BDF8)),
      Triple(98f, -350f, Color.White),
    )
  }
  Box(modifier = Modifier.size(1.dp)) {
    cards.forEachIndexed { idx, (dx, dy, color) ->
      val p = progress.value
      val alpha = when {
        p < 0.14f -> p / 0.14f
        p > 0.72f -> (1f - (p - 0.72f) / 0.28f).coerceAtLeast(0f)
        else -> 0.92f
      }
      val rot = (if (idx % 2 == 0) -1f else 1f) * (240f + idx * 45f) * p
      Box(
        modifier = Modifier
          .size(width = 96.dp, height = 34.dp)
          .graphicsLayer {
            translationX = with(density) { (dx * p).dp.toPx() }
            translationY = with(density) { (dy * p).dp.toPx() }
            rotationZ = rot
            scaleX = 0.38f + p * 0.62f
            scaleY = 0.38f + p * 0.62f
            this.alpha = alpha
          }
          .clip(RoundedCornerShape(10.dp))
          .background(Color(0xFF131C30))
          .border(1.5.dp, color, RoundedCornerShape(10.dp)),
      )
    }
  }
}

/** Evaluates horizontal spread, parabolic drop, and impact fade for a fountain coin. */
internal fun evaluateCoinOffset(
  progress: Float,
  cxPx: Float,
  cyPx: Float,
  dropDistPx: Float,
): Triple<Float, Float, Float> = evaluateXpCoinOffset(progress, cxPx, cyPx, dropDistPx)

@Composable
internal fun CoinFountainWaveLayer(
  wave: CoinWaveState,
  targetYPx: Float,
  onFinished: (Int) -> Unit,
) {
  val density = LocalDensity.current
  val progress = remember(wave.id) { Animatable(0f) }
  val currentTargetYPx by rememberUpdatedState(targetYPx)
  val currentOnFinished by rememberUpdatedState(onFinished)

  LaunchedEffect(wave.id) {
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(COIN_FLIGHT_MS, easing = XpCoinFlightEasing),
    )
    currentOnFinished(wave.id)
  }

  val halfCoinPx = with(density) { 7.dp.toPx() }
  val startX = wave.spawnXPx - halfCoinPx
  val startY = wave.spawnYPx

  val offsetsPx = remember(density) {
    val offsetsDp = listOf(
      -92f to -36f,
      22f to -50f,
      -34f to -24f,
      84f to -40f,
      -64f to -46f,
      52f to -20f,
      -8f to -56f,
    )
    with(density) { offsetsDp.map { (cxDp, cyDp) -> cxDp.dp.toPx() to cyDp.dp.toPx() } }
  }

  Box(
    modifier = Modifier
      .fillMaxSize()
      .testTag("debrief_coin_wave_${wave.id}"),
  ) {
    offsetsPx.forEachIndexed { idx, (cxPx, cyPx) ->
      Box(
        modifier = Modifier
          .graphicsLayer {
            val p = progress.value
            val dropDist = (currentTargetYPx - startY).coerceAtLeast(120f)
            val (dx, dy, alphaVal) = evaluateCoinOffset(p, cxPx, cyPx, dropDist)
            translationX = startX + dx
            translationY = startY + dy
            scaleX = if (p > 0.72f) 0.72f else 1f
            scaleY = if (p > 0.72f) 1.35f else 1f
            alpha = alphaVal
          }
          .size(14.dp)
          .clip(CircleShape)
          .background(if (idx % 2 == 0) Color(0xFFFBBF24) else wave.color),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "✦",
          style = GitGoodTheme.typography.monoMicro.copy(fontSize = 8.sp),
          color = Color(0xFF020617),
        )
      }
    }
  }
}

internal fun roomItemAccent(
  category: LootItemCategory,
  colors: GitGoodColors,
): Color = resolveLootGroupAccent(category, colors)
