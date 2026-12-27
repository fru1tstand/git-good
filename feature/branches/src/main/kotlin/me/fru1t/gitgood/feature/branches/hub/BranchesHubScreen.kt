package me.fru1t.gitgood.feature.branches.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

@Composable
fun BranchesHubRoute(
  onNavigate: (NavRoute) -> Unit,
  modifier: Modifier = Modifier,
  onBack: () -> Unit = {},
  viewModel: BranchesHubViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is BranchesHubUiEffect.Navigate -> onNavigate(effect.route)
      }
    }
  }

  BranchesHubScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    onBack = onBack,
    modifier = modifier,
  )
}

@Composable
fun BranchesHubScreenContent(
  state: BranchesHubUiState,
  onEvent: (BranchesHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
  onBack: () -> Unit = {},
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("branches_hub_root"),
  ) {
    GitGoodTopHeader(
      title = "Branches & Workout Templates",
      onBackClick = onBack,
      backButtonTestTag = "hub_back_button",
    )

    val actionError = state.actionError
    if (actionError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
          .testTag("hub_action_error"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = actionError, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(BranchesHubUiEvent.DismissActionError) }) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      onRetry = { onEvent(BranchesHubUiEvent.RetryLoad) },
      emptyContent = { emptyState ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = emptyState.message,
            modifier = Modifier.testTag("hub_empty_message"),
          )
          BranchesHubCreationActionsRow(onEvent = onEvent)
        }
      },
    ) { content ->
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("hub_content_list"),
        contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "creation_actions") {
          BranchesHubCreationActionsRow(onEvent = onEvent)
        }

        item(key = "active_branch") {
          ActiveBranchCycleCard(
            activeBranch = content.activeBranch,
            isSubmitting = state.isSubmitting,
            onEvent = onEvent,
          )
        }

        item(key = "inactive_branches_header") {
          Text(
            text = "Branches (${content.inactiveBranches.size})",
            modifier = Modifier.testTag("hub_inactive_branches_header"),
          )
        }

        if (content.inactiveBranches.isEmpty()) {
          item(key = "inactive_branches_empty") {
            Text(text = "No other branches.")
          }
        } else {
          items(content.inactiveBranches, key = { "branch_${it.branchId}" }) { branch ->
            InactiveBranchRowCard(
              branch = branch,
              isSubmitting = state.isSubmitting,
              onEvent = onEvent,
            )
          }
        }

        item(key = "standalone_templates_header") {
          Text(
            text = "Workout Templates (${content.standaloneTemplates.size})",
            modifier = Modifier.testTag("hub_standalone_templates_header"),
          )
        }

        if (content.standaloneTemplates.isEmpty()) {
          item(key = "standalone_templates_empty") {
            Text(text = "No standalone workout templates.")
          }
        } else {
          items(content.standaloneTemplates, key = { "tpl_${it.templateId}" }) { tpl ->
            StandaloneTemplateRowCard(
              template = tpl,
              isSubmitting = state.isSubmitting,
              onEvent = onEvent,
            )
          }
        }
      }
    }
  }

  when (val confirmation = state.pendingConfirmation) {
    is BranchesHubConfirmation.ResetCycle -> {
      ConfirmationDialog(
        title = "Reset Branch Cycle?",
        body = "Resetting '${confirmation.branchName}' closes the current cycle with 0 Branch " +
          "Completion Bonus XP and starts a fresh Pending cycle.",
        confirmLabel = "Reset Cycle",
        isDestructive = true,
        tagPrefix = "hub_reset_cycle_dialog",
        onConfirm = { onEvent(BranchesHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(BranchesHubUiEvent.DismissConfirmation) },
      )
    }

    is BranchesHubConfirmation.DeleteBranch -> {
      ConfirmationDialog(
        title = "Delete Branch?",
        body = "Delete '${confirmation.branchName}'? Historical workout commits are preserved.",
        confirmLabel = "Delete",
        isDestructive = true,
        tagPrefix = "hub_delete_branch_dialog",
        onConfirm = { onEvent(BranchesHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(BranchesHubUiEvent.DismissConfirmation) },
      )
    }

    is BranchesHubConfirmation.DeleteTemplate -> {
      ConfirmationDialog(
        title = "Delete Workout Template?",
        body = "Delete '${confirmation.templateName}'? Historical workout commits are preserved.",
        confirmLabel = "Delete",
        isDestructive = true,
        tagPrefix = "hub_delete_template_dialog",
        onConfirm = { onEvent(BranchesHubUiEvent.ConfirmPendingAction) },
        onDismiss = { onEvent(BranchesHubUiEvent.DismissConfirmation) },
      )
    }

    null -> Unit
  }
}
