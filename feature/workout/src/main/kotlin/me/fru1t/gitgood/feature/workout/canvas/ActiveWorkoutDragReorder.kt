package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSectionItem
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.contracts.workout.CanvasOrderEntry

private val COLLAPSED_PITCH = 62.dp
private val DEFAULT_ROW_PITCH = 72.dp

@Immutable
internal data class CanvasItemDragState(
  val canvasKey: String,
  val isSlot: Boolean,
  val fromIdx: Int,
  val targetIdx: Int,
  val anchorCardRootY: Float,
  val deltaY: Float,
  val pitchPx: Float,
)

@Immutable
internal data class RowDragState(
  val sectionId: String,
  val setId: String,
  val fromIdx: Int,
  val targetIdx: Int,
  val anchorRowRootY: Float,
  val deltaY: Float,
  val pitchPx: Float,
)

@Stable
internal class ActiveWorkoutDragController {
  var canvasDragState by mutableStateOf<CanvasItemDragState?>(null)
  var rowDragState by mutableStateOf<RowDragState?>(null)
  var containerRootTopY by mutableFloatStateOf(0f)
  val canvasSlotRootYs = mutableStateMapOf<String, Float>()
  val rowSlotRootYs = mutableStateMapOf<String, Float>()
  val rowHeightsPx = mutableStateMapOf<String, Float>()
  var suppressNextHeaderClick by mutableStateOf(false)
}

@Composable
internal fun rememberActiveWorkoutDragController(): ActiveWorkoutDragController =
  remember { ActiveWorkoutDragController() }

/**
 * Stationary press-and-hold (`260ms`, `±7dp` slop) drag reorder on top-level canvas items
 * (exercise section headers and unresolved muscle slot cards). Keyed strictly on stable
 * [canvasKey] and tracks root Y (`localToRoot`) so collapsing set rows never jumps `deltaY`.
 */
internal fun Modifier.canvasItemHoldDrag(
  canvasKey: String,
  isSlot: Boolean,
  itemIndex: Int,
  canvasItems: List<CanvasListItem>,
  allSections: List<ActiveDraftSectionItem>,
  controller: ActiveWorkoutDragController,
  onReorderCanvasItems: (List<CanvasOrderEntry>) -> Unit,
  pressInteractionSource: MutableInteractionSource? = null,
): Modifier = composed {
  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val coordsHolder = remember(canvasKey) { object { var value: LayoutCoordinates? = null } }

  val currentIndex by rememberUpdatedState(itemIndex)
  val currentCanvasItems by rememberUpdatedState(canvasItems)
  val currentAllSections by rememberUpdatedState(allSections)
  val currentOnReorder by rememberUpdatedState(onReorderCanvasItems)
  val slopPx = remember(density) { with(density) { 7.dp.toPx() } }
  val pitchPx = remember(density) { with(density) { COLLAPSED_PITCH.toPx() } }

  this
    .onGloballyPositioned { coords ->
      if (coords.isAttached) {
        coordsHolder.value = coords
        controller.canvasSlotRootYs[canvasKey] = coords.localToRoot(Offset.Zero).y
      }
    }
    .pointerInput(canvasKey, pressInteractionSource) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        if (currentCanvasItems.size <= 1 || controller.rowDragState != null) return@awaitEachGesture
        var fromIdx = 0
        var maxIdx = 0
        var anchorPointerRootY = 0f
        var lastRootY = 0f
        var latestTarget = 0

        awaitHoldOrDrag(
          down = down,
          slopPx = slopPx,
          scope = scope,
          onHoldEngaged = { holdChange ->
            val coords = coordsHolder.value?.takeIf { it.isAttached } ?: return@awaitHoldOrDrag false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            if (!isSlot) controller.suppressNextHeaderClick = true
            fromIdx = currentIndex
            maxIdx = (currentCanvasItems.size - 1).coerceAtLeast(0)
            anchorPointerRootY = coords.localToRoot(holdChange.position).y
            lastRootY = anchorPointerRootY
            latestTarget = fromIdx
            controller.canvasDragState = CanvasItemDragState(
              canvasKey, isSlot, fromIdx, fromIdx, coords.localToRoot(Offset.Zero).y, 0f, pitchPx,
            )
            true
          },
          onMove = { change ->
            val currentRootY = coordsHolder.value?.takeIf { it.isAttached }?.localToRoot(change.position)?.y ?: lastRootY
            lastRootY = currentRootY
            val dy = currentRootY - anchorPointerRootY
            latestTarget = (fromIdx + (dy / pitchPx).roundToInt()).coerceIn(0, maxIdx)
            controller.canvasDragState = controller.canvasDragState?.copy(targetIdx = latestTarget, deltaY = dy)
          },
          onReleaseOrCancel = {
            if (latestTarget != fromIdx && fromIdx in currentCanvasItems.indices && latestTarget in currentCanvasItems.indices) {
              val reorderedVisible = currentCanvasItems.map { it.entry }.toMutableList().apply {
                add(latestTarget, removeAt(fromIdx))
              }
              val hiddenCompletedOnly = currentAllSections
                .filter { it.plannedSets.isEmpty() }
                .map { CanvasOrderEntry.Section(it.sectionId) }
              currentOnReorder(hiddenCompletedOnly + reorderedVisible)
            }
            controller.canvasDragState = null
            if (!isSlot) {
              scope.launch { delay(120L); controller.suppressNextHeaderClick = false }
            }
          },
          pressInteractionSource = pressInteractionSource,
        )
      }
    }
}

