package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.fru1t.gitgood.core.contracts.nav.NavRoute
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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
      GitGoodTopHeader(
        title = if (state.pickerMode) "Pick Workout to Copy" else "Workout History",
        onBackClick = { onEvent(WorkoutHistoryUiEvent.CloseClicked) },
        backButtonTestTag = "history_close_button",
        titleTestTag = "history_header_title",
        actions = {
          HistoryViewModePill(
            label = "Feed",
            isSelected = state.viewMode == HistoryViewMode.FEED,
            onClick = { onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.FEED)) },
            testTag = "history_mode_feed",
          )
          HistoryViewModePill(
            label = "Calendar",
            isSelected = state.viewMode == HistoryViewMode.CALENDAR,
            onClick = { onEvent(WorkoutHistoryUiEvent.SelectViewMode(HistoryViewMode.CALENDAR)) },
            testTag = "history_mode_calendar",
          )
        },
      )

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
            .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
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
private fun HistoryViewModePill(
  label: String,
  isSelected: Boolean,
  onClick: () -> Unit,
  testTag: String,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(GitGoodRadii.full),
    color = if (isSelected) colors.xpSoftFill else colors.card,
    border = BorderStroke(1.dp, if (isSelected) colors.xpSoftBorder else colors.borderStrong),
    modifier = Modifier
      .heightIn(min = 36.dp)
      .semantics { selected = isSelected }
      .testTag(testTag),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = typography.labelSm,
        color = if (isSelected) colors.xpHi else colors.inkSecondary,
        maxLines = 1,
      )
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
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp),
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
