package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftExerciseItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.ui.OverflowMenuAction
import me.fru1t.gitgood.core.ui.RowOverflowFallbackMenu
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Obsidian planned exercise / superset section header with `💤 Ns` badge, setup summary, reorder & `⋮` overflow. */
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
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  val overflowActions = buildList {
    add(
      OverflowMenuAction(
        id = "reorder",
        label = if (isReorderSectionsMode) "Done Reordering" else "Reorder Sections",
      ),
    )
    if (totalSections >= 2) {
      when {
        mergeSourceSectionId == null -> add(OverflowMenuAction("merge_start", "Merge Superset"))
        mergeSourceSectionId == section.sectionId -> add(OverflowMenuAction("merge_cancel", "Cancel Superset Merge"))
        else -> add(OverflowMenuAction("merge_confirm", "Merge Into This Section"))
      }
    }
    if (section.isSupersetGroup && section.exercises.size >= 2) {
      section.exercises.forEach { ex ->
        add(OverflowMenuAction("extract_${ex.draftExerciseId}", "Extract ${ex.canonicalName}"))
      }
    }
  }

  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(top = 6.dp)
      .testTag("workout_section_${section.sectionId}_header"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    if (mergeSourceSectionId != null && totalSections >= 2) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        if (mergeSourceSectionId == section.sectionId) {
          TextButton(
            onClick = { onEvent(ActiveWorkoutUiEvent.CancelMergeSuperset) },
            modifier = Modifier.testTag("workout_section_${section.sectionId}_merge_cancel"),
          ) { Text("Cancel Merge", style = typography.monoLabelSm, color = colors.inkSecondary) }
        } else {
          Button(
            onClick = { onEvent(ActiveWorkoutUiEvent.ConfirmMergeSuperset(section.sectionId)) },
            colors = ButtonDefaults.buttonColors(containerColor = colors.xp, contentColor = colors.inkInverse),
            modifier = Modifier.testTag("workout_section_${section.sectionId}_merge_target"),
          ) { Text("Merge Here", style = typography.monoLabelSm) }
        }
      }
    }

    section.exercises.forEachIndexed { exIndex, exercise ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (section.isSupersetGroup) {
          Box(
            modifier = Modifier
              .size(width = 4.dp, height = 28.dp)
              .clip(RoundedCornerShape(GitGoodRadii.full))
              .background(colors.supersetColor(exIndex)),
          )
        }
        Column(
          modifier = Modifier
            .weight(1f)
            .testTag("workout_exercise_${exercise.draftExerciseId}_header")
            .clickable { onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(exercise.draftExerciseId)) },
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = exercise.customSectionTitle ?: exercise.canonicalName,
              style = typography.titleMd,
              color = colors.inkPrimary,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f, fill = false),
            )
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.card,
              border = BorderStroke(1.dp, colors.border),
            ) {
              Text(
                text = "💤 ${exercise.restSecondsEffective}s",
                style = typography.monoMicro,
                color = colors.inkSecondary,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
              )
            }
          }
          val summary = buildList {
            exercise.stationSnapshot.presetName?.let { add(it) }
            exercise.setupNotes?.takeIf { it.isNotBlank() }?.let { add(it) }
            if (exercise.hasActiveInjury) add("⚠ Injury")
            if (exercise.isCutShort) add("Cut Short")
            if (section.isSupersetGroup) add("Superset")
          }.joinToString(" · ")
          if (summary.isNotEmpty()) {
            Text(
              text = summary,
              style = typography.labelSm,
              color = if (exercise.hasActiveInjury) colors.injury else colors.inkMuted,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        if (exIndex == 0) {
          if (isReorderSectionsMode) {
            if (sectionIndex > 0) {
              TextButton(
                onClick = { onEvent(ActiveWorkoutUiEvent.MoveSection(section.sectionId, -1)) },
                modifier = Modifier.testTag("workout_section_${section.sectionId}_move_up"),
              ) { Text("↑", style = typography.monoTitleMd, color = colors.xpHi) }
            }
            if (sectionIndex < totalSections - 1) {
              TextButton(
                onClick = { onEvent(ActiveWorkoutUiEvent.MoveSection(section.sectionId, 1)) },
                modifier = Modifier.testTag("workout_section_${section.sectionId}_move_down"),
              ) { Text("↓", style = typography.monoTitleMd, color = colors.xpHi) }
            }
          }
          RowOverflowFallbackMenu(
            actions = overflowActions,
            tagPrefix = "workout_section_${section.sectionId}",
            onActionClick = { action ->
              when {
                action.id == "reorder" -> onEvent(ActiveWorkoutUiEvent.ToggleSectionReorderMode(!isReorderSectionsMode))
                action.id == "merge_start" -> onEvent(ActiveWorkoutUiEvent.StartMergeSuperset(section.sectionId))
                action.id == "merge_cancel" -> onEvent(ActiveWorkoutUiEvent.CancelMergeSuperset)
                action.id == "merge_confirm" -> onEvent(ActiveWorkoutUiEvent.ConfirmMergeSuperset(section.sectionId))
                action.id.startsWith("extract_") -> onEvent(
                  ActiveWorkoutUiEvent.ExtractFromSuperset(section.sectionId, action.id.removePrefix("extract_")),
                )
              }
            },
          )
        }
      }
    }
  }
}

/** Helper resolving the owning [ActiveDraftExerciseItem] for a set inside a section. */
fun resolveExerciseForSet(
  section: ActiveDraftSectionItem,
  draftExerciseId: String,
): ActiveDraftExerciseItem =
  section.exercises.firstOrNull { it.draftExerciseId == draftExerciseId }
    ?: section.exercises.first()
