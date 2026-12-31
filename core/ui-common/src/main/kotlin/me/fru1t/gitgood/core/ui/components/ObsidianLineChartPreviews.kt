package me.fru1t.gitgood.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private const val PREVIEW_BG = 0xFF0B0E14

@Preview(name = "Obsidian Line Chart Bodyweight (344dp)", widthDp = 344, showBackground = true, backgroundColor = PREVIEW_BG)
@Composable
private fun ObsidianLineChartBodyweightFoldedPreview() = ObsidianLineChartBodyweightPreviewBody()

@Preview(name = "Obsidian Line Chart Bodyweight (390dp)", widthDp = 390, showBackground = true, backgroundColor = PREVIEW_BG)
@Composable
private fun ObsidianLineChartBodyweightPhonePreview() = ObsidianLineChartBodyweightPreviewBody()

@Composable
private fun ObsidianLineChartBodyweightPreviewBody() {
  GitGoodTheme {
    val colors = GitGoodTheme.colors
    val typography = GitGoodTheme.typography
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .background(colors.canvas)
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = "3M Effective Bodyweight + Raw Readings",
        style = typography.labelSm,
        color = colors.inkSecondary,
      )
      ObsidianLineChart(
        data = sampleBodyweightTrendChartData(),
        primaryColor = colors.xp,
        chartHeight = 112.dp,
        modifier = Modifier
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.card)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      )
      Text(
        text = "Single-Point Reference State",
        style = typography.labelSm,
        color = colors.inkSecondary,
      )
      ObsidianLineChart(
        data = sampleSinglePointBodyweightChartData(),
        primaryColor = colors.xp,
        chartHeight = 112.dp,
        modifier = Modifier
          .clip(RoundedCornerShape(GitGoodRadii.sm))
          .background(colors.card)
          .padding(horizontal = 8.dp, vertical = 6.dp),
      )
    }
  }
}

private fun sampleBodyweightTrendChartData(): ObsidianLineChartData {
  val monthTicks = listOf(
    LineChartAxisTick(0f, "Oct"),
    LineChartAxisTick(28f, "Nov"),
    LineChartAxisTick(58f, "Dec"),
    LineChartAxisTick(89f, "Jan"),
  )
  val rawReadings = listOf(
    4f to 176.2f,
    12f to 175.4f,
    21f to 175.8f,
    30f to 174.9f,
    41f to 174.3f,
    52f to 174.6f,
    63f to 173.8f,
    74f to 173.2f,
    82f to 173.5f,
    89f to 172.9f,
  )
  val smoothedCurve = listOf(
    LineChartPoint(4f, 176.2f),
    LineChartPoint(12f, 175.8f),
    LineChartPoint(21f, 175.6f),
    LineChartPoint(30f, 175.2f),
    LineChartPoint(41f, 174.6f),
    LineChartPoint(52f, 174.5f),
    LineChartPoint(63f, 174.0f),
    LineChartPoint(74f, 173.5f),
    LineChartPoint(82f, 173.4f),
    LineChartPoint(89f, 173.1f),
  )
  val scatter = rawReadings.mapIndexed { idx, (day, weight) ->
    val style = if (idx == rawReadings.lastIndex) {
      LineChartScatterStyle.ACCENT
    } else {
      LineChartScatterStyle.HOLLOW
    }
    LineChartScatterPoint(day, weight, style)
  }
  return ObsidianLineChartData(
    xMin = 0f,
    xMax = 89f,
    yUnitLabel = "lb",
    xTicks = monthTicks,
    primaryCurve = smoothedCurve,
    scatterPoints = scatter,
    semanticDescription = "3-month bodyweight trend in lb",
  )
}

private fun sampleSinglePointBodyweightChartData(): ObsidianLineChartData = ObsidianLineChartData(
  xMin = 0f,
  xMax = 89f,
  yUnitLabel = "lb",
  xTicks = listOf(
    LineChartAxisTick(0f, "Oct"),
    LineChartAxisTick(28f, "Nov"),
    LineChartAxisTick(58f, "Dec"),
    LineChartAxisTick(89f, "Jan"),
  ),
  referenceCurve = listOf(
    LineChartPoint(0f, 173.4f),
    LineChartPoint(89f, 173.4f),
  ),
  scatterPoints = listOf(
    LineChartScatterPoint(89f, 173.4f, LineChartScatterStyle.ACCENT),
  ),
  semanticDescription = "3-month bodyweight trend in lb",
)
