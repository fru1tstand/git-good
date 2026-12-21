package me.fru1t.gitgood.feature.debrief.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Compact Season & Lifetime XP progress bars rendered beneath the scrollable loot receipt. */
@Composable
internal fun LootXpProgressBars(
  totalXpDelta: Int,
  seasonTarget: Float,
  lifetimeTarget: Float,
) {
  val colors = GitGoodTheme.colors
  val seasonFill by animateFloatAsState(
    targetValue = seasonTarget.coerceIn(0.05f, 1f),
    animationSpec = tween(420),
    label = "loot_season_xp_bar",
  )
  val lifetimeFill by animateFloatAsState(
    targetValue = lifetimeTarget.coerceIn(0.05f, 1f),
    animationSpec = tween(480),
    label = "loot_lifetime_xp_bar",
  )

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .background(colors.canvas)
      .padding(10.dp)
      .testTag("debrief_loot_xp_bars"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    XpTrackProgressRow(
      label = "Season Athlete Track",
      xpLabel = formatLootXpSigned(totalXpDelta),
      fillFraction = seasonFill,
      barColor = colors.xp,
      accentInk = colors.xpHi,
    )
    XpTrackProgressRow(
      label = "Lifetime Athlete Track",
      xpLabel = formatLootXpSigned(totalXpDelta),
      fillFraction = lifetimeFill,
      barColor = colors.legendaryHi,
      accentInk = colors.legendaryHi,
    )
  }
}

@Composable
private fun XpTrackProgressRow(
  label: String,
  xpLabel: String,
  fillFraction: Float,
  barColor: Color,
  accentInk: Color,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
      Text(text = label, style = typography.monoMicro, color = colors.inkSecondary)
      Text(text = xpLabel, style = typography.monoMicro, color = accentInk)
    }
    Box(
      modifier = Modifier
        .fillMaxWidth()
        .height(6.dp)
        .clip(RoundedCornerShape(GitGoodRadii.full))
        .background(colors.elevated),
    ) {
      Box(
        modifier = Modifier
          .fillMaxHeight()
          .fillMaxWidth(fillFraction)
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(barColor),
      )
    }
  }
}
