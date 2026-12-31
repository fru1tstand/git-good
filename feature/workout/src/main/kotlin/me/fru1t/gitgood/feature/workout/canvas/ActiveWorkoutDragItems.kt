package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.model.UnitSystem
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

internal val DragDisplacementEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val DRAG_DISPLACEMENT_MS = 220
internal val COLLAPSED_CARD_HEIGHT = 52.dp

/**
 * Persistent outer header slot container keeping `pointerInput` mounted while
 * inner content morphs between [ActiveWorkoutSectionHeader] and [CollapsedSectionDragCard].
 */
@Composable
internal fun SectionDragListItem(
  section: ActiveDraftSectionItem,
  canvasIndex: Int,
  canvasItems: List<CanvasListItem>,
  allSections: List<ActiveDraftSectionItem>,
  controller: ActiveWorkoutDragController,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val canvasDrag = controller.canvasDragState
  val canvasKey = "sec_${section.sectionId}"
  val headerDragModifier = Modifier.canvasItemHoldDrag(
    canvasKey = canvasKey,
    isSlot = false,
    itemIndex = canvasIndex,
    canvasItems = canvasItems,
    allSections = allSections,
    controller = controller,
    onReorderCanvasItems = { ordered -> onEvent(ActiveWorkoutUiEvent.CanvasItemsReordered(ordered)) },
  )

  Box(modifier = modifier.fillMaxWidth().then(headerDragModifier)) {
    if (canvasDrag != null) {
      val isDraggingThis = canvasDrag.canvasKey == canvasKey
      val targetShiftPx = when {
        isDraggingThis -> 0f
        canvasDrag.fromIdx < canvasDrag.targetIdx && canvasIndex in (canvasDrag.fromIdx + 1)..canvasDrag.targetIdx ->
          -canvasDrag.pitchPx
        canvasDrag.fromIdx > canvasDrag.targetIdx && canvasIndex in canvasDrag.targetIdx until canvasDrag.fromIdx ->
          canvasDrag.pitchPx
        else -> 0f
      }
      val animatedShiftY by animateFloatAsState(
        targetValue = targetShiftPx,
        animationSpec = tween(durationMillis = DRAG_DISPLACEMENT_MS, easing = DragDisplacementEase),
        label = "sec_shift_${section.sectionId}",
      )
      CollapsedSectionDragCard(
        section = section,
        isDragged = false,
        modifier = Modifier.graphicsLayer {
          alpha = if (isDraggingThis) 0f else 1f
          translationY = animatedShiftY
        },
      )
    } else {
      ActiveWorkoutSectionHeader(
        section = section,
        sectionIndex = canvasIndex,
        totalSections = canvasItems.size,
        onEvent = onEvent,
        canClickHeader = { !controller.suppressNextHeaderClick },
      )
    }
  }
}

