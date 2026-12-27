package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodTopHeader
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
fun ExerciseLibraryRoute(
  onNavigate: (NavRoute) -> Unit,
  onNavigateBack: () -> Unit,
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
  viewModel: ExerciseLibraryViewModel = hiltViewModel(),
) {
  val state by viewModel.uiState.collectAsStateWithLifecycle()

  LaunchedEffect(viewModel) {
    viewModel.effects.collect { effect ->
      when (effect) {
        is ExerciseLibraryUiEffect.Navigate -> onNavigate(effect.route)
        ExerciseLibraryUiEffect.NavigateBack -> onNavigateBack()
        is ExerciseLibraryUiEffect.ShowMessage -> onShowMessage(effect.message)
      }
    }
  }

  ExerciseLibraryScreenContent(
    state = state,
    onEvent = viewModel::onEvent,
    modifier = modifier,
  )
}

@Composable
fun ExerciseLibraryScreenContent(
  state: ExerciseLibraryUiState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("exercise_library_root"),
  ) {
    GitGoodTopHeader(
      title = "Exercise Library",
      onBackClick = { onEvent(ExerciseLibraryUiEvent.BackClicked) },
      backButtonTestTag = "library_back_button",
      actions = {
        OutlinedButton(
          onClick = { onEvent(ExerciseLibraryUiEvent.ManageStationPresetsClicked) },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier
            .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
            .testTag("library_manage_stations_button"),
        ) {
          Text(
            text = "Stations (${state.stationPresetsCount})",
            style = typography.labelSm,
            maxLines = 1,
          )
        }
        Button(
          onClick = { onEvent(ExerciseLibraryUiEvent.CreateExerciseClicked) },
          contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
          modifier = Modifier
            .defaultMinSize(minWidth = 1.dp, minHeight = 36.dp)
            .testTag("library_create_exercise_button"),
        ) {
          Text(
            text = "+ Create Exercise",
            style = typography.labelSm,
            maxLines = 1,
          )
        }
      },
    )

    LibrarySearchBar(state = state, onEvent = onEvent)

    if (state.isBulkMode) {
      BulkVisibilityBar(
        selectedCount = state.selectedExerciseIds.size,
        isMutating = state.isMutating,
        onEvent = onEvent,
      )
    }

    if (state.actionError != null) {
      OutlinedCard(
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
          .testTag("library_action_error_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = state.actionError, modifier = Modifier.weight(1f))
          TextButton(onClick = { onEvent(ExerciseLibraryUiEvent.DismissActionError) }) {
            Text(text = "Dismiss")
          }
        }
      }
    }

    HorizontalDivider(modifier = Modifier.padding(top = 6.dp))

    StateHost(
      state = state.loadState,
      modifier = Modifier.weight(1f).fillMaxWidth(),
      onRetry = { onEvent(ExerciseLibraryUiEvent.RetryLoad) },
      emptyContent = { empty ->
        LibraryEmptyState(
          state = state,
          empty = empty,
          onEvent = onEvent,
        )
      },
    ) { rows ->
      val muscleGroups = state.muscleGroups.ifEmpty {
        ExerciseLibraryUiMapper.groupRowsByMuscleAndFamily(
          rows = rows,
          familiesById = state.families.associateBy { it.id },
        )
      }
      val autoExpand = state.hasActiveDiscoveryFilters || state.isBulkMode || muscleGroups.size <= 1
      LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("library_list"),
        contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item(key = "discovery_controls") {
          LibraryDiscoveryControls(state = state, onEvent = onEvent)
        }
        if (state.consolidationSuggestions.isNotEmpty()) {
          item(key = "consolidation_banner") {
            ConsolidationSuggestionBanner(
              suggestions = state.consolidationSuggestions,
              isMutating = state.isMutating,
              onEvent = onEvent,
            )
          }
        }
        items(muscleGroups, key = { it.muscle.name }) { group ->
          LibraryMuscleGroupSection(
            group = group,
            isExpanded = autoExpand || group.muscle in state.expandedMuscles,
            expandedFamilyIds = state.expandedFamilyIds,
            autoExpandFamilies = autoExpand,
            showHidden = state.showHidden,
            isBulkMode = state.isBulkMode,
            selectedExerciseIds = state.selectedExerciseIds,
            onEvent = onEvent,
          )
        }
      }
    }
  }

  state.mergeModal?.let { modal ->
    MergeExerciseModal(modal = modal, onEvent = onEvent)
  }
  state.deleteModal?.let { modal ->
    DeleteExerciseModal(modal = modal, onEvent = onEvent)
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryEmptyState(
  state: ExerciseLibraryUiState,
  empty: UiLoadState.Empty,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp)
      .testTag("library_empty_state"),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    LibraryDiscoveryControls(state = state, onEvent = onEvent)
    if (state.consolidationSuggestions.isNotEmpty()) {
      ConsolidationSuggestionBanner(
        suggestions = state.consolidationSuggestions,
        isMutating = state.isMutating,
        onEvent = onEvent,
      )
    }
    Text(text = empty.message)
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (state.hiddenMatchCount > 0) {
        OutlinedButton(
          onClick = { onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled) },
          modifier = Modifier.testTag("library_empty_show_hidden_button"),
        ) {
          Text(text = "Show Hidden (${state.hiddenMatchCount})")
        }
      }
      OutlinedButton(
        onClick = { onEvent(ExerciseLibraryUiEvent.ClearFiltersClicked) },
        modifier = Modifier.testTag("library_empty_clear_filters_button"),
      ) {
        Text(text = "Clear Filters")
      }
      Button(
        onClick = { onEvent(ExerciseLibraryUiEvent.CreateExerciseClicked) },
        modifier = Modifier.testTag("library_empty_create_button"),
      ) {
        Text(text = "+ Create Exercise")
      }
    }
  }
}
