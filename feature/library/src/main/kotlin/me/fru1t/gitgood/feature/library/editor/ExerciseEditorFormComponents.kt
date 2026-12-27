package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MuscleCreditTier
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.displayLabel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MuscleRatiosSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  val selectedFamily = content.families.firstOrNull { it.id == content.familyId }

  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(text = "Muscle Credits & Sub-Region Shares (Strictly 1 Primary)")
    if (content.validationErrors.musclesError != null) {
      Text(
        text = content.validationErrors.musclesError,
        modifier = Modifier.testTag("editor_muscles_error"),
      )
    }
    MajorMuscleGroup.entries.forEach { muscle ->
      val weight = content.muscleWeights[muscle]
      val role = when {
        weight == null -> MuscleCreditRole.NONE
        abs(weight - MuscleCreditTier.PRIMARY.weight) <= 1e-6 -> MuscleCreditRole.PRIMARY
        abs(weight - MuscleCreditTier.SYNERGIST.weight) <= 1e-6 -> MuscleCreditRole.SYNERGIST
        else -> MuscleCreditRole.STABILIZER
      }
      OutlinedCard(
        modifier = Modifier.fillMaxWidth().testTag("editor_muscle_card_${muscle.name}"),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(text = muscle.displayName)
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            MuscleCreditRole.entries.forEach { candidateRole ->
              FilterChip(
                selected = role == candidateRole,
                onClick = { onEvent(ExerciseEditorUiEvent.MuscleRoleSelected(muscle, candidateRole)) },
                label = {
                  Text(text = candidateRole.tier?.displayLabel() ?: "Off")
                },
                modifier = Modifier.testTag("editor_muscle_role_${muscle.name}_${candidateRole.name}"),
              )
            }
          }

          if (role == MuscleCreditRole.PRIMARY) {
            val defaultShares = if (selectedFamily?.primaryMuscle == muscle) {
              selectedFamily.defaultSubRegionShares
            } else {
              MuscleSubRegion.defaultSharesForGroup(muscle)
            }
            val defaultSummary = MuscleSubRegion.forGroup(muscle).joinToString(" · ") { sub ->
              val pct = ((defaultShares[sub] ?: 0.0) * 100.0).roundToInt()
              "${sub.name} $pct%"
            }
            Text(text = "Family default: $defaultSummary")
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(text = "Customize Sub-Region Split")
              Switch(
                checked = content.isCustomSubRegionsEnabled,
                onCheckedChange = { onEvent(ExerciseEditorUiEvent.ToggleCustomSubRegions(it)) },
                modifier = Modifier.testTag("editor_customize_subregions_toggle"),
              )
            }
            val subErr = content.validationErrors.subRegionErrors[muscle]
            if (content.isCustomSubRegionsEnabled || subErr != null) {
              val subMap = content.subRegionPercentages[muscle].orEmpty()
              EditorChipScrollRow {
                MuscleSubRegion.forGroup(muscle).forEach { sub ->
                  OutlinedTextField(
                    value = subMap[sub].orEmpty(),
                    onValueChange = {
                      onEvent(ExerciseEditorUiEvent.SubRegionPercentChanged(muscle, sub, it))
                    },
                    label = { Text(text = "${sub.name} %") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.testTag("editor_subregion_input_${sub.name}"),
                  )
                }
              }
              if (subErr != null) {
                Text(
                  text = subErr,
                  modifier = Modifier.testTag("editor_subregion_error_${muscle.name}"),
                )
              }
            }
          }
        }
      }
    }
  }
}