/**
 * Stationary press-and-hold (`260ms`, `±7dp` slop) intra-exercise drag reorder on planned set rows.
 * Yields immediately on fast vertical scroll or horizontal swipe-to-delete.
 */
internal fun Modifier.setRowHoldDrag(
  sectionId: String,
  setId: String,
  rowIndex: Int,
  section: ActiveDraftSectionItem,
  controller: ActiveWorkoutDragController,
  onReorderRows: (String, List<String>) -> Unit,
): Modifier = composed {
  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()
  val coordsHolder = remember(setId) { object { var value: LayoutCoordinates? = null } }

  val currentIndex by rememberUpdatedState(rowIndex)
  val currentSection by rememberUpdatedState(section)
  val currentOnReorder by rememberUpdatedState(onReorderRows)
  val completeBoxGuardPx = remember(density) { with(density) { 60.dp.toPx() } }
  val slopPx = remember(density) { with(density) { 7.dp.toPx() } }
  val fallbackPitchPx = remember(density) { with(density) { DEFAULT_ROW_PITCH.toPx() } }
  val gapPx = remember(density) { with(density) { 10.dp.toPx() } }

  this
    .onGloballyPositioned { coords ->
      if (coords.isAttached) {
        coordsHolder.value = coords
        controller.rowSlotRootYs[setId] = coords.localToRoot(Offset.Zero).y
        controller.rowHeightsPx[setId] = coords.size.height.toFloat()
      }
    }
    .pointerInput(setId) {
      awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val rowWidth = coordsHolder.value?.takeIf { it.isAttached }?.size?.width?.toFloat()
        val inCompleteBox = rowWidth != null && down.position.x >= (rowWidth - completeBoxGuardPx)
        if (inCompleteBox || currentSection.plannedSets.size <= 1 || controller.canvasDragState != null) {
          return@awaitEachGesture
        }
        var fromIdx = 0
        var maxIdx = 0
        var pitchPx = fallbackPitchPx
        var anchorPointerRootY = 0f
        var lastRootY = 0f
        var latestTarget = 0

        awaitHoldOrDrag(
          down = down,
          slopPx = slopPx,
          scope = scope,
          onHoldEngaged = { holdChange ->
            val coords = coordsHolder.value?.takeIf { it.isAttached } ?: return@awaitHoldOrDrag false
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            fromIdx = currentIndex
            maxIdx = (currentSection.plannedSets.size - 1).coerceAtLeast(0)
            val measuredHeight = controller.rowHeightsPx[setId] ?: 0f
            pitchPx = if (measuredHeight > 0f) measuredHeight + gapPx else fallbackPitchPx
            anchorPointerRootY = coords.localToRoot(holdChange.position).y
            lastRootY = anchorPointerRootY
            latestTarget = fromIdx
            controller.rowDragState = RowDragState(
              sectionId, setId, fromIdx, fromIdx, coords.localToRoot(Offset.Zero).y, 0f, pitchPx,
            )
            true
          },
          onMove = { change ->
            val currentRootY = coordsHolder.value?.takeIf { it.isAttached }?.localToRoot(change.position)?.y ?: lastRootY
            lastRootY = currentRootY
            val clampedDy = (currentRootY - anchorPointerRootY).coerceIn(-fromIdx * pitchPx - 14f, (maxIdx - fromIdx) * pitchPx + 14f)
            latestTarget = (fromIdx + (clampedDy / pitchPx).roundToInt()).coerceIn(0, maxIdx)
            controller.rowDragState = controller.rowDragState?.copy(targetIdx = latestTarget, deltaY = clampedDy)
          },
          onReleaseOrCancel = {
            val planned = currentSection.plannedSets
            if (latestTarget != fromIdx && fromIdx in planned.indices && latestTarget in planned.indices) {
              val reorderedPlanned = planned.map { it.setId }.toMutableList().apply {
                add(latestTarget, removeAt(fromIdx))
              }
              currentOnReorder(sectionId, currentSection.completedSets.map(ActiveDraftSetItem::setId) + reorderedPlanned)
            }
            controller.rowDragState = null
          },
        )
      }
    }
}
