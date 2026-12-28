package me.fru1t.gitgood.feature.branches.builder

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.DurationPickerDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.AddExerciseMuscleCard
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.MuscleSlotCard
import me.fru1t.gitgood.core.ui.components.ObsidianCard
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
  val successContent = (state.loadState as? UiLoadState.Success)?.data

  BackHandler { onEvent(TemplateBuilderUiEvent.BackClicked) }
  BackHandler(enabled = state.isSettingsDrawerOpen) {
    onEvent(TemplateBuilderUiEvent.CloseSettingsDrawer)
  }
  BackHandler(enabled = state.editingItemLocalId != null) {
    onEvent(TemplateBuilderUiEvent.CloseItemConfigSheet)
  }
  BackHandler(enabled = state.restPickerItemLocalId != null) {
    onEvent(TemplateBuilderUiEvent.ItemRestPickerDismissed)
  }
  BackHandler(enabled = state.showDiscardConfirmation) {
    onEvent(TemplateBuilderUiEvent.DismissDiscard)
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("template_builder_root"),
  ) {
    Scaffold(
      containerColor = colors.canvas,
      contentColor = colors.inkPrimary,
      topBar = {
        GitGoodTopHeader(
          title = if (state.isEditMode) "Edit Workout" else "New Workout",
          onBackClick = { onEvent(TemplateBuilderUiEvent.BackClicked) },
          backButtonTestTag = "template_builder_back_button",
          titleTestTag = "template_builder_header_title",
        )
      },
      bottomBar = {
        if (successContent != null) {
          TemplateBuilderFooterBar(
            content = successContent,
            isDrawerOpen = state.isSettingsDrawerOpen,
            onOpenDrawer = { onEvent(TemplateBuilderUiEvent.OpenSettingsDrawer) },
          )
        }
      },
    ) { innerPadding ->
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(innerPadding),
      ) {
        val actionError = state.actionError
        if (actionError != null) {
          ObsidianCard(
            containerColor = colors.destructiveSoftFill,
            borderColor = colors.destructiveSoftBorder,
            cornerRadius = GitGoodRadii.md,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            modifier = Modifier
              .fillMaxWidth()
              .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
              .testTag("template_builder_action_error"),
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
              TextButton(onClick = { onEvent(TemplateBuilderUiEvent.DismissActionError) }) {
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
          onRetry = { onEvent(TemplateBuilderUiEvent.RetryLoad) },
        ) { content ->
          val supersetSlotByGroupId = remember(content.items) {
            val map = LinkedHashMap<String, Int>()
            var seq = 0
            content.items.forEach { item ->
              val gid = item.supersetGroupId
              if (gid != null && !map.containsKey(gid)) {
                map[gid] = seq++
              }
            }
            map
          }

          LazyColumn(
            modifier = Modifier
              .fillMaxSize()
              .testTag("template_builder_list"),
            contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            itemsIndexed(content.items, key = { _, item -> item.localId }) { _, item ->
              if (item.itemType == TemplateItemType.MUSCLE_SLOT) {
                MuscleSlotCard(
                  muscle = item.slotMajorMuscle ?: MajorMuscleGroup.CHEST,
                  targetWorkingSets = item.targetSetCount,
                  showAutoFill = false,
                  onPickExercise = { onEvent(TemplateBuilderUiEvent.ReplaceMuscleSlotClicked(item.localId)) },
                  onAutoFill = {},
                  onRemove = { onEvent(TemplateBuilderUiEvent.ItemRemoved(item.localId)) },
                  onCardClick = { onEvent(TemplateBuilderUiEvent.OpenItemConfigSheet(item.localId)) },
                  tagPrefix = "template_builder_slot_${item.localId}",
                )
              } else {
                TemplateBuilderSectionBlock(
                  item = item,
                  supersetSlotIndex = item.supersetGroupId?.let { supersetSlotByGroupId[it] } ?: 0,
                  onEvent = onEvent,
                )
              }
            }

            item(key = "add_exercise_card") {
              AddExerciseMuscleCard(
                onMuscleClick = { onEvent(TemplateBuilderUiEvent.QuickAddMuscleSlot(it)) },
                onSearchAllClick = { onEvent(TemplateBuilderUiEvent.AddExerciseOrSlotClicked) },
                highlightedMuscles = content.targetedMuscles.toSet(),
                tagPrefix = "template_builder_add_exercise_card",
              )
            }
          }
        }
      }
    }

    if (state.isSettingsDrawerOpen && successContent != null) {
      TemplateBuilderFooterDrawer(
        content = successContent,
        activeTab = state.activeBalanceTab,
        isSubmitting = state.isSubmitting,
        onEvent = onEvent,
      )
    }

    val editingId = state.editingItemLocalId
    val editingIndex = if (editingId != null && successContent != null) {
      successContent.items.indexOfFirst { it.localId == editingId }
    } else {
      -1
    }
    if (editingIndex >= 0 && successContent != null) {
      TemplateBuilderExerciseSheet(
        item = successContent.items[editingIndex],
        index = editingIndex,
        totalCount = successContent.items.size,
        onEvent = onEvent,
      )
    }

    if (state.restPickerItemLocalId != null) {
      DurationPickerDialog(
        initialSeconds = state.restPickerInitialSeconds,
        title = "Item Rest Override",
        tagPrefix = "template_builder_rest_dialog",
        onConfirm = { seconds -> onEvent(TemplateBuilderUiEvent.ItemRestOverrideConfirmed(seconds)) },
        onDismiss = { onEvent(TemplateBuilderUiEvent.ItemRestPickerDismissed) },
      )
    }

    if (state.showDiscardConfirmation) {
      ConfirmationDialog(
        title = "Discard Unsaved Changes?",
        body = "You have unsaved workout edits. Discard them and go back?",
        confirmLabel = "Discard",
        isDestructive = true,
        tagPrefix = "template_builder_discard_dialog",
        onConfirm = { onEvent(TemplateBuilderUiEvent.ConfirmDiscard) },
        onDismiss = { onEvent(TemplateBuilderUiEvent.DismissDiscard) },
      )
    }
  }
}
