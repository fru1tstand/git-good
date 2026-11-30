package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion

@Composable
internal fun ExerciseSelectorMuscleSlotPanel(
  selectedMuscle: MajorMuscleGroup,
  selectedSubRegion: MuscleSubRegion?,
  selectedVerb: MovementVerb?,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val subRegions = MuscleSubRegion.forGroup(selectedMuscle)
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 4.dp)
      .testTag("selector_muscle_slot_panel"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(text = "Auto-Filling Muscle Slot (Template Builder)")

      Text(text = "Major Muscle Group (Required)")
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
          FilterChip(
            selected = selectedMuscle == muscle,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotMajorMuscleSelected(muscle)) },
            label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(muscle.name)) },
            modifier = Modifier.testTag("selector_slot_muscle_${muscle.name}"),
          )
        }
      }

      Text(text = "Sub-Region (Optional)")
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "subregion_any") {
          FilterChip(
            selected = selectedSubRegion == null,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotSubRegionSelected(null)) },
            label = { Text(text = "Any") },
            modifier = Modifier.testTag("selector_slot_subregion_any"),
          )
        }
        items(subRegions, key = { it.name }) { sub ->
          FilterChip(
            selected = selectedSubRegion == sub,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotSubRegionSelected(sub)) },
            label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(sub.name)) },
            modifier = Modifier.testTag("selector_slot_subregion_${sub.name}"),
          )
        }
      }

      Text(text = "Movement Verb (Optional)")
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "verb_any") {
          FilterChip(
            selected = selectedVerb == null,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotMovementVerbSelected(null)) },
            label = { Text(text = "Any") },
            modifier = Modifier.testTag("selector_slot_verb_any"),
          )
        }
        items(MovementVerb.entries, key = { it.name }) { verb ->
          FilterChip(
            selected = selectedVerb == verb,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotMovementVerbSelected(verb)) },
            label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(verb.name)) },
            modifier = Modifier.testTag("selector_slot_verb_${verb.name}"),
          )
        }
      }

      Button(
        onClick = { onEvent(ExerciseSelectorUiEvent.ConfirmMuscleSlotClicked) },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("selector_insert_muscle_slot_button"),
      ) {
        Text(text = "Insert Muscle Slot")
      }
    }
  }
}
