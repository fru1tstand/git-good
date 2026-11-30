package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import me.fru1t.gitgood.core.ui.UiLoadState

@Composable
fun BranchBuilderRoute(
  onNavigate: (NavRoute) -> Unit,
  onBranchSaved: (branchId: String, setActive: Boolean) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: BranchBuilderViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is BranchBuilderUiEffect.Navigate -> onNavigate(effect.route)
        is BranchBuilderUiEffect.BranchSaved -> onBranchSaved(effect.branchId, effect.setActive)
        BranchBuilderUiEffect.NavigateBack -> onBack()
      }
    }
  }

  BranchBuilderScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun BranchBuilderScreenContent(
  state: BranchBuilderUiState,
  onEvent: (BranchBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("branch_builder_root"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TextButton(
        onClick = { onEvent(BranchBuilderUiEvent.BackClicked) },
        modifier = Modifier.testTag("branch_builder_back_button"),
      ) {
        Text(text = "Back")
      }
      Text(text = if (state.isEditMode) "Edit Branch" else "New Branch")
      Text(text = "")
    }
    HorizontalDivider()

    val actionError = state.actionError
    if (actionError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 6.dp)
          .testTag("branch_builder_action_error"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = actionError, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(BranchBuilderUiEvent.DismissActionError) }) {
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
      onRetry = { onEvent(BranchBuilderUiEvent.RetryLoad) },
    ) { content ->
      Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
          modifier = Modifier
            .weight(1f)
            .fillMaxWidth()
            .testTag("branch_builder_list"),
          contentPadding = PaddingValues(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item(key = "name_input") {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              OutlinedTextField(
                value = content.name,
                onValueChange = { onEvent(BranchBuilderUiEvent.NameChanged(it)) },
                label = { Text(text = "Branch Name") },
                singleLine = true,
                isError = content.nameError != null,
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("branch_builder_name_input"),
              )
              if (content.nameError != null) {
                Text(
                  text = content.nameError,
                  modifier = Modifier.testTag("branch_builder_name_error"),
                )
              }
              if (content.isEditingActiveBranchCycleNote) {
                Text(
                  text = "Editing active branch: saving syncs pending templates in the open cycle.",
                  modifier = Modifier.testTag("branch_builder_active_cycle_note"),
                )
              }
            }
          }

          item(key = "templates_header") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Ordered Workout Templates (${content.attachedTemplates.size}/7)",
                modifier = Modifier.testTag("branch_builder_templates_header"),
              )
              if (content.templateCountError != null) {
                Text(
                  text = content.templateCountError,
                  modifier = Modifier.testTag("branch_builder_template_count_error"),
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                OutlinedButton(
                  onClick = { onEvent(BranchBuilderUiEvent.OpenAttachTemplateDialog) },
                  enabled = content.canAddMoreTemplates,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("branch_builder_add_existing_button"),
                ) {
                  Text(text = "+ Add Existing Template")
                }
                OutlinedButton(
                  onClick = { onEvent(BranchBuilderUiEvent.CreateNewTemplateClicked) },
                  enabled = content.canAddMoreTemplates,
                  modifier = Modifier
                    .weight(1f)
                    .testTag("branch_builder_create_template_button"),
                ) {
                  Text(text = "+ Create New Template")
                }
              }
            }
          }

          if (content.attachedTemplates.isEmpty()) {
            item(key = "empty_attached") {
              Text(
                text = "No templates attached yet.",
                modifier = Modifier.testTag("branch_builder_empty_templates"),
              )
            }
          } else {
            itemsIndexed(
              content.attachedTemplates,
              key = { _, row -> row.templateId },
            ) { idx, row ->
              BranchBuilderTemplateRowCard(
                row = row,
                index = idx,
                totalCount = content.attachedTemplates.size,
                onEvent = onEvent,
              )
            }
          }

          item(key = "focus_overrides") {
            BranchFocusOverridesSection(
              focusOverrides = content.focusOverrides,
              onFocusChanged = { muscle, priority ->
                onEvent(BranchBuilderUiEvent.FocusOverrideChanged(muscle, priority))
              },
            )
          }

          item(key = "balance_preview") {
            BranchBalancePreviewSection(
              preview = content.balancePreview,
              onSuggestionClick = { suggestion ->
                onEvent(BranchBuilderUiEvent.SuggestionClicked(suggestion))
              },
            )
          }
        }

        HorizontalDivider()
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { onEvent(BranchBuilderUiEvent.SaveClicked(setActive = false)) },
            enabled = content.isSaveEnabled,
            modifier = Modifier
              .weight(1f)
              .testTag("branch_builder_save_button"),
          ) {
            Text(text = "Save Branch")
          }
          Button(
            onClick = { onEvent(BranchBuilderUiEvent.SaveClicked(setActive = true)) },
            enabled = content.isSaveEnabled,
            modifier = Modifier
              .weight(1f)
              .testTag("branch_builder_save_activate_button"),
          ) {
            Text(text = "Save & Activate")
          }
        }
      }
    }
  }

  val successContent = (state.loadState as? UiLoadState.Success)?.data
  if (state.isAttachTemplateDialogOpen && successContent != null) {
    AttachTemplateDialog(
      options = successContent.availableTemplatesToAttach,
      onSelect = { templateId ->
        onEvent(BranchBuilderUiEvent.AttachTemplateSelected(templateId))
      },
      onCreateNew = {
        onEvent(BranchBuilderUiEvent.DismissAttachTemplateDialog)
        onEvent(BranchBuilderUiEvent.CreateNewTemplateClicked)
      },
      onDismiss = { onEvent(BranchBuilderUiEvent.DismissAttachTemplateDialog) },
    )
  }

  if (state.showDiscardConfirmation) {
    ConfirmationDialog(
      title = "Discard Unsaved Changes?",
      body = "You have unsaved branch edits. Discard them and go back?",
      confirmLabel = "Discard",
      isDestructive = true,
      tagPrefix = "branch_builder_discard_dialog",
      onConfirm = { onEvent(BranchBuilderUiEvent.ConfirmDiscard) },
      onDismiss = { onEvent(BranchBuilderUiEvent.DismissDiscard) },
    )
  }
}
