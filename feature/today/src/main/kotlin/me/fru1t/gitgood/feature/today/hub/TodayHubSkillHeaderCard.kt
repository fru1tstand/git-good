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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.model.NeglectState
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

@Composable
internal fun ExpandedSkillLevelHeaderCard(
  selection: HudSelection,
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
  val lifetimeLv = node?.lifetimeLevel ?: 1
  val seasonalXp = node?.seasonalXp ?: 0
  val seasonalXpToNext = (node?.seasonalXpToNext ?: 120).coerceAtLeast(1)
  val lifetimeXp = node?.lifetimeXp ?: 0
  val lifetimeXpToNext = (node?.lifetimeXpToNext ?: 150).coerceAtLeast(1)
  val targetSeasonFrac = (seasonalXp.toFloat() / seasonalXpToNext.toFloat()).coerceIn(0.04f, 1f)
  val targetLifeFrac = (lifetimeXp.toFloat() / lifetimeXpToNext.toFloat()).coerceIn(0.04f, 1f)

  val seasonBar = remember { Animatable(0f) }
  val lifetimeBar = remember { Animatable(0f) }

  LaunchedEffect(visible, selection) {
    if (!visible) {
      seasonBar.snapTo(0f)
      lifetimeBar.snapTo(0f)
      return@LaunchedEffect
    }
    seasonBar.snapTo(0f)
    lifetimeBar.snapTo(0f)
    launch { seasonBar.animateTo(targetSeasonFrac, tween(620, delayMillis = 60, easing = HUD_EASE)) }
    launch { lifetimeBar.animateTo(targetLifeFrac, tween(680, delayMillis = 60, easing = HUD_EASE)) }
  }

  val shape = RoundedCornerShape(GitGoodRadii.lg)
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 48.dp)
      .clip(shape)
      .background(
        Brush.linearGradient(
          listOf(
            colors.elevated.copy(alpha = 0.94f),
            colors.canvas.copy(alpha = 0.97f),
          ),
        ),
      )
      .border(1.dp, if (isNeglected) colors.borderStrong else style.stroke.copy(alpha = 0.65f), shape)
      .clickable(onClick = onClose)
      .padding(horizontal = 14.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      val identity: @Composable () -> Unit = {
        Row(
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier = Modifier
              .size(36.dp)
              .clip(RoundedCornerShape(GitGoodRadii.sm))
              .background(style.fill)
              .border(1.dp, style.stroke, RoundedCornerShape(GitGoodRadii.sm)),
            contentAlignment = Alignment.Center,
          ) {
            MuscleIcon(muscle = selection.iconMuscle(), tint = style.stroke, size = 20.dp)
          }
          Text(
            text = selection.displayLabel(node).uppercase(),
            style = typography.titleLg,
            color = colors.inkPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      val statusPill: @Composable () -> Unit = {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = style.fill,
          border = BorderStroke(1.dp, style.stroke.copy(alpha = 0.7f)),
        ) {
          Text(
            text = if (isNeglected) "NEGLECTED" else "${freshnessPct.roundToInt()}% · ${style.bandLabel.uppercase()}",
            style = typography.monoLabelSm,
            color = style.ink,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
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
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      SkillMiniXpTrack(
        label = seasonLabel,
        levelText = "Lv.$seasonalLv",
        xpMeta = "${formatHeaderXp(seasonalXp)} / ${formatHeaderXp(seasonalXpToNext)} XP",
        fillFraction = seasonBar.value,
        brush = Brush.horizontalGradient(listOf(colors.xp, colors.commitHi)),
        labelColor = colors.xp,
        modifier = Modifier.weight(1f),
      )
      SkillMiniXpTrack(
        label = "LIFETIME",
        levelText = "Lv.$lifetimeLv",
        xpMeta = "${formatHeaderXp(lifetimeXp)} / ${formatHeaderXp(lifetimeXpToNext)} XP",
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
  xpMeta: String,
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
      Text(text = label, style = typography.monoLabelSm, color = labelColor)
      Text(
        text = levelText,
        style = typography.monoBodyMd.copy(fontWeight = FontWeight.Bold),
        color = colors.inkPrimary,
      )
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(7.dp)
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
    Text(
      text = xpMeta,
      style = typography.monoLabelSm,
      color = colors.inkMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private fun formatHeaderXp(xp: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(xp)
