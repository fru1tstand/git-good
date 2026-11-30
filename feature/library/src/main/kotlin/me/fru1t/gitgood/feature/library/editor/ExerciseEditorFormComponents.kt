package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.AnchorDimension
import me.fru1t.gitgood.core.model.AnchorUnitClass
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension

@Composable
internal fun FamilySelectorSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Exercise Family (Reactive: ${content.reactiveDimension})")
      OutlinedButton(
        onClick = { onEvent(ExerciseEditorUiEvent.OpenCreateFamilyDialog) },
        modifier = Modifier.testTag("editor_family_new_button"),
      ) {
        Text(text = "+ New Family")
      }
    }
    Row(
      modifier = Modifier.horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      content.families.forEach { family ->
        FilterChip(
          selected = content.familyId == family.id,
          onClick = { onEvent(ExerciseEditorUiEvent.FamilySelected(family.id)) },
          label = { Text(text = "${family.name} (${family.reactiveDimension})") },
          modifier = Modifier.testTag("editor_family_chip_${family.id}"),
        )
      }
    }
    if (content.validationErrors.familyError != null) {
      Text(
        text = content.validationErrors.familyError,
        modifier = Modifier.testTag("editor_family_error"),
      )
    }
  }
}

@Composable
internal fun CreateFamilyDialog(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  AlertDialog(
    onDismissRequest = { onEvent(ExerciseEditorUiEvent.DismissCreateFamilyDialog) },
    modifier = Modifier.testTag("editor_create_family_dialog"),
    title = { Text(text = "Create Exercise Family") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          value = content.newFamilyNameInput,
          onValueChange = { onEvent(ExerciseEditorUiEvent.NewFamilyNameChanged(it)) },
          label = { Text(text = "Family name") },
          singleLine = true,
          isError = content.newFamilyError != null,
          modifier = Modifier.fillMaxWidth().testTag("editor_create_family_name"),
        )
        if (content.newFamilyError != null) {
          Text(text = content.newFamilyError)
        }
        Text(text = "Reactive Dimension:")
        Row(
          modifier = Modifier.horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ReactiveDimension.entries.forEach { dim ->
            FilterChip(
              selected = content.newFamilyReactive == dim,
              onClick = { onEvent(ExerciseEditorUiEvent.NewFamilyReactiveSelected(dim)) },
              label = { Text(text = dim.name) },
              modifier = Modifier.testTag("editor_create_family_reactive_${dim.name}"),
            )
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = { onEvent(ExerciseEditorUiEvent.ConfirmCreateFamily) },
        modifier = Modifier.testTag("editor_create_family_confirm"),
      ) {
        Text(text = "Create")
      }
    },
    dismissButton = {
      TextButton(onClick = { onEvent(ExerciseEditorUiEvent.DismissCreateFamilyDialog) }) {
        Text(text = "Cancel")
      }
    },
  )
}

@Composable
internal fun MuscleRatiosSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text(text = "Muscle Credits & Sub-Region Shares")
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
        weight >= 0.99 -> MuscleCreditRole.PRIMARY
        else -> MuscleCreditRole.SECONDARY
      }
      OutlinedCard(
        modifier = Modifier.fillMaxWidth().testTag("editor_muscle_card_${muscle.name}"),
      ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(text = muscle.name)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
              MuscleCreditRole.entries.forEach { candidateRole ->
                FilterChip(
                  selected = role == candidateRole,
                  onClick = { onEvent(ExerciseEditorUiEvent.MuscleRoleSelected(muscle, candidateRole)) },
                  label = {
                    Text(
                      text = when (candidateRole) {
                        MuscleCreditRole.NONE -> "Off"
                        MuscleCreditRole.PRIMARY -> "Primary"
                        MuscleCreditRole.SECONDARY -> "Secondary"
                      },
                    )
                  },
                  modifier = Modifier.testTag("editor_muscle_role_${muscle.name}_${candidateRole.name}"),
                )
              }
            }
          }
          if (role == MuscleCreditRole.SECONDARY && weight != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
              listOf(0.25, 0.35, 0.50).forEach { w ->
                FilterChip(
                  selected = kotlin.math.abs(weight - w) < 0.01,
                  onClick = { onEvent(ExerciseEditorUiEvent.SecondaryWeightChanged(muscle, w)) },
                  label = { Text(text = "${(w * 100).toInt()}%") },
                  modifier = Modifier.testTag("editor_secondary_weight_${muscle.name}_${(w * 100).toInt()}"),
                )
              }
            }
          }
          if (role != MuscleCreditRole.NONE) {
            val subMap = content.subRegionPercentages[muscle].orEmpty()
            Row(
              modifier = Modifier.horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              MuscleSubRegion.forGroup(muscle).forEach { sub ->
                OutlinedTextField(
                  value = subMap[sub].orEmpty(),
                  onValueChange = { onEvent(ExerciseEditorUiEvent.SubRegionPercentChanged(muscle, sub, it)) },
                  label = { Text(text = "${sub.name} %") },
                  singleLine = true,
                  keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                  modifier = Modifier.testTag("editor_subregion_input_${sub.name}"),
                )
              }
            }
            val subErr = content.validationErrors.subRegionErrors[muscle]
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

@Composable
internal fun MeasurementProfileSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text = "Measurement Profile (1 Anchor × 1 Reactive + Pinned)")
    if (content.validationErrors.profileError != null) {
      Text(
        text = content.validationErrors.profileError,
        modifier = Modifier.testTag("editor_profile_error"),
      )
    }
    Text(text = "Anchor Dimension")
    Row(
      modifier = Modifier.horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      AnchorDimension.entries.forEach { anchor ->
        FilterChip(
          selected = content.anchorDimension == anchor,
          onClick = { onEvent(ExerciseEditorUiEvent.AnchorDimensionSelected(anchor)) },
          label = { Text(text = anchor.name) },
          modifier = Modifier.testTag("editor_anchor_chip_${anchor.name}"),
        )
      }
    }
    Text(text = "Anchor Unit Class")
    Row(
      modifier = Modifier.horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      AnchorUnitClass.entries.forEach { unitClass ->
        FilterChip(
          selected = content.anchorUnitClass == unitClass,
          onClick = { onEvent(ExerciseEditorUiEvent.AnchorUnitClassSelected(unitClass)) },
          label = { Text(text = unitClass.name) },
          modifier = Modifier.testTag("editor_anchor_unit_chip_${unitClass.name}"),
        )
      }
    }
    Text(text = "Reactive Dimension")
    Row(
      modifier = Modifier.horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ReactiveDimension.entries.forEach { reactive ->
        FilterChip(
          selected = content.reactiveDimension == reactive,
          onClick = { onEvent(ExerciseEditorUiEvent.ReactiveDimensionSelected(reactive)) },
          label = { Text(text = reactive.name) },
          modifier = Modifier.testTag("editor_reactive_chip_${reactive.name}"),
        )
      }
    }
    Text(text = "Pinned / Tracked Dimensions")
    Row(
      modifier = Modifier.horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MetricDimension.entries.forEach { dim ->
        FilterChip(
          selected = dim in content.pinnedTrackedDimensions,
          onClick = { onEvent(ExerciseEditorUiEvent.PinnedDimensionToggled(dim)) },
          label = { Text(text = dim.name) },
          modifier = Modifier.testTag("editor_pinned_chip_${dim.name}"),
        )
      }
    }
  }
}
