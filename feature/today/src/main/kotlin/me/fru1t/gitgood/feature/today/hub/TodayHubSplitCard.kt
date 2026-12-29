package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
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
        .padding(horizontal = 16.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Today", style = typography.titleLg, color = colors.inkPrimary)
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.commitSoftFill,
        border = BorderStroke(1.dp, colors.commitSoftBorder),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.FLAME,
            contentDescription = null,
            tint = colors.commitHi,
            size = 13.dp,
          )
          Text(
            text = streakLabel,
            style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.commitHi,
          )
        }
      }
    }
    HorizontalDivider(thickness = 1.dp, color = colors.border)

    ActiveRotationSplitHalf(branch = branch, onEvent = onEvent)

    HorizontalDivider(thickness = 1.dp, color = colors.border)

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
  val ctaShape = RoundedCornerShape(GitGoodRadii.sm)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 14.dp)
      .testTag("today_active_branch_card"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Text(
      text = "ACTIVE ROTATION",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.inkSecondary,
    )
    if (branch == null) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Text(
            text = "No active Branch",
            style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
            modifier = Modifier.testTag("today_no_active_branch"),
          )
          Text(
            text = "Create or activate a training rotation",
            style = typography.bodyMd,
            color = colors.inkSecondary,
          )
        }
        Box(
          contentAlignment = Alignment.Center,
          modifier = Modifier
            .heightIn(min = 44.dp)
            .clip(ctaShape)
            .background(colors.xpSoftFill)
            .border(1.dp, colors.xpSoftBorder, ctaShape)
            .clickable(role = Role.Button) {
              onEvent(TodayHubUiEvent.ActiveBranchCardClicked)
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
          Text(
            text = "Set up →",
            style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
            color = colors.xpHi,
          )
        }
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier
            .weight(1f)
            .clip(RoundedCornerShape(GitGoodRadii.xs))
            .clickable(role = Role.Button) {
              onEvent(TodayHubUiEvent.ActiveBranchCardClicked)
            }
            .padding(vertical = 2.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.xpSoftFill,
            ) {
              Text(
                text = branch.name,
                style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
                color = colors.xpHi,
                modifier = Modifier
                  .padding(horizontal = 8.dp, vertical = 3.dp)
                  .testTag("today_branch_name"),
              )
            }
            Text(
              text = "Cycle ${branch.completedCount}/${branch.totalCount}",
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
            )
          }
          branch.nextExpectedTemplateName?.let { nextName ->
            Text(
              text = nextName,
              style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
              color = colors.inkPrimary,
            )
          }
        }

        val nextId = branch.nextExpectedTemplateId
        if (nextId != null) {
          Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
              .heightIn(min = 44.dp)
              .clip(ctaShape)
              .background(colors.commitSoftFill)
              .border(1.dp, colors.commitSoftBorder, ctaShape)
              .clickable(role = Role.Button) {
                onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked(nextId))
              }
              .padding(horizontal = 16.dp, vertical = 10.dp)
              .testTag("today_branch_next_expected_button"),
          ) {
            Text(
              text = "Launch →",
              style = typography.bodyMd.copy(fontWeight = FontWeight.Bold),
              color = colors.commitHi,
            )
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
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
              style = typography.monoLabelSm,
              color = chipInk,
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            )
          }
        }
      }
    }
  }
}
