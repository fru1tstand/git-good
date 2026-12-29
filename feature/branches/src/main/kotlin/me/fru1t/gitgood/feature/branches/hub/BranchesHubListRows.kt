package me.fru1t.gitgood.feature.branches.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@Composable
internal fun InactiveBranchRowCard(
  branch: InactiveBranchRowUi,
  isSubmitting: Boolean,
  onEvent: (BranchesHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val menuActions = listOf(
    OverflowMenuAction(id = "activate", label = "Activate", enabled = !isSubmitting),
    OverflowMenuAction(id = "edit", label = "Edit"),
    OverflowMenuAction(id = "duplicate", label = "Duplicate", enabled = !isSubmitting),
    OverflowMenuAction(id = "delete", label = "Delete", enabled = !isSubmitting, isDestructive = true),
  )

  OutlinedCard(
    onClick = { onEvent(BranchesHubUiEvent.EditBranchClicked(branch.branchId)) },
    modifier = modifier
      .fillMaxWidth()
      .testTag("hub_branch_card_${branch.branchId}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = branch.name)
        Text(
          text = "${branch.templateCount} templates · ${branch.completedCyclesCount} completed cycles",
        )
        Text(text = branch.templateNamesPreview)
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton(
          onClick = { onEvent(BranchesHubUiEvent.ActivateBranchClicked(branch.branchId)) },
          enabled = !isSubmitting,
          modifier = Modifier.testTag("hub_branch_activate_${branch.branchId}"),
        ) {
          Text(text = "Activate")
        }
        RowOverflowFallbackMenu(
          actions = menuActions,
          onActionClick = { action ->
            when (action.id) {
              "activate" -> onEvent(BranchesHubUiEvent.ActivateBranchClicked(branch.branchId))
              "edit" -> onEvent(BranchesHubUiEvent.EditBranchClicked(branch.branchId))
              "duplicate" -> onEvent(BranchesHubUiEvent.DuplicateBranchClicked(branch.branchId))
              "delete" -> onEvent(
                BranchesHubUiEvent.RequestDeleteBranch(branch.branchId, branch.name),
              )
            }
          },
          tagPrefix = "hub_branch_${branch.branchId}",
          compact = true,
          compactHorizontalPadding = 4.dp,
        )
      }
    }
  }
}

@Composable
internal fun StandaloneTemplateRowCard(
  template: StandaloneTemplateRowUi,
  isSubmitting: Boolean,
  onEvent: (BranchesHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val menuActions = listOf(
    OverflowMenuAction(id = "start", label = "Start Workout", enabled = !isSubmitting),
    OverflowMenuAction(id = "edit", label = "Edit"),
    OverflowMenuAction(id = "duplicate", label = "Duplicate", enabled = !isSubmitting),
    OverflowMenuAction(id = "delete", label = "Delete", enabled = !isSubmitting, isDestructive = true),
  )

  OutlinedCard(
    onClick = { onEvent(BranchesHubUiEvent.EditTemplateClicked(template.templateId)) },
    modifier = modifier
      .fillMaxWidth()
      .testTag("hub_tpl_card_${template.templateId}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(text = template.name)
        Text(
          text = "${template.targetedMusclesLabel} · ${template.exerciseCountLabel} · " +
            template.estimatedDurationLabel,
        )
      }
      RowOverflowFallbackMenu(
        actions = menuActions,
        onActionClick = { action ->
          when (action.id) {
            "start" -> onEvent(BranchesHubUiEvent.StartTemplateClicked(template.templateId))
            "edit" -> onEvent(BranchesHubUiEvent.EditTemplateClicked(template.templateId))
            "duplicate" -> onEvent(BranchesHubUiEvent.DuplicateTemplateClicked(template.templateId))
            "delete" -> onEvent(
              BranchesHubUiEvent.RequestDeleteTemplate(template.templateId, template.name),
            )
          }
        },
        tagPrefix = "hub_tpl_${template.templateId}",
        compact = true,
        compactHorizontalPadding = 4.dp,
      )
    }
  }
}
