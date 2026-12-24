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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.NumberFormat
import java.util.Locale
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle

@Composable
internal fun BodyweightCornerChip(
  card: BodyweightCardUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = colors.canvas,
    border = BorderStroke(1.dp, if (!card.todayCheckinLogged) colors.commitSoftBorder else colors.border),
    modifier = modifier.defaultMinSize(minHeight = 56.dp).testTag("today_bodyweight_card"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = if (compact) 10.dp else 12.dp, vertical = 9.dp),
      horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "BODYWEIGHT",
            style = typography.labelSm,
            color = colors.inkMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (!card.todayCheckinLogged) {
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.full),
              color = colors.commitSoftFill,
              border = BorderStroke(1.dp, colors.commitSoftBorder),
              modifier = Modifier.testTag("today_bodyweight_xp_badge"),
            ) {
              Text(
                text = "+20 XP",
                style = if (compact) typography.monoMicro else typography.monoLabelSm,
                color = colors.commitHi,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
        }
        Text(
          text = card.formattedBwEff ?: "Not logged",
          style = typography.monoTitleMd.copy(fontWeight = FontWeight.Bold),
          color = colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("today_bodyweight_value"),
        )
        card.sourceLabel?.let { source ->
          Text(
            text = source,
            style = typography.labelSm,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("today_bodyweight_source"),
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.interactive,
        border = BorderStroke(1.dp, colors.borderStrong),
        modifier = Modifier.size(if (compact) 32.dp else 36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          GitGoodIcon(
            icon = GitGoodIconType.ADD,
            contentDescription = "Log bodyweight",
            tint = colors.commitHi,
            size = 18.dp,
          )
        }
      }
    }
  }
}

@Composable
internal fun AthleteXpStrip(
  summary: CharacterSummaryCardUi,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  val seasonPct = xpPercent(summary.seasonalXp, summary.seasonalXpToNext)
  val seasonFraction by animateFloatAsState(
    targetValue = xpFraction(summary.seasonalXp, summary.seasonalXpToNext),
    animationSpec = tween(durationMillis = 420),
    label = "athlete_season_xp_fill",
  )

  val lifetimePct = xpPercent(summary.lifetimeXp, summary.lifetimeXpToNext)
  val lifetimeFraction by animateFloatAsState(
    targetValue = xpFraction(summary.lifetimeXp, summary.lifetimeXpToNext),
    animationSpec = tween(durationMillis = 460),
    label = "athlete_lifetime_xp_fill",
  )
  val lifetimeProgressLabel = if (summary.lifetimeXp == 0 && summary.lifetimeLevel == 1) {
    "Lifetime progression"
  } else {
    "${lifetimePct}% to Lv.${summary.lifetimeLevel + 1}"
  }

  ObsidianCard(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("today_character_header"),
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
        levelText = "Lv.${summary.seasonalLevel}",
        levelStyle = typography.monoTitleLg,
        levelColor = colors.xp,
        fillFraction = seasonFraction,
        barHeight = 9.dp,
        barBrush = Brush.horizontalGradient(listOf(colors.xp, colors.commitHi)),
        leftMeta = "${seasonPct}% to Lv.${summary.seasonalLevel + 1}",
        rightMeta = "${formatXp(summary.seasonalXp)} / ${formatXp(summary.seasonalXpToNext)} XP",
        metaColor = colors.inkSecondary,
      )
      AthleteXpTrack(
        title = "Lifetime",
        titleStyle = typography.titleMd.copy(fontWeight = FontWeight.Bold),
        titleColor = colors.inkSecondary,
        badgeText = summary.freeRestLabel.takeIf { it.isNotBlank() },
        levelText = "Lv.${summary.lifetimeLevel}",
        levelStyle = typography.monoTitleMd.copy(fontWeight = FontWeight.Bold),
        levelColor = colors.inkPrimary,
        fillFraction = lifetimeFraction,
        barHeight = 8.dp,
        barBrush = Brush.horizontalGradient(listOf(ReadinessStyle.RecoveringColor, colors.xp)),
        leftMeta = lifetimeProgressLabel,
        rightMeta = "${formatXp(summary.lifetimeXp)} / ${formatXp(summary.lifetimeXpToNext)} XP",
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
