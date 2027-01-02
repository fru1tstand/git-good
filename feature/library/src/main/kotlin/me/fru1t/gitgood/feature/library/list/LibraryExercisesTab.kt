package me.fru1t.gitgood.feature.library.list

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.StateHost
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianActionButton
import me.fru1t.gitgood.core.ui.components.ObsidianActionButtonDefaults
import me.fru1t.gitgood.core.ui.components.ObsidianButtonSize
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Exercises tab inside the unified Library hub (`View 13` / `View 28`), styled after View 10. */
@Composable
fun LibraryExercisesTab(
  state: ExerciseLibraryUiState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  var filtersOpen by remember { mutableStateOf(false) }

  Column(
    modifier = modifier
      .fillMaxSize()
      .testTag("library_exercises_tab"),
  ) {
    LibraryExercisesPinnedHeader(
      state = state,
      isFiltersExpanded = filtersOpen,
      onToggleFilters = { filtersOpen = !filtersOpen },
      onEvent = onEvent,
    )

    if (state.isBulkMode) {
      BulkVisibilityBar(
        selectedCount = state.selectedExerciseIds.size,
        isMutating = state.isMutating,
        onEvent = onEvent,
      )
    }

    if (state.actionError != null) {
      ObsidianCard(
        containerColor = colors.destructiveSoftFill,
        borderColor = colors.destructiveSoftBorder,
        cornerRadius = GitGoodRadii.md,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp)
          .testTag("library_action_error_banner"),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = state.actionError,
            style = typography.labelSm,
            color = colors.inkPrimary,
            modifier = Modifier.weight(1f),
          )
          TextButton(onClick = { onEvent(ExerciseLibraryUiEvent.DismissActionError) }) {
            Text(text = "Dismiss", style = typography.labelSm, color = colors.xpHi)
          }
        }
      }
    }

    HorizontalDivider(color = colors.border)

    StateHost(
      state = state.loadState,
      modifier = Modifier
        .weight(1f)
        .fillMaxWidth(),
      onRetry = { onEvent(ExerciseLibraryUiEvent.RetryLoad) },
      emptyContent = { empty ->
        LibraryExercisesEmptyState(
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
      val showMuscleHeaders = state.selectedMuscle == null && muscleGroups.size > 1

      LazyColumn(
        modifier = Modifier
          .fillMaxSize()
          .testTag("library_list"),
        contentPadding = PaddingValues(horizontal = GitGoodSpacing.screenHorizontal, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (state.consolidationSuggestions.isNotEmpty()) {
          item(key = "consolidation_banner") {
            ConsolidationSuggestionBanner(
              suggestions = state.consolidationSuggestions,
              isMutating = state.isMutating,
              onEvent = onEvent,
            )
          }
        }

        muscleGroups.forEach { group ->
          val isMuscleExpanded = autoExpand || group.muscle !in state.collapsedMuscles
          if (showMuscleHeaders) {
            item(key = "muscle_hdr_${group.muscle.name}") {
              LibraryMuscleGroupHeader(
                group = group,
                isExpanded = isMuscleExpanded,
                showHidden = state.showHidden,
                onClick = { onEvent(ExerciseLibraryUiEvent.ToggleMuscleExpanded(group.muscle)) },
              )
            }
          }
          if (!showMuscleHeaders || isMuscleExpanded) {
            items(group.families, key = { "family_${it.familyId}" }) { family ->
              val isFamilyExpanded = autoExpand || family.familyId in state.expandedFamilyIds
              LibraryFamilyCard(
                family = family,
                isExpanded = isFamilyExpanded,
                showHidden = state.showHidden,
                isBulkMode = state.isBulkMode,
                selectedExerciseIds = state.selectedExerciseIds,
                onEvent = onEvent,
              )
            }
          }
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibraryExercisesEmptyState(
  state: ExerciseLibraryUiState,
  empty: UiLoadState.Empty,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = Modifier
      .fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 12.dp)
      .testTag("library_empty_state"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    if (state.consolidationSuggestions.isNotEmpty()) {
      ConsolidationSuggestionBanner(
        suggestions = state.consolidationSuggestions,
        isMutating = state.isMutating,
        onEvent = onEvent,
      )
    }
    ObsidianCard(
      containerColor = colors.card,
      borderColor = colors.border,
      cornerRadius = GitGoodRadii.md,
      contentPadding = PaddingValues(16.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text = empty.message, style = typography.bodyMd, color = colors.inkSecondary)
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          if (state.hiddenMatchCount > 0) {
            ObsidianActionButton(
              label = "Show Hidden (${state.hiddenMatchCount})",
              onClick = { onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled) },
              size = ObsidianButtonSize.COMPACT,
              colors = ObsidianActionButtonDefaults.softAccent(),
              modifier = Modifier.testTag("library_empty_show_hidden_button"),
            )
          }
          ObsidianActionButton(
            label = "Clear Filters",
            onClick = { onEvent(ExerciseLibraryUiEvent.ClearFiltersClicked) },
            size = ObsidianButtonSize.COMPACT,
            modifier = Modifier.testTag("library_empty_clear_filters_button"),
          )
          ObsidianActionButton(
            label = "Create Exercise",
            onClick = { onEvent(ExerciseLibraryUiEvent.CreateExerciseClicked) },
            size = ObsidianButtonSize.COMPACT,
            leadingIcon = GitGoodIconType.ADD,
            colors = ObsidianActionButtonDefaults.primary(
              containerColor = colors.commit,
              contentColor = colors.inkInverse,
            ),
            modifier = Modifier.testTag("library_empty_create_button"),
          )
        }
      }
    }
  }
}
