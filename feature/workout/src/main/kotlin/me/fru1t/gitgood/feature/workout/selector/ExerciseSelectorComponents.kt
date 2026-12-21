package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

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
      .padding(horizontal = 16.dp, vertical = 8.dp)
      .testTag("selector_search_input"),
  )
}

@Composable
internal fun ExerciseSelectorFilterControls(
  state: ExerciseSelectorUiState,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val chipColors = FilterChipDefaults.filterChipColors(
    containerColor = colors.card,
    labelColor = colors.inkSecondary,
    selectedContainerColor = colors.xpSoftFill,
    selectedLabelColor = colors.xpHi,
  )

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
          label = { Text(text = if (state.showHidden) "Showing Hidden" else "Show Hidden", style = typography.labelSm) },
          colors = chipColors,
          modifier = Modifier.testTag("selector_show_hidden_chip"),
        )
      }
      if (state.hasActiveFilters) {
        item(key = "clear_filters") {
          TextButton(
            onClick = { onEvent(ExerciseSelectorUiEvent.ClearFiltersClicked) },
            modifier = Modifier.testTag("selector_clear_filters_button"),
          ) { Text(text = "Clear Filters", style = typography.labelSm, color = colors.xpHi) }
        }
      }
    }

    LazyRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      modifier = Modifier.testTag("selector_muscle_chips"),
    ) {
      items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
        val selected = state.selectedMuscle == muscle
        FilterChip(
          selected = selected,
          onClick = { onEvent(ExerciseSelectorUiEvent.MuscleFilterToggled(muscle)) },
          leadingIcon = {
            MuscleIcon(
              muscle = muscle,
              tint = if (selected) colors.xpHi else colors.xp,
              size = 14.dp,
            )
          },
          label = { Text(text = muscle.displayName, style = typography.labelSm) },
          colors = chipColors,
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
          label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(verb.name), style = typography.labelSm) },
          colors = chipColors,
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
          label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(equip.name), style = typography.labelSm) },
          colors = chipColors,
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
        shape = RoundedCornerShape(GitGoodRadii.sm),
        border = BorderStroke(1.dp, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
          containerColor = colors.interactive,
          contentColor = colors.inkPrimary,
        ),
        modifier = Modifier.weight(1f).testTag("selector_add_new_exercise_button"),
      ) { Text(text = "+ Add New Exercise", style = typography.labelSm) }

      if (state.showMuscleSlotOption) {
        Button(
          onClick = { onEvent(ExerciseSelectorUiEvent.ToggleMuscleSlotPanel) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
          modifier = Modifier.weight(1f).testTag("selector_add_muscle_slot_button"),
        ) {
          Text(
            text = if (state.isMuscleSlotPanelExpanded) "Hide Muscle Slot" else "Add Muscle Slot",
            style = typography.labelSm,
          )
        }
      }
    }
  }
}

@Composable
internal fun ExerciseSelectorRowCard(
  item: ExerciseSelectorRowUi,
  selectedMuscleFilter: MajorMuscleGroup?,
  enabled: Boolean,
  onClick: () -> Unit,
  onToggleHidden: () -> Unit,
  onEdit: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isMuscleMatch = selectedMuscleFilter != null && item.primaryMuscle == selectedMuscleFilter
  val actions = listOf(
    OverflowMenuAction(id = "toggle_hidden", label = if (item.isHidden) "Unhide" else "Hide"),
    OverflowMenuAction(id = "edit", label = "Edit Exercise"),
  )

  ObsidianCard(
    onClick = if (enabled) onClick else null,
    containerColor = colors.card,
    borderColor = if (isMuscleMatch) colors.xpSoftBorder else colors.border,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
    modifier = modifier.fillMaxWidth().testTag("selector_row_${item.exerciseId}"),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      item.primaryMuscle?.let { muscle ->
        MuscleIcon(
          muscle = muscle,
          tint = if (isMuscleMatch) colors.xpHi else colors.xp,
          size = 20.dp,
        )
      }
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = if (item.isHidden) "${item.canonicalName} (Hidden)" else item.canonicalName,
            style = typography.titleMd,
            color = if (item.isHidden) colors.inkMuted else colors.inkPrimary,
            modifier = Modifier.weight(1f, fill = false).testTag("selector_row_${item.exerciseId}_name"),
          )
          if (isMuscleMatch) {
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.commitSoftFill,
              border = BorderStroke(1.dp, colors.commitSoftBorder),
            ) {
              Text(
                text = "MATCH",
                style = typography.monoMicro,
                color = colors.commitHi,
                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
              )
            }
          }
        }
        Text(
          text = "${item.primaryMusclesLabel} · ${item.movementVerbLabel} · ${item.equipmentLabel}",
          style = typography.labelSm,
          color = colors.inkSecondary,
        )
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = "Family: ${item.familyName}", style = typography.monoMicro, color = colors.inkMuted)
          if (item.totalCommitsCount > 0) {
            Text(
              text = "${item.totalCommitsCount} logs",
              style = typography.monoMicro,
              color = colors.xpHi,
            )
          }
        }
        if (item.hasActiveInjury) {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.xs),
            color = colors.legendarySoftFill,
            border = BorderStroke(1.dp, colors.legendarySoftBorder),
            modifier = Modifier.testTag("selector_row_${item.exerciseId}_injury_badge"),
          ) {
            Text(
              text = "⚠ Active Injury Flag",
              style = typography.monoMicro,
              color = colors.injury,
              modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            )
          }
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
