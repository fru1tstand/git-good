package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ExerciseSelectorMuscleSlotPanel(
  selectedMuscle: MajorMuscleGroup,
  selectedSubRegion: MuscleSubRegion?,
  selectedVerb: MovementVerb?,
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val subRegions = MuscleSubRegion.forGroup(selectedMuscle)
  val chipColors = FilterChipDefaults.filterChipColors(
    containerColor = colors.interactive,
    labelColor = colors.inkSecondary,
    selectedContainerColor = colors.xpSoftFill,
    selectedLabelColor = colors.xpHi,
  )

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.xpSoftBorder,
    contentPadding = PaddingValues(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = 16.dp, vertical = 8.dp)
      .testTag("selector_muscle_slot_panel"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Text(
        text = "Auto-Filling Muscle Slot (Template Builder)",
        style = typography.titleMd,
        color = colors.xpHi,
      )

      Text(text = "MAJOR MUSCLE GROUP (REQUIRED)", style = typography.monoMicro, color = colors.inkSecondary)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
          val selected = selectedMuscle == muscle
          FilterChip(
            selected = selected,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotMajorMuscleSelected(muscle)) },
            leadingIcon = { MuscleIcon(muscle = muscle, tint = if (selected) colors.xpHi else colors.xp, size = 14.dp) },
            label = { Text(text = muscle.displayName, style = typography.labelSm) },
            colors = chipColors,
            modifier = Modifier.testTag("selector_slot_muscle_${muscle.name}"),
          )
        }
      }

      Text(text = "SUB-REGION (OPTIONAL)", style = typography.monoMicro, color = colors.inkSecondary)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "subregion_any") {
          FilterChip(
            selected = selectedSubRegion == null,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotSubRegionSelected(null)) },
            label = { Text(text = "Any", style = typography.labelSm) },
            colors = chipColors,
            modifier = Modifier.testTag("selector_slot_subregion_any"),
          )
        }
        items(subRegions, key = { it.name }) { sub ->
          FilterChip(
            selected = selectedSubRegion == sub,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotSubRegionSelected(sub)) },
            label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(sub.name), style = typography.labelSm) },
            colors = chipColors,
            modifier = Modifier.testTag("selector_slot_subregion_${sub.name}"),
          )
        }
      }

      Text(text = "MOVEMENT VERB (OPTIONAL)", style = typography.monoMicro, color = colors.inkSecondary)
      LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        item(key = "verb_any") {
          FilterChip(
            selected = selectedVerb == null,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotMovementVerbSelected(null)) },
            label = { Text(text = "Any", style = typography.labelSm) },
            colors = chipColors,
            modifier = Modifier.testTag("selector_slot_verb_any"),
          )
        }
        items(MovementVerb.entries, key = { it.name }) { verb ->
          FilterChip(
            selected = selectedVerb == verb,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotMovementVerbSelected(verb)) },
            label = { Text(text = ExerciseSelectorUiMapper.formatEnumLabel(verb.name), style = typography.labelSm) },
            colors = chipColors,
            modifier = Modifier.testTag("selector_slot_verb_${verb.name}"),
          )
        }
      }

      Button(
        onClick = { onEvent(ExerciseSelectorUiEvent.ConfirmMuscleSlotClicked) },
        shape = RoundedCornerShape(GitGoodRadii.sm),
        colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
        modifier = Modifier.fillMaxWidth().testTag("selector_insert_muscle_slot_button"),
      ) { Text(text = "Insert Muscle Slot", style = typography.titleMd) }
    }
  }
}
