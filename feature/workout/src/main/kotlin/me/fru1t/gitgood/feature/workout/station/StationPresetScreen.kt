package me.fru1t.gitgood.feature.workout.station

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.StationSheetMode
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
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
  val mode = (state.loadState as? UiLoadState.Success)?.data?.mode
  val title = when (mode) {
    StationSheetMode.DRAFT_APPLY -> "Station & Rigging (Draft)"
    StationSheetMode.LIBRARY_MANAGE -> "Manage Station Presets"
    StationSheetMode.DEFAULT_PICK -> "Pick Default Station"
    null -> "Station Preset"
  }

  BackHandler(enabled = true) {
    dismissSignal++
  }

  ModalScrimScaffold(
    title = title,
    dismissBehavior = ScrimDismissBehavior.CANCEL,
    dismissSignal = dismissSignal,
    onDismiss = { onEvent(StationPresetUiEvent.DismissClicked) },
    modifier = modifier.testTag("station_preset_sheet"),
    footer = {
      val content = (state.loadState as? UiLoadState.Success)?.data
      if (content != null) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          TextButton(
            onClick = { onEvent(StationPresetUiEvent.DismissClicked) },
            enabled = !content.isSaving,
            modifier = Modifier.weight(1f).testTag("station_cancel_button"),
          ) { Text("Cancel", style = typography.labelSm, color = colors.inkSecondary) }

          val primaryLabel = when (content.mode) {
            StationSheetMode.DRAFT_APPLY -> "Apply to Draft"
            StationSheetMode.DEFAULT_PICK -> "Select Station"
            StationSheetMode.LIBRARY_MANAGE -> "Done"
          }
          val hasFormError = content.pulleyRatioError != null ||
            content.baseWeightError != null ||
            content.incrementStepError != null
          Button(
            onClick = { onEvent(StationPresetUiEvent.ApplyOrDoneClicked) },
            enabled = !content.isSaving && (content.mode == StationSheetMode.LIBRARY_MANAGE || !hasFormError),
            shape = RoundedCornerShape(GitGoodRadii.sm),
            colors = ButtonDefaults.buttonColors(
              containerColor = colors.xp,
              contentColor = colors.inkInverse,
              disabledContainerColor = colors.interactive,
              disabledContentColor = colors.inkMuted,
            ),
            modifier = Modifier.weight(1f).testTag("station_apply_button"),
          ) { Text(primaryLabel, style = typography.labelSm) }
        }
      }
    },
  ) {
    StateHost(
      state = state.loadState,
      onRetry = { onEvent(StationPresetUiEvent.RetryLoad) },
    ) { content ->
      Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        content.submitError?.let {
          Text(
            text = it,
            style = typography.labelSm,
            color = colors.destructive,
            modifier = Modifier.testTag("station_submit_error"),
          )
        }
        StationSavedPresetsSection(content = content, onEvent = onEvent)
        HorizontalDivider(color = colors.border)
        StationConfigFormSection(content = content, onEvent = onEvent)
        HorizontalDivider(color = colors.border)
        StationEffectiveLoadAndPlatesSection(content = content, onEvent = onEvent)
      }
    }
  }
}
