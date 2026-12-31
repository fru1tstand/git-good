package me.fru1t.gitgood.feature.today.picker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun PickerRotationsTab(
  content: TemplatePickerContent,
  expandedBranchIds: Map<String, Boolean>,
  onToggleBranch: (String) -> Unit,
  onEvent: (TemplatePickerUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val hasAnyRotations = content.activeBranchId != null || content.inactiveBranches.isNotEmpty()
  val buttonShape = RoundedCornerShape(GitGoodRadii.md)

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("picker_rotations_tab"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (content.activeBranchId != null && content.branchTemplates.isNotEmpty()) {
      ActiveRotationCard(content = content, onEvent = onEvent)
    } else {
      NoActiveRotationCard(hasAnyRotations = hasAnyRotations)
    }

    if (hasAnyRotations) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderStrong)
        Text(text = "ALL ROTATIONS", style = typography.monoLabelSm, color = colors.inkMuted)
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderStrong)
      }
    }

    Row(
      modifier = Modifier
        .fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(buttonShape)
        .background(colors.card)
        .drawBehind {
          val strokePx = 1.3.dp.toPx()
          val inset = strokePx / 2f
          val radius = GitGoodRadii.md.toPx()
          drawRoundRect(
            color = colors.commitSoftBorder,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            cornerRadius = CornerRadius(radius, radius),
            style = Stroke(
              width = strokePx,
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
            ),
          )
        }
        .clickable(
          enabled = !content.isLaunching,
          role = Role.Button,
          onClick = { onEvent(TemplatePickerUiEvent.CreateRotationClicked) },
        )
        .padding(vertical = 12.dp, horizontal = 16.dp)
        .testTag("picker_new_rotation_button"),
      horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "New rotation", style = typography.titleMd, color = colors.commitHi)
      GitGoodIcon(
        icon = GitGoodIconType.ADD,
        contentDescription = null,
        tint = colors.commitHi,
        size = 16.dp,
      )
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
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier = Modifier
            .weight(1f)
            .testTag("picker_active_rotation_header"),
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
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          StatusPillBadge(
            label = "$completedCount/${content.branchTemplates.size} done",
            containerColor = colors.commitSoftFill,
            borderColor = colors.commitSoftBorder,
            textColor = colors.commitHi,
            modifier = Modifier.testTag("picker_active_rotation_progress_pill"),
          )
          content.activeBranchId?.let { activeBranchId ->
            PickerEditIconButton(
              onClick = { onEvent(TemplatePickerUiEvent.EditRotationClicked(activeBranchId)) },
              contentDescription = "Edit ${content.activeBranchName ?: "Active Rotation"}",
              tag = "picker_active_rotation_edit",
              enabled = !content.isLaunching,
            )
          }
        }
      }

      if (content.activeRotationMuscleCounts.isNotEmpty()) {
        MuscleSetChips(
          counts = content.activeRotationMuscleCounts,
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
            onEditClick = { onEvent(TemplatePickerUiEvent.EditTemplateClicked(item.templateId)) },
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
