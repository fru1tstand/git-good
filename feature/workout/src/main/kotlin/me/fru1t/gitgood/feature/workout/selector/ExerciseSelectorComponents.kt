package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

@Composable
internal fun ExerciseSelectorSearchBar(
  searchQuery: String,
  onQueryChanged: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedTextField(
    value = searchQuery,
    onValueChange = onQueryChanged,
    label = { Text(text = "Search exercise or synonym") },
    singleLine = true,
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 6.dp)
      .testTag("selector_search_input"),
  )
}

@Composable
internal fun ExerciseSelectorFilterControls(
  state: ExerciseSelectorUiState,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      contentPadding = PaddingValues(horizontal = 2.dp),
      modifier = Modifier.testTag("selector_utility_chips"),
    ) {
      item(key = "show_hidden") {
        FilterChip(
          selected = state.showHidden,
          onClick = { onEvent(ExerciseSelectorUiEvent.ShowHiddenToggled) },
          label = { Text(text = if (state.showHidden) "Showing Hidden" else "Show Hidden") },
          modifier = Modifier.testTag("selector_show_hidden_chip"),
        )
      }
      if (state.hasActiveFilters) {
        item(key = "clear_filters") {
          TextButton(
            onClick = { onEvent(ExerciseSelectorUiEvent.ClearFiltersClicked) },
            modifier = Modifier.testTag("selector_clear_filters_button"),
          ) {
            Text(text = "Clear Filters")
          }
        }
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("selector_muscle_chips"),
    ) {
      items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
        FilterChip(
          selected = state.selectedMuscle == muscle,
          onClick = { onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(muscle)) },
          label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(muscle.name)) },
          modifier = Modifier.testTag("selector_filter_muscle_${muscle.name}"),
        )
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("selector_verb_chips"),
    ) {
      items(MovementVerb.entries, key = { it.name }) { verb ->
        FilterChip(
          selected = state.selectedVerb == verb,
          onClick = { onEvent(ExerciseSelectorUiEvent.MovementVerbFilterToggled(verb)) },
          label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(verb.name)) },
          modifier = Modifier.testTag("selector_filter_verb_${verb.name}"),
        )
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("selector_equipment_chips"),
    ) {
      items(EquipmentType.entries, key = { it.name }) { equip ->
        FilterChip(
          selected = state.selectedEquipment == equip,
          onClick = { onEvent(ExerciseSelectorUiEvent.EquipmentFilterToggled(equip)) },
          label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(equip.name)) },
          modifier = Modifier.testTag("selector_filter_equipment_${equip.name}"),
        )
      }
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      OutlinedButton(
        onClick = { onEvent(ExerciseSelectorUiEvent.AddNewExerciseClicked) },
        modifier = Modifier
          .weight(1f)
          .testTag("selector_add_new_exercise_button"),
      ) {
        Text(text = "+ Add New Exercise")
      }
      if (state.showMuscleSlotOption) {
        Button(
          onClick = { onEvent(ExerciseSelectorUiEvent.ToggleMuscleSlotPanel) },
          modifier = Modifier
            .weight(1f)
            .testTag("selector_add_muscle_slot_button"),
        ) {
          Text(
            text = if (state.isMuscleSlotPanelExpanded) {
              "Hide Muscle Slot"
            } else {
              "Add Muscle Slot"
            },
          )
        }
      }
    }
  }
}

@Composable
internal fun ExerciseSelectorRowCard(
  item: ExerciseSelectorRowUi,
  enabled: Boolean,
  onClick: () -> Unit,
  onToggleHidden: () -> Unit,
  onEdit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val actions = listOf(
    OverflowMenuAction(
      id = "toggle_hidden",
      label = if (item.isHidden) "Unhide" else "Hide",
    ),
    OverflowMenuAction(
      id = "edit",
      label = "Edit Exercise",
    ),
  )

  OutlinedCard(
    onClick = onClick,
    enabled = enabled,
    modifier = modifier
      .fillMaxWidth()
      .testTag("selector_row_${item.exerciseId}"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = if (item.isHidden) "${item.canonicalName} (Hidden)" else item.canonicalName,
          modifier = Modifier.testTag("selector_row_${item.exerciseId}_name"),
        )
        Text(
          text = "${item.primaryMusclesLabel} · ${item.movementVerbLabel} · ${item.equipmentLabel}",
        )
        Text(text = "Family: ${item.familyName}")
        if (item.hasActiveInjury) {
          Text(
            text = "Active Injury Flag",
            modifier = Modifier.testTag("selector_row_${item.exerciseId}_injury_badge"),
          )
        }
      }
      RowOverflowFallbackMenu(
        actions = actions,
        onActionClick = { action ->
          when (action.id) {
            "toggle_hidden" -> onToggleHidden()
            "edit" -> onEdit()
          }
        },
        tagPrefix = "selector_row_${item.exerciseId}",
      )
    }
  }
}
