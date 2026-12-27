package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxSize()
      .background(colors.canvas)
      .testTag("branch_builder_root"),
  ) {
    GitGoodTopHeader(
      title = if (state.isEditMode) "Edit Rotation" else "New Rotation",
      onBackClick = { onEvent(BranchBuilderUiEvent.BackClicked) },
      backButtonTestTag = "branch_builder_back_button",
      titleTestTag = "branch_builder_header_title",
    )

    val actionError = state.actionError
    if (actionError != null) {
      ObsidianCard(
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
          .testTag("branch_builder_action_error"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = actionError,
            style = typography.bodyMd,
            color = colors.inkPrimary,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = { onEvent(BranchBuilderUiEvent.DismissActionError) }) {
            Text(text = "Dismiss", style = typography.labelSm, color = colors.inkPrimary)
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
          contentPadding = PaddingValues(
            horizontal = GitGoodSpacing.screenHorizontal,
            vertical = 12.dp,
          ),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          item(key = "name_input") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              OutlinedTextField(
                value = content.name,
                onValueChange = { onEvent(BranchBuilderUiEvent.NameChanged(it)) },
                label = { Text(text = "Name (Required)") },
                singleLine = true,
                isError = false,
                shape = RoundedCornerShape(GitGoodRadii.md),
                textStyle = typography.bodyMd,
                colors = OutlinedTextFieldDefaults.colors(
                  focusedBorderColor = colors.xp,
                  unfocusedBorderColor = colors.borderStrong,
                  focusedContainerColor = colors.card,
                  unfocusedContainerColor = colors.card,
                  focusedTextColor = colors.inkPrimary,
                  unfocusedTextColor = colors.inkPrimary,
                  focusedLabelColor = colors.xp,
                  unfocusedLabelColor = colors.inkSecondary,
                  cursorColor = colors.xp,
                ),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("branch_builder_name_input"),
              )
              if (content.isEditingActiveBranchCycleNote) {
                Text(
                  text = "Editing active rotation: saving syncs pending workouts in the open cycle.",
                  style = typography.labelSm,
                  color = colors.inkSecondary,
                  modifier = Modifier.testTag("branch_builder_active_cycle_note"),
                )
              }
            }
          }

          item(key = "workouts_card") {
            BranchWorkoutsCard(
              attachedTemplates = content.attachedTemplates,
              canAddMore = content.canAddMoreTemplates,
              onEvent = onEvent,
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

        HorizontalDivider(color = colors.border)
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .background(colors.canvas)
            .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = { onEvent(BranchBuilderUiEvent.SaveClicked(setActive = false)) },
            enabled = content.isSaveEnabled,
            shape = RoundedCornerShape(GitGoodRadii.md),
            border = BorderStroke(
              width = 1.dp,
              color = if (content.isSaveEnabled) colors.borderStrong else colors.border,
            ),
            colors = ButtonDefaults.outlinedButtonColors(
              containerColor = colors.card,
              contentColor = colors.inkPrimary,
              disabledContainerColor = colors.completed,
              disabledContentColor = colors.inkMuted,
            ),
            modifier = Modifier
              .weight(1f)
              .defaultMinSize(minHeight = 44.dp)
              .testTag("branch_builder_save_button"),
          ) {
            Text(
              text = "Save Rotation",
              style = typography.labelSm,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Button(
            onClick = { onEvent(BranchBuilderUiEvent.SaveClicked(setActive = true)) },
            enabled = content.isSaveEnabled,
            shape = RoundedCornerShape(GitGoodRadii.md),
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.commit,
              contentColor = colors.inkInverse,
              disabledContainerColor = colors.interactive,
              disabledContentColor = colors.inkMuted,
            ),
            modifier = Modifier
              .weight(1f)
              .defaultMinSize(minHeight = 44.dp)
              .testTag("branch_builder_save_activate_button"),
          ) {
            Text(
              text = "Save & Activate",
              style = typography.labelSm,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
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
      body = "You have unsaved rotation edits. Discard them and go back?",
      confirmLabel = "Discard",
      isDestructive = true,
      tagPrefix = "branch_builder_discard_dialog",
      onConfirm = { onEvent(BranchBuilderUiEvent.ConfirmDiscard) },
      onDismiss = { onEvent(BranchBuilderUiEvent.DismissDiscard) },
    )
  }
}
