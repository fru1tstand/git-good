package me.fru1t.gitgood.feature.today.hub

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun BodyweightCornerChip(
  card: BodyweightCardUi,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = colors.canvas,
    border = BorderStroke(1.dp, if (!card.todayCheckinLogged) colors.commitSoftBorder else colors.border),
    modifier = modifier.testTag("today_bodyweight_card"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "BODYWEIGHT", style = typography.monoMicro, color = colors.inkMuted)
          if (!card.todayCheckinLogged) {
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.full),
              color = colors.commitSoftFill,
              border = BorderStroke(1.dp, colors.commitSoftBorder),
              modifier = Modifier.testTag("today_bodyweight_xp_badge"),
            ) {
              Text(
                text = "+20 XP",
                style = typography.monoMicro,
                color = colors.commitHi,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
          }
        }
        Text(
          text = card.formattedBwEff ?: "Not logged",
          style = typography.monoLabelSm,
          color = colors.inkPrimary,
          modifier = Modifier.testTag("today_bodyweight_value"),
        )
        card.sourceLabel?.let { source ->
          Text(
            text = source,
            style = typography.monoMicro,
            color = colors.inkSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("today_bodyweight_source"),
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.xs),
        color = colors.interactive,
        modifier = Modifier.size(22.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(text = "+", style = typography.monoLabelSm, color = colors.commitHi)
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
  val targetFraction = if (summary.seasonalXpToNext > 0) {
    (summary.seasonalXp.toFloat() / summary.seasonalXpToNext.toFloat()).coerceIn(0.02f, 1f)
  } else {
    0.02f
  }
  val animatedFraction by animateFloatAsState(
    targetValue = targetFraction,
    animationSpec = tween(durationMillis = 420),
    label = "athlete_xp_fill",
  )

  ObsidianCard(
    onClick = onClick,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_character_header"),
    containerColor = colors.canvas.copy(alpha = 0.7f),
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "Season: ${summary.seasonLabel}", style = typography.labelSm, color = colors.inkPrimary)
        Text(text = "Lv.${summary.seasonalLevel}", style = typography.monoTitleMd, color = colors.xp)
      }

      Box(
        modifier = Modifier
          .fillMaxWidth()
          .height(7.dp)
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(colors.completed),
      ) {
        Box(
          modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(animatedFraction)
            .clip(RoundedCornerShape(GitGoodRadii.full))
            .background(Brush.horizontalGradient(listOf(colors.xp, colors.commitHi))),
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Text(
          text = "Lifetime Lv.${summary.lifetimeLevel} · ${summary.freeRestLabel}",
          style = typography.monoMicro,
          color = colors.inkSecondary,
        )
        Text(
          text = "${summary.seasonalXp} / ${summary.seasonalXpToNext} XP",
          style = typography.monoMicro,
          color = colors.inkSecondary,
        )
      }
    }
  }
}
