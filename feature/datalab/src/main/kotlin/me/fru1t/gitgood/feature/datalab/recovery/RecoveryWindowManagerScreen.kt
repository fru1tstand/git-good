package me.fru1t.gitgood.feature.datalab.recovery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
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
import me.fru1t.gitgood.core.model.RecoveryWindowType
import me.fru1t.gitgood.core.ui.ConfirmationDialog
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

@Composable
fun RecoveryWindowManagerRoute(
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: RecoveryWindowManagerViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        RecoveryWindowManagerUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  RecoveryWindowManagerContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun RecoveryWindowManagerContentView(
  state: RecoveryWindowManagerUiState,
  onEvent: (RecoveryWindowManagerUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("recovery_manager_root"),
  ) {
    GitGoodTopHeader(
      title = "Recovery Window Manager",
      onBackClick = { onEvent(RecoveryWindowManagerUiEvent.BackClicked) },
      backButtonTestTag = "recovery_back_button",
    )

    state.actionErrorMessage?.let { err ->
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
          .testTag("recovery_error_banner"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = err, modifier = Modifier.weight(1f))
          TextButton(
            onClick = { onEvent(RecoveryWindowManagerUiEvent.DismissActionError) },
            modifier = Modifier.testTag("recovery_error_dismiss"),
          ) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
      onRetry = { onEvent(RecoveryWindowManagerUiEvent.RetryObserve) },
      emptyContent = { emptyState ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(text = emptyState.message)
          QuickCreateRecoveryActions(onEvent = onEvent)
          state.emptyContent?.let { emptyData ->
            LayoffReentryCard(status = emptyData.layoffReentry)
          }
        }
      },
    ) { content ->
      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("recovery_manager_list"),
        contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        item(key = "quick_create") {
          QuickCreateRecoveryActions(onEvent = onEvent)
        }

        content.focusedCheckinWindow?.let { focused ->
          item(key = "focused_checkin") {
            InjuryCheckinPromptCard(
              item = focused,
              isFocused = true,
              onEvent = onEvent,
            )
          }
        }

        val otherCheckins = content.pendingCheckinWindows.filterNot {
          it.id == content.focusedCheckinWindow?.id
        }
        if (otherCheckins.isNotEmpty()) {
          item(key = "pending_checkins") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              otherCheckins.forEach { pending ->
                InjuryCheckinPromptCard(
                  item = pending,
                  isFocused = false,
                  onEvent = onEvent,
                )
              }
            }
          }
        }

        content.editorForm?.let { form ->
          item(key = "editor_form") {
            RecoveryWindowEditorCard(
              form = form,
              availableExercises = content.availableExercises,
              minVacationStartDate = content.minVacationStartDate,
              isSubmitting = state.isSubmitting,
              onEvent = onEvent,
            )
          }
        }

        item(key = "layoff_reentry") {
          LayoffReentryCard(status = content.layoffReentry)
        }

        item(key = "active_windows") {
          RecoveryWindowsListSection(
            title = "Active Windows (${content.activeWindows.size})",
            emptyMessage = "No active Deload, Injury, or Vacation windows.",
            windows = content.activeWindows,
            sectionTag = "recovery_active_section",
            onEvent = onEvent,
          )
        }

        if (content.pastWindows.isNotEmpty()) {
          item(key = "past_windows") {
            RecoveryWindowsListSection(
              title = "Past Windows History (${content.pastWindows.size})",
              emptyMessage = "",
              windows = content.pastWindows,
              sectionTag = "recovery_past_section",
              onEvent = onEvent,
            )
          }
        }
      }
    }
  }

  if (state.pendingDeleteWindowId != null) {
    ConfirmationDialog(
      title = "Delete Recovery Window?",
      body = "This deletes the window and recomputes historical baselines and streaks.",
      confirmLabel = "Delete",
      isDestructive = true,
      tagPrefix = "recovery_delete_dialog",
      onConfirm = { onEvent(RecoveryWindowManagerUiEvent.ConfirmDeleteWindow) },
      onDismiss = { onEvent(RecoveryWindowManagerUiEvent.CancelDeleteWindow) },
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun QuickCreateRecoveryActions(
  onEvent: (RecoveryWindowManagerUiEvent) -> Unit,
) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    modifier = Modifier.testTag("recovery_create_actions"),
  ) {
    Button(
      onClick = { onEvent(RecoveryWindowManagerUiEvent.OpenCreateForm(RecoveryWindowType.DELOAD)) },
      modifier = Modifier.testTag("recovery_add_deload"),
    ) {
      Text(text = "+ Start Deload")
    }
    Button(
      onClick = { onEvent(RecoveryWindowManagerUiEvent.OpenCreateForm(RecoveryWindowType.INJURY)) },
      modifier = Modifier.testTag("recovery_add_injury"),
    ) {
      Text(text = "+ Flag Injury / Tweak")
    }
    Button(
      onClick = { onEvent(RecoveryWindowManagerUiEvent.OpenCreateForm(RecoveryWindowType.VACATION)) },
      modifier = Modifier.testTag("recovery_add_vacation"),
    ) {
      Text(text = "+ Log Vacation")
    }
  }
}
