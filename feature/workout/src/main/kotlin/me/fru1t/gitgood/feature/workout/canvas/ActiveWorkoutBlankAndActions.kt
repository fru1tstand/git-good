package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.ui.UiLoadState
import me.fru1t.gitgood.core.ui.components.AddExerciseMuscleCard
import me.fru1t.gitgood.core.ui.components.CompactEffortStrip
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.workout.footer.FooterUiState

/** Blank slate draft content when zero sections and zero muscle slots exist. */
@Composable
fun BlankSlateWorkoutContent(
  message: String,
  footerState: FooterUiState,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  var draftSlider by remember(footerState.effortSlider) { mutableFloatStateOf(footerState.effortSlider.toFloat()) }
  val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
  Column(
    modifier = modifier
      .fillMaxSize()
      .verticalScroll(rememberScrollState())
      .padding(
        start = GitGoodSpacing.screenHorizontal,
        end = GitGoodSpacing.screenHorizontal,
        top = 10.dp,
        bottom = 112.dp + navBarBottom,
      )
      .testTag("workout_blank_slate"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    CanvasSessionEyebrow(title = "Blank Workout", isDraftStaging = true)
    CompactEffortStrip(
      effortValue = draftSlider,
      onEffortChange = { draftSlider = it },
      isFixedThreeSets = footerState.setCountMode == DraftSetCountMode.FIXED_3,
      onToggleSetCountMode = { onEvent(ActiveWorkoutUiEvent.ToggleSetCountMode) },
      hasManualPins = footerState.hasManualPins,
      onResetManualPins = { onEvent(ActiveWorkoutUiEvent.ResetManualPins) },
      isLocked = footerState.isEffortLocked,
      onLockAndApply = {
        onEvent(ActiveWorkoutUiEvent.LockAndApplyEffortGoal(EffortLevelSpec.clamp(draftSlider.roundToInt())))
      },
      onDismissEffort = { onEvent(ActiveWorkoutUiEvent.DismissEffortCard) },
      onUnlockEffort = { onEvent(ActiveWorkoutUiEvent.UnlockEffortSlider) },
      tagPrefix = "workout_draft_effort_strip",
    )
    Text(
      text = message,
      style = GitGoodTheme.typography.bodyMd,
      color = GitGoodTheme.colors.inkSecondary,
    )
    CanvasBottomActions(
      canFinish = footerState.canFinishEarly,
      isCommitting = footerState.isCommitting,
      highlightedMuscles = emptySet(),
      onEvent = onEvent,
    )
  }
}

/** Unified bottom `AddExerciseMuscleCard` + scroll-bottom escape links (`Pause & Hub`, `Finish Workout`). */
@Composable
fun CanvasBottomActions(
  canFinish: Boolean,
  isCommitting: Boolean,
  highlightedMuscles: Set<MajorMuscleGroup>,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(
    modifier = modifier
      .fillMaxWidth()
      .padding(vertical = 8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    AddExerciseMuscleCard(
      onMuscleClick = { muscle -> onEvent(ActiveWorkoutUiEvent.AddMuscleSlot(muscle)) },
      onSearchAllClick = { onEvent(ActiveWorkoutUiEvent.AddExerciseClicked) },
      highlightedMuscles = highlightedMuscles,
      tagPrefix = "workout_add_exercise_card",
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      TextButton(
        onClick = { onEvent(ActiveWorkoutUiEvent.PauseAndGoBackClicked) },
        modifier = Modifier.testTag("workout_escape_pause_back"),
      ) {
        Text(
          text = "Pause and go back",
          style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
          color = colors.inkSecondary,
        )
      }
      TextButton(
        onClick = { onEvent(ActiveWorkoutUiEvent.FinishWorkoutClicked) },
        enabled = canFinish && !isCommitting,
        modifier = Modifier.testTag("workout_escape_finish"),
      ) {
        Text(
          text = "Finish Workout",
          style = typography.bodyMd.copy(fontWeight = FontWeight.SemiBold),
          color = if (canFinish && !isCommitting) colors.commitHi else colors.inkMuted,
        )
      }
    }
  }
}

internal fun computeFlatListKeys(state: ActiveWorkoutUiState): List<String> {
  val content = (state.loadState as? UiLoadState.Success)?.data ?: return emptyList()
  val canvasItems = ActiveWorkoutMutationHelpers.buildOrderedCanvasItems(
    sections = content.sections,
    muscleSlots = content.muscleSlots,
  )
  return buildList {
    add("session_eyebrow")
    add("draft_effort_strip")
    if (content.unifiedCompletedSets.isNotEmpty()) {
      add("unified_completed_header")
      content.unifiedCompletedSets.forEach { add("set_${it.set.setId}") }
      if (content.finishedExercisesForRir.isNotEmpty()) add("unified_completed_rir")
    }
    canvasItems.forEach { item ->
      when (item) {
        is CanvasListItem.SectionItem -> {
          val section = item.section
          add("sec_header_${section.sectionId}")
          if (section.plannedSets.isNotEmpty() &&
            content.missingBodyweightForRelativeExercise &&
            section.exercises.any { it.isBodyweightRelative }
          ) {
            add("missing_bw_${section.sectionId}")
          }
          section.plannedSets.forEach { add("set_${it.setId}") }
        }
        is CanvasListItem.SlotItem -> add("mslot_${item.slot.slotId}")
      }
    }
    add("bottom_actions")
  }
}
