package me.fru1t.gitgood.feature.branches.builder

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.model.MajorMuscleGroup
import me.fru1t.gitgood.core.model.TemplateItemType
import me.fru1t.gitgood.core.ui.components.MuscleSlotCard
import me.fru1t.gitgood.core.ui.components.awaitHoldOrDrag

internal val COLLAPSED_CARD_HEIGHT = 52.dp
private val COLLAPSED_PITCH = 64.dp
internal val DragDisplacementEase = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val DRAG_DISPLACEMENT_MS = 200

@Immutable
internal data class TemplateItemDragState(
  val localId: String,
  val fromIdx: Int,
  val targetIdx: Int,
  val anchorCardRootY: Float,
  val deltaY: Float,
  val pitchPx: Float,
)

@Stable
internal class TemplateBuilderDragController {
  var dragState by mutableStateOf<TemplateItemDragState?>(null)
  var containerRootTopY by mutableFloatStateOf(0f)
  val slotRootYs = mutableStateMapOf<String, Float>()
  var suppressNextHeaderClick by mutableStateOf(false)
}

@Composable
internal fun rememberTemplateBuilderDragController(): TemplateBuilderDragController =
  remember { TemplateBuilderDragController() }

internal fun Modifier.templateItemHoldDrag(
  localId: String,
  itemIndex: Int,
  items: List<TemplateBuilderItemUi>,
  controller: TemplateBuilderDragController,
  pressInteractionSource: MutableInteractionSource? = null,
  onReorder: (List<String>) -> Unit,
): Modifier = composed {
  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val scope = rememberCoroutineScope()
  val coordsHolder = remember(localId) { object { var value: LayoutCoordinates? = null } }

  val currentIndex by rememberUpdatedState(itemIndex)
  val currentItems by rememberUpdatedState(items)
  val currentOnReorder by rememberUpdatedState(onReorder)
  val slopPx = remember(density) { with(density) { 7.dp.toPx() } }
  val pitchPx = remember(density) { with(density) { COLLAPSED_PITCH.toPx() } }

  this
    .onGloballyPositioned { coords ->
      if (coords.isAttached) {
        coordsHolder.value = coords
        controller.slotRootYs[localId] = coords.localToRoot(Offset.Zero).y
      }
    }
    .pointerInput(localId) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var fromIdx = 0
        var maxIdx = 0
        var anchorPointerRootY = 0f
        var lastRootY = 0f
        var latestTarget = 0

        awaitHoldOrDrag(
          down = down,
          slopPx = slopPx,
          scope = scope,
          pressInteractionSource = pressInteractionSource,
          onHoldEngaged = { holdChange ->
            val coords = coordsHolder.value?.takeIf { it.isAttached } ?: return@awaitHoldOrDrag false
            focusManager.clearFocus()
            keyboardController?.hide()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            controller.suppressNextHeaderClick = true
            fromIdx = currentIndex
            maxIdx = (currentItems.size - 1).coerceAtLeast(0)
            anchorPointerRootY = coords.localToRoot(holdChange.position).y
            lastRootY = anchorPointerRootY
            latestTarget = fromIdx
            controller.dragState = TemplateItemDragState(
              localId, fromIdx, fromIdx, coords.localToRoot(Offset.Zero).y, 0f, pitchPx,
            )
            true
          },
          onMove = { change ->
            val currentRootY = coordsHolder.value?.takeIf { it.isAttached }?.localToRoot(change.position)?.y ?: lastRootY
            lastRootY = currentRootY
            val dy = currentRootY - anchorPointerRootY
            latestTarget = (fromIdx + (dy / pitchPx).roundToInt()).coerceIn(0, maxIdx)
            controller.dragState = controller.dragState?.copy(targetIdx = latestTarget, deltaY = dy)
          },
          onReleaseOrCancel = {
            if (latestTarget != fromIdx && fromIdx in currentItems.indices && latestTarget in currentItems.indices) {
              val reordered = currentItems.map { it.localId }.toMutableList().apply {
                add(latestTarget, removeAt(fromIdx))
              }
              currentOnReorder(reordered)
            }
            controller.dragState = null
            scope.launch { delay(120L); controller.suppressNextHeaderClick = false }
          },
        )
      }
    }
}

@Composable
internal fun TemplateBuilderDraggableItem(
  item: TemplateBuilderItemUi,
  itemIndex: Int,
  items: List<TemplateBuilderItemUi>,
  supersetSlotIndex: Int,
  controller: TemplateBuilderDragController,
  onEvent: (TemplateBuilderUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  val drag = controller.dragState
  val cardInteractionSource = remember(item.localId) { MutableInteractionSource() }
  val dragMod = Modifier.templateItemHoldDrag(
    localId = item.localId,
    itemIndex = itemIndex,
    items = items,
    controller = controller,
    pressInteractionSource = if (item.itemType == TemplateItemType.MUSCLE_SLOT) null else cardInteractionSource,
    onReorder = { ordered -> onEvent(TemplateBuilderUiEvent.ItemsReordered(ordered)) },
  )
  val actions = buildList {
    if (itemIndex > 0) add(CustomAccessibilityAction("Move up") { onEvent(TemplateBuilderUiEvent.ItemMoveUp(item.localId)); true })
    if (itemIndex < items.lastIndex) add(CustomAccessibilityAction("Move down") { onEvent(TemplateBuilderUiEvent.ItemMoveDown(item.localId)); true })
  }

  Box(modifier = modifier.fillMaxWidth().then(dragMod)) {
    if (drag != null) {
      val isDragged = drag.localId == item.localId
      val targetShift = when {
        isDragged -> 0f
        drag.fromIdx < drag.targetIdx && itemIndex in (drag.fromIdx + 1)..drag.targetIdx -> -drag.pitchPx
        drag.fromIdx > drag.targetIdx && itemIndex in drag.targetIdx until drag.fromIdx -> drag.pitchPx
        else -> 0f
      }
      val shiftY by animateFloatAsState(
        targetValue = targetShift,
        animationSpec = tween(durationMillis = DRAG_DISPLACEMENT_MS, easing = DragDisplacementEase),
        label = "tpl_shift_${item.localId}",
      )
      CollapsedTemplateItemDragCard(
        item = item,
        isDragged = false,
        supersetSlotIndex = supersetSlotIndex,
        modifier = Modifier.graphicsLayer { alpha = if (isDragged) 0f else 1f; translationY = shiftY },
      )
    } else if (item.itemType == TemplateItemType.MUSCLE_SLOT) {
      MuscleSlotCard(
        muscle = item.slotMajorMuscle ?: MajorMuscleGroup.CHEST,
        targetWorkingSets = item.targetSetCount,
        showAutoFill = false,
        showSetCountBadge = false,
        onPickExercise = { onEvent(TemplateBuilderUiEvent.ReplaceMuscleSlotClicked(item.localId)) },
        onAutoFill = {},
        onRemove = { onEvent(TemplateBuilderUiEvent.ItemRemoved(item.localId)) },
        onCardClick = { if (!controller.suppressNextHeaderClick) onEvent(TemplateBuilderUiEvent.OpenItemConfigSheet(item.localId)) },
        interactionSource = cardInteractionSource,
        tagPrefix = "template_builder_slot_${item.localId}",
        modifier = Modifier.semantics { customActions = actions },
      )
    } else {
      TemplateBuilderSectionBlock(
        item = item,
        supersetSlotIndex = supersetSlotIndex,
        onEvent = onEvent,
        cardInteractionSource = cardInteractionSource,
        modifier = Modifier.semantics { customActions = actions },
      )
    }
  }
}
