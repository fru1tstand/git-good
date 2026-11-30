package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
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
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState

/** Stateful Hilt-backed route for Workout History Feed & Calendar (`View 21`). */
@Composable
fun WorkoutHistoryRoute(
  onNavigate: (NavRoute) -> Unit,
  onCommitPicked: (commitId: String) -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
  viewModel: WorkoutHistoryViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()
  val lifecycleOwner = LocalLifecycleOwner.current

  DisposableEffect(lifecycleOwner) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_START) {
        viewModel.onEvent(WorkoutHistoryUiEvent.Refresh)
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is WorkoutHistoryUiEffect.Navigate -> onNavigate(effect.route)
        is WorkoutHistoryUiEffect.ReturnPickedCommitId -> onCommitPicked(effect.commitId)
        WorkoutHistoryUiEffect.NavigateBack -> onNavigateBack()
      }
    }
  }

  WorkoutHistoryScreen(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

/** Stateless structural UI for Workout History Feed & Calendar (`View 21`). */
@Composable
fun WorkoutHistoryScreen(
  state: WorkoutHistoryUiState,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier
      .fillMaxSize()
      .testTag("workout_history_screen"),
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding),
    ) {
      HistoryHeaderBar(state = state, onEvent = onEvent)

      if (!state.pickerMode) {
        HistoryEntryActionRow(onEvent = onEvent)
      }

      HistoryFilterBar(
        filter = state.filter,
        branchOptions = state.branchOptions,
        onEvent = onEvent,
      )
      HorizontalDivider()

      val successData = (state.loadState as? UiLoadState.Success)?.data
      val actionError = successData?.actionError
      if (actionError != null) {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("history_action_error_banner"),
        ) {
          Row(
            modifier = Modifier
              .fillMaxWidth()
              .padding(10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = actionError, modifier = Modifier.weight(1f))
            TextButton(onClick = { onEvent(WorkoutHistoryUiEvent.DismissActionError) }) {
              Text(text = "Dismiss")
            }
          }
        }
      }

      StateHost(
        state = state.loadState,
        modifier = Modifier.weight(1f),
        onRetry = { onEvent(WorkoutHistoryUiEvent.RetryLoad) },
        onEmptyAction = {
          if (state.filter.hasActiveFilters) {
            onEvent(WorkoutHistoryUiEvent.ClearAllFilters)
          } else {
            onEvent(WorkoutHistoryUiEvent.LogPastWorkoutClicked)
          }
        },
      ) { content ->
        when (content.viewMode) {
          HistoryViewMode.FEED -> HistoryFeedList(content = content, onEvent = onEvent)
          HistoryViewMode.CALENDAR -> HistoryCalendarPane(content = content, onEvent = onEvent)
        }

        val picker = content.dayPicker
        if (picker != null) {
          DayCommitPickerDialog(
            state = picker,
            pickerMode = content.pickerMode,
            onEvent = onEvent,
          )
        }
      }
    }
  }
}

@Composable
private fun HistoryHeaderBar(
  state: WorkoutHistoryUiState,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = if (state.pickerMode) "Pick Workout to Copy" else "Workout History",
      modifier = Modifier.testTag("history_header_title"),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
      FilterChip(
        selected = state.viewMode == HistoryViewMode.FEED,
        onClick = { onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.FEED)) },
        label = { Text(text = "Feed") },
        modifier = Modifier.testTag("history_mode_feed"),
      )
      FilterChip(
        selected = state.viewMode == HistoryViewMode.CALENDAR,
        onClick = { onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.CALENDAR)) },
        label = { Text(text = "Calendar") },
        modifier = Modifier.testTag("history_mode_calendar"),
      )
      TextButton(
        onClick = { onEvent(WorkoutHistoryUiEvent.CloseClicked) },
        modifier = Modifier.testTag("history_close_button"),
      ) {
        Text(text = "Back")
      }
    }
  }
}

@Composable
private fun HistoryEntryActionRow(
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
) {
  Row(
    modifier = Modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Button(
      onClick = { onEvent(WorkoutHistoryUiEvent.LogPastWorkoutClicked) },
      modifier = Modifier
        .weight(1f)
        .testTag("history_log_past_button"),
    ) {
      Text(text = "+ Log Past Workout")
    }
    OutlinedButton(
      onClick = { onEvent(WorkoutHistoryUiEvent.ImportFitNotesClicked) },
      modifier = Modifier
        .weight(1f)
        .testTag("history_import_fitnotes_button"),
    ) {
      Text(text = "Import FitNotes")
    }
    TextButton(
      onClick = { onEvent(WorkoutHistoryUiEvent.RecoveryWindowsClicked) },
      modifier = Modifier.testTag("history_recovery_button"),
    ) {
      Text(text = "Recovery")
    }
  }
}
