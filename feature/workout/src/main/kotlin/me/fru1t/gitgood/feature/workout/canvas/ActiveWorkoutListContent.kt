package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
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
import kotlin.math.roundToInt
import me.fru1t.gitgood.core.model.DraftSetCountMode
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.components.CompactEffortStrip
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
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
 * Intermixed Hold-Draggable Exercise Sections & MuscleSlotCards -> Bottom Actions.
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
  val burstingPrSetIdsState = rememberBurstingPrSetIds(content)
  val popState = rememberEffortCascadeController(content, listState)

  rememberNextSetAutoScroll(content = content, state = state, listState = listState)

  val canvasItems = remember(content.sections, content.muscleSlots) {
    ActiveWorkoutMutationHelpers.buildOrderedCanvasItems(content.sections, content.muscleSlots)
  }
  val (tier0TooltipSetId, dismissTier0Tooltip) = rememberTier0TooltipTargetSetId(
    draftId = content.draftId,
    canvasItems = canvasItems,
    popState = popState,
    listState = listState,
    entryOverlay = state.entryOverlay,
    completedSetRowsCount = content.completedSetRowsCount,
  )
  val firstBwSectionId = remember(canvasItems, content.missingBodyweightForRelativeExercise) {
    if (!content.missingBodyweightForRelativeExercise) {
      null
    } else {
      canvasItems
        .filterIsInstance<CanvasListItem.SectionItem>()
        .firstOrNull { item -> item.section.exercises.any { it.isBodyweightRelative } }
        ?.section?.sectionId
    }
  }
  val isAnyCanvasItemDragging = dragController.canvasDragState != null
  val isUserScrollEnabled = dragController.canvasDragState == null && dragController.rowDragState == null
  var revealedDeleteSetId by remember(content.draftId) { mutableStateOf<String?>(null) }

  LaunchedEffect(dragController.rowDragState, dragController.canvasDragState) {
    if (dragController.rowDragState != null || dragController.canvasDragState != null) {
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
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    LazyColumn(
      state = listState,
      userScrollEnabled = isUserScrollEnabled,
      modifier = Modifier.fillMaxSize().testTag("workout_canvas_list"),
      contentPadding = PaddingValues(
        start = GitGoodSpacing.screenHorizontal,
        end = GitGoodSpacing.screenHorizontal,
        top = 10.dp,
        bottom = 112.dp + navBarBottom,
      ),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      item(key = "session_eyebrow") {
        CanvasSessionEyebrow(
          title = content.copiedFromTemplateName ?: "Workout",
          isDraftStaging = content.completedSetRowsCount == 0,
        )
      }

      item(key = "draft_effort_strip") {
        CompactEffortStrip(
          effortValue = draftSlider,
          onEffortChange = { draftSlider = it },
          isFixedThreeSets = content.setCountMode == DraftSetCountMode.FIXED_3,
          onToggleSetCountMode = { onEvent(ActiveWorkoutUiEvent.ToggleSetCountMode) },
          hasManualPins = content.hasManualPins,
          onResetManualPins = { onEvent(ActiveWorkoutUiEvent.ResetManualPins) },
          isLocked = content.isEffortLocked,
          onLockAndApply = {
            onEvent(ActiveWorkoutUiEvent.LockAndApplyEffortGoal(EffortLevelSpec.clamp(draftSlider.roundToInt())))
          },
          onDismissEffort = { onEvent(ActiveWorkoutUiEvent.DismissEffortCard) },
          onUnlockEffort = { onEvent(ActiveWorkoutUiEvent.UnlockEffortSlider) },
          tagPrefix = "workout_draft_effort_strip",
        )
      }

      unifiedCompletedBlockItems(
        content = content,
        unitSystem = state.unitSystem,
        burstingPrSetIdsState = burstingPrSetIdsState,
        onEvent = onEvent,
        itemAnimModifier = { workoutAnimateItem() },
      )

      if (isAnyCanvasItemDragging) {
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

      canvasItems.forEachIndexed { canvasIndex, canvasItem ->
        when (canvasItem) {
          is CanvasListItem.SectionItem -> {
            val section = canvasItem.section
            item(key = "sec_header_${section.sectionId}") {
              SectionDragListItem(
                section = section,
                canvasIndex = canvasIndex,
                canvasItems = canvasItems,
                allSections = content.sections,
                controller = dragController,
                onEvent = onEvent,
                modifier = workoutAnimateItem(),
              )
            }
            if (!isAnyCanvasItemDragging && section.plannedSets.isNotEmpty()) {
              val exerciseSlotById = section.exercises.mapIndexed { idx, ex -> ex.draftExerciseId to idx }.toMap()
              itemsIndexed(
                items = section.plannedSets,
                key = { _, set -> "set_${set.setId}" },
              ) { idx, set ->
                val showTier0Tooltip = set.setId == tier0TooltipSetId
                PlannedSetDragRowItem(
                  section = section,
                  set = set,
                  rowIndex = idx,
                  supersetSlotIndex = exerciseSlotById[set.draftExerciseId] ?: 0,
                  isCurrentSet = set.setId == content.nextUncompletedSetId,
                  isEffortLocked = content.isEffortLocked,
                  unitSystem = state.unitSystem,
                  showTier0Tooltip = showTier0Tooltip,
                  onDismissTier0Tooltip = dismissTier0Tooltip,
                  anchorPopTrigger = popState.anchorPopTriggers[set.setId] ?: 0,
                  reactivePopTrigger = popState.reactivePopTriggers[set.setId] ?: 0,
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
              if (content.missingBodyweightForRelativeExercise && section.exercises.any { it.isBodyweightRelative }) {
                item(key = "missing_bw_${section.sectionId}") {
                  MissingBodyweightBanner(
                    onLogBodyweight = { onEvent(ActiveWorkoutUiEvent.LogBodyweightClicked) },
                    tag = if (section.sectionId == firstBwSectionId) {
                      "workout_missing_bw_banner"
                    } else {
                      "workout_missing_bw_banner_${section.sectionId}"
                    },
                    modifier = workoutAnimateItem(),
                  )
                }
              }
            }
          }

          is CanvasListItem.SlotItem -> {
            val slot = canvasItem.slot
            val prevIsSection = canvasItems.getOrNull(canvasIndex - 1) is CanvasListItem.SectionItem
            val nextIsSection = canvasItems.getOrNull(canvasIndex + 1) is CanvasListItem.SectionItem
            val slotSpacingModifier = if (!isAnyCanvasItemDragging && (prevIsSection || nextIsSection)) {
              Modifier.padding(
                top = if (prevIsSection) 8.dp else 0.dp,
                bottom = if (nextIsSection) 8.dp else 0.dp,
              )
            } else {
              Modifier
            }
            item(key = "mslot_${slot.slotId}") {
              CanvasSlotDragListItem(
                slot = slot,
                canvasIndex = canvasIndex,
                canvasItems = canvasItems,
                allSections = content.sections,
                controller = dragController,
                onEvent = onEvent,
                modifier = workoutAnimateItem().then(slotSpacingModifier),
              )
            }
          }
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
      canvasItems = canvasItems,
      controller = dragController,
      onEvent = onEvent,
    )
  }
}
