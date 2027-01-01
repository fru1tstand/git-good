package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.today.picker.PulsingActiveRotationLabel
import me.fru1t.gitgood.feature.today.picker.StatusPillBadge
import me.fru1t.gitgood.feature.today.picker.TemplateCardUi
import me.fru1t.gitgood.feature.today.picker.UnifiedWorkoutLaunchCard

@Composable
internal fun TodaySplitCard(
  streakLabel: String,
  branch: ActiveBranchCardUi?,
  pinnedCharts: List<PinnedChartCardUi>,
  onEvent: (TodayHubUiEvent) -> Unit,
  canDirectLaunch: Boolean = true,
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

    ActiveRotationSplitHalf(branch = branch, canDirectLaunch = canDirectLaunch, onEvent = onEvent)

    HorizontalDivider(thickness = 1.dp, color = colors.border)

    PinnedChartsEmbeddedSection(charts = pinnedCharts, onEvent = onEvent)
  }
}

@Composable
private fun ActiveRotationSplitHalf(
  branch: ActiveBranchCardUi?,
  canDirectLaunch: Boolean,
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
    if (branch == null) {
      Text(
        text = "ACTIVE ROTATION",
        style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
        color = colors.inkSecondary,
      )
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
            .height(36.dp)
            .clip(ctaShape)
            .background(colors.xpSoftFill)
            .border(1.dp, colors.xpSoftBorder, ctaShape)
            .clickable(role = Role.Button) {
              onEvent(TodayHubUiEvent.ActiveBranchCardClicked)
            }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        ) {
          Text(
            text = "Set up →",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.xpHi,
            maxLines = 1,
            softWrap = false,
          )
        }
      }
    } else {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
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
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          PulsingActiveRotationLabel()
          Text(
            text = branch.name,
            style = typography.titleLg,
            color = colors.inkPrimary,
            maxLines = 1,
            modifier = Modifier
              .basicMarquee(
                iterations = Int.MAX_VALUE,
                initialDelayMillis = 3_000,
                repeatDelayMillis = 3_000,
                velocity = 30.dp,
              )
              .testTag("today_branch_name"),
          )
        }
        StatusPillBadge(
          label = "${branch.completedCount}/${branch.totalCount} done",
          containerColor = colors.commitSoftFill,
          borderColor = colors.commitSoftBorder,
          textColor = colors.commitHi,
          modifier = Modifier.testTag("today_branch_progress_pill"),
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        branch.templates.forEach { item ->
          val isToday = item.isTodayExpected || item.templateId == branch.nextExpectedTemplateId
          val cardTag = if (isToday) "today_branch_next_expected_card" else "today_branch_template_${item.templateId}"
          val cardItem = TemplateCardUi(
            templateId = item.templateId,
            name = item.name,
            musclesLabel = "",
            muscleSetCounts = item.muscleSetCounts,
            exerciseCount = item.exerciseCount,
            hasMuscleSlots = item.hasMuscleSlots,
            estimatedDurationMinutes = item.estimatedDurationMinutes,
            cycleStatus = item.status,
            isTodayExpected = isToday,
          )
          UnifiedWorkoutLaunchCard(
            item = cardItem,
            enabled = false,
            tagPrefix = cardTag,
            onClick = {},
            onEditClick = null,
            isHighlighted = false,
            rightPill = {
              when {
                isToday -> StatusPillBadge("TODAY", colors.commit, colors.commitHi, colors.inkInverse)
                item.status == CycleTemplateStatus.COMPLETE ->
                  StatusPillBadge("Done ✓", colors.interactive, colors.borderStrong, colors.inkSecondary)
                item.status == CycleTemplateStatus.SKIPPED ->
                  StatusPillBadge("Skipped", colors.legendarySoftFill, colors.legendarySoftBorder, colors.legendaryHi)
              }
            },
            footerContent = if (isToday) {
              {
                TodayLaunchFooterBar(
                  canDirectLaunch = canDirectLaunch,
                  onClick = { onEvent(TodayHubUiEvent.NextExpectedQuickLaunchClicked(item.templateId)) },
                )
              }
            } else {
              null
            },
          )
        }
      }
    }
  }
}

@Composable
private fun TodayLaunchFooterBar(
  canDirectLaunch: Boolean,
  onClick: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val dividerColor = if (canDirectLaunch) colors.commitSoftBorder else colors.border
  val footerFill = if (canDirectLaunch) colors.commitSoftFill else colors.card
  val footerInk = if (canDirectLaunch) colors.commitHi else colors.inkMuted
  val footerShape = RoundedCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomStart = GitGoodRadii.md, bottomEnd = GitGoodRadii.md)

  HorizontalDivider(thickness = 1.dp, color = dividerColor)
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = onClick,
      enabled = canDirectLaunch,
      shape = footerShape,
      color = footerFill,
      modifier = Modifier.fillMaxWidth().height(36.dp).testTag("today_branch_next_expected_button"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Text(
          text = "Launch →",
          style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
          color = footerInk,
          maxLines = 1,
          softWrap = false,
        )
      }
    }
  }
}
