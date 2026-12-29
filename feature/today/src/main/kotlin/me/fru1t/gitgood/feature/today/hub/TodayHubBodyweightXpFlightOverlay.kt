package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.XP_COIN_ABSORPTION_PROGRESS
import me.fru1t.gitgood.core.ui.components.XP_COIN_FLIGHT_MS
import me.fru1t.gitgood.core.ui.components.XpCoinFlightEasing
import me.fru1t.gitgood.core.ui.components.evaluateXpCoinOffset
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Unclipped overlay animating the returned bodyweight `+20 XP` sticker along a parabolic arc
 * from the bodyweight card's top-right anchor into `AthleteXpStrip`, firing [onAbsorbed] and
 * [onImpactFlash] at [XP_COIN_ABSORPTION_PROGRESS] (`0.92f`) so the XP bars fill reactively.
 */
@Composable
internal fun TodayHubBodyweightXpFlightOverlay(
  award: PendingBodyweightXpAwardUi?,
  badgeAnchorInRoot: Offset?,
  xpCardCenterInRoot: Offset?,
  onAbsorbed: (awardId: Int) -> Unit,
  onImpactFlash: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var activeAward by remember { mutableStateOf<PendingBodyweightXpAwardUi?>(null) }
  if (award != null && activeAward?.awardId != award.awardId) {
    activeAward = award
  }
  val currentAward = activeAward ?: return

  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val latestAward by rememberUpdatedState(award)
  val currentOnAbsorbed by rememberUpdatedState(onAbsorbed)
  val currentOnImpactFlash by rememberUpdatedState(onImpactFlash)

  var overlayOriginInRoot by remember { mutableStateOf(Offset.Zero) }
  var pillSize by remember { mutableStateOf(IntSize.Zero) }
  val progress = remember(currentAward.awardId) { Animatable(0f) }

  LaunchedEffect(currentAward.awardId) {
    var absorbed = false
    progress.animateTo(
      targetValue = 1f,
      animationSpec = tween(durationMillis = XP_COIN_FLIGHT_MS, easing = XpCoinFlightEasing),
    ) {
      if (!absorbed && value >= XP_COIN_ABSORPTION_PROGRESS) {
        absorbed = true
        currentOnImpactFlash()
        currentOnAbsorbed(currentAward.awardId)
      }
    }
    if (!absorbed) {
      currentOnImpactFlash()
      currentOnAbsorbed(currentAward.awardId)
    }
    if (latestAward?.awardId != currentAward.awardId) {
      activeAward = null
    }
  }

  val stickerShape = RoundedCornerShape(GitGoodRadii.full)
  val spreadPx = remember(density) { with(density) { 28.dp.toPx() } }
  val ejectUpPx = remember(density) { with(density) { (-46).dp.toPx() } }

  BoxWithConstraints(
    modifier = modifier
      .fillMaxSize()
      .onGloballyPositioned { coords -> overlayOriginInRoot = coords.localToRoot(Offset.Zero) },
  ) {
    val wPx = with(density) { maxWidth.toPx() }
    val hPx = with(density) { maxHeight.toPx() }
    val defaultHalfPillW = with(density) { 28.dp.toPx() }
    val halfW = if (pillSize.width > 0) pillSize.width / 2f else defaultHalfPillW
    val halfH = if (pillSize.height > 0) pillSize.height / 2f else with(density) { 10.dp.toPx() }

    val startLocal = badgeAnchorInRoot?.let { it - overlayOriginInRoot }
      ?: Offset(wPx * 0.35f, hPx * 0.35f)
    val targetLocal = xpCardCenterInRoot?.let { it - overlayOriginInRoot }
      ?: Offset(wPx * 0.50f, hPx * 0.68f)

    val startX = startLocal.x - halfW
    val startY = startLocal.y - halfH
    val targetX = targetLocal.x - halfW
    val dropDistPx = (targetLocal.y - startLocal.y).coerceAtLeast(120f)

    Box(
      modifier = Modifier
        .onSizeChanged { pillSize = it }
        .graphicsLayer {
          val p = progress.value
          val (dx, dy, alphaVal) = evaluateXpCoinOffset(
            progress = p,
            cxPx = spreadPx,
            cyPx = ejectUpPx,
            dropDistPx = dropDistPx,
          )
          translationX = startX + (targetX - startX) * p + dx
          translationY = startY + dy
          rotationZ = 10f * (1f - p)
          scaleX = if (p > 0.72f) 0.72f else 1f
          scaleY = if (p > 0.72f) 1.35f else 1f
          alpha = alphaVal
        }
        .shadow(elevation = 6.dp, shape = stickerShape)
        .clip(stickerShape)
        .background(Brush.horizontalGradient(listOf(colors.commit, colors.legendaryHi)))
        .border(1.dp, colors.inkPrimary.copy(alpha = 0.75f), stickerShape)
        .padding(horizontal = 8.dp, vertical = 3.dp)
        .testTag("today_bodyweight_xp_flight_pill"),
    ) {
      Text(
        text = "+${currentAward.xpAmount} XP",
        style = typography.monoMicro,
        color = colors.inkInverse,
        maxLines = 1,
      )
    }
  }
}
