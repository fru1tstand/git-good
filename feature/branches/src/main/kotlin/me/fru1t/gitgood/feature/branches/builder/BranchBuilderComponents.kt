package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun BranchWorkoutsCard(
  attachedTemplates: List<BranchBuilderTemplateRowUi>,
  canAddMore: Boolean,
  onEvent: (BranchBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val count = attachedTemplates.size
  val isInvalid = count < BranchBuilderUiMapper.MIN_TEMPLATES ||
    count > BranchBuilderUiMapper.MAX_TEMPLATES

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(12.dp),
    modifier = modifier
      .fillMaxWidth()
      .animateContentSize()
      .testTag("branch_builder_workouts_card"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Workouts",
          style = typography.titleMd,
          color = colors.inkPrimary,
          modifier = Modifier.testTag("branch_builder_templates_header"),
        )
        Text(
          text = "$count/${BranchBuilderUiMapper.MAX_TEMPLATES}",
          style = typography.monoLabelSm,
          color = if (isInvalid) colors.destructive else colors.commitHi,
          modifier = Modifier.testTag("branch_builder_workout_counter"),
        )
      }

      if (attachedTemplates.isNotEmpty()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          attachedTemplates.forEachIndexed { idx, row ->
            BranchBuilderTemplateRowCard(
              row = row,
              index = idx,
              totalCount = attachedTemplates.size,
              onEvent = onEvent,
            )
          }
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        WorkoutAddButton(
          label = "+ Add Existing",
          enabled = canAddMore,
          onClick = { onEvent(BranchBuilderUiEvent.OpenAttachTemplateDialog) },
          modifier = Modifier
            .weight(1f)
            .testTag("branch_builder_add_existing_button"),
        )
        WorkoutAddButton(
          label = "+ Create New",
          enabled = canAddMore,
          onClick = { onEvent(BranchBuilderUiEvent.CreateNewTemplateClicked) },
          modifier = Modifier
            .weight(1f)
            .testTag("branch_builder_create_template_button"),
        )
      }

      val (hintText, hintColor) = when {
        count < BranchBuilderUiMapper.MIN_TEMPLATES ->
          "Add at least ${BranchBuilderUiMapper.MIN_TEMPLATES} workouts to make a rotation" to colors.inkSecondary

        count >= BranchBuilderUiMapper.MAX_TEMPLATES ->
          "${BranchBuilderUiMapper.MAX_TEMPLATES} workouts max per rotation" to colors.inkPrimary

        else ->
          "${BranchBuilderUiMapper.MAX_TEMPLATES} workouts max per rotation" to colors.inkMuted
      }
      Text(
        text = hintText,
        style = typography.labelSm,
        color = hintColor,
        modifier = Modifier.testTag("branch_builder_workout_count_hint"),
      )
    }
  }
}

@Composable
private fun WorkoutAddButton(
  label: String,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = if (enabled) colors.interactive else colors.completed,
    border = BorderStroke(
      width = 1.dp,
      color = if (enabled) colors.borderStrong else colors.border,
    ),
    modifier = modifier.defaultMinSize(minHeight = 44.dp),
  ) {
    Box(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        style = typography.labelSm,
        color = if (enabled) colors.inkPrimary else colors.inkMuted,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
internal fun BranchBuilderTemplateRowCard(
  row: BranchBuilderTemplateRowUi,
  index: Int,
  totalCount: Int,
  onEvent: (BranchBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val menuActions = listOf(
    OverflowMenuAction(id = "move_up", label = "Move Up", enabled = index > 0),
    OverflowMenuAction(id = "move_down", label = "Move Down", enabled = index < totalCount - 1),
    OverflowMenuAction(id = "edit", label = "Edit Workout"),
    OverflowMenuAction(id = "remove", label = "Remove from Rotation", isDestructive = true),
  )

  ObsidianCard(
    onClick = { onEvent(BranchBuilderUiEvent.EditTemplateClicked(row.templateId)) },
    containerColor = colors.elevated,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("branch_builder_tpl_${row.templateId}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = "#${row.orderNumber} · ${row.name}",
          style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
          color = colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${row.targetedMusclesLabel} · ${row.exerciseCountLabel} · ${row.estimatedDurationLabel}",
          style = typography.labelSm,
          color = colors.inkSecondary,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      RowOverflowFallbackMenu(
        actions = menuActions,
        onActionClick = { action ->
          when (action.id) {
            "move_up" -> onEvent(BranchBuilderUiEvent.MoveTemplateUp(row.templateId))
            "move_down" -> onEvent(BranchBuilderUiEvent.MoveTemplateDown(row.templateId))
            "edit" -> onEvent(BranchBuilderUiEvent.EditTemplateClicked(row.templateId))
            "remove" -> onEvent(BranchBuilderUiEvent.RemoveTemplate(row.templateId))
          }
        },
        tagPrefix = "branch_builder_tpl_${row.templateId}",
        compact = true,
        compactHorizontalPadding = 4.dp,
      )
    }
  }
}
