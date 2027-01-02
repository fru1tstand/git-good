package me.fru1t.gitgood.feature.workout.station

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun StationPresetRoute(
  onCompletedWithSnapshot: (resultKey: String, snapshotJson: String, presetId: String?) -> Unit,
  onDismiss: () -> Unit,
  onShowMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: StationPresetViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is StationPresetUiEffect.CompletedWithSnapshot ->
          onCompletedWithSnapshot(effect.resultKey, effect.snapshotJson, effect.presetId)
        StationPresetUiEffect.Dismissed -> onDismiss()
        is StationPresetUiEffect.ShowMessage -> onShowMessage(effect.message)
      }
    }
  }

  StationPresetScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun StationPresetScreenContent(
  state: StationPresetUiState,
  onEvent: (StationPresetUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var dismissSignal by remember { mutableIntStateOf(0) }
  val content = (state.loadState as? UiLoadState.Success)?.data

  val title = when (content?.activeView) {
    StationSheetView.PICKER -> when (content.mode) {
      StationSheetMode.DRAFT_APPLY -> "Pick Station (Draft)"
      StationSheetMode.DEFAULT_PICK -> "Pick Default Station"
      StationSheetMode.LIBRARY_MANAGE -> "Pick Station"
    }
    StationSheetView.MANAGE -> "Manage Stations"
    StationSheetView.EDITOR -> if (content.editingPresetId != null) "Edit Station" else "New Station"
    null -> "Station Presets"
  }

  BackHandler(enabled = true) {
    when {
      content?.pendingUsageConfirm != null -> onEvent(StationPresetUiEvent.DismissUsageConfirmClicked)
      content?.activeView == StationSheetView.EDITOR -> onEvent(StationPresetUiEvent.CancelEditorClicked)
      content?.activeView == StationSheetView.MANAGE && content.canReturnToPicker ->
        onEvent(StationPresetUiEvent.BackToPickerClicked)
      else -> dismissSignal++
    }
  }

  ModalScrimScaffold(
    dismissBehavior = ScrimDismissBehavior.CANCEL,
    dismissSignal = dismissSignal,
    showDismissButton = content?.activeView != StationSheetView.EDITOR,
    onDismiss = { onEvent(StationPresetUiEvent.DismissClicked) },
    modifier = modifier.testTag("station_preset_sheet"),
    header = {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = title,
          style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
          color = colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f),
        )
        when (content?.activeView) {
          StationSheetView.PICKER -> {
            ObsidianActionButton(
              label = "Manage",
              onClick = { onEvent(StationPresetUiEvent.OpenManageClicked) },
              size = ObsidianButtonSize.COMPACT,
              leadingIcon = GitGoodIconType.SETTINGS,
              modifier = Modifier.testTag("station_manage_button"),
            )
          }
          StationSheetView.MANAGE -> {
            if (content.canReturnToPicker) {
              ObsidianActionButton(
                label = "Picker",
                onClick = { onEvent(StationPresetUiEvent.BackToPickerClicked) },
                size = ObsidianButtonSize.COMPACT,
                leadingIcon = GitGoodIconType.ARROW_BACK,
                modifier = Modifier.testTag("station_back_to_picker_button"),
              )
            }
          }
          StationSheetView.EDITOR, null -> Unit
        }
      }
    },
    footer = {
      if (content != null) {
        StationSheetFooter(content = content, onEvent = onEvent)
      }
    },
  ) {
    StateHost(
      state = state.loadState,
      onRetry = { onEvent(StationPresetUiEvent.RetryLoad) },
    ) { loaded ->
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        loaded.submitError?.let {
          Text(
            text = it,
            style = typography.labelSm,
            color = colors.destructive,
            modifier = Modifier.testTag("station_submit_error"),
          )
        }
        when (loaded.activeView) {
          StationSheetView.PICKER,
          StationSheetView.MANAGE -> {
            StationPickerAndManageBody(content = loaded, onEvent = onEvent)
          }
          StationSheetView.EDITOR -> {
            StationEditorSection(content = loaded, onEvent = onEvent)
          }
        }
      }
    }
  }

  content?.pendingUsageConfirm?.let { dialog ->
    StationUsageConfirmDialog(
      dialog = dialog,
      onConfirm = { onEvent(StationPresetUiEvent.ConfirmUsageActionClicked) },
      onDismiss = { onEvent(StationPresetUiEvent.DismissUsageConfirmClicked) },
    )
  }
}

@Composable
private fun StationSheetFooter(
  content: StationPresetContent,
  onEvent: (StationPresetUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val hasEditorError = content.pulleyRatioError != null ||
    content.baseWeightError != null ||
    content.incrementStepError != null

  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (content.activeView != StationSheetView.MANAGE) {
      TextButton(
        onClick = {
          val ev = if (content.activeView == StationSheetView.EDITOR) {
            StationPresetUiEvent.CancelEditorClicked
          } else {
            StationPresetUiEvent.DismissClicked
          }
          onEvent(ev)
        },
        enabled = !content.isSaving,
        modifier = Modifier.weight(1f).testTag("station_cancel_button"),
      ) {
        Text("Cancel", style = typography.labelSm, color = colors.inkSecondary)
      }
    }

    val primaryLabel = when (content.activeView) {
      StationSheetView.PICKER -> when (content.mode) {
        StationSheetMode.DRAFT_APPLY -> "Apply to Draft"
        StationSheetMode.DEFAULT_PICK -> "Select Station"
        StationSheetMode.LIBRARY_MANAGE -> "Select Station"
      }
      StationSheetView.MANAGE -> "Done"
      StationSheetView.EDITOR -> if (content.editingPresetId != null) "Update Station" else "Save Station"
    }
    val primaryEnabled = when (content.activeView) {
      StationSheetView.PICKER -> !content.isSaving && content.selectedPresetId != null
      StationSheetView.MANAGE -> !content.isSaving
      StationSheetView.EDITOR -> !content.isSaving && !hasEditorError
    }
    val primaryColors = if (content.activeView == StationSheetView.MANAGE) {
      ObsidianActionButtonDefaults.secondary()
    } else {
      ObsidianActionButtonDefaults.softAccent()
    }

    ObsidianActionButton(
      label = primaryLabel,
      onClick = { onEvent(StationPresetUiEvent.ApplyOrDoneClicked) },
      enabled = primaryEnabled,
      size = ObsidianButtonSize.CARD,
      colors = primaryColors,
      modifier = Modifier.weight(1f).testTag("station_apply_button"),
    )
  }
}
