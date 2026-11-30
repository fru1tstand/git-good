package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.SynergistPreFatigueWarning
import me.fru1t.gitgood.core.model.RirFeedback

/** Session-level banners for synergist pre-fatigue warnings and missing bodyweight prompts. */
@Composable
fun WorkoutSessionWarningsBanner(
  warnings: List<SynergistPreFatigueWarning>,
  missingBodyweight: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (missingBodyweight) {
      Surface(
        tonalElevation = 2.dp,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("workout_missing_bw_banner")
          .clickable { onEvent(ActiveWorkoutUiEvent.LogBodyweightClicked) },
      ) {
        Row(
          modifier = Modifier.padding(12.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Bodyweight missing for relative exercise (showing relative load).",
            modifier = Modifier.weight(1f),
          )
          OutlinedButton(
            onClick = { onEvent(ActiveWorkoutUiEvent.LogBodyweightClicked) },
            modifier = Modifier.testTag("workout_log_bw_button"),
          ) { Text("Log BW") }
        }
      }
    }
    if (warnings.isNotEmpty()) {
      Surface(
        tonalElevation = 1.dp,
        modifier = Modifier
          .fillMaxWidth()
          .testTag("workout_synergist_warnings"),
      ) {
        Column(
          modifier = Modifier.padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(text = "Synergist Pre-Fatigue Warnings")
          warnings.forEach { warning ->
            Text(
              text = "• ${warning.message}",
              modifier = Modifier.testTag("workout_synergist_warning_${warning.muscleId.name.lowercase()}"),
            )
          }
        }
      }
    }
  }
}

/** Section header card (standalone exercise or merged superset group) with reorder, merge/extract, and RIR controls. */
@Composable
fun ActiveWorkoutSectionHeader(
  section: ActiveDraftSectionItem,
  sectionIndex: Int,
  totalSections: Int,
  isReorderSectionsMode: Boolean,
  mergeSourceSectionId: String?,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    tonalElevation = 2.dp,
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_section_${section.sectionId}_header"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          modifier = Modifier.weight(1f),
        ) {
          TextButton(
            onClick = { onEvent(ActiveWorkoutUiEvent.ToggleSectionReorderMode(!isReorderSectionsMode)) },
            modifier = Modifier.testTag("workout_section_${section.sectionId}_reorder_handle"),
          ) { Text("≡") }
          Text(
            text = if (section.isSupersetGroup) "Superset Group" else "Exercise Section",
          )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
          if (isReorderSectionsMode) {
            if (sectionIndex > 0) {
              TextButton(
                onClick = { onEvent(ActiveWorkoutUiEvent.MoveSection(section.sectionId, -1)) },
                modifier = Modifier.testTag("workout_section_${section.sectionId}_move_up"),
              ) { Text("↑") }
            }
            if (sectionIndex < totalSections - 1) {
              TextButton(
                onClick = { onEvent(ActiveWorkoutUiEvent.MoveSection(section.sectionId, 1)) },
                modifier = Modifier.testTag("workout_section_${section.sectionId}_move_down"),
              ) { Text("↓") }
            }
          }
          if (totalSections >= 2) {
            when {
              mergeSourceSectionId == null -> {
                TextButton(
                  onClick = { onEvent(ActiveWorkoutUiEvent.StartMergeSuperset(section.sectionId)) },
                  modifier = Modifier.testTag("workout_section_${section.sectionId}_merge_superset"),
                ) { Text("Merge Superset") }
              }
              mergeSourceSectionId == section.sectionId -> {
                TextButton(
                  onClick = { onEvent(ActiveWorkoutUiEvent.CancelMergeSuperset) },
                  modifier = Modifier.testTag("workout_section_${section.sectionId}_merge_cancel"),
                ) { Text("Cancel Merge") }
              }
              else -> {
                Button(
                  onClick = { onEvent(ActiveWorkoutUiEvent.ConfirmMergeSuperset(section.sectionId)) },
                  modifier = Modifier.testTag("workout_section_${section.sectionId}_merge_target"),
                ) { Text("Merge Here") }
              }
            }
          }
        }
      }

      section.exercises.forEach { exercise ->
        ExerciseTitleAndRirRow(
          sectionId = section.sectionId,
          isSupersetGroup = section.isSupersetGroup,
          canExtract = section.isSupersetGroup && section.exercises.size >= 2,
          exercise = exercise,
          onEvent = onEvent,
        )
      }
    }
  }
}

