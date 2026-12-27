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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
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
import me.fru1t.gitgood.core.ui.DurationPickerDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun TemplateBuilderRoute(
  onNavigate: (NavRoute) -> Unit,
  onTemplateSaved: (templateId: String) -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: TemplateBuilderViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is TemplateBuilderUiEffect.Navigate -> onNavigate(effect.route)
        is TemplateBuilderUiEffect.TemplateSaved -> onTemplateSaved(effect.templateId)
        TemplateBuilderUiEffect.NavigateBack -> onBack()
      }
    }
  }

  TemplateBuilderScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun TemplateBuilderScreenContent(
  state: TemplateBuilderUiState,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("template_builder_root"),
  ) {
    val saveEnabled = (state.loadState as? UiLoadState.Success)?.data?.isSaveEnabled == true
    GitGoodTopHeader(
      title = if (state.isEditMode) "Edit Workout Template" else "New Workout Template",
      onBackClick = { onEvent(TemplateBuilderUiEvent.BackClicked) },
      backButtonTestTag = "template_builder_back_button",
      actions = {
        Button(
          onClick = { onEvent(TemplateBuilderUiEvent.SaveClicked) },
          enabled = saveEnabled,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          colors = ButtonDefaults.buttonColors(
            containerColor = colors.commit,
            contentColor = colors.inkInverse,
            disabledContainerColor = colors.interactive,
            disabledContentColor = colors.inkMuted,
          ),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier.testTag("template_builder_save_button"),
        ) {
          Text(
            text = if (state.isSubmitting) "Saving..." else "Save",
            style = typography.labelSm,
          )
        }
      },
    )

    val actionError = state.actionError
    if (actionError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
          .testTag("template_builder_action_error"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(10.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = actionError, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(TemplateBuilderUiEvent.DismissActionError) }) {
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
      onRetry = { onEvent(TemplateBuilderUiEvent.RetryLoad) },
    ) { content ->
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("template_builder_list"),
        contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "header") {
          TemplateBuilderHeaderSummary(content = content, onEvent = onEvent)
        }

        val validationSummary = content.validationErrorSummary
        if (validationSummary != null) {
          item(key = "validation_summary") {
            Text(
              text = validationSummary,
              modifier = Modifier.testTag("template_builder_validation_summary"),
            )
          }
        }

        item(key = "add_item_cta") {
          OutlinedButton(
            onClick = { onEvent(TemplateBuilderUiEvent.AddExerciseOrSlotClicked) },
            modifier = Modifier
              .fillMaxWidth()
              .testTag("template_builder_add_item_button"),
          ) {
            Text(text = "+ Add Exercise / Muscle Slot")
          }
        }

        if (content.items.isEmpty()) {
          item(key = "empty_items_hint") {
            Text(
              text = "No items yet. Tap '+ Add Exercise / Muscle Slot' to add exercises or muscle slots.",
              modifier = Modifier.testTag("template_builder_empty_items"),
            )
          }
        } else {
          itemsIndexed(content.items, key = { _, item -> item.localId }) { idx, item ->
            TemplateBuilderItemCard(
              item = item,
              index = idx,
              totalCount = content.items.size,
              onEvent = onEvent,
            )
          }
        }
      }
    }
  }

  if (state.restPickerItemLocalId != null) {
    DurationPickerDialog(
      initialSeconds = state.restPickerInitialSeconds,
      title = "Item Rest Override",
      tagPrefix = "template_builder_rest_dialog",
      onConfirm = { seconds ->
        onEvent(TemplateBuilderUiEvent.ItemRestOverrideConfirmed(seconds))
      },
      onDismiss = { onEvent(TemplateBuilderUiEvent.ItemRestPickerDismissed) },
    )
  }

  if (state.showDiscardConfirmation) {
    ConfirmationDialog(
      title = "Discard Unsaved Changes?",
      body = "You have unsaved template edits. Discard them and go back?",
      confirmLabel = "Discard",
      isDestructive = true,
      tagPrefix = "template_builder_discard_dialog",
      onConfirm = { onEvent(TemplateBuilderUiEvent.ConfirmDiscard) },
      onDismiss = { onEvent(TemplateBuilderUiEvent.DismissDiscard) },
    )
  }
}
