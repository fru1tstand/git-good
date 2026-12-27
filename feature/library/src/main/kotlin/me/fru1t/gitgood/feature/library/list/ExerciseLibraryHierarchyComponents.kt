package me.fru1t.gitgood.feature.library.list

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.MovementVerb
import me.fru1t.gitgood.core.model.ReactiveDimension
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.components.displayName

@Composable
internal fun LibraryMuscleGroupSection(
  group: ExerciseLibraryMuscleGroupUi,
  isExpanded: Boolean,
  expandedFamilyIds: Set<String>,
  autoExpandFamilies: Boolean,
  showHidden: Boolean,
  isBulkMode: Boolean,
  selectedExerciseIds: Set<String>,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("library_muscle_section_${group.muscle.name}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier
          .fillMaxWidth()
          .clickable { onEvent(ExerciseLibraryUiEvent.ToggleMuscleExpanded(group.muscle)) }
          .testTag("library_muscle_header_${group.muscle.name}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = group.muscle.displayName)
          val hiddenText = if (!showHidden && group.hiddenVariantCount > 0) {
            " · +${group.hiddenVariantCount} hidden"
          } else {
            ""
          }
          Text(
            text = "${group.families.size} families · ${group.visibleVariantCount} variants$hiddenText",
          )
        }
        Text(text = if (isExpanded) "Collapse" else "Expand")
      }

      if (isExpanded) {
        HorizontalDivider()
        group.families.forEach { family ->
          LibraryFamilyCard(
            family = family,
            isDetailsExpanded = autoExpandFamilies || family.familyId in expandedFamilyIds,
            showHidden = showHidden,
            isBulkMode = isBulkMode,
            selectedExerciseIds = selectedExerciseIds,
            onEvent = onEvent,
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibraryFamilyCard(
  family: ExerciseLibraryFamilyGroupUi,
  isDetailsExpanded: Boolean,
  showHidden: Boolean,
  isBulkMode: Boolean,
  selectedExerciseIds: Set<String>,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  OutlinedCard(
    modifier = modifier
      .fillMaxWidth()
      .testTag("library_family_card_${family.familyId}"),
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = family.familyName)
          Text(
            text = "${family.reactiveDimension.displayLabel()} · ${family.variants.size} variant(s)",
          )
        }
        TextButton(
          onClick = { onEvent(ExerciseLibraryUiEvent.ToggleFamilyExpanded(family.familyId)) },
          modifier = Modifier.testTag("library_family_manage_${family.familyId}"),
        ) {
          Text(text = if (isDetailsExpanded) "Hide Rows" else "Manage (${family.variants.size})")
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        family.variants.forEach { variant ->
          val isSelected = isBulkMode && variant.id in selectedExerciseIds
          val chipText = if (variant.isHidden) "${variant.variantChipLabel} [Hidden]" else variant.variantChipLabel
          FilterChip(
            selected = isSelected,
            onClick = { onEvent(ExerciseLibraryUiEvent.ExerciseRowClicked(variant.id)) },
            label = { Text(text = chipText) },
            modifier = Modifier.testTag("library_variant_chip_${variant.id}"),
          )
        }
        if (!showHidden && family.hiddenVariantCount > 0) {
          FilterChip(
            selected = false,
            onClick = { onEvent(ExerciseLibraryUiEvent.ShowHiddenToggled) },
            label = { Text(text = "+${family.hiddenVariantCount} hidden") },
            modifier = Modifier.testTag("library_family_hidden_chip_${family.familyId}"),
          )
        }
      }

      if (isDetailsExpanded) {
        HorizontalDivider()
        family.variants.forEach { row ->
          ExerciseLibraryRow(
            row = row,
            isBulkMode = isBulkMode,
            isSelected = row.id in selectedExerciseIds,
            onEvent = onEvent,
          )
        }
      }
    }
  }
}

@Composable
internal fun ExerciseLibraryRow(
  row: ExerciseLibraryRowUi,
  isBulkMode: Boolean,
  isSelected: Boolean,
  onEvent: (ExerciseLibraryUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .clickable { onEvent(ExerciseLibraryUiEvent.ExerciseRowClicked(row.id)) }
      .padding(vertical = 4.dp)
      .testTag("library_row_${row.id}"),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isBulkMode) {
      Checkbox(
        checked = isSelected,
        onCheckedChange = { onEvent(ExerciseLibraryUiEvent.ToggleSelectExercise(row.id)) },
        modifier = Modifier.testTag("library_row_checkbox_${row.id}"),
      )
    }
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      val hiddenTag = if (row.isHidden) " [Hidden]" else ""
      Text(text = "${row.canonicalName}$hiddenTag")
      Text(text = "${row.movementVerb.displayLabel()} · ${row.equipmentLabel} · ${row.loadModeLabel}")
      Text(
        text = "v${row.activeVersionNum} · ${row.totalCommitsCount} commits · ${row.referencedByTemplateIds.size} templates",
      )
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
      TextButton(
        onClick = { onEvent(ExerciseLibraryUiEvent.ToggleExerciseHiddenClicked(row.id, row.isHidden)) },
        modifier = Modifier.testTag("library_row_toggle_hidden_${row.id}"),
      ) {
        Text(text = if (row.isHidden) "Unhide" else "Hide")
      }
      RowOverflowFallbackMenu(
        actions = listOf(
          OverflowMenuAction(id = "edit", label = "Edit"),
          OverflowMenuAction(
            id = "toggle_hidden",
            label = if (row.isHidden) "Unhide" else "Hide",
          ),
          OverflowMenuAction(id = "merge", label = "Merge into Another Exercise"),
          OverflowMenuAction(id = "delete", label = "Delete", isDestructive = true),
        ),
        onActionClick = { action ->
          when (action.id) {
            "edit" -> onEvent(ExerciseLibraryUiEvent.ExerciseRowClicked(row.id))
            "toggle_hidden" -> onEvent(
              ExerciseLibraryUiEvent.ToggleExerciseHiddenClicked(row.id, row.isHidden),
            )
            "merge" -> onEvent(ExerciseLibraryUiEvent.OpenMergeModal(row.id))
            "delete" -> onEvent(ExerciseLibraryUiEvent.RequestDeleteExercise(row.id))
          }
        },
        tagPrefix = "library_row_${row.id}",
      )
    }
  }
}

internal fun ReactiveDimension.displayLabel(): String = when (this) {
  ReactiveDimension.REPS -> "Reps"
  ReactiveDimension.DURATION -> "Duration"
  ReactiveDimension.DISTANCE -> "Distance"
  ReactiveDimension.CYCLES -> "Cycles"
}

internal fun MovementVerb.displayLabel(): String = when (this) {
  MovementVerb.PRESS -> "Press"
  MovementVerb.ROW -> "Row"
  MovementVerb.FLY -> "Fly"
  MovementVerb.CURL -> "Curl"
  MovementVerb.EXTENSION -> "Extension"
  MovementVerb.RAISE -> "Raise"
  MovementVerb.PULLDOWN -> "Pulldown"
  MovementVerb.COMPOUND -> "Compound"
  MovementVerb.CONDITIONING -> "Conditioning"
}
