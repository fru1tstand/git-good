package me.fru1t.gitgood.feature.history.feed

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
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
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade
import me.fru1t.gitgood.core.ui.formatOriginLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Filter bar with Search, PRs toggle, Date clear-chip, Rotation, Muscle, and Origin chips. */
@Composable
internal fun HistoryFilterBar(
  filter: HistoryFilterState,
  branchOptions: List<FilterOptionUi>,
  onEvent: (WorkoutHistoryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    OutlinedTextField(
      value = filter.searchQuery,
      onValueChange = { onEvent(WorkoutHistoryUiEvent.SearchQueryChanged(it)) },
      label = { Text(text = "Search workouts (origin, rotation, date, muscle)") },
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("history_search_input"),
    )

    val filterScrollState = rememberScrollState()
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .horizontalEdgeFade(filterScrollState)
        .horizontalScroll(filterScrollState),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (filter.fromLocalDate != null && filter.fromLocalDate == filter.toLocalDate) {
        FilterChip(
          selected = true,
          onClick = { onEvent(WorkoutHistoryUiEvent.ClearDateFilter) },
          label = { Text(text = "Date: ${filter.fromLocalDate} ×") },
          modifier = Modifier.testTag("history_filter_date_clear_chip"),
        )
      }

      FilterChip(
        selected = filter.onlyWithPrs,
        onClick = { onEvent(WorkoutHistoryUiEvent.TogglePrsOnly) },
        label = { Text(text = "PRs Only") },
        modifier = Modifier.testTag("history_filter_prs_chip"),
      )

      RotationFilterChip(
        selectedBranchId = filter.branchId,
        selectedBranchName = filter.branchName,
        options = branchOptions,
        onSelect = { onEvent(WorkoutHistoryUiEvent.SelectBranchFilter(it)) },
      )

      MuscleFilterChip(
        selectedMuscle = filter.muscleId,
        onSelect = { onEvent(WorkoutHistoryUiEvent.SelectMuscleFilter(it)) },
      )

      OriginFilterChip(
        selectedOrigin = filter.originType,
        onSelect = { onEvent(WorkoutHistoryUiEvent.SelectOriginFilter(it)) },
      )

      if (filter.hasActiveFilters) {
        TextButton(
          onClick = { onEvent(WorkoutHistoryUiEvent.ClearAllFilters) },
          modifier = Modifier.testTag("history_clear_filters_button"),
        ) {
          Text(text = "Clear Filters", style = typography.labelSm, color = colors.xpHi)
        }
      }
    }
  }
}

@Composable
private fun RotationFilterChip(
  selectedBranchId: String?,
  selectedBranchName: String?,
  options: List<FilterOptionUi>,
  onSelect: (String?) -> Unit,
) {
  val colors = GitGoodTheme.colors
  var expanded by remember { mutableStateOf(false) }
  Box {
    FilterChip(
      selected = selectedBranchId != null,
      onClick = { expanded = true },
      label = { Text(text = selectedBranchName?.let { "Rotation: $it" } ?: "Rotation") },
      modifier = Modifier.testTag("history_filter_branch_chip"),
    )
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      containerColor = colors.elevated,
    ) {
      DropdownMenuItem(
        text = { Text(text = "All Rotations", color = colors.inkPrimary) },
        onClick = {
          expanded = false
          onSelect(null)
        },
        modifier = Modifier.testTag("history_filter_branch_all"),
      )
      options.forEach { opt ->
        DropdownMenuItem(
          text = { Text(text = opt.label, color = colors.inkPrimary) },
          onClick = {
            expanded = false
            onSelect(opt.id)
          },
          modifier = Modifier.testTag("history_filter_branch_${opt.id}"),
        )
      }
    }
  }
}

@Composable
private fun MuscleFilterChip(
  selectedMuscle: MajorMuscleGroup?,
  onSelect: (MajorMuscleGroup?) -> Unit,
) {
  val colors = GitGoodTheme.colors
  var expanded by remember { mutableStateOf(false) }
  Box {
    FilterChip(
      selected = selectedMuscle != null,
      onClick = { expanded = true },
      label = {
        Text(
          text = selectedMuscle?.let { "Muscle: ${WorkoutHistoryUiMapper.formatMuscleLabel(it)}" }
            ?: "Muscle",
        )
      },
      modifier = Modifier.testTag("history_filter_muscle_chip"),
    )
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      containerColor = colors.elevated,
    ) {
      DropdownMenuItem(
        text = { Text(text = "All Muscles", color = colors.inkPrimary) },
        onClick = {
          expanded = false
          onSelect(null)
        },
        modifier = Modifier.testTag("history_filter_muscle_all"),
      )
      MajorMuscleGroup.entries.forEach { muscle ->
        DropdownMenuItem(
          text = { Text(text = WorkoutHistoryUiMapper.formatMuscleLabel(muscle), color = colors.inkPrimary) },
          onClick = {
            expanded = false
            onSelect(muscle)
          },
          modifier = Modifier.testTag("history_filter_muscle_${muscle.name}"),
        )
      }
    }
  }
}

@Composable
private fun OriginFilterChip(
  selectedOrigin: OriginType?,
  onSelect: (OriginType?) -> Unit,
) {
  val colors = GitGoodTheme.colors
  var expanded by remember { mutableStateOf(false) }
  Box {
    FilterChip(
      selected = selectedOrigin != null,
      onClick = { expanded = true },
      label = { Text(text = selectedOrigin?.let { "Origin: ${formatOriginLabel(it)}" } ?: "Origin") },
      modifier = Modifier.testTag("history_filter_origin_chip"),
    )
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false },
      containerColor = colors.elevated,
    ) {
      DropdownMenuItem(
        text = { Text(text = "All Origins", color = colors.inkPrimary) },
        onClick = {
          expanded = false
          onSelect(null)
        },
      )
      OriginType.entries.forEach { origin ->
        DropdownMenuItem(
          text = { Text(text = formatOriginLabel(origin), color = colors.inkPrimary) },
          onClick = {
            expanded = false
            onSelect(origin)
          },
        )
      }
    }
  }
}
