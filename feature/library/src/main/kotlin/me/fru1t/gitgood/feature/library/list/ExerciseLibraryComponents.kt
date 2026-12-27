package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.EquipmentType
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade
import me.fru1t.gitgood.core.ui.displayLabel
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing

@Composable
internal fun LibrarySearchBar(
  state: ExerciseLibraryUiState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val hiddenBadgeCount = if (state.showHidden) state.totalHiddenCount else state.hiddenMatchCount
  val showHiddenLabel = if (hiddenBadgeCount > 0) "Show Hidden ($hiddenBadgeCount)" else "Show Hidden"

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 4.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    OutlinedTextField(
      value = state.searchQuery,
      onValueChange = { onEvent(ExerciseLibraryUiEvent.SearchQueryChanged(it)) },
      label = { Text(text = "Search exercises or synonyms") },
      singleLine = true,
      modifier = Modifier
        .fillMaxWidth()
        .testTag("library_search_input"),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
          text = showHiddenLabel,
          modifier = Modifier.testTag("library_show_hidden_label"),
        )
        Switch(
          checked = state.showHidden,
          onCheckedChange = { onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled) },
          modifier = Modifier.testTag("library_show_hidden_switch"),
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { onEvent(ExerciseLibraryUiEvent.ToggleBulkMode) },
          modifier = Modifier.testTag("library_bulk_mode_toggle"),
        ) {
          Text(text = if (state.isBulkMode) "Done Bulk" else "Bulk Select")
        }
        TextButton(
          onClick = { onEvent(ExerciseLibraryUiEvent.ClearFiltersClicked) },
          modifier = Modifier.testTag("library_clear_filters_button"),
        ) {
          Text(text = "Clear")
        }
      }
    }
  }
}

@Composable
internal fun LibraryDiscoveryControls(
  state: ExerciseLibraryUiState,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    val muscleScrollState = rememberScrollState()
    Row(
      modifier = Modifier
        .horizontalEdgeFade(muscleScrollState)
        .horizontalScroll(muscleScrollState),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MajorMuscleGroup.entries.forEach { muscle ->
        FilterChip(
          selected = state.selectedMuscle == muscle,
          onClick = { onEvent(ExerciseLibraryUiEvent.MuscleFilterToggled(muscle)) },
          label = { Text(text = muscle.displayName) },
          modifier = Modifier.testTag("library_muscle_chip_${muscle.name}"),
        )
      }
    }

    val verbScrollState = rememberScrollState()
    Row(
      modifier = Modifier
        .horizontalEdgeFade(verbScrollState)
        .horizontalScroll(verbScrollState),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MovementVerb.entries.forEach { verb ->
        FilterChip(
          selected = state.selectedVerb == verb,
          onClick = { onEvent(ExerciseLibraryUiEvent.VerbFilterToggled(verb)) },
          label = { Text(text = verb.displayLabel()) },
          modifier = Modifier.testTag("library_verb_chip_${verb.name}"),
        )
      }
    }

    val equipScrollState = rememberScrollState()
    Row(
      modifier = Modifier
        .horizontalEdgeFade(equipScrollState)
        .horizontalScroll(equipScrollState),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      EquipmentType.entries.forEach { equip ->
        FilterChip(
          selected = state.selectedEquipment == equip,
          onClick = { onEvent(ExerciseLibraryUiEvent.EquipmentFilterToggled(equip)) },
          label = { Text(text = equip.displayLabel()) },
          modifier = Modifier.testTag("library_equipment_chip_${equip.name}"),
        )
      }
    }
  }
}
