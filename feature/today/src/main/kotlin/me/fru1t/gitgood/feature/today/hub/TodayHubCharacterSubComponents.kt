package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.components.NonagonRadar
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal val HUD_EASE = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val HUD_DURATION_MS = 520

@Composable
internal fun MuscleBalanceExpandableStrip(
  balancePercent: Int,
  scores: Map<MajorMuscleGroup, Float>,
  readinessByMuscle: Map<MajorMuscleGroup, Float>,
  neglectedMuscles: Set<MajorMuscleGroup>,
  expanded: Boolean,
  dimmedForSkill: Boolean,
  onToggle: () -> Unit,
  onAxisClick: (MajorMuscleGroup) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val cardAlpha by animateFloatAsState(
    targetValue = if (dimmedForSkill) 0.78f else 1f,
    animationSpec = tween(HUD_DURATION_MS, easing = HUD_EASE),
    label = "nonagon_card_alpha",
  )
  val miniScale by animateFloatAsState(
    targetValue = if (expanded) 0f else 1f,
    animationSpec = tween(360, easing = HUD_EASE),
    label = "nonagon_mini_scale",
  )

  val shape = RoundedCornerShape(GitGoodRadii.lg)
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .graphicsLayer { alpha = cardAlpha }
      .clip(shape)
      .background(
        Brush.linearGradient(
          colors = listOf(
            colors.elevated.copy(alpha = 0.94f),
            colors.canvas.copy(alpha = 0.97f),
          ),
        ),
      )
      .border(
        width = 1.dp,
        color = when {
          expanded -> colors.xp.copy(alpha = 0.75f)
          dimmedForSkill -> colors.border.copy(alpha = 0.65f)
          else -> colors.xp.copy(alpha = 0.38f)
        },
        shape = shape,
      ),
  ) {
    HudCornerReticles(
      color = colors.xp.copy(alpha = 0.55f),
      modifier = Modifier.matchParentSize(),
    )

    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(
          horizontal = 14.dp,
          vertical = if (expanded) 12.dp else if (dimmedForSkill) 8.dp else 10.dp,
        ),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .defaultMinSize(minHeight = 52.dp)
          .clickable(onClick = onToggle)
          .testTag("today_muscle_balance_card"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
          modifier = Modifier.weight(1f),
        ) {
          if (miniScale > 0.02f) {
            Box(
              modifier = Modifier.graphicsLayer {
                scaleX = miniScale
                scaleY = miniScale
                alpha = miniScale
              },
            ) {
              NonagonRadar(
                scores = scores,
                mini = true,
                size = 40.dp,
                tagPrefix = "today_nonagon_mini",
              )
            }
          }
          Text(
            text = "MUSCLE BALANCE",
            style = typography.titleMd.copy(
              fontWeight = FontWeight.Bold,
              letterSpacing = 0.5.sp,
            ),
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Column(horizontalAlignment = Alignment.End) {
          Text(
            text = if (balancePercent > 0) "$balancePercent%" else "—",
            style = typography.monoTitleLg,
            color = colors.xp,
          )
          Text(text = "BALANCE", style = typography.monoLabelSm, color = colors.inkMuted)
        }
      }

      AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(tween(HUD_DURATION_MS, easing = HUD_EASE)) +
          fadeIn(tween(340, easing = HUD_EASE)) +
          scaleIn(tween(HUD_DURATION_MS, easing = HUD_EASE), initialScale = 0.84f),
        exit = shrinkVertically(tween(420, easing = HUD_EASE)) +
          fadeOut(tween(240)) +
          scaleOut(tween(420, easing = HUD_EASE), targetScale = 0.84f),
      ) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("today_nonagon_expanded"),
          contentAlignment = Alignment.Center,
        ) {
          NonagonRadar(
            scores = scores,
            readinessByMuscle = readinessByMuscle,
            neglectedMuscles = neglectedMuscles,
            mini = false,
            size = 236.dp,
            onAxisClick = onAxisClick,
            tagPrefix = "today_nonagon_full",
          )
        }
      }
    }
  }
}

@Composable
internal fun HudCornerReticles(
  color: Color,
  modifier: Modifier = Modifier,
) {
  Canvas(modifier = modifier) {
    val len = 8.dp.toPx()
    val inset = 10.dp.toPx()
    val stroke = 1.2.dp.toPx()
    val w = size.width
    val h = size.height
    drawLine(color, Offset(inset, inset), Offset(inset + len, inset), stroke)
    drawLine(color, Offset(inset, inset), Offset(inset, inset + len), stroke)
    drawLine(color, Offset(w - inset - len, inset), Offset(w - inset, inset), stroke)
    drawLine(color, Offset(w - inset, inset), Offset(w - inset, inset + len), stroke)
    drawLine(color, Offset(inset, h - inset), Offset(inset + len, h - inset), stroke)
    drawLine(color, Offset(inset, h - inset - len), Offset(inset, h - inset), stroke)
    drawLine(color, Offset(w - inset - len, h - inset), Offset(w - inset, h - inset), stroke)
    drawLine(color, Offset(w - inset, h - inset - len), Offset(w - inset, h - inset), stroke)
  }
}
