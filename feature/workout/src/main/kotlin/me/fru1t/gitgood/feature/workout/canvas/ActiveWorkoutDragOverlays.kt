package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Dashed drop-slot ghost + floating lifted card rendered in the outer overlay [Box] during drag. */
@Composable
internal fun BoxScope.DragReorderOverlayLayer(
  canvasItems: List<CanvasListItem>,
  controller: ActiveWorkoutDragController,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
) {
  val colors = GitGoodTheme.colors
  val canvasDrag = controller.canvasDragState
  if (canvasDrag != null) {
    val draggedItem = canvasItems.firstOrNull { it.canvasKey == canvasDrag.canvasKey }
    val targetCanvasKey = canvasItems.getOrNull(canvasDrag.targetIdx)?.canvasKey
    val ghostTargetY = ((targetCanvasKey?.let { controller.canvasSlotRootYs[it] } ?: canvasDrag.anchorCardRootY) -
      controller.containerRootTopY)
    val animatedGhostY by animateFloatAsState(
      targetValue = ghostTargetY,
      animationSpec = tween(durationMillis = DRAG_DISPLACEMENT_MS, easing = DragDisplacementEase),
      label = "section_drop_ghost_y",
    )

    Box(
      modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = GitGoodSpacing.screenHorizontal)
        .height(COLLAPSED_CARD_HEIGHT)
        .zIndex(10f)
        .graphicsLayer { translationY = animatedGhostY }
        .clip(RoundedCornerShape(GitGoodRadii.md))
        .background(colors.xp.copy(alpha = 0.06f))
        .drawBehind {
          val radiusPx = GitGoodRadii.md.toPx()
          drawRoundRect(
            color = colors.xp.copy(alpha = 0.58f),
            cornerRadius = CornerRadius(radiusPx, radiusPx),
            style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
          )
        }
        .testTag("workout_section_drop_ghost"),
    )

    val baseY = (controller.canvasSlotRootYs[canvasDrag.canvasKey] ?: canvasDrag.anchorCardRootY) -
      controller.containerRootTopY
    val overlayModifier = Modifier
      .padding(horizontal = GitGoodSpacing.screenHorizontal)
      .zIndex(30f)
      .graphicsLayer {
        translationY = baseY + canvasDrag.deltaY
        scaleX = 1.03f
        scaleY = 1.03f
      }
    when (draggedItem) {
      is CanvasListItem.SectionItem -> CollapsedSectionDragCard(
        section = draggedItem.section,
        isDragged = true,
        modifier = overlayModifier.testTag("workout_section_drag_overlay"),
      )
      is CanvasListItem.SlotItem -> CollapsedMuscleSlotDragCard(
        slot = draggedItem.slot,
        isDragged = true,
        modifier = overlayModifier.testTag("workout_slot_drag_overlay"),
      )
      null -> Unit
    }
  }

  val rowDrag = controller.rowDragState
  if (rowDrag != null) {
    val section = canvasItems
      .asSequence()
      .filterIsInstance<CanvasListItem.SectionItem>()
      .firstOrNull { it.section.sectionId == rowDrag.sectionId }
      ?.section
    val set = section?.plannedSets?.firstOrNull { it.setId == rowDrag.setId }
    if (section != null && set != null) {
      val baseY = (controller.rowSlotRootYs[rowDrag.setId] ?: rowDrag.anchorRowRootY) -
        controller.containerRootTopY
      val exercise = resolveExerciseForSet(section, set.draftExerciseId)
      val slotIndex = section.exercises.indexOfFirst { it.draftExerciseId == set.draftExerciseId }.coerceAtLeast(0)
      ActiveWorkoutSetRow(
        sectionId = section.sectionId,
        set = set,
        exercise = exercise,
        isSupersetGroup = section.isSupersetGroup,
        supersetSlotIndex = slotIndex,
        isCurrentSet = false,
        canMoveUp = false,
        canMoveDown = false,
        callbacks = remember(onEvent) { activeWorkoutSetRowCallbacks(onEvent) },
        isDraggedOverlay = true,
        modifier = Modifier
          .padding(horizontal = GitGoodSpacing.screenHorizontal)
          .zIndex(30f)
          .graphicsLayer {
            translationY = baseY + rowDrag.deltaY
            scaleX = 1.02f
            scaleY = 1.02f
          },
      )
    }
  }
}
