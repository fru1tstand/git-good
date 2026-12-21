package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.debrief.LootItemCategory
import me.fru1t.gitgood.core.contracts.debrief.LootLineItem
import me.fru1t.gitgood.core.ui.theme.GitGoodColors
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

internal data class CoinWaveState(
  val id: Int,
  val color: Color,
  val spawnYFrac: Float,
)

@Composable
internal fun SlammingLootRewardCard(
  item: LootLineItem,
  instant: Boolean,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val accent = roomItemAccent(item.category, colors)

  val slamScale = remember { Animatable(if (instant) 1f else 1.44f) }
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

  val musclePrefix = item.muscleId?.let { "${DebriefUiMapper.muscleLabel(it)} · " }.orEmpty()
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer {
        scaleX = slamScale.value
        scaleY = slamScale.value
        translationY = slamTy.value
        alpha = slamAlpha.value
      }
      .clip(RoundedCornerShape(GitGoodRadii.md))
      .background(Color(0x990B0E14))
      .border(1.dp, accent.copy(alpha = 0.65f), RoundedCornerShape(GitGoodRadii.md))
      .padding(horizontal = 12.dp, vertical = 10.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      modifier = Modifier.weight(1f),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = roomItemGlyph(item.category),
        style = typography.labelSm,
        color = accent,
      )
      Text(
        text = "$musclePrefix${item.label}",
        style = typography.bodyMd,
        color = colors.inkPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Text(
      text = formatLootXpSigned(if (instant) item.xpAmount else animatedXp),
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.ExtraBold),
      color = accent,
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

@Composable
internal fun CoinFountainWaveLayer(
  wave: CoinWaveState,
  roomWidthPx: Float,
  roomHeightPx: Float,
) {
  val density = LocalDensity.current
  val progress = remember(wave.id) { Animatable(0f) }
  LaunchedEffect(wave.id) {
    progress.animateTo(1f, tween(680, easing = CubicBezierEasing(0.32f, 0.02f, 0.76f, 0.98f)))
  }

  val p = progress.value
  val startX = roomWidthPx * 0.5f
  val startY = roomHeightPx * wave.spawnYFrac
  val targetY = roomHeightPx * 0.86f
  val dropDist = (targetY - startY).coerceAtLeast(160f)

  val offsets = remember {
    listOf(
      -92f to -36f,
      22f to -50f,
      -34f to -24f,
      84f to -40f,
      -64f to -46f,
      52f to -20f,
      -8f to -56f,
    )
  }

  offsets.forEachIndexed { idx, (cxDp, cyDp) ->
    val cx = with(density) { cxDp.dp.toPx() }
    val cy = with(density) { cyDp.dp.toPx() }
    val localX = when {
      p < 0.40f -> cx * (p / 0.40f)
      else -> cx * (1f - (p - 0.40f) / 0.60f)
    }
    val localY = when {
      p < 0.16f -> cy * (p / 0.16f)
      else -> {
        val t = (p - 0.16f) / 0.84f
        cy * (1f - t) + dropDist * (t * t)
      }
    }
    val alpha = when {
      p < 0.12f -> p / 0.12f
      p > 0.90f -> ((1f - p) / 0.10f).coerceAtLeast(0f)
      else -> 1f
    }
    Box(
      modifier = Modifier
        .graphicsLayer {
          translationX = startX + localX
          translationY = startY + localY
          scaleX = if (p > 0.72f) 0.72f else 1f
          scaleY = if (p > 0.72f) 1.35f else 1f
          this.alpha = alpha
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

internal fun roomItemAccent(
  category: LootItemCategory,
  colors: GitGoodColors,
): Color = when (category) {
  LootItemCategory.CRIT_PR,
  LootItemCategory.CRIT_CAPACITY_HIGH,
  LootItemCategory.ACHIEVEMENT,
  -> colors.legendaryHi
  LootItemCategory.EXERCISE_BONUS,
  LootItemCategory.TEMPLATE_COMPLETION,
  LootItemCategory.CYCLE_COMPLETION,
  -> colors.commitHi
  LootItemCategory.MULTIPLIER,
  LootItemCategory.STREAK,
  LootItemCategory.CONSISTENCY,
  -> colors.failure
  else -> colors.xpHi
}

internal fun roomItemGlyph(category: LootItemCategory): String = when (category) {
  LootItemCategory.CRIT_PR -> "🏆"
  LootItemCategory.CRIT_CAPACITY_HIGH -> "🔥"
  LootItemCategory.ACHIEVEMENT -> "★"
  LootItemCategory.EXERCISE_BONUS,
  LootItemCategory.TEMPLATE_COMPLETION,
  LootItemCategory.CYCLE_COMPLETION,
  -> "✓"
  LootItemCategory.MULTIPLIER,
  LootItemCategory.STREAK,
  LootItemCategory.CONSISTENCY,
  -> "✦"
  else -> "⚡"
}