@Composable
private fun ExerciseTitleAndRirRow(
  sectionId: String,
  isSupersetGroup: Boolean,
  canExtract: Boolean,
  exercise: ActiveDraftExerciseItem,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Column(
        modifier = Modifier
          .weight(1f)
          .testTag("workout_exercise_${exercise.draftExerciseId}_header")
          .clickable { onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(exercise.draftExerciseId)) },
      ) {
        Text(text = exercise.customSectionTitle ?: exercise.canonicalName)
        val details = buildList {
          add("Rest ${exercise.restSecondsEffective}s")
          if (exercise.hasActiveInjury) add("Injury Flag")
          if (exercise.isCutShort) add("Cut Short")
          if (isSupersetGroup) add("Superset")
        }.joinToString(" · ")
        Text(text = details)
      }
      if (canExtract) {
        TextButton(
          onClick = { onEvent(ActiveWorkoutUiEvent.ExtractFromSuperset(sectionId, exercise.draftExerciseId)) },
          modifier = Modifier.testTag("workout_exercise_${exercise.draftExerciseId}_extract"),
        ) { Text("Extract") }
      }
    }

    val allPlannedDone = exercise.sets.isNotEmpty() && exercise.sets.all { it.isCompleted }
    if (allPlannedDone || exercise.rirFeedback != null) {
      QuickRirSelectorRow(
        draftExerciseId = exercise.draftExerciseId,
        selectedRir = exercise.rirFeedback,
        onSelect = { rir -> onEvent(ActiveWorkoutUiEvent.SetExerciseRir(exercise.draftExerciseId, rir)) },
      )
    }
  }
}

/** Per-exercise Quick RIR selector (`Easy 4+` / `Mod ~2` / `Hard 0–1`), never mutating `[F]`. */
@Composable
fun QuickRirSelectorRow(
  draftExerciseId: String,
  selectedRir: RirFeedback?,
  onSelect: (RirFeedback?) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_rir_${draftExerciseId}"),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(text = "RIR:")
    listOf(
      RirFeedback.EASY to "Easy 4+",
      RirFeedback.MODERATE to "Mod ~2",
      RirFeedback.HARD to "Hard 0–1",
    ).forEach { (rir, label) ->
      val selected = selectedRir == rir
      val nextValue = if (selected) null else rir
      val tag = "workout_rir_${draftExerciseId}_${rir.name.lowercase()}"
      if (selected) {
        Button(
          onClick = { onSelect(nextValue) },
          modifier = Modifier.testTag(tag),
        ) { Text(label) }
      } else {
        OutlinedButton(
          onClick = { onSelect(nextValue) },
          modifier = Modifier.testTag(tag),
        ) { Text(label) }
      }
    }
  }
}

/** Renders the Completed Block (locked/dimmed above) or Planned Block (below) divider header. */
@Composable
fun SectionBlockLabel(
  text: String,
  tag: String,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier.fillMaxWidth().padding(vertical = 2.dp)) {
    Text(text = text, modifier = Modifier.testTag(tag))
    HorizontalDivider()
  }
}

/** Helper resolving the owning [ActiveDraftExerciseItem] for a set inside a section. */
fun resolveExerciseForSet(
  section: ActiveDraftSectionItem,
  draftExerciseId: String,
): ActiveDraftExerciseItem =
  section.exercises.firstOrNull { it.draftExerciseId == draftExerciseId }
    ?: section.exercises.first()
