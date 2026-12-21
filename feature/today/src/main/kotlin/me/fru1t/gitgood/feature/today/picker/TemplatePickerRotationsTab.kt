package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PickerRotationsTab(
  content: TemplatePickerContent,
  emptyNotice: String?,
  expandedBranchIds: Map<String, Boolean>,
  onToggleBranch: (String) -> Unit,
  onEvent: (TemplatePickerUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors

  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (content.activeBranchId != null && content.branchTemplates.isNotEmpty()) {
      ActiveRotationCard(content = content, onEvent = onEvent)
    } else {
      NoActiveRotationCard(emptyNotice = emptyNotice)
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .testTag("picker_rotations_tab"),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderStrong)
      Text(text = "ALL ROTATIONS", style = GitGoodTheme.typography.monoMicro, color = colors.inkMuted)
      HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderStrong)
    }

    Surface(
      onClick = { onEvent(TemplatePickerUiEvent.CreateRotationClicked) },
      enabled = !content.isLaunching,
      shape = RoundedCornerShape(GitGoodRadii.md),
      color = colors.card,
      border = BorderStroke(1.dp, colors.commitSoftBorder),
      modifier = Modifier
        .fillMaxWidth()
        .testTag("picker_new_rotation_button"),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .padding(vertical = 12.dp, horizontal = 14.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(text = "New rotation  +", style = GitGoodTheme.typography.titleMd, color = colors.commitHi)
      }
    }

    content.inactiveBranches.forEach { branch ->
      val expanded = expandedBranchIds[branch.branchId] == true
      InactiveRotationCard(
        branch = branch,
        expanded = expanded,
        isLaunching = content.isLaunching,
        onToggle = { onToggleBranch(branch.branchId) },
        onEvent = onEvent,
      )
    }
  }
}

@Composable
private fun ActiveRotationCard(
  content: TemplatePickerContent,
  onEvent: (TemplatePickerUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val completedCount = content.branchTemplates.count { it.cycleStatus == CycleTemplateStatus.COMPLETE }

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_active_rotation_card"),
    containerColor = colors.card,
    borderColor = colors.commitSoftBorder,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          PulsingActiveRotationLabel()
          Text(
            text = content.activeBranchName ?: "Active Rotation",
            style = typography.titleLg,
            color = colors.inkPrimary,
            modifier = Modifier.testTag("picker_active_rotation_name"),
          )
        }
        StatusPillBadge(
          label = "$completedCount/${content.branchTemplates.size} done",
          containerColor = colors.commitSoftFill,
          borderColor = colors.commitSoftBorder,
          textColor = colors.commitHi,
        )
      }

      if (content.activeRotationMuscleCounts.isNotEmpty()) {
        MuscleSetChips(
          counts = content.activeRotationMuscleCounts,
          maxVisible = 6,
          tagPrefix = "picker_active_rot_muscle",
        )
      }

      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content.branchTemplates.forEach { item ->
          val isToday = item.isTodayExpected
          val cardTag = if (isToday) "picker_next_expected" else "picker_template_${item.templateId}"
          UnifiedWorkoutLaunchCard(
            item = item,
            enabled = !content.isLaunching,
            tagPrefix = cardTag,
            isHighlighted = isToday,
            rightPill = {
              when {
                isToday -> StatusPillBadge("TODAY", colors.commit, colors.commitHi, colors.inkInverse)
                item.cycleStatus == CycleTemplateStatus.COMPLETE ->
                  StatusPillBadge("Done ✓", colors.interactive, colors.borderStrong, colors.inkSecondary)
                item.cycleStatus == CycleTemplateStatus.SKIPPED ->
                  StatusPillBadge("Skipped", colors.legendarySoftFill, colors.legendarySoftBorder, colors.legendaryHi)
              }
            },
            onClick = {
              onEvent(
                TemplatePickerUiEvent.TemplateSelected(
                  templateId = item.templateId,
                  isBranchTemplate = true,
                  explicitBranchId = content.activeBranchId,
                ),
              )
            },
          )
        }
      }
    }
  }
}
