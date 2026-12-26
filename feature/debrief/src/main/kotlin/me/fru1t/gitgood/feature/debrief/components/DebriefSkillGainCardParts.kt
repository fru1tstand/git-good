package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.TrainedMuscleBadgeUi

@Composable
internal fun SkillGainCardHeader(
  badge: TrainedMuscleBadgeUi,
  accentColor: Color,
  isLeveledVisual: Boolean,
  isFinal: Boolean,
  parsedXp: Int,
  animatedXpCount: Int,
  lvScale: () -> Float,
  lvRot: () -> Float,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
      modifier = Modifier.weight(1f),
    ) {
      Box(
        modifier = Modifier
          .size(26.dp)
          .clip(RoundedCornerShape(8.dp))
          .background(accentColor.copy(alpha = 0.16f))
          .border(1.dp, accentColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp)),
        contentAlignment = Alignment.Center,
      ) {
        MuscleIcon(muscle = badge.muscleId, tint = accentColor, size = 14.dp)
      }
      Column {
        Text(
          text = badge.muscleId.displayName,
          style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        val lifeText = badge.lifetimeLevel?.let { life ->
          val lifeBefore = badge.lifetimeLevelBefore ?: life
          when {
            life > lifeBefore && isLeveledVisual -> "Lifetime $lifeBefore → $life"
            isLeveledVisual || isFinal -> "Lifetime $life"
            else -> "Lifetime $lifeBefore"
          }
        } ?: (badge.scoreLabel ?: "Readiness ${badge.readinessPct.roundToInt()}%")
        Text(
          text = lifeText,
          style = typography.monoMicro,
          color = colors.inkMuted,
        )
      }
    }

    Column(horizontalAlignment = Alignment.End) {
      val displayBefore = if (badge.leveledUp && badge.seasonalLevelBefore == badge.seasonalLevel) {
        (badge.seasonalLevel - 1).coerceAtLeast(1)
      } else {
        badge.seasonalLevelBefore
      }
      val seasonalLeveled = badge.seasonalLevel > displayBefore
      val levelText = when {
        seasonalLeveled && isLeveledVisual -> "$displayBefore → ${badge.seasonalLevel}"
        isLeveledVisual || isFinal -> "Lv.${badge.seasonalLevel}"
        else -> "Lv.$displayBefore"
      }
      Text(
        text = levelText,
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.ExtraBold),
        color = if (isLeveledVisual) colors.legendaryHi else colors.inkPrimary,
        modifier = Modifier.graphicsLayer {
          scaleX = lvScale()
          scaleY = lvScale()
          rotationZ = lvRot()
        },
      )
      val xpDisplay = when {
        parsedXp > 0 && isFinal -> "+$parsedXp XP"
        parsedXp > 0 -> "+$animatedXpCount XP"
        else -> badge.xpGainLabel.orEmpty()
      }
      if (xpDisplay.isNotEmpty()) {
        Text(
          text = xpDisplay,
          style = typography.monoMicro.copy(fontWeight = FontWeight.Bold),
          color = accentColor,
        )
      }
    }
  }
}

@Composable
internal fun SkillGainProgressBar(
  accentColor: Color,
  isChargingMax: Boolean,
  isExploding: Boolean,
  isReplaced: Boolean,
  isFinal: Boolean,
  animatedBarWidth: Float,
  shardProgress: () -> Float,
  barSlideInX: () -> Float,
) {
  val colors = GitGoodTheme.colors

  Box(
    modifier = Modifier
      .fillMaxWidth()
      .height(8.dp),
  ) {
    if (isExploding) {
      SkillBarExplosionShards(progress = shardProgress())
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .fillMaxHeight()
        .clip(RoundedCornerShape(GitGoodRadii.full))
        .background(Color.White.copy(alpha = 0.10f))
        .graphicsLayer {
          if (isExploding) {
            val sp = shardProgress()
            scaleY = 1f + (1f - sp) * 0.9f
            translationX = sp * size.width * 1.15f
            alpha = (1f - sp).coerceIn(0f, 1f)
          } else if (isReplaced && !isFinal) {
            translationX = barSlideInX() * size.width
          }
        },
    ) {
      val fillBrush = when {
        isChargingMax || isExploding -> Brush.horizontalGradient(
          listOf(Color.White, Color(0xFFFDE047), colors.legendary),
        )
        isReplaced -> Brush.horizontalGradient(
          listOf(colors.legendary, colors.commitHi, colors.xp),
        )
        else -> Brush.horizontalGradient(listOf(accentColor, accentColor.copy(alpha = 0.85f)))
      }
      Box(
        modifier = Modifier
          .fillMaxHeight()
          .fillMaxWidth(animatedBarWidth.coerceIn(0.05f, 1f))
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(fillBrush),
      )
    }
  }
}

@Composable
internal fun SkillGainXpDropChip(
  parsedXp: Int,
  accentColor: Color,
  tx: () -> Float,
  ty: () -> Float,
  scale: () -> Float,
  rotation: () -> Float,
  alpha: () -> Float,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = Color(0xFF0F172A),
    border = BorderStroke(1.5.dp, accentColor),
    shadowElevation = 10.dp,
    modifier = modifier.graphicsLayer {
      translationX = tx()
      translationY = ty()
      scaleX = scale()
      scaleY = scale()
      rotationZ = rotation()
      this.alpha = alpha()
    },
  ) {
    Text(
      text = "+$parsedXp XP",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.ExtraBold),
      color = accentColor,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun SkillBarExplosionShards(progress: Float) {
  val density = LocalDensity.current
  val specs = remember {
    listOf(
      Triple(0.18f, -18f, -24f),
      Triple(0.38f, -6f, -32f),
      Triple(0.58f, 10f, -28f),
      Triple(0.80f, 22f, -20f),
      Triple(0.48f, 4f, 18f),
    )
  }
  BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(8.dp)) {
    val trackWidthPx = constraints.maxWidth.toFloat()
    specs.forEachIndexed { idx, (fracX, dxDp, dyDp) ->
      val color = if (idx % 2 == 0) Color.White else Color(0xFFFDE047)
      Box(
        modifier = Modifier
          .align(Alignment.CenterStart)
          .graphicsLayer {
            translationX = (trackWidthPx * fracX) + with(density) { (dxDp * progress).dp.toPx() }
            translationY = with(density) { (dyDp * progress).dp.toPx() }
            scaleX = (1.1f - progress * 0.9f).coerceAtLeast(0.1f)
            scaleY = (1.1f - progress * 0.9f).coerceAtLeast(0.1f)
            rotationZ = progress * 140f
            alpha = (1f - progress).coerceIn(0f, 1f)
          }
          .size(6.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(color),
      )
    }
  }
}
