package me.fru1t.gitgood.feature.today.hub

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.contracts.nav.SettingsSection
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState

@Composable
fun TodayHubRoute(
  onNavigate: (NavRoute) -> Unit,
  modifier: Modifier = Modifier,
  viewModel: TodayHubViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_START) {
        viewModel.onEvent(TodayHubUiEvent.OnForeground)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is TodayHubUiEffect.Navigate -> onNavigate(effect.route)
      }
    }
  }

  TodayHubContentView(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun TodayHubContentView(
  state: TodayHubUiState,
  onEvent: (TodayHubUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("today_hub_root"),
  ) {
    val catchUpError = state.catchUpErrorMessage
    if (catchUpError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp)
          .testTag("today_catchup_error_banner"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Catch-up issue: $catchUpError",
            modifier = Modifier.weight(1f),
          )
          TextButton(
            onClick = { onEvent(TodayHubUiEvent.RetryCatchUp) },
            modifier = Modifier.testTag("today_catchup_retry"),
          ) {
            Text(text = "Retry")
          }
        }
      }
    }

    val actionError = state.actionErrorMessage
    if (actionError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 4.dp)
          .testTag("today_action_error_banner"),
      ) {
        Row(
          modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = actionError, modifier = Modifier.weight(1f))
          TextButton(
            onClick = { onEvent(TodayHubUiEvent.DismissActionError) },
            modifier = Modifier.testTag("today_action_error_dismiss"),
          ) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    StateHost(
      state = state.loadState,
      modifier = Modifier.fillMaxSize(),
      onRetry = { onEvent(TodayHubUiEvent.RetryObserve) },
      emptyContent = { emptyState ->
        val content = state.emptyContent
        if (content != null) {
          TodayHubBody(
            content = content,
            emptyMessage = emptyState.message,
            onEvent = onEvent,
          )
        } else {
          Column(
            modifier = Modifier
              .fillMaxWidth()
              .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(text = emptyState.message)
            Button(
              onClick = { onEvent(TodayHubUiEvent.PrimaryWorkoutActionClicked) },
              modifier = Modifier.testTag("today_empty_start_workout"),
            ) {
              Text(text = emptyState.actionLabel ?: "Start Workout")
            }
          }
        }
      },
      errorContent = { errorState ->
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Text(
            text = errorState.message,
            modifier = Modifier.testTag("today_error_message"),
          )
          Button(
            onClick = { onEvent(TodayHubUiEvent.RetryObserve) },
            modifier = Modifier.testTag("state_error_retry"),
          ) {
            Text(text = errorState.retryLabel ?: "Retry")
          }
          OutlinedButton(
            onClick = {
              onEvent(
                TodayHubUiEvent.SpokeClicked(
                  NavRoute.Settings(focusSection = SettingsSection.DATA_PORTABILITY),
                ),
              )
            },
            modifier = Modifier.testTag("today_error_restore_settings"),
          ) {
            Text(text = "Restore in Settings")
          }
        }
      },
    ) { content ->
      TodayHubBody(
        content = content,
        emptyMessage = null,
        onEvent = onEvent,
      )
    }
  }
}
