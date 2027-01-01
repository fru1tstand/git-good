package me.fru1t.gitgood.feature.library.editor

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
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
import me.fru1t.gitgood.core.model.MeasurementProfile
import me.fru1t.gitgood.core.model.MetricDimension
import me.fru1t.gitgood.core.model.MuscleSubRegion
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.model.SpeedDisplayUnit
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.components.horizontalEdgeFade
import me.fru1t.gitgood.feature.library.list.displayLabel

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
      Text(text = "Exercise Family (Reactive: ${content.reactiveDimension.displayLabel()})")
      OutlinedButton(
        onClick = { onEvent(ExerciseEditorUiEvent.OpenCreateFamilyDialog) },
        modifier = Modifier.testTag("editor_family_new_button"),
      ) {
        Text(text = "+ New Family")
      }
    }
    EditorChipScrollRow {
      content.families.forEach { family ->
        FilterChip(
          selected = content.familyId == family.id,
          onClick = { onEvent(ExerciseEditorUiEvent.FamilySelected(family.id)) },
          label = {
            Text(text = "${family.name} (${family.primaryMuscle.displayName} · ${family.reactiveDimension.displayLabel()})")
          },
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

@OptIn(ExperimentalLayoutApi::class)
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
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .heightIn(max = 420.dp)
          .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = content.newFamilyNameInput,
          onValueChange = { onEvent(ExerciseEditorUiEvent.NewFamilyNameChanged(it)) },
          label = { Text(text = "Family name") },
          singleLine = true,
          isError = content.newFamilyError != null,
          modifier = Modifier.fillMaxWidth().testTag("editor_create_family_name"),
        )
        if (content.newFamilyError != null) {
          Text(
            text = content.newFamilyError,
            modifier = Modifier.testTag("editor_create_family_error"),
          )
        }
        Text(text = "Primary Muscle:")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          MajorMuscleGroup.entries.forEach { muscle ->
            FilterChip(
              selected = content.newFamilyPrimaryMuscle == muscle,
              onClick = { onEvent(ExerciseEditorUiEvent.NewFamilyPrimaryMuscleSelected(muscle)) },
              label = { Text(text = muscle.displayName) },
              modifier = Modifier.testTag("editor_create_family_muscle_${muscle.name}"),
            )
          }
        }
        Text(text = "Reactive Dimension:")
        EditorChipScrollRow {
          ReactiveDimension.entries.forEach { dim ->
            FilterChip(
              selected = content.newFamilyReactive == dim,
              onClick = { onEvent(ExerciseEditorUiEvent.NewFamilyReactiveSelected(dim)) },
              label = { Text(text = dim.displayLabel()) },
              modifier = Modifier.testTag("editor_create_family_reactive_${dim.name}"),
            )
          }
        }
        Text(text = "Default Sub-Region Shares (%):")
        MuscleSubRegion.forGroup(content.newFamilyPrimaryMuscle).forEach { sub ->
          OutlinedTextField(
            value = content.newFamilySubRegionPercentages[sub].orEmpty(),
            onValueChange = {
              onEvent(ExerciseEditorUiEvent.NewFamilySubRegionPercentChanged(sub, it))
            },
            label = { Text(text = "${sub.name} %") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier
              .fillMaxWidth()
              .testTag("editor_create_family_subregion_${sub.name}"),
          )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeasurementProfileSection(
  content: ExerciseEditorContent,
  onEvent: (ExerciseEditorUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(text = "Measurement Profile (P01–P12)")
      TextButton(
        onClick = { onEvent(ExerciseEditorUiEvent.ToggleCustomProfileExpanded) },
        modifier = Modifier.testTag("editor_custom_profile_toggle"),
      ) {
        Text(text = if (content.isCustomProfileExpanded) "Hide Custom" else "Custom")
      }
    }
    if (content.validationErrors.profileError != null) {
      Text(
        text = content.validationErrors.profileError,
        modifier = Modifier.testTag("editor_profile_error"),
      )
    }

    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      MeasurementProfile.STANDARD_PROFILES.forEach { profile ->
        FilterChip(
          selected = content.selectedProfileId == profile.id,
          onClick = { onEvent(ExerciseEditorUiEvent.MeasurementProfileSelected(profile)) },
          label = { Text(text = "${profile.id} · ${profile.name}") },
          modifier = Modifier.testTag("editor_profile_chip_${profile.id}"),
        )
      }
    }

    if (content.anchorDimension == AnchorDimension.SPEED) {
      Text(text = "Speed Unit")
      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        FilterChip(
          selected = content.preferredSpeedUnit == null,
          onClick = { onEvent(ExerciseEditorUiEvent.PreferredSpeedUnitSelected(null)) },
          label = { Text(text = "Auto (Default)") },
          modifier = Modifier.testTag("editor_speed_unit_AUTO"),
        )
        SpeedDisplayUnit.entries.forEach { unit ->
          FilterChip(
            selected = content.preferredSpeedUnit == unit,
            onClick = { onEvent(ExerciseEditorUiEvent.PreferredSpeedUnitSelected(unit)) },
            label = { Text(text = unit.label) },
            modifier = Modifier.testTag("editor_speed_unit_${unit.name}"),
          )
        }
      }
    }

    if (content.isCustomProfileExpanded) {
      Text(text = "Anchor Dimension")
      EditorChipScrollRow {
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
      EditorChipScrollRow {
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
      EditorChipScrollRow {
        ReactiveDimension.entries.forEach { reactive ->
          FilterChip(
            selected = content.reactiveDimension == reactive,
            onClick = { onEvent(ExerciseEditorUiEvent.ReactiveDimensionSelected(reactive)) },
            label = { Text(text = reactive.displayLabel()) },
            modifier = Modifier.testTag("editor_reactive_chip_${reactive.name}"),
          )
        }
      }
      Text(text = "Pinned / Tracked Dimensions")
      EditorChipScrollRow {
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
}

@Composable
internal fun EditorChipScrollRow(content: @Composable RowScope.() -> Unit) {
  val scrollState = rememberScrollState()
  Row(
    modifier = Modifier
      .horizontalEdgeFade(scrollState)
      .horizontalScroll(scrollState),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    content = content,
  )
}
