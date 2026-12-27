package me.fru1t.gitgood.feature.workout.selector

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.ExerciseFamily
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.components.CompactFilterPillChip
import me.fru1t.gitgood.core.ui.components.FadingHorizontalChipRow
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun ExerciseSelectorMuscleSlotPanel(
  activeTab: SelectorSlotTab = SelectorSlotTab.MUSCLE_SLOT,
  selectedMuscle: MajorMuscleGroup,
  selectedSubRegion: MuscleSubRegion?,
  selectedVerb: MovementVerb?,
  familiesForMuscle: List<ExerciseFamily> = emptyList(),
  onEvent: (ExerciseSelectorUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val subRegions = MuscleSubRegion.forGroup(selectedMuscle)

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.xpSoftBorder,
    contentPadding = PaddingValues(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .padding(horizontal = GitGoodSpacing.screenHorizontal, vertical = 8.dp)
      .testTag("selector_muscle_slot_panel"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val isMuscleTab = activeTab == SelectorSlotTab.MUSCLE_SLOT
        Surface(
          onClick = { onEvent(ExerciseSelectorUiEvent.SlotTabSelected(SelectorSlotTab.MUSCLE_SLOT)) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (isMuscleTab) colors.xpSoftFill else colors.interactive,
          border = BorderStroke(1.dp, if (isMuscleTab) colors.xp else colors.border),
          modifier = Modifier.weight(1f).testTag("selector_slot_tab_muscle"),
        ) {
          Text(
            text = "Muscle Slot",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            color = if (isMuscleTab) colors.xpHi else colors.inkSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
        Surface(
          onClick = { onEvent(ExerciseSelectorUiEvent.SlotTabSelected(SelectorSlotTab.FAMILY_SLOT)) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = if (!isMuscleTab) colors.xpSoftFill else colors.interactive,
          border = BorderStroke(1.dp, if (!isMuscleTab) colors.xp else colors.border),
          modifier = Modifier.weight(1f).testTag("selector_slot_tab_family"),
        ) {
          Text(
            text = "Family Slot",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            color = if (!isMuscleTab) colors.xpHi else colors.inkSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
      }

      Text(text = "MAJOR MUSCLE GROUP (REQUIRED)", style = typography.monoMicro, color = colors.inkSecondary)
      FadingHorizontalChipRow {
        items(MajorMuscleGroup.entries, key = { it.name }) { muscle ->
          val selected = selectedMuscle == muscle
          CompactFilterPillChip(
            label = muscle.displayName,
            selected = selected,
            onClick = { onEvent(ExerciseSelectorUiEvent.SlotMajorMuscleSelected(muscle)) },
            leadingIcon = {
              MuscleIcon(muscle = muscle, tint = if (selected) colors.xpHi else colors.xp, size = 14.dp)
            },
            modifier = Modifier.testTag("selector_slot_muscle_${muscle.name}"),
          )
        }
      }

      if (activeTab == SelectorSlotTab.MUSCLE_SLOT) {
        Text(text = "SUB-REGION (OPTIONAL)", style = typography.monoMicro, color = colors.inkSecondary)
        FadingHorizontalChipRow {
          item(key = "subregion_any") {
            CompactFilterPillChip(
              label = "Any",
              selected = selectedSubRegion == null,
              onClick = { onEvent(ExerciseSelectorUiEvent.SlotSubRegionSelected(null)) },
              modifier = Modifier.testTag("selector_slot_subregion_any"),
            )
          }
          items(subRegions, key = { it.name }) { sub ->
            CompactFilterPillChip(
              label = ExerciseSelectorUiMapper.formatEnumLabel(sub.name),
              selected = selectedSubRegion == sub,
              onClick = { onEvent(ExerciseSelectorUiEvent.SlotSubRegionSelected(sub)) },
              modifier = Modifier.testTag("selector_slot_subregion_${sub.name}"),
            )
          }
        }

        Text(text = "MOVEMENT VERB (OPTIONAL)", style = typography.monoMicro, color = colors.inkSecondary)
        FadingHorizontalChipRow {
          item(key = "verb_any") {
            CompactFilterPillChip(
              label = "Any",
              selected = selectedVerb == null,
              onClick = { onEvent(ExerciseSelectorUiEvent.SlotMovementVerbSelected(null)) },
              modifier = Modifier.testTag("selector_slot_verb_any"),
            )
          }
          items(MovementVerb.entries, key = { it.name }) { verb ->
            CompactFilterPillChip(
              label = ExerciseSelectorUiMapper.formatEnumLabel(verb.name),
              selected = selectedVerb == verb,
              onClick = { onEvent(ExerciseSelectorUiEvent.SlotMovementVerbSelected(verb)) },
              modifier = Modifier.testTag("selector_slot_verb_${verb.name}"),
            )
          }
        }

        Button(
          onClick = { onEvent(ExerciseSelectorUiEvent.ConfirmMuscleSlotClicked) },
          shape = RoundedCornerShape(GitGoodRadii.sm),
          colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("selector_insert_muscle_slot_button"),
        ) { Text(text = "Insert Muscle Slot", style = typography.titleMd) }
      } else {
        Text(
          text = "SELECT EXERCISE FAMILY FOR ${selectedMuscle.displayName.uppercase()}",
          style = typography.monoMicro,
          color = colors.inkSecondary,
        )
        if (familiesForMuscle.isEmpty()) {
          Text(
            text = "No families found for ${selectedMuscle.displayName}.",
            style = typography.bodyMd,
            color = colors.inkMuted,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            familiesForMuscle.forEach { family ->
              ObsidianCard(
                onClick = { onEvent(ExerciseSelectorUiEvent.ConfirmFamilySlotClicked(family.id)) },
                containerColor = colors.interactive,
                borderColor = colors.borderStrong,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                  .fillMaxWidth()
                  .testTag("selector_family_slot_pick_${family.id}"),
              ) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text(
                    text = family.name,
                    style = typography.titleMd,
                    color = colors.inkPrimary,
                  )
                  Text(
                    text = family.reactiveDimension.name.lowercase().replaceFirstChar { it.uppercase() },
                    style = typography.monoLabelSm,
                    color = colors.xpHi,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
