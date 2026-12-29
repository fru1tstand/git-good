package me.fru1t.gitgood.feature.branches.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.CycleTemplateStatus
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BranchesHubCreationActionsRow(
  onEvent: (BranchesHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  FlowRow(
    modifier = modifier
      .fillMaxWidth()
      .testTag("hub_creation_actions"),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Button(
      onClick = { onEvent(BranchesHubUiEvent.CreateBranchClicked) },
      modifier = Modifier.testTag("hub_create_branch_button"),
    ) {
      Text(text = "+ New Branch")
    }
    OutlinedButton(
      onClick = { onEvent(BranchesHubUiEvent.CreateTemplateClicked) },
      modifier = Modifier.testTag("hub_create_template_button"),
    ) {
      Text(text = "+ New Workout Template")
    }
    OutlinedButton(
      onClick = { onEvent(BranchesHubUiEvent.AiBranchArchitectClicked) },
      modifier = Modifier.testTag("hub_ai_branch_architect_button"),
    ) {
      Text(text = "AI Branch Architect")
    }
    OutlinedButton(
      onClick = { onEvent(BranchesHubUiEvent.SingleWorkoutPlannerClicked) },
      modifier = Modifier.testTag("hub_single_workout_planner_button"),
    ) {
      Text(text = "Single-Workout Planner")
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ActiveBranchCycleCard(
  activeBranch: ActiveBranchDetailUi?,
  isSubmitting: Boolean,
  onEvent: (BranchesHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("hub_active_branch_card"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      if (activeBranch == null) {
        Text(
          text = "No Active Branch",
          modifier = Modifier.testTag("hub_no_active_branch_label"),
        )
        Text(text = "Activate an existing branch below or create a new 2–7 template branch.")
        return@Column
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Active Branch: ${activeBranch.branchName}",
            modifier = Modifier.testTag("hub_active_branch_name"),
          )
          Text(
            text = "${activeBranch.cycleStartedLabel} · ${activeBranch.sequenceStatusLabel} · " +
              "${activeBranch.completedOrSkippedCount}/${activeBranch.totalTemplatesCount}",
            modifier = Modifier.testTag("hub_active_cycle_summary"),
          )
        }
        TextButton(
          onClick = { onEvent(BranchesHubUiEvent.EditBranchClicked(activeBranch.branchId)) },
          modifier = Modifier.testTag("hub_edit_active_branch_button"),
        ) {
          Text(text = "Edit")
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(BranchesHubUiEvent.SkipCurrentWorkoutClicked) },
          enabled = !isSubmitting && activeBranch.nextExpectedTemplateId != null,
          modifier = Modifier.testTag("hub_skip_current_button"),
        ) {
          Text(text = "Skip Current Workout")
        }
        OutlinedButton(
          onClick = {
            onEvent(
              BranchesHubUiEvent.RequestResetCycle(
                cycleId = activeBranch.cycleId,
                branchName = activeBranch.branchName,
              ),
            )
          },
          enabled = !isSubmitting,
          modifier = Modifier.testTag("hub_reset_cycle_button"),
        ) {
          Text(text = "Reset Cycle")
        }
        TextButton(
          onClick = { onEvent(BranchesHubUiEvent.DeactivateActiveBranchClicked) },
          enabled = !isSubmitting,
          modifier = Modifier.testTag("hub_deactivate_branch_button"),
        ) {
          Text(text = "Deactivate Branch")
        }
      }

      HorizontalDivider()

      activeBranch.templates.forEach { tpl ->
        ActiveCycleTemplateRow(
          cycleId = activeBranch.cycleId,
          template = tpl,
          isSubmitting = isSubmitting,
          onEvent = onEvent,
        )
      }
    }
  }
}

@Composable
private fun ActiveCycleTemplateRow(
  cycleId: String,
  template: CycleTemplateRowUi,
  isSubmitting: Boolean,
  onEvent: (BranchesHubUiEvent) -> Unit,
) {
  val menuActions = listOf(
    OverflowMenuAction(id = "start", label = "Start Workout", enabled = !isSubmitting),
    OverflowMenuAction(
      id = "skip",
      label = "Mark Skipped",
      enabled = !isSubmitting && template.status == CycleTemplateStatus.PENDING,
    ),
    OverflowMenuAction(id = "edit", label = "Edit Template"),
  )

  OutlinedCard(
    onClick = { onEvent(BranchesHubUiEvent.StartTemplateClicked(template.templateId)) },
    modifier = Modifier
      .fillMaxWidth()
      .testTag("hub_active_tpl_card_${template.templateId}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        val nextSuffix = if (template.isNextExpected) " (Next Expected)" else ""
        Text(
          text = "${template.name}$nextSuffix",
          modifier = Modifier.testTag("hub_active_tpl_name_${template.templateId}"),
        )
        Text(
          text = "${template.statusLabel} · ${template.targetedMusclesLabel} · " +
            "${template.exerciseCountLabel} · ${template.estimatedDurationLabel}",
        )
      }
      RowOverflowFallbackMenu(
        actions = menuActions,
        onActionClick = { action ->
          when (action.id) {
            "start" -> onEvent(BranchesHubUiEvent.StartTemplateClicked(template.templateId))
            "skip" -> onEvent(BranchesHubUiEvent.SkipTemplateClicked(cycleId, template.templateId))
            "edit" -> onEvent(BranchesHubUiEvent.EditTemplateClicked(template.templateId))
          }
        },
        tagPrefix = "hub_active_tpl_${template.templateId}",
        compact = true,
        compactHorizontalPadding = 4.dp,
      )
    }
  }
}
