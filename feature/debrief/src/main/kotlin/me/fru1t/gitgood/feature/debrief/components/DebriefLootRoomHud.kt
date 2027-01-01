package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

/** Animation stage for the Loot Room's bottom Season XP bar level-up sequence. */
internal enum class RoomLevelUpStage {
  NORMAL,
  CHARGING_MAX,
  EXPLODING,
  REPLACED,
}

private val HUD_ROOM_EASE = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Borderless impact-driven Season & Lifetime XP HUD bars with glowing added-XP delta. */
@Composable
internal fun RoomBottomXpHud(
  seasonLabel: String,
  seasonFraction: Float,
  lifetimeFraction: Float,
  seasonBeforeFraction: Float,
  lifetimeBeforeFraction: Float,
  hudFlashing: Boolean,
  lvUpStage: RoomLevelUpStage,
  seasonLevelLabel: String?,
  lifetimeLevelLabel: String?,
  skipAnimations: Boolean = false,
  onSeasonBarPositioned: (Rect) -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val animSeason by animateFloatAsState(
    targetValue = seasonFraction.coerceIn(0f, 1f),
    animationSpec = tween(if (skipAnimations) 1 else 360, easing = HUD_ROOM_EASE),
    label = "room_season_bar",
  )
  val animLife by animateFloatAsState(
    targetValue = lifetimeFraction.coerceIn(0f, 1f),
    animationSpec = tween(if (skipAnimations) 1 else 420, easing = HUD_ROOM_EASE),
    label = "room_lifetime_bar",
  )

  val lvPopScale = remember { Animatable(1f) }
  val lvPopRot = remember { Animatable(0f) }
  val barSlideIn = remember { Animatable(-1.08f) }
  val barExplodeProgress = remember { Animatable(0f) }
  val shardProgress = remember { Animatable(0f) }
  var replacedBarReady by remember { mutableStateOf(false) }

  LaunchedEffect(lvUpStage, skipAnimations) {
    if (skipAnimations) {
      lvPopScale.snapTo(1f)
      lvPopRot.snapTo(0f)
      barSlideIn.snapTo(0f)
      replacedBarReady = true
      barExplodeProgress.snapTo(0f)
      shardProgress.snapTo(0f)
      return@LaunchedEffect
    }
    when (lvUpStage) {
      RoomLevelUpStage.EXPLODING -> {
        replacedBarReady = false
        barSlideIn.snapTo(-1.08f)
        launch {
          lvPopScale.snapTo(1f)
          lvPopScale.animateTo(1.9f, tween(140, easing = HUD_ROOM_EASE))
          lvPopScale.animateTo(1.12f, tween(420, easing = HUD_ROOM_EASE))
        }
        launch {
          lvPopRot.snapTo(0f)
          lvPopRot.animateTo(-7f, tween(90))
          lvPopRot.animateTo(7f, tween(90))
          lvPopRot.animateTo(-4f, tween(90))
          lvPopRot.animateTo(0f, tween(140))
        }
        launch {
          barExplodeProgress.snapTo(0f)
          barExplodeProgress.animateTo(1f, tween(620, easing = BAR_EXPLODE_EASE))
        }
        launch {
          shardProgress.snapTo(0f)
          shardProgress.animateTo(1f, tween(620, easing = LinearEasing))
        }
      }
      RoomLevelUpStage.REPLACED -> {
        barSlideIn.snapTo(-1.08f)
        replacedBarReady = true
        barSlideIn.animateTo(0f, tween(420, easing = HUD_ROOM_EASE))
      }
      else -> {
        replacedBarReady = false
        barExplodeProgress.snapTo(0f)
        shardProgress.snapTo(0f)
      }
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = seasonLabel,
          style = typography.labelSm.copy(fontWeight = FontWeight.ExtraBold),
          color = colors.xpHi,
        )
        if (!seasonLevelLabel.isNullOrBlank()) {
          Text(
            text = seasonLevelLabel,
            style = typography.monoLabelSm.copy(fontWeight = FontWeight.ExtraBold),
            color = if (lvUpStage == RoomLevelUpStage.EXPLODING || lvUpStage == RoomLevelUpStage.REPLACED) {
              colors.legendaryHi
            } else {
              colors.xpHi
            },
            modifier = Modifier.graphicsLayer {
              scaleX = lvPopScale.value
              scaleY = lvPopScale.value
              rotationZ = lvPopRot.value
            },
          )
        }
      }

      // Unclipped container so the 8 explosion shards burst freely above & below the track.
      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(8.dp)
          .onGloballyPositioned { coords -> onSeasonBarPositioned(coords.boundsInRoot()) }
          .testTag("debrief_loot_room_season_bar"),
      ) {
        if (lvUpStage == RoomLevelUpStage.EXPLODING) {
          SeasonBarExplosionShards(rawProgress = shardProgress.value)
        }
        val explode = if (lvUpStage == RoomLevelUpStage.EXPLODING) evaluateBarExplodeOut(barExplodeProgress.value) else null
        val haloAlpha = when (lvUpStage) {
          RoomLevelUpStage.CHARGING_MAX -> 0.55f
          RoomLevelUpStage.EXPLODING -> (explode?.glowStrength ?: 0f) * 0.85f
          else -> 0f
        }
        val isBurstStage = lvUpStage == RoomLevelUpStage.CHARGING_MAX || lvUpStage == RoomLevelUpStage.EXPLODING
        val barBefore = if (lvUpStage == RoomLevelUpStage.NORMAL) seasonBeforeFraction else 0f
        val barAfter = when {
          isBurstStage -> 1f
          lvUpStage == RoomLevelUpStage.REPLACED -> seasonFraction.coerceIn(0f, 1f)
          else -> animSeason
        }
        val barAddedColors = when {
          isBurstStage -> listOf(Color.White, Color(0xFFFDE047), colors.legendary)
          lvUpStage == RoomLevelUpStage.REPLACED -> listOf(colors.legendaryHi, colors.commitHi, colors.xpHi)
          else -> listOf(colors.commitHi, colors.legendaryHi)
        }
        val barGlowColor = when {
          isBurstStage -> Color(0xFFFEF08A)
          lvUpStage == RoomLevelUpStage.REPLACED -> colors.legendaryHi
          else -> colors.commitHi
        }
        val barTrackColor = when {
          isBurstStage || hudFlashing -> Color.White.copy(alpha = 0.24f)
          else -> Color.White.copy(alpha = 0.10f)
        }

        Box(
          modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .drawBehind {
              if (haloAlpha > 0.02f) {
                val padY = 10.dp.toPx()
                val padX = 6.dp.toPx()
                val offsetX = (explode?.translationXFraction ?: 0f) * size.width
                drawRoundRect(
                  brush = Brush.verticalGradient(
                    colors = listOf(
                      Color.Transparent, Color(0xFFFEF08A).copy(alpha = haloAlpha),
                      Color.White.copy(alpha = haloAlpha * 0.72f),
                      Color(0xFFFEF08A).copy(alpha = haloAlpha), Color.Transparent,
                    ),
                    startY = -padY,
                    endY = size.height + padY,
                  ),
                  topLeft = Offset(offsetX - padX, -padY),
                  size = Size(size.width + padX * 2f, size.height + padY * 2f),
                  cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx()),
                )
              }
            }
            .graphicsLayer {
              if (explode != null) {
                scaleY = explode.scaleY
                translationX = explode.translationXFraction * size.width
                alpha = explode.alpha
              } else if (lvUpStage == RoomLevelUpStage.REPLACED) {
                translationX = (if (skipAnimations) 0f else if (replacedBarReady) barSlideIn.value else -1.08f) * size.width
              }
            },
        ) {
          GlowingDeltaXpBar(
            beforeFraction = barBefore,
            afterFraction = barAfter,
            leveledUp = lvUpStage != RoomLevelUpStage.NORMAL,
            baseColor = colors.xp,
            addedColors = barAddedColors,
            glowColor = barGlowColor,
            trackColor = barTrackColor,
            heightDp = 8,
          )

          if (explode != null && explode.glowStrength > 0.05f) {
            val g = explode.glowStrength
            Box(
              modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .clip(RoundedCornerShape(GitGoodRadii.full))
                .background(
                  Brush.horizontalGradient(
                    listOf(Color.White.copy(alpha = 0.88f * g), Color(0xFFFEF08A).copy(alpha = 0.65f * g), Color.Transparent),
                  ),
                ),
            )
          }
        }
      }
    }

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
      Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(text = "Lifetime", style = typography.monoMicro.copy(fontWeight = FontWeight.Medium), color = colors.inkMuted)
        if (!lifetimeLevelLabel.isNullOrBlank()) {
          Text(text = lifetimeLevelLabel, style = typography.monoMicro, color = colors.inkSecondary)
        }
      }
      GlowingDeltaXpBar(
        beforeFraction = lifetimeBeforeFraction,
        afterFraction = animLife,
        leveledUp = false,
        baseColor = ReadinessStyle.RecoveringColor,
        baseColors = listOf(ReadinessStyle.RecoveringColor, colors.xp),
        addedColors = listOf(colors.legendary, colors.legendaryHi),
        glowColor = colors.legendaryHi,
        trackColor = Color.White.copy(alpha = 0.10f),
        heightDp = 6,
      )
    }
  }
}
