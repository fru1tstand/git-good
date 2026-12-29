package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

@Composable
internal fun AthleteXpStrip(
  summary: CharacterSummaryCardUi,
  onClick: () -> Unit,
  heldBaseline: XpBaselineSnapshot? = null,
  flashAlpha: Float = 0f,
  onCardPositioned: (Offset) -> Unit = {},
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  val seasonalLevel = heldBaseline?.seasonalLevel ?: summary.seasonalLevel
  val seasonalXp = heldBaseline?.seasonalXp ?: summary.seasonalXp
  val seasonalXpToNext = heldBaseline?.seasonalXpToNext ?: summary.seasonalXpToNext
  val lifetimeLevel = heldBaseline?.lifetimeLevel ?: summary.lifetimeLevel
  val lifetimeXp = heldBaseline?.lifetimeXp ?: summary.lifetimeXp
  val lifetimeXpToNext = heldBaseline?.lifetimeXpToNext ?: summary.lifetimeXpToNext

  val seasonPct = xpPercent(seasonalXp, seasonalXpToNext)
  val seasonFraction by animateFloatAsState(
    targetValue = xpFraction(seasonalXp, seasonalXpToNext),
    animationSpec = tween(durationMillis = 420),
    label = "athlete_season_xp_fill",
  )

  val lifetimePct = xpPercent(lifetimeXp, lifetimeXpToNext)
  val lifetimeFraction by animateFloatAsState(
    targetValue = xpFraction(lifetimeXp, lifetimeXpToNext),
    animationSpec = tween(durationMillis = 460),
    label = "athlete_lifetime_xp_fill",
  )
  val lifetimeProgressLabel = if (lifetimeXp == 0 && lifetimeLevel == 1) {
    "Lifetime progression"
  } else {
    "${lifetimePct}% to Lv.${lifetimeLevel + 1}"
  }

  ObsidianCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .defaultMinSize(minHeight = 48.dp)
      .onGloballyPositioned { coords -> onCardPositioned(coords.boundsInRoot().center) }
      .drawWithContent {
        drawContent()
        if (flashAlpha > 0f) {
          drawRect(Color.White.copy(alpha = flashAlpha.coerceIn(0f, 1f)))
        }
      }
      .testTag("today_character_header"),
    containerColor = colors.canvas.copy(alpha = 0.72f),
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      AthleteXpTrack(
        title = "Season: ${summary.seasonLabel}",
        titleStyle = typography.titleLg,
        titleColor = colors.inkPrimary,
        levelText = "Lv.$seasonalLevel",
        levelStyle = typography.monoTitleLg,
        levelColor = colors.xp,
        fillFraction = seasonFraction,
        barHeight = 9.dp,
        barBrush = Brush.horizontalGradient(listOf(colors.xp, colors.commitHi)),
        leftMeta = "${seasonPct}% to Lv.${seasonalLevel + 1}",
        rightMeta = "${formatXp(seasonalXp)} / ${formatXp(seasonalXpToNext)} XP",
        metaColor = colors.inkSecondary,
        barTestTag = "today_season_xp_bar",
      )
      AthleteXpTrack(
        title = "Lifetime",
        titleStyle = typography.titleMd.copy(fontWeight = FontWeight.Bold),
        titleColor = colors.inkSecondary,
        badgeText = summary.freeRestLabel.takeIf { it.isNotBlank() },
        levelText = "Lv.$lifetimeLevel",
        levelStyle = typography.monoTitleMd.copy(fontWeight = FontWeight.Bold),
        levelColor = colors.inkPrimary,
        fillFraction = lifetimeFraction,
        barHeight = 8.dp,
        barBrush = Brush.horizontalGradient(listOf(ReadinessStyle.RecoveringColor, colors.xp)),
        leftMeta = lifetimeProgressLabel,
        rightMeta = "${formatXp(lifetimeXp)} / ${formatXp(lifetimeXpToNext)} XP",
        metaColor = colors.inkMuted,
        barTestTag = "today_lifetime_xp_bar",
      )
    }
  }
}

@Composable
private fun AthleteXpTrack(
  title: String,
  titleStyle: TextStyle,
  titleColor: Color,
  levelText: String,
  levelStyle: TextStyle,
  levelColor: Color,
  fillFraction: Float,
  barHeight: Dp,
  barBrush: Brush,
  leftMeta: String,
  rightMeta: String,
  metaColor: Color,
  badgeText: String? = null,
  barTestTag: String? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val pillShape = RoundedCornerShape(GitGoodRadii.full)

  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      ) {
        Text(text = title, style = titleStyle, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (badgeText != null) {
          Surface(shape = pillShape, color = colors.elevated, border = BorderStroke(1.dp, colors.border)) {
            Text(
              text = badgeText,
              style = typography.monoMicro,
              color = colors.inkMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
            )
          }
        }
      }
      Text(text = levelText, style = levelStyle, color = levelColor, maxLines = 1)
    }

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(barHeight)
        .clip(pillShape)
        .background(colors.canvas)
        .border(1.dp, colors.border, pillShape)
        .let { if (barTestTag != null) it.testTag(barTestTag) else it },
    ) {
      Box(
        modifier = Modifier
          .fillMaxHeight()
          .fillMaxWidth(fillFraction)
          .clip(pillShape)
          .background(barBrush),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = leftMeta, style = typography.monoLabelSm, color = metaColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(text = rightMeta, style = typography.monoLabelSm, color = metaColor, maxLines = 1)
    }
  }
}

private fun xpFraction(xp: Int, xpToNext: Int): Float =
  if (xpToNext > 0) (xp.toFloat() / xpToNext.toFloat()).coerceIn(0.02f, 1f) else 0.02f

private fun xpPercent(xp: Int, xpToNext: Int): Int =
  if (xpToNext > 0) ((xp.toLong() * 100L) / xpToNext).toInt().coerceIn(0, 100) else 0

private fun formatXp(xp: Int): String = NumberFormat.getIntegerInstance(Locale.US).format(xp)
