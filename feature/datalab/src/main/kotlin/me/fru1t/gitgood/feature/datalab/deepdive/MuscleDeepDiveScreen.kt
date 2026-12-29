package me.fru1t.gitgood.feature.datalab.deepdive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import me.fru1t.gitgood.core.ui.ModalScrimScaffold
import me.fru1t.gitgood.core.ui.ScrimDismissBehavior
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState

@Composable
fun MuscleDeepDiveRoute(
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: MuscleDeepDiveViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is MuscleDeepDiveUiEffect.Navigate -> onNavigate(effect.route)
        MuscleDeepDiveUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  MuscleDeepDiveContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun MuscleDeepDiveContentView(
  state: MuscleDeepDiveUiState,
  onEvent: (MuscleDeepDiveUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val successContent = (state.loadState as? UiLoadState.Success)?.data
  Box(
    modifier = modifier
      .fillMaxSize()
      .testTag("datalab_deepdive_root"),
  ) {
    Column(modifier = Modifier.fillMaxSize()) {
      MuscleDeepDiveTopBar(
        selectedMuscle = successContent?.selectedMuscle,
        onEvent = onEvent,
      )

      state.actionErrorMessage?.let { err ->
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("datalab_deepdive_error_banner"),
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
              onClick = { onEvent(MuscleDeepDiveUiEvent.DismissActionError) },
              modifier = Modifier.testTag("datalab_deepdive_error_dismiss"),
            ) {
              Text(text = "Dismiss")
            }
          }
        }
      }

      StateHost(
        state = state.loadState,
        modifier = Modifier.fillMaxSize(),
        onRetry = { onEvent(MuscleDeepDiveUiEvent.RetryObserve) },
      ) { content ->
        Column(modifier = Modifier.fillMaxSize()) {
          MuscleSwitcherRow(
            selectedMuscle = content.selectedMuscle,
            onSelectMuscle = { onEvent(MuscleDeepDiveUiEvent.SelectMuscle(it)) },
          )
          DeepDiveTabRow(
            activeTab = content.activeTab,
            onSelectTab = { onEvent(MuscleDeepDiveUiEvent.SelectTab(it)) },
          )
          when (content.activeTab) {
            DeepDiveTab.MUSCLE_OVERVIEW -> MuscleOverviewList(content = content, onEvent = onEvent)
            DeepDiveTab.PER_EXERCISE -> PerExerciseSubTabList(content = content, onEvent = onEvent)
          }
        }
      }
    }

    if (successContent != null && successContent.isCalibrationInspectorOpen) {
      ModalScrimScaffold(
        title = "Calibration Inspector — ${MuscleDeepDiveUiMapper.formatMuscleName(successContent.selectedMuscle)}",
        onDismiss = { onEvent(MuscleDeepDiveUiEvent.OpenCalibrationInspector(false)) },
        dismissBehavior = ScrimDismissBehavior.CLOSE,
        modifier = Modifier.testTag("datalab_deepdive_calibration_scrim"),
      ) {
        CalibrationInspectorBody(
          inspector = successContent.calibrationInspector,
          isSubmitting = successContent.isSubmitting,
          onEvent = onEvent,
        )
      }
    }
  }
}
