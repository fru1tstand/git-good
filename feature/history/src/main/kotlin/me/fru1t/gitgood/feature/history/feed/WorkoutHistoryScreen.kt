package me.fru1t.gitgood.feature.history.feed

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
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
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.components.HoloDeckTabBar
import me.fru1t.gitgood.core.ui.components.HoloDeckTabItem
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.holoTabPopInTransition
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Stateful Hilt-backed route for Workout History Feed, Calendar, & Graph (`View 21`). */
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
      if (event == Lifecycle.Event.ON_START) viewModel.onEvent(WorkoutHistoryUiEvent.Refresh)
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

  WorkoutHistoryScreen(state = state, onEvent = viewModel::onEvent, modifier = modifier)
}

/** Stateless UI for Workout History Feed, Calendar, & Graph (`View 21`). */
@Composable
fun WorkoutHistoryScreen(
  state: WorkoutHistoryUiState,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val tabs = remember(colors) {
    listOf(
      HoloDeckTabItem(HistoryViewMode.FEED.name, "Feed", colors.commit, "history_mode_feed", GitGoodIconType.TAB_FEED),
      HoloDeckTabItem(HistoryViewMode.CALENDAR.name, "Calendar", colors.xp, "history_mode_calendar", GitGoodIconType.TAB_CALENDAR),
      HoloDeckTabItem(HistoryViewMode.GRAPH.name, "Graph", colors.legendary, "history_mode_graph", GitGoodIconType.TAB_GRAPH),
    )
  }

  Scaffold(
    containerColor = colors.canvas,
    modifier = modifier.fillMaxSize().testTag("workout_history_screen"),
  ) { innerPadding ->
    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
      GitGoodTopHeader(
        title = if (state.pickerMode) "Pick Workout to Copy" else "Workout History",
        onBackClick = { onEvent(WorkoutHistoryUiEvent.CloseClicked) },
        backButtonTestTag = "history_close_button",
        titleTestTag = "history_header_title",
        actions = { if (!state.pickerMode) HistoryHeaderOverflowMenu(onEvent = onEvent) },
      )

      HoloDeckTabBar(
        tabs = tabs,
        selectedTabId = state.viewMode.name,
        onSelectTab = { id ->
          HistoryViewMode.entries.firstOrNull { it.name == id }?.let {
            onEvent(WorkoutHistoryUiEvent.SelectViewMode(it))
          }
        },
        compact = true,
        modifier = Modifier
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp)
          .testTag("history_mode_tabs"),
      )

      if (state.viewMode == HistoryViewMode.FEED) {
        HistoryFilterBar(filter = state.filter, branchOptions = state.branchOptions, onEvent = onEvent)
        HorizontalDivider(color = colors.border)
      }

      val actionError = (state.loadState as? UiLoadState.Success)?.data?.actionError
      if (actionError != null) {
        ObsidianCard(
          containerColor = colors.roughDaySurface,
          borderColor = colors.roughDayBorder.copy(alpha = 0.45f),
          contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
          modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
            .testTag("history_action_error_banner"),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = actionError, style = typography.bodyMd, color = colors.roughDayInk, modifier = Modifier.weight(1f))
            TextButton(onClick = { onEvent(WorkoutHistoryUiEvent.DismissActionError) }) {
              Text(text = "Dismiss", style = typography.labelSm, color = colors.xpHi)
            }
          }
        }
      }

      AnimatedContent(
        targetState = state.viewMode,
        transitionSpec = { holoTabPopInTransition(density) },
        label = "history_mode_transition",
        modifier = Modifier.weight(1f).fillMaxWidth(),
      ) { mode ->
        StateHost(
          state = state.loadState,
          modifier = Modifier.fillMaxSize(),
          onRetry = { onEvent(WorkoutHistoryUiEvent.RetryLoad) },
          onEmptyAction = {
            if (state.filter.hasActiveFilters) {
              onEvent(WorkoutHistoryUiEvent.ClearAllFilters)
            } else {
              onEvent(WorkoutHistoryUiEvent.LogPastWorkoutClicked)
            }
          },
        ) { content ->
          when (mode) {
            HistoryViewMode.FEED -> HistoryFeedList(content = content, onEvent = onEvent)
            HistoryViewMode.CALENDAR -> HistoryCalendarPane(content = content, onEvent = onEvent)
            HistoryViewMode.GRAPH -> HistoryGraphPane(content = content, onEvent = onEvent)
          }
          content.dayPicker?.let { picker ->
            DayCommitPickerDialog(state = picker, pickerMode = content.pickerMode, onEvent = onEvent)
          }
        }
      }
    }
  }
}

@Composable
private fun HistoryHeaderOverflowMenu(onEvent: (WorkoutHistoryUiEvent) -> Unit) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var expanded by remember { mutableStateOf(false) }

  Box {
    Surface(
      onClick = { expanded = true },
      shape = RoundedCornerShape(GitGoodRadii.sm),
      color = colors.card,
      border = BorderStroke(1.dp, colors.borderStrong),
      modifier = Modifier.size(44.dp).testTag("history_header_overflow_trigger"),
    ) {
      Box(contentAlignment = Alignment.Center) {
        GitGoodIcon(icon = GitGoodIconType.MORE_VERT, contentDescription = "More history actions", tint = colors.inkPrimary, size = 20.dp)
      }
    }
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }, containerColor = colors.elevated) {
      DropdownMenuItem(
        text = { Text(text = "Log Past Workout", style = typography.bodyMd, color = colors.inkPrimary) },
        onClick = { expanded = false; onEvent(WorkoutHistoryUiEvent.LogPastWorkoutClicked) },
        modifier = Modifier.testTag("history_menu_log_past"),
      )
      DropdownMenuItem(
        text = { Text(text = "Import FitNotes", style = typography.bodyMd, color = colors.inkPrimary) },
        onClick = { expanded = false; onEvent(WorkoutHistoryUiEvent.ImportFitNotesClicked) },
        modifier = Modifier.testTag("history_menu_import_fitnotes"),
      )
      DropdownMenuItem(
        text = { Text(text = "Past Rewinds", style = typography.bodyMd, color = colors.inkPrimary) },
        onClick = { expanded = false; onEvent(WorkoutHistoryUiEvent.PastRewindsClicked) },
        modifier = Modifier.testTag("history_menu_past_rewinds"),
      )
    }
  }
}
