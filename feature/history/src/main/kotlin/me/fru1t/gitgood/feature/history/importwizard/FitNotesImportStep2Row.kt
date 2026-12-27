package me.fru1t.gitgood.feature.history.importwizard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.history.ImportDisambiguationKind
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu

/** Single exercise mapping & consolidation row card in Step 2 (`View 24`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExerciseMappingRowCard(
  row: ExerciseMappingRowUi,
  rowIndex: Int,
  onEvent: (FitNotesImportWizardUiEvent) -> Unit,
) {
  val rowTag = "fitnotes_mapping_row_${FitNotesImportWizardUiMapper.sanitizeTag(row.importedName)}"
  val showConsolidation =
    row.consolidationSuggestedName != null && !row.consolidationDismissed && !row.consolidationAccepted
  val isSkipped = row.resolution is MappingResolution.Skipped

  val overflowActions = buildList {
    add(OverflowMenuAction(id = "map_existing", label = "Map to Existing"))
    add(OverflowMenuAction(id = "create_new", label = "+ Create New Exercise"))
    add(OverflowMenuAction(id = "toggle_skip", label = if (isSkipped) "Unskip Exercise" else "Skip Exercise"))
    if (row.autoMatchedExerciseId != null) {
      add(OverflowMenuAction(id = "reset_auto", label = "Reset to Auto-Match"))
    }
    if (showConsolidation) {
      add(OverflowMenuAction(id = "accept_consolidation", label = "Accept Consolidation"))
      add(OverflowMenuAction(id = "dismiss_consolidation", label = "Dismiss Consolidation"))
    }
    if (row.disambiguationKind == ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW && !isSkipped) {
      add(
        OverflowMenuAction(
          id = "toggle_invert_sign",
          label = if (row.invertWeightSign) "Disable Sign Inversion" else "Invert Counterweight Sign",
        ),
      )
    }
  }

  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag(rowTag),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(text = row.importedName, modifier = Modifier.testTag("${rowTag}_name"))
          val categorySuffix = row.importedCategory?.let { " · $it" }.orEmpty()
          Text(
            text = "Match: ${row.confidence.name}$categorySuffix · ${row.occurrenceCount} sets",
            modifier = Modifier.testTag("${rowTag}_confidence"),
          )
        }
        RowOverflowFallbackMenu(
          actions = overflowActions,
          onActionClick = { action ->
            when (action.id) {
              "map_existing" -> onEvent(FitNotesImportWizardUiEvent.MapToExistingClicked(row.importedName))
              "create_new" -> onEvent(FitNotesImportWizardUiEvent.CreateNewExerciseClicked(row.importedName))
              "toggle_skip" -> onEvent(FitNotesImportWizardUiEvent.ToggleSkipExercise(row.importedName))
              "reset_auto" -> onEvent(FitNotesImportWizardUiEvent.ResetToAutoMatch(row.importedName))
              "accept_consolidation" -> onEvent(FitNotesImportWizardUiEvent.AcceptConsolidation(row.importedName))
              "dismiss_consolidation" -> onEvent(FitNotesImportWizardUiEvent.DismissConsolidation(row.importedName))
              "toggle_invert_sign" -> onEvent(FitNotesImportWizardUiEvent.ToggleInvertWeightSign(row.importedName))
            }
          },
          tagPrefix = "fitnotes_mapping_$rowIndex",
        )
      }

      val resolutionLabel = when (val res = row.resolution) {
        MappingResolution.Unmapped -> "Status: Unmapped (Action Required)"
        is MappingResolution.Mapped -> "Mapped → ${res.canonicalName}"
        MappingResolution.Skipped -> "Status: Skipped (sets will not be imported)"
      }
      Text(text = resolutionLabel, modifier = Modifier.testTag("${rowTag}_status"))

      val metadataHints = buildList {
        row.importedDefaultRestSeconds?.let { add("Rest ${it}s") }
        row.importedWeightIncrement?.let { add("Step $it") }
        row.importedSetupNotes?.takeIf { it.isNotBlank() }?.let { add("Notes: $it") }
      }
      if (metadataHints.isNotEmpty()) {
        Text(text = metadataHints.joinToString(" · "), modifier = Modifier.testTag("${rowTag}_metadata"))
      }

      if (row.disambiguationKind != null && !isSkipped) {
        Step2DisambiguationCard(
          row = row,
          rowTag = rowTag,
          onToggleInvertSign = {
            onEvent(FitNotesImportWizardUiEvent.ToggleInvertWeightSign(row.importedName))
          },
        )
      }

      if (showConsolidation) {
        OutlinedCard(
          modifier = Modifier
            .fillMaxWidth()
            .testTag("${rowTag}_consolidation_card"),
        ) {
          Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Text(text = "Soft Consolidation: align to \"${row.consolidationSuggestedName}\"?")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              OutlinedButton(
                onClick = { onEvent(FitNotesImportWizardUiEvent.AcceptConsolidation(row.importedName)) },
                modifier = Modifier.testTag("${rowTag}_accept_consolidation"),
              ) { Text(text = "Accept") }
              TextButton(
                onClick = { onEvent(FitNotesImportWizardUiEvent.DismissConsolidation(row.importedName)) },
                modifier = Modifier.testTag("${rowTag}_dismiss_consolidation"),
              ) { Text(text = "Dismiss") }
            }
          }
        }
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedButton(
          onClick = { onEvent(FitNotesImportWizardUiEvent.MapToExistingClicked(row.importedName)) },
          modifier = Modifier.testTag("${rowTag}_map_button"),
        ) { Text(text = "Map to Existing") }
        OutlinedButton(
          onClick = { onEvent(FitNotesImportWizardUiEvent.CreateNewExerciseClicked(row.importedName)) },
          modifier = Modifier.testTag("${rowTag}_create_button"),
        ) { Text(text = "+ Create New Exercise") }
        TextButton(
          onClick = { onEvent(FitNotesImportWizardUiEvent.ToggleSkipExercise(row.importedName)) },
          modifier = Modifier.testTag("${rowTag}_skip_button"),
        ) { Text(text = if (isSkipped) "Unskip" else "Skip Exercise") }
      }
    }
  }
}

@Composable
private fun Step2DisambiguationCard(
  row: ExerciseMappingRowUi,
  rowTag: String,
  onToggleInvertSign: () -> Unit,
) {
  OutlinedCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("${rowTag}_disambiguation_card"),
  ) {
    Column(
      modifier = Modifier.padding(8.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      when (row.disambiguationKind) {
        ImportDisambiguationKind.COUNTERWEIGHT_ASSISTED_BW -> {
          Text(text = "Assisted bodyweight counterweight detected.")
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Checkbox(
              checked = row.invertWeightSign,
              onCheckedChange = { onToggleInvertSign() },
              modifier = Modifier.testTag("${rowTag}_invert_sign_toggle"),
            )
            Text(text = "Invert counterweight sign (+60 lb → -60 lb offset)")
          }
        }
        ImportDisambiguationKind.PNEUMATIC_PSI_UNIT ->
          Text(text = "Pneumatic station: imported resistance values map to PSI.")
        ImportDisambiguationKind.PER_SIDE_VS_TOTAL_WEIGHT ->
          Text(text = "Per-side implement: verify whether FitNotes logged single-hand weight.")
        null -> Unit
      }
    }
  }
}
