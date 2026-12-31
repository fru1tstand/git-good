package me.fru1t.gitgood.feature.today.bodyweight

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.ObsidianLineChart
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun QuickBodyweightTrendCard(
  content: QuickBodyweightContent,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("bodyweight_trend_card"),
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("bodyweight_eff_summary"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Effective Bodyweight",
            style = typography.labelSm.copy(fontWeight = FontWeight.SemiBold),
            color = colors.inkPrimary,
          )
          Box(
            modifier = Modifier
              .clip(RoundedCornerShape(GitGoodRadii.xs))
              .background(colors.xpSoftFill)
              .border(1.dp, colors.xpSoftBorder, RoundedCornerShape(GitGoodRadii.xs))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = "3M",
              style = typography.monoMicro,
              color = colors.xpHi,
            )
          }
        }

        content.bwEffLabel?.let { label ->
          Text(
            text = label,
            style = typography.monoTitleMd,
            color = colors.inkPrimary,
          )
        }
      }

      Text(
        text = content.bwEffExplanation,
        style = typography.micro,
        color = colors.inkSecondary,
        modifier = Modifier.testTag("bodyweight_eff_explanation"),
      )

      val chartData = content.trendChartData
      if (chartData != null) {
        Box(
          modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(GitGoodRadii.sm))
            .background(colors.canvas)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        ) {
          ObsidianLineChart(
            data = chartData,
            primaryColor = colors.xp,
            chartHeight = 112.dp,
            modifier = Modifier
              .fillMaxWidth()
              .testTag("bodyweight_trend_chart"),
          )
        }

        if (content.hasSmoothedTrendLine) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .width(14.dp)
                  .height(2.5.dp)
                  .clip(RoundedCornerShape(GitGoodRadii.full))
                  .background(colors.xp),
              )
              Text(
                text = "7d Effective",
                style = typography.monoMicro,
                color = colors.inkMuted,
              )
            }
            Row(
              horizontalArrangement = Arrangement.spacedBy(5.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Box(
                modifier = Modifier
                  .size(7.dp)
                  .clip(CircleShape)
                  .background(colors.card)
                  .border(1.5.dp, colors.inkSecondary, CircleShape),
              )
              Text(
                text = "Logged",
                style = typography.monoMicro,
                color = colors.inkMuted,
              )
            }
          }
        }
      } else {
        Text(
          text = "No readings in the last 3 months — log today to start your trend.",
          style = typography.micro,
          color = colors.inkMuted,
          modifier = Modifier.testTag("bodyweight_trend_empty"),
        )
      }
    }
  }
}
