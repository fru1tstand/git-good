package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.core.ui.theme.ReadinessStyle
import me.fru1t.gitgood.feature.debrief.contract.TrackXpProgressUi

/**
 * Compact Season & Lifetime XP progress bars rendered beneath the scrollable loot receipt.
 * Season uses bold colored emphasis (`8.dp` glowing delta bar); Lifetime stays visually subordinate
 * (`6.dp` bar), with zero repeated `+XP` readout on either track.
 */
@Composable
internal fun LootXpProgressBars(
  seasonTarget: Float,
  lifetimeTarget: Float,
  seasonBefore: Float = seasonTarget,
  lifetimeBefore: Float = (lifetimeTarget - 0.06f).coerceIn(0.05f, 0.95f),
  seasonLabel: String = "Season",
  seasonTrackProgress: TrackXpProgressUi? = null,
  lifetimeTrackProgress: TrackXpProgressUi? = null,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  val seasonFill by animateFloatAsState(
    targetValue = seasonTarget.coerceIn(0f, 1f),
    animationSpec = tween(420),
    label = "loot_season_xp_bar",
  )
  val lifetimeFill by animateFloatAsState(
    targetValue = lifetimeTarget.coerceIn(0f, 1f),
    animationSpec = tween(480),
    label = "loot_lifetime_xp_bar",
  )

  val seasonLeveledUp = seasonTrackProgress?.leveledUp == true
  val seasonLevelText = when {
    seasonTrackProgress == null -> null
    seasonLeveledUp -> "Lv.${seasonTrackProgress.levelBefore} → ${seasonTrackProgress.levelAfter}"
    else -> "Lv.${seasonTrackProgress.levelAfter}"
  }

  val lifetimeLeveledUp = lifetimeTrackProgress?.leveledUp == true
  val lifetimeLevelText = when {
    lifetimeTrackProgress == null -> null
    lifetimeLeveledUp -> "Lv.${lifetimeTrackProgress.levelBefore} → ${lifetimeTrackProgress.levelAfter}"
    else -> "Lv.${lifetimeTrackProgress.levelAfter}"
  }

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .background(colors.canvas)
      .padding(10.dp)
      .testTag("debrief_loot_xp_bars"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    // Primary bold Season track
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
        if (seasonLevelText != null) {
          Text(
            text = seasonLevelText,
            style = typography.monoLabelSm.copy(fontWeight = FontWeight.ExtraBold),
            color = if (seasonLeveledUp) colors.legendaryHi else colors.xpHi,
          )
        }
      }

      GlowingDeltaXpBar(
        beforeFraction = seasonBefore,
        afterFraction = seasonFill,
        leveledUp = seasonLeveledUp,
        baseColor = colors.xp,
        addedColors = if (seasonLeveledUp) {
          listOf(colors.legendaryHi, colors.commitHi, colors.xpHi)
        } else {
          listOf(colors.commitHi, colors.legendaryHi)
        },
        glowColor = if (seasonLeveledUp) colors.legendaryHi else colors.commitHi,
        trackColor = colors.elevated,
        trackBorderColor = colors.border.copy(alpha = 0.55f),
        heightDp = 8,
      )

      if (seasonTrackProgress != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "${seasonTrackProgress.xpIntoAfter} / ${seasonTrackProgress.xpToNextAfter} XP",
            style = typography.monoMicro,
            color = colors.inkMuted,
          )
          if (seasonLeveledUp) {
            Text(
              text = "Level Up!",
              style = typography.monoMicro,
              color = colors.legendaryHi,
            )
          }
        }
      }
    }

    // Subordinate muted Lifetime track
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Lifetime",
          style = typography.labelSm.copy(fontWeight = FontWeight.Medium),
          color = colors.inkMuted,
        )
        if (lifetimeLevelText != null) {
          Text(
            text = lifetimeLevelText,
            style = typography.monoMicro.copy(fontWeight = FontWeight.Medium),
            color = if (lifetimeLeveledUp) colors.legendary else colors.inkSecondary,
          )
        }
      }

      GlowingDeltaXpBar(
        beforeFraction = lifetimeBefore,
        afterFraction = lifetimeFill,
        leveledUp = lifetimeLeveledUp,
        baseColor = ReadinessStyle.RecoveringColor,
        baseColors = listOf(ReadinessStyle.RecoveringColor, colors.xp),
        addedColors = listOf(colors.legendary, colors.legendaryHi),
        glowColor = colors.legendaryHi,
        trackColor = colors.elevated,
        heightDp = 6,
      )

      if (lifetimeTrackProgress != null) {
        Text(
          text = "${lifetimeTrackProgress.xpIntoAfter} / ${lifetimeTrackProgress.xpToNextAfter} XP",
          style = typography.monoMicro,
          color = colors.inkMuted,
        )
      }
    }
  }
}
