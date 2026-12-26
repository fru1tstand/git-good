package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.ui.components.CompactEffortStrip
import me.fru1t.gitgood.core.ui.components.MuscleSlotCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val ListItemPlacementEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val ListItemPlacementSpec = tween<IntOffset>(durationMillis = 220, easing = ListItemPlacementEasing)
private val ListItemFadeSpec = tween<Float>(durationMillis = 180, easing = ListItemPlacementEasing)

private fun LazyItemScope.workoutAnimateItem(): Modifier = Modifier.animateItem(
  fadeInSpec = ListItemFadeSpec,
  placementSpec = ListItemPlacementSpec,
  fadeOutSpec = ListItemFadeSpec,
)

/**
 * Scrollable View 5 Active Workout Canvas:
 * Eyebrow -> Draft-Only CompactEffortStrip -> Unified Completed Block + Quick RIR ->
 * Hold-Draggable Exercise Sections & Planned Set Rows -> MuscleSlotCards -> Bottom Actions.
 */
@Composable
fun ActiveWorkoutSetList(
  content: ActiveWorkoutSuccessContent,
  state: ActiveWorkoutUiState,
  listState: LazyListState,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val dragController = rememberActiveWorkoutDragController()
  var draftSlider by remember(content.effortSlider) { mutableFloatStateOf(content.effortSlider.toFloat()) }
  var seenCompletedIds by remember(content.draftId) {
    mutableStateOf(content.unifiedCompletedSets.map { it.set.setId }.toSet())
  }
  val burstingPrSetIdsState = remember(content.draftId) { mutableStateOf<Set<String>>(emptySet()) }
  val burstingPrSetIds by burstingPrSetIdsState
  val completedSnapshotKey = remember(content.unifiedCompletedSets) {
    content.unifiedCompletedSets.map { it.set.setId to it.set.isPrFlagged }
  }

  LaunchedEffect(content.draftId, completedSnapshotKey) {
    val currentIds = content.unifiedCompletedSets.map { it.set.setId }.toSet()
    val newlyCompletedPr = content.unifiedCompletedSets
      .filter { it.set.isPrFlagged && it.set.setId !in seenCompletedIds }
      .map { it.set.setId }
    seenCompletedIds = currentIds
    if (newlyCompletedPr.isNotEmpty()) {
      burstingPrSetIdsState.value = burstingPrSetIdsState.value + newlyCompletedPr
    }
  }

  val visibleSections = remember(content.sections) {
    content.sections.filter { it.plannedSets.isNotEmpty() }
  }
  val isAnySectionDragging = dragController.sectionDragState != null
  val isUserScrollEnabled = dragController.sectionDragState == null && dragController.rowDragState == null
  var revealedDeleteSetId by remember(content.draftId) { mutableStateOf<String?>(null) }

  LaunchedEffect(dragController.rowDragState, dragController.sectionDragState) {
    if (dragController.rowDragState != null || dragController.sectionDragState != null) {
      revealedDeleteSetId = null
    }
  }

  Box(
    modifier = modifier
      .fillMaxSize()
      .onGloballyPositioned { coords ->
        if (coords.isAttached) {
          dragController.containerRootTopY = coords.localToRoot(Offset.Zero).y
        }
      },
  ) {
    LazyColumn(
      state = listState,
      userScrollEnabled = isUserScrollEnabled,
      modifier = Modifier.fillMaxSize().testTag("workout_canvas_list"),
      contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item(key = "session_eyebrow") {
        CanvasSessionEyebrow(
          title = content.copiedFromTemplateName ?: "Workout",
          isDraftStaging = content.completedSetRowsCount == 0,
        )
      }

      item(key = "draft_effort_strip") {
        AnimatedVisibility(visible = content.completedSetRowsCount == 0) {
          CompactEffortStrip(
            effortValue = draftSlider,
            onEffortChange = { draftSlider = it },
            onEffortChangeFinished = {
              onEvent(ActiveWorkoutUiEvent.EffortSliderCommitted(draftSlider.roundToInt().coerceIn(0, 10)))
            },
            isFixedThreeSets = content.setCountMode == DraftSetCountMode.FIXED_3,
            onToggleSetCountMode = { onEvent(ActiveWorkoutUiEvent.ToggleSetCountMode) },
            hasManualPins = content.hasManualPins,
            onResetManualPins = { onEvent(ActiveWorkoutUiEvent.ResetManualPins) },
            tagPrefix = "workout_draft_effort_strip",
          )
        }
      }

      if (content.missingBodyweightForRelativeExercise || content.synergistPreFatigueWarnings.isNotEmpty()) {
        item(key = "session_warnings") {
          WorkoutSessionWarningsBanner(
            warnings = content.synergistPreFatigueWarnings,
            missingBodyweight = content.missingBodyweightForRelativeExercise,
            onEvent = onEvent,
            modifier = workoutAnimateItem(),
          )
        }
      }

      if (content.unifiedCompletedSets.isNotEmpty()) {
        item(key = "unified_completed_header") {
          SectionBlockLabel(
            text = "COMPLETED · ${content.unifiedCompletedSets.size}",
            tag = "workout_completed_block_header",
            accentColor = colors.commit,
            modifier = workoutAnimateItem(),
          )
        }
        items(items = content.unifiedCompletedSets, key = { "set_${it.set.setId}" }) { row ->
          val isBursting = row.set.setId in burstingPrSetIds
          CompletedWorkoutSetRow(
            row = row,
            onEvent = onEvent,
            isPrBursting = isBursting,
            onPrBurstFinished = {
              burstingPrSetIdsState.value = burstingPrSetIdsState.value - row.set.setId
            },
            modifier = workoutAnimateItem().zIndex(if (isBursting) 30f else 0f),
          )
        }
        if (content.finishedExercisesForRir.isNotEmpty()) {
          item(key = "unified_completed_rir") {
            Column(modifier = workoutAnimateItem(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              content.finishedExercisesForRir.forEach { ex ->
                QuickRirSelectorRow(
                  draftExerciseId = ex.draftExerciseId,
                  exerciseName = ex.customSectionTitle ?: ex.canonicalName,
                  selectedRir = ex.rirFeedback,
                  onHeaderClick = { onEvent(ActiveWorkoutUiEvent.ExerciseHeaderClicked(ex.draftExerciseId)) },
                  onSelect = { rir -> onEvent(ActiveWorkoutUiEvent.SetExerciseRir(ex.draftExerciseId, rir)) },
                )
              }
            }
          }
        }
      }

      if (isAnySectionDragging) {
        item(key = "section_drag_hint") {
          Surface(
            shape = RoundedCornerShape(GitGoodRadii.md),
            color = colors.xpSoftFill,
            border = BorderStroke(1.dp, colors.xpSoftBorder),
            modifier = Modifier.fillMaxWidth().testTag("workout_section_drag_hint"),
          ) {
            Text(
              text = "Drag card up or down · Release to drop into slot",
              style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
              color = colors.xpHi,
              textAlign = TextAlign.Center,
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
          }
        }
      }

      visibleSections.forEachIndexed { sectionIndex, section ->
        item(key = "sec_header_${section.sectionId}") {
          SectionDragListItem(
            section = section,
            sectionIndex = sectionIndex,
            visibleSections = visibleSections,
            allSections = content.sections,
            controller = dragController,
            onEvent = onEvent,
            modifier = workoutAnimateItem(),
          )
        }

        if (!isAnySectionDragging && section.plannedSets.isNotEmpty()) {
          val exerciseSlotById = section.exercises.mapIndexed { idx, ex -> ex.draftExerciseId to idx }.toMap()
          itemsIndexed(
            items = section.plannedSets,
            key = { _, set -> "set_${set.setId}" },
          ) { idx, set ->
            PlannedSetDragRowItem(
              section = section,
              set = set,
              rowIndex = idx,
              supersetSlotIndex = exerciseSlotById[set.draftExerciseId] ?: 0,
              isCurrentSet = set.setId == content.nextUncompletedSetId,
              isSwipeDeleteEnabled = isUserScrollEnabled,
              isDeleteRevealed = revealedDeleteSetId == set.setId,
              onDeleteRevealChanged = { open ->
                revealedDeleteSetId = if (open) {
                  set.setId
                } else if (revealedDeleteSetId == set.setId) {
                  null
                } else {
                  revealedDeleteSetId
                }
              },
              targetPropagationPrompt = content.targetPropagationPrompt?.takeIf { it.sourceSetId == set.setId },
              controller = dragController,
              onEvent = onEvent,
              modifier = workoutAnimateItem(),
            )
          }
        }
      }

      if (content.muscleSlots.isNotEmpty()) {
        items(items = content.muscleSlots, key = { "mslot_${it.slotId}" }) { slot ->
          MuscleSlotCard(
            muscle = slot.majorMuscleId,
            targetWorkingSets = slot.targetWorkingSets,
            suggestedExerciseName = slot.suggestedExerciseName,
            onPickExercise = { onEvent(ActiveWorkoutUiEvent.PickExerciseForMuscleSlot(slot.slotId)) },
            onAutoFill = { onEvent(ActiveWorkoutUiEvent.AutoFillMuscleSlot(slot.slotId)) },
            onRemove = { onEvent(ActiveWorkoutUiEvent.RemoveMuscleSlot(slot.slotId)) },
            tagPrefix = "workout_muscle_slot_${slot.slotId}",
            modifier = workoutAnimateItem(),
          )
        }
      }

      item(key = "bottom_actions") {
        CanvasBottomActions(
          canFinish = content.completedSetRowsCount >= 1,
          isCommitting = state.footerState.isCommitting,
          highlightedMuscles = content.muscleSlots.map { it.majorMuscleId }.toSet(),
          onEvent = onEvent,
          modifier = workoutAnimateItem(),
        )
      }
    }

    DragReorderOverlayLayer(
      visibleSections = visibleSections,
      controller = dragController,
      onEvent = onEvent,
    )
  }
}
