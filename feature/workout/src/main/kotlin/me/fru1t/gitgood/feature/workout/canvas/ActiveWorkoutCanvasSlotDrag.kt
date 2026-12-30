package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftMuscleSlotItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.MuscleSlotCard
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Persistent outer container for an unresolved muscle slot, keeping `pointerInput` mounted while
 * morphing between [MuscleSlotCard] and [CollapsedMuscleSlotDragCard] during canvas drag reorder.
 */
@Composable
internal fun CanvasSlotDragListItem(
  slot: ActiveDraftMuscleSlotItem,
  canvasIndex: Int,
  canvasItems: List<CanvasListItem>,
  allSections: List<ActiveDraftSectionItem>,
  controller: ActiveWorkoutDragController,
  onEvent: (ActiveWorkoutUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val canvasDrag = controller.canvasDragState
  val canvasKey = "mslot_${slot.slotId}"
  val slotInteractionSource = remember(slot.slotId) { MutableInteractionSource() }
  val slotDragModifier = Modifier.canvasItemHoldDrag(
    canvasKey = canvasKey,
    isSlot = true,
    itemIndex = canvasIndex,
    canvasItems = canvasItems,
    allSections = allSections,
    controller = controller,
    onReorderCanvasItems = { ordered -> onEvent(ActiveWorkoutUiEvent.CanvasItemsReordered(ordered)) },
    pressInteractionSource = slotInteractionSource,
  )
  val talkBackActions = buildList {
    if (canvasIndex > 0) {
      add(
        CustomAccessibilityAction("Move slot up") {
          onEvent(ActiveWorkoutUiEvent.MoveCanvasSlot(slot.slotId, -1))
          true
        },
      )
    }
    if (canvasIndex < canvasItems.lastIndex) {
      add(
        CustomAccessibilityAction("Move slot down") {
          onEvent(ActiveWorkoutUiEvent.MoveCanvasSlot(slot.slotId, 1))
          true
        },
      )
    }
  }

  Box(modifier = modifier.fillMaxWidth().then(slotDragModifier)) {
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
        label = "slot_shift_${slot.slotId}",
      )
      CollapsedMuscleSlotDragCard(
        slot = slot,
        isDragged = false,
        modifier = Modifier.graphicsLayer {
          alpha = if (isDraggingThis) 0f else 1f
          translationY = animatedShiftY
        },
      )
    } else {
      MuscleSlotCard(
        muscle = slot.majorMuscleId,
        targetWorkingSets = slot.targetWorkingSets,
        suggestedExerciseName = slot.suggestedExerciseName,
        onPickExercise = { onEvent(ActiveWorkoutUiEvent.PickExerciseForMuscleSlot(slot.slotId)) },
        onAutoFill = { onEvent(ActiveWorkoutUiEvent.AutoFillMuscleSlot(slot.slotId)) },
        onRemove = { onEvent(ActiveWorkoutUiEvent.RemoveMuscleSlot(slot.slotId)) },
        tagPrefix = "workout_muscle_slot_${slot.slotId}",
        interactionSource = slotInteractionSource,
        modifier = Modifier.semantics { customActions = talkBackActions },
      )
    }
  }
}

/** Compact `52.dp` collapsed muscle slot card matching [CollapsedSectionDragCard] pitch during drag. */
@Composable
internal fun CollapsedMuscleSlotDragCard(
  slot: ActiveDraftMuscleSlotItem,
  isDragged: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val shape = RoundedCornerShape(GitGoodRadii.md)
  val borderColor = if (isDragged) colors.xp else colors.xp.copy(alpha = 0.55f)

  Box(
    modifier = modifier
      .fillMaxWidth()
      .height(COLLAPSED_CARD_HEIGHT)
      .clip(shape)
      .background(if (isDragged) Color(0xFF1A2740) else colors.xp.copy(alpha = 0.08f))
      .drawBehind {
        val radiusPx = GitGoodRadii.md.toPx()
        drawRoundRect(
          color = borderColor,
          cornerRadius = CornerRadius(radiusPx, radiusPx),
          style = Stroke(
            width = if (isDragged) 2.dp.toPx() else 1.4.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
          ),
        )
      }
      .padding(horizontal = 12.dp)
      .testTag(
        if (isDragged) "workout_slot_drag_overlay_card" else "workout_slot_${slot.slotId}_collapsed",
      ),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        MuscleIcon(muscle = slot.majorMuscleId, tint = colors.xpHi, size = 18.dp)
        Text(
          text = "✦ ${slot.majorMuscleId.displayName} Slot",
          style = typography.titleMd.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
          color = colors.xpHi,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.weight(1f, fill = false),
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
        ) {
          Text(
            text = "${slot.targetWorkingSets.coerceAtLeast(1)} sets",
            style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.xpHi,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.sm),
        color = colors.elevated,
        border = BorderStroke(1.dp, colors.border),
      ) {
        Text(
          text = "⋮⋮",
          style = typography.monoLabelSm,
          color = colors.inkMuted,
          modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
      }
    }
  }
}