/** Planned set-row item wrapper providing hold-drag reorder and sibling push-apart displacement. */
@Composable
internal fun PlannedSetDragRowItem(
  section: ActiveDraftSectionItem,
  set: ActiveDraftSetItem,
  rowIndex: Int,
  supersetSlotIndex: Int,
  isCurrentSet: Boolean,
  isEffortLocked: Boolean = true,
  unitSystem: UnitSystem = UnitSystem.IMPERIAL,
  showTier0Tooltip: Boolean = false,
  onDismissTier0Tooltip: () -> Unit = {},
  anchorPopTrigger: Int = 0,
  reactivePopTrigger: Int = 0,
  isSwipeDeleteEnabled: Boolean,
  isDeleteRevealed: Boolean,
  onDeleteRevealChanged: (Boolean) -> Unit,
  targetPropagationPrompt: TargetPropagationPromptUi?,
  controller: ActiveWorkoutDragController,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val rowDrag = controller.rowDragState
  val isRowDragInSection = rowDrag?.sectionId == section.sectionId
  val isDraggingRow = isRowDragInSection && rowDrag?.setId == set.setId
  val targetRowShift = when {
    rowDrag == null || rowDrag.sectionId != section.sectionId || isDraggingRow -> 0f
    rowDrag.fromIdx < rowDrag.targetIdx && rowIndex in (rowDrag.fromIdx + 1)..rowDrag.targetIdx -> -rowDrag.pitchPx
    rowDrag.fromIdx > rowDrag.targetIdx && rowIndex in rowDrag.targetIdx until rowDrag.fromIdx -> rowDrag.pitchPx
    else -> 0f
  }
  val animatedRowShift by animateFloatAsState(
    targetValue = targetRowShift,
    animationSpec = tween(durationMillis = DRAG_DISPLACEMENT_MS, easing = DragDisplacementEase),
    label = "row_shift_${set.setId}",
  )
  val rowDragModifier = Modifier.setRowHoldDrag(
    sectionId = section.sectionId,
    setId = set.setId,
    rowIndex = rowIndex,
    section = section,
    controller = controller,
    onReorderRows = { secId, ordered ->
      onEvent(ActiveWorkoutUiEvent.ReorderRowsInSection(secId, ordered))
    },
  )
  val exercise = resolveExerciseForSet(section, set.draftExerciseId)
  val rowModifier = modifier
    .then(rowDragModifier)
    .graphicsLayer {
      alpha = if (isDraggingRow) 0f else 1f
      translationY = if (isRowDragInSection && !isDraggingRow) animatedRowShift else 0f
    }

  if (showTier0Tooltip) {
    Box(modifier = modifier.fillMaxWidth()) {
      ActiveWorkoutSetRow(
        sectionId = section.sectionId,
        set = set,
        exercise = exercise,
        isSupersetGroup = section.isSupersetGroup,
        supersetSlotIndex = supersetSlotIndex,
        isCurrentSet = isCurrentSet,
        canMoveUp = rowIndex > 0,
        canMoveDown = rowIndex < section.plannedSets.lastIndex,
        callbacks = remember(onEvent) { activeWorkoutSetRowCallbacks(onEvent) },
        isEffortLocked = isEffortLocked,
        unitSystem = unitSystem,
        showTier0Hint = false,
        anchorPopTrigger = anchorPopTrigger,
        reactivePopTrigger = reactivePopTrigger,
        isSwipeDeleteEnabled = isSwipeDeleteEnabled,
        isDeleteRevealed = isDeleteRevealed,
        onDeleteRevealChanged = onDeleteRevealChanged,
        targetPropagationPrompt = targetPropagationPrompt,
        modifier = rowDragModifier.graphicsLayer {
          alpha = if (isDraggingRow) 0f else 1f
          translationY = if (isRowDragInSection && !isDraggingRow) animatedRowShift else 0f
        },
      )
      Tier0BaselineTooltipPopup(
        draftExerciseId = set.draftExerciseId,
        onDismiss = onDismissTier0Tooltip,
      )
    }
  } else {
    ActiveWorkoutSetRow(
      sectionId = section.sectionId,
      set = set,
      exercise = exercise,
      isSupersetGroup = section.isSupersetGroup,
      supersetSlotIndex = supersetSlotIndex,
      isCurrentSet = isCurrentSet,
      canMoveUp = rowIndex > 0,
      canMoveDown = rowIndex < section.plannedSets.lastIndex,
      callbacks = remember(onEvent) { activeWorkoutSetRowCallbacks(onEvent) },
      isEffortLocked = isEffortLocked,
      unitSystem = unitSystem,
      showTier0Hint = false,
      anchorPopTrigger = anchorPopTrigger,
      reactivePopTrigger = reactivePopTrigger,
      isSwipeDeleteEnabled = isSwipeDeleteEnabled,
      isDeleteRevealed = isDeleteRevealed,
      onDeleteRevealChanged = onDeleteRevealChanged,
      targetPropagationPrompt = targetPropagationPrompt,
      modifier = rowModifier,
    )
  }
}

/** Compact `52.dp` collapsed section card used during exercise section hold-drag reorder. */
@Composable
internal fun CollapsedSectionDragCard(
  section: ActiveDraftSectionItem,
  isDragged: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val primary = section.exercises.first()
  val titleText = if (section.isSupersetGroup && section.exercises.size > 1) {
    section.exercises.joinToString(" + ") { it.customSectionTitle ?: it.canonicalName }
  } else {
    primary.customSectionTitle ?: primary.canonicalName
  }

  Surface(
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = if (isDragged) Color(0xFF1A2740) else colors.card,
    border = BorderStroke(if (isDragged) 2.dp else 1.dp, if (isDragged) colors.xp else colors.borderStrong),
    shadowElevation = if (isDragged) 14.dp else 0.dp,
    modifier = modifier.fillMaxWidth().height(COLLAPSED_CARD_HEIGHT),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        if (section.isSupersetGroup) {
          Box(
            modifier = Modifier
              .size(width = 4.dp, height = 24.dp)
              .clip(RoundedCornerShape(GitGoodRadii.full))
              .background(colors.supersetColor(0)),
          )
        }
        Text(
          text = titleText,
          style = typography.titleMd.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
          color = colors.inkPrimary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        Text(
          text = "(${section.plannedSets.size} sets)",
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
        )
      }
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.elevated,
        border = BorderStroke(1.dp, colors.border),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
          horizontalArrangement = Arrangement.spacedBy(4.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.REST,
            contentDescription = null,
            tint = colors.inkSecondary,
            size = 13.dp,
          )
          Text(
            text = "${primary.restSecondsEffective}s",
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
          )
        }
      }
    }
  }
}
