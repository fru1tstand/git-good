package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.shortLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

@Composable
internal fun ExpandedSkillLevelHeaderCard(
  group: MajorMuscleGroup,
  node: MuscleNodeUi?,
  seasonLabel: String,
  isLeftSide: Boolean,
  visible: Boolean,
  onClose: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val freshnessPct = node?.freshnessPct ?: 100f
  val isNeglected = node?.neglectState == NeglectState.NEGLECTED
  val style = ReadinessStyle.from(readinessPct = freshnessPct, isNeglected = isNeglected)
  val seasonalLv = node?.seasonalLevel ?: 1
  val lifetimeLv = (seasonalLv * 5 + 4).coerceAtLeast(seasonalLv)
  val targetSeasonFrac = ((node?.nonagonScore ?: 0.65f) / 1.8f).coerceIn(0.12f, 0.96f)
  val targetLifeFrac = (0.35f + (seasonalLv % 10) * 0.06f).coerceIn(0.16f, 0.94f)

  val seasonBar = remember { Animatable(0f) }
  val lifetimeBar = remember { Animatable(0f) }

  LaunchedEffect(visible, group) {
    if (!visible) {
      seasonBar.snapTo(0f)
      lifetimeBar.snapTo(0f)
      return@LaunchedEffect
    }
    seasonBar.snapTo(0f)
    lifetimeBar.snapTo(0f)
    delay(60L)
    launch { seasonBar.animateTo(targetSeasonFrac, tween(620, easing = HUD_EASE)) }
    launch { lifetimeBar.animateTo(targetLifeFrac, tween(680, easing = HUD_EASE)) }
  }

  val shape = RoundedCornerShape(GitGoodRadii.lg)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(shape)
      .background(Brush.linearGradient(listOf(Color(0xF0131B2A), Color(0xF70B0F18))))
      .border(1.dp, if (isNeglected) colors.borderStrong else style.stroke.copy(alpha = 0.65f), shape)
      .clickable(onClick = onClose)
      .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val identity: @Composable () -> Unit = {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(28.dp)
              .clip(RoundedCornerShape(GitGoodRadii.sm))
              .background(style.fill)
              .border(1.dp, style.stroke, RoundedCornerShape(GitGoodRadii.sm)),
            contentAlignment = Alignment.Center,
          ) {
            MuscleIcon(muscle = group, tint = style.stroke, size = 16.dp)
          }
          Text(
            text = (node?.label ?: group.shortLabel).uppercase(),
            style = typography.titleMd,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      val statusPill: @Composable () -> Unit = {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = style.fill,
          border = BorderStroke(1.dp, style.stroke.copy(alpha = 0.7f)),
        ) {
          Text(
            text = if (isNeglected) "NEGLECTED" else "${freshnessPct.toInt()}% · ${style.bandLabel.uppercase()}",
            style = typography.monoMicro,
            color = style.ink,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          )
        }
      }

      if (isLeftSide) {
        statusPill()
        identity()
      } else {
        identity()
        statusPill()
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      SkillMiniXpTrack(
        label = seasonLabel,
        levelText = "Lv.$seasonalLv",
        fillFraction = seasonBar.value,
        brush = Brush.horizontalGradient(listOf(colors.xp, colors.commitHi)),
        labelColor = colors.xp,
        modifier = Modifier.weight(1f),
      )
      SkillMiniXpTrack(
        label = "LIFETIME",
        levelText = "Lv.$lifetimeLv",
        fillFraction = lifetimeBar.value,
        brush = Brush.horizontalGradient(listOf(style.stroke, style.stroke.copy(alpha = 0.7f))),
        labelColor = colors.inkSecondary,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

@Composable
private fun SkillMiniXpTrack(
  label: String,
  levelText: String,
  fillFraction: Float,
  brush: Brush,
  labelColor: Color,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = label, style = typography.monoMicro, color = labelColor)
      Text(text = levelText, style = typography.monoLabelSm, color = colors.inkPrimary)
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(RoundedCornerShape(GitGoodRadii.full))
        .background(colors.canvas),
    ) {
      Box(
        modifier = Modifier
          .fillMaxHeight()
          .fillMaxWidth(fillFraction.coerceIn(0f, 1f))
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(brush),
      )
    }
  }
}
