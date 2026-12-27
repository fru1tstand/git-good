package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.FocusPriority
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.displayName

@Composable
internal fun BranchBuilderTemplateRowCard(
  row: BranchBuilderTemplateRowUi,
  index: Int,
  totalCount: Int,
  onEvent: (BranchBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val menuActions = listOf(
    OverflowMenuAction(id = "move_up", label = "Move Up", enabled = index > 0),
    OverflowMenuAction(id = "move_down", label = "Move Down", enabled = index < totalCount - 1),
    OverflowMenuAction(id = "edit", label = "Edit Template"),
    OverflowMenuAction(id = "remove", label = "Remove from Branch", isDestructive = true),
  )

  OutlinedCard(
    onClick = { onEvent(BranchBuilderUiEvent.EditTemplateClicked(row.templateId)) },
    modifier = modifier
      .fillMaxWidth()
      .testTag("branch_builder_tpl_${row.templateId}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = "#${row.orderNumber} · ${row.name}")
        Text(
          text = "${row.targetedMusclesLabel} · ${row.exerciseCountLabel} · ${row.estimatedDurationLabel}",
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
      )
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BranchFocusOverridesSection(
  focusOverrides: Map<MajorMuscleGroup, FocusPriority>,
  onFocusChanged: (MajorMuscleGroup, FocusPriority) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("branch_builder_focus_overrides"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Per-Muscle Focus Overrides")
      MajorMuscleGroup.entries.forEach { muscle ->
        val current = focusOverrides[muscle] ?: FocusPriority.NORMAL
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(text = muscle.displayName)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            FocusPriority.entries.forEach { priority ->
              FilterChip(
                selected = current == priority,
                onClick = { onFocusChanged(muscle, priority) },
                label = { Text(text = priority.name) },
                modifier = Modifier.testTag(
                  "branch_builder_focus_${muscle.name}_${priority.name}",
                ),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun AttachTemplateDialog(
  options: List<AttachableTemplateOptionUi>,
  onSelect: (String) -> Unit,
  onCreateNew: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    modifier = Modifier.testTag("branch_builder_attach_dialog"),
    title = { Text(text = "Attach Workout Template") },
    text = {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (options.isEmpty()) {
          Text(text = "All existing templates are already attached, or none exist yet.")
        } else {
          options.forEach { option ->
            OutlinedCard(
              onClick = { onSelect(option.templateId) },
              modifier = Modifier
                .fillMaxWidth()
                .testTag("branch_builder_attach_option_${option.templateId}"),
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Text(text = option.name)
                Text(text = "${option.targetedMusclesLabel} · ${option.exerciseCountLabel}")
              }
            }
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = onCreateNew,
        modifier = Modifier.testTag("branch_builder_attach_dialog_create_new"),
      ) {
        Text(text = "+ Create New")
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(text = "Close")
      }
    },
  )
}
