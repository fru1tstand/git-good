package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.feature.workout.entry.SetEntryOverlayState

internal fun resolveFirstTier0WorkingSetId(canvasItems: List<CanvasListItem>): String? =
  canvasItems.asSequence()
    .filterIsInstance<CanvasListItem.SectionItem>()
    .mapNotNull { sec ->
      val completedWorkingExIds = sec.section.completedSets
        .asSequence()
        .filter { !it.attributes.warmup }
        .mapTo(HashSet()) { it.draftExerciseId }
      val seenWorkingExIds = HashSet<String>()
      sec.section.plannedSets.firstOrNull { set ->
        if (set.attributes.warmup || set.draftExerciseId in completedWorkingExIds) {
          return@firstOrNull false
        }
        val isFirstWorkingForEx = seenWorkingExIds.add(set.draftExerciseId)
        isFirstWorkingForEx &&
          set.predictionTier == 0 &&
          set.plannedAnchor == null &&
          !set.isAnchorPinned &&
          !set.isReactivePinned &&
          !set.isCompleted
      }
    }
    .firstOrNull()
    ?.setId

/**
 * Tracks whether the floating Tier-0 baseline tooltip should be shown over Set 1 of the first
 * visible Tier-0 uncalibrated exercise. Arms strictly post-cascade and auto-dismisses on scroll,
 * Set 1 edit, or Set 1 completion.
 */
@Composable
internal fun rememberTier0TooltipTargetSetId(
  draftId: String,
  canvasItems: List<CanvasListItem>,
  popState: SetPopTriggerState,
  listState: LazyListState,
  entryOverlay: SetEntryOverlayState,
  completedSetRowsCount: Int,
): Pair<String?, () -> Unit> {
  var lastFinishedCascadeToken by remember(draftId) { mutableIntStateOf(0) }
  var tier0TooltipArmed by remember(draftId) { mutableStateOf(false) }
  var prevCompletedCount by remember(draftId) { mutableIntStateOf(completedSetRowsCount) }

  val firstTier0SetId = remember(canvasItems) { resolveFirstTier0WorkingSetId(canvasItems) }

  LaunchedEffect(popState.cascadeFinishedToken) {
    if (popState.cascadeFinishedToken > lastFinishedCascadeToken) {
      lastFinishedCascadeToken = popState.cascadeFinishedToken
      tier0TooltipArmed = true
    }
  }
  LaunchedEffect(tier0TooltipArmed, listState) {
    if (!tier0TooltipArmed) return@LaunchedEffect
    snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
      if (scrolling) tier0TooltipArmed = false
    }
  }
  LaunchedEffect(firstTier0SetId, entryOverlay) {
    if (firstTier0SetId == null || entryOverlay !is SetEntryOverlayState.None) {
      tier0TooltipArmed = false
    }
  }
  LaunchedEffect(completedSetRowsCount) {
    if (completedSetRowsCount > prevCompletedCount) tier0TooltipArmed = false
    prevCompletedCount = completedSetRowsCount
  }

  val targetSetId = if (tier0TooltipArmed) firstTier0SetId else null
  return targetSetId to { tier0TooltipArmed = false }
}

/**
 * Draws the full-row left-to-right translucent hold-to-complete background sweep on planned
 * `ActiveWorkoutSetRow` cards (`0% -> 100%`) with a crisp vertical leading edge.
 */
internal fun Modifier.plannedRowHoldFillSweep(
  progress: Animatable<Float, AnimationVector1D>,
  fillColor: Color,
  fillAlpha: Float,
): Modifier = drawBehind {
  val p = progress.value.coerceIn(0f, 1f)
  if (p > 0.002f) {
    val fillW = size.width * p
    drawRect(
      color = fillColor.copy(alpha = fillAlpha),
      topLeft = Offset.Zero,
      size = Size(fillW, size.height),
    )
    drawLine(
      color = Color.White.copy(alpha = 0.55f),
      start = Offset(fillW, 0f),
      end = Offset(fillW, size.height),
      strokeWidth = 1.5.dp.toPx(),
    )
  }
}

/**
 * Draws the full-row right-to-left receding green/gold bar (`100% -> 0%`) on
 * `CompletedWorkoutSetRow` during hold-to-uncomplete, fading smoothly on early release.
 */
internal fun Modifier.completedRowUndoFillSweep(
  progress: Animatable<Float, AnimationVector1D>,
  isHoldingUndo: Boolean,
  fillColor: Color,
  fillAlpha: Float,
): Modifier = drawBehind {
  val p = progress.value.coerceIn(0f, 1f)
  if (isHoldingUndo || p > 0.002f) {
    val remainingFraction = (1f - p).coerceIn(0f, 1f)
    val barW = size.width * remainingFraction
    val fadeMultiplier = if (isHoldingUndo) 1f else (p / 0.25f).coerceIn(0f, 1f)
    if (barW > 0.5f && fadeMultiplier > 0.01f) {
      drawRect(
        color = fillColor.copy(alpha = fillAlpha * fadeMultiplier),
        topLeft = Offset.Zero,
        size = Size(barW, size.height),
      )
      if (p > 0.002f) {
        drawLine(
          color = Color.White.copy(alpha = 0.55f * fadeMultiplier),
          start = Offset(barW, 0f),
          end = Offset(barW, size.height),
          strokeWidth = 1.5.dp.toPx(),
        )
      }
    }
  }
}
