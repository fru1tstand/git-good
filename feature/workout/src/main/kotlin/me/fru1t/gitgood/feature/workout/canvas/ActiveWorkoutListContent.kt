package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.UiLoadState

/** Scrollable section & set list for View 5 (Completed locked block above, Planned block below). */
@Composable
fun ActiveWorkoutSetList(
  content: ActiveWorkoutSuccessContent,
  state: ActiveWorkoutUiState,
  listState: LazyListState,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    state = listState,
    modifier = modifier
      .fillMaxSize()
      .padding(horizontal = 12.dp)
      .testTag("workout_canvas_list"),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (content.copiedFromTemplateName != null) {
      item(key = "copied_origin_banner") {
        Text(
          text = "Carried over from ${content.copiedFromTemplateName}",
          modifier = Modifier.testTag("workout_copied_banner"),
        )
      }
    }

    if (content.missingBodyweightForRelativeExercise || content.synergistPreFatigueWarnings.isNotEmpty()) {
      item(key = "session_warnings") {
        WorkoutSessionWarningsBanner(
          warnings = content.synergistPreFatigueWarnings,
          missingBodyweight = content.missingBodyweightForRelativeExercise,
          onEvent = onEvent,
        )
      }
    }

    content.sections.forEachIndexed { sectionIndex, section ->
      item(key = "sec_header_${section.sectionId}") {
        ActiveWorkoutSectionHeader(
          section = section,
          sectionIndex = sectionIndex,
          totalSections = content.sections.size,
          isReorderSectionsMode = state.isReorderSectionsMode,
          mergeSourceSectionId = state.supersetMergeSourceSectionId,
          onEvent = onEvent,
        )
      }

      if (!state.isReorderSectionsMode) {
        if (section.completedSets.isNotEmpty()) {
          item(key = "sec_completed_label_${section.sectionId}") {
            SectionBlockLabel(
              text = "Completed (Locked) — ${section.completedSets.size}",
              tag = "workout_section_${section.sectionId}_completed_label",
            )
          }
          items(
            items = section.completedSets,
            key = { "set_${it.setId}" },
          ) { set ->
            val idx = section.completedSets.indexOf(set)
            ActiveWorkoutSetRow(
              sectionId = section.sectionId,
              set = set,
              exercise = resolveExerciseForSet(section, set.draftExerciseId),
              isSupersetGroup = section.isSupersetGroup,
              unitSystem = state.unitSystem,
              canMoveUp = idx > 0,
              canMoveDown = idx < section.completedSets.lastIndex,
              onEvent = onEvent,
            )
          }
        }

        if (section.plannedSets.isNotEmpty()) {
          item(key = "sec_planned_label_${section.sectionId}") {
            SectionBlockLabel(
              text = "Planned — ${section.plannedSets.size}",
              tag = "workout_section_${section.sectionId}_planned_label",
            )
          }
          items(
            items = section.plannedSets,
            key = { "set_${it.setId}" },
          ) { set ->
            val idx = section.plannedSets.indexOf(set)
            ActiveWorkoutSetRow(
              sectionId = section.sectionId,
              set = set,
              exercise = resolveExerciseForSet(section, set.draftExerciseId),
              isSupersetGroup = section.isSupersetGroup,
              unitSystem = state.unitSystem,
              canMoveUp = idx > 0,
              canMoveDown = idx < section.plannedSets.lastIndex,
              onEvent = onEvent,
            )
          }
        }
      }
    }

    item(key = "bottom_actions") {
      CanvasBottomActions(
        canFinish = content.completedSetRowsCount >= 1,
        isCommitting = state.footerState.isCommitting,
        onEvent = onEvent,
      )
    }
  }
}

/** Blank slate draft content when zero exercise sections exist (`total_set_rows_count == 0`). */
@Composable
fun BlankSlateWorkoutContent(
  message: String,
  canFinish: Boolean,
  isCommitting: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxSize()
      .padding(16.dp)
      .testTag("workout_blank_slate"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Text(text = message)
    CanvasBottomActions(
      canFinish = canFinish,
      isCommitting = isCommitting,
      onEvent = onEvent,
    )
  }
}

/** Bottom `+ Add Exercise` CTA and scroll-bottom escape links (`Pause and go back`, `Finish Workout`). */
@Composable
fun CanvasBottomActions(
  canFinish: Boolean,
  isCommitting: Boolean,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    OutlinedButton(
      onClick = { onEvent(ActiveWorkoutUiEvent.AddExerciseClicked) },
      modifier = Modifier
        .fillMaxWidth()
        .testTag("workout_add_exercise_button"),
    ) {
      Text("+ Add Exercise")
    }
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      TextButton(
        onClick = { onEvent(ActiveWorkoutUiEvent.PauseAndGoBackClicked) },
        modifier = Modifier.testTag("workout_escape_pause_back"),
      ) {
        Text("Pause and go back")
      }
      TextButton(
        onClick = { onEvent(ActiveWorkoutUiEvent.FinishWorkoutClicked) },
        enabled = canFinish && !isCommitting,
        modifier = Modifier.testTag("workout_escape_finish"),
      ) {
        Text("Finish Workout")
      }
    }
  }
}

internal fun computeFlatListKeys(state: ActiveWorkoutUiState): List<String> {
  val content = (state.loadState as? UiLoadState.Success)?.data ?: return emptyList()
  return buildList {
    if (content.copiedFromTemplateName != null) add("copied_origin_banner")
    if (content.missingBodyweightForRelativeExercise || content.synergistPreFatigueWarnings.isNotEmpty()) {
      add("session_warnings")
    }
    content.sections.forEach { section ->
      add("sec_header_${section.sectionId}")
      if (!state.isReorderSectionsMode) {
        if (section.completedSets.isNotEmpty()) {
          add("sec_completed_label_${section.sectionId}")
          section.completedSets.forEach { add("set_${it.setId}") }
        }
        if (section.plannedSets.isNotEmpty()) {
          add("sec_planned_label_${section.sectionId}")
          section.plannedSets.forEach { add("set_${it.setId}") }
        }
      }
    }
    add("bottom_actions")
  }
}
