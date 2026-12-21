package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun TodaySplitCard(
  streakLabel: String,
  branch: ActiveBranchCardUi?,
  pinnedCharts: List<PinnedChartCardUi>,
  onEvent: (TodayHubUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("today_split_card"),
    containerColor = colors.card,
    borderColor = colors.borderStrong,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(0.dp),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 14.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Today", style = typography.titleMd, color = colors.inkPrimary)
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.commitSoftFill,
        border = BorderStroke(1.dp, colors.commitSoftBorder),
      ) {
        Text(
          text = "🔥 $streakLabel",
          style = typography.monoMicro,
          color = colors.commitHi,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
      }
    }
    HorizontalDivider(color = colors.border)

    ActiveRotationSplitHalf(branch = branch, onEvent = onEvent)

    HorizontalDivider(color = colors.border)

    PinnedChartsEmbeddedSection(charts = pinnedCharts, onEvent = onEvent)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveRotationSplitHalf(
  branch: ActiveBranchCardUi?,
  onEvent: (TodayHubUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(14.dp)
      .testTag("today_active_branch_card"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Text(text = "ACTIVE ROTATION", style = typography.monoMicro, color = colors.inkMuted)
    if (branch == null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "No active Branch",
            style = typography.titleMd,
            color = colors.inkPrimary,
            modifier = Modifier.testTag("today_no_active_branch"),
          )
          Text(
            text = "Create or activate a training rotation",
            style = typography.labelSm,
            color = colors.inkSecondary,
          )
        }
        Surface(
          onClick = { onEvent(TodayHubUiEvent.ActiveBranchCardClicked) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
        ) {
          Text(
            text = "Set up →",
            style = typography.labelSm,
            color = colors.xpHi,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
          )
        }
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              onClick = { onEvent(TodayHubUiEvent.ActiveBranchCardClicked) },
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.xpSoftFill,
            ) {
              Text(
                text = branch.name,
                style = typography.monoMicro,
                color = colors.xpHi,
                modifier = Modifier
                  .padding(horizontal = 6.dp, vertical = 2.dp)
                  .testTag("today_branch_name"),
              )
            }
            Text(
              text = "Cycle ${branch.completedCount}/${branch.totalCount}",
              style = typography.monoMicro,
              color = colors.inkSecondary,
            )
          }
          branch.nextExpectedTemplateName?.let { nextName ->
            Text(text = nextName, style = typography.titleMd, color = colors.inkPrimary)
          }
        }

        val nextId = branch.nextExpectedTemplateId
        if (nextId != null) {
          Surface(
            onClick = { onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked(nextId)) },
            shape = RoundedCornerShape(GitGoodRadii.sm),
            color = colors.commitSoftFill,
            border = BorderStroke(1.dp, colors.commitSoftBorder),
            modifier = Modifier.testTag("today_branch_next_expected_button"),
          ) {
            Text(
              text = "Launch →",
              style = typography.labelSm,
              color = colors.commitHi,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        branch.templates.forEach { item ->
          val chipBg = when (item.status) {
            CycleTemplateStatus.COMPLETE -> colors.commitSoftFill
            CycleTemplateStatus.SKIPPED -> colors.legendarySoftFill
            CycleTemplateStatus.PENDING -> colors.canvas
          }
          val chipInk = when (item.status) {
            CycleTemplateStatus.COMPLETE -> colors.commitHi
            CycleTemplateStatus.SKIPPED -> colors.legendaryHi
            CycleTemplateStatus.PENDING -> colors.inkSecondary
          }
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = chipBg,
            border = BorderStroke(1.dp, colors.border),
          ) {
            Text(
              text = item.name,
              style = typography.monoMicro,
              color = chipInk,
              modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            )
          }
        }
      }
    }
  }
}
