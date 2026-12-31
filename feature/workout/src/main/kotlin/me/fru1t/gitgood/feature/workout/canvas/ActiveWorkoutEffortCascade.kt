package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Immutable
internal data class SetPopTriggerState(
  val anchorPopTriggers: Map<String, Int> = emptyMap(),
  val reactivePopTriggers: Map<String, Int> = emptyMap(),
  val cascadeFinishedToken: Int = 0,
)

@Composable
internal fun rememberEffortCascadeController(
  content: ActiveWorkoutSuccessContent,
  listState: LazyListState,
): SetPopTriggerState {
  val currentContent by rememberUpdatedState(content)

  var popState by remember(content.draftId) { mutableStateOf(SetPopTriggerState()) }
  var lastHandledToken by remember(content.draftId) { mutableIntStateOf(content.effortCascadeToken) }
  var lastHandledPropagationToken by remember(content.draftId) {
    mutableIntStateOf(content.propagationPopEvent?.token ?: 0)
  }
  var lastUnlockedMetrics by remember(content.draftId) {
    mutableStateOf<Map<String, Pair<Double?, Int?>>>(
      content.sections.flatMap { it.plannedSets }.associate { it.setId to (it.plannedAnchor to it.plannedReactive) },
    )
  }

  LaunchedEffect(content.draftId, content.isEffortLocked, content.sections) {
    if (!content.isEffortLocked) {
      lastUnlockedMetrics = content.sections
        .flatMap { it.plannedSets }
        .associate { it.setId to (it.plannedAnchor to it.plannedReactive) }
    }
  }

  LaunchedEffect(content.draftId, content.effortCascadeToken, content.isEffortLocked, content.sections) {
    if (content.effortCascadeToken <= lastHandledToken || !content.isEffortLocked) return@LaunchedEffect
    lastHandledToken = content.effortCascadeToken
    withFrameNanos { }

    val snapshot = currentContent
    val visibleKeys = listState.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key }
    val visibleWorking = snapshot.sections
      .flatMap { it.plannedSets }
      .filter { !it.attributes.warmup && "set_${it.setId}" in visibleKeys }

    val targets = visibleWorking.mapNotNull { set ->
      val prev = lastUnlockedMetrics[set.setId]
      val popAnchor = !set.isAnchorPinned && (prev == null || set.plannedAnchor != prev.first)
      val popReactive = !set.isReactivePinned
      if (popAnchor || popReactive) Triple(set.setId, popAnchor, popReactive) else null
    }

    for ((setId, popAnchor, popReactive) in targets) {
      val nextAnchors = if (popAnchor) {
        popState.anchorPopTriggers + (setId to ((popState.anchorPopTriggers[setId] ?: 0) + 1))
      } else {
        popState.anchorPopTriggers
      }
      val nextReactives = if (popReactive) {
        popState.reactivePopTriggers + (setId to ((popState.reactivePopTriggers[setId] ?: 0) + 1))
      } else {
        popState.reactivePopTriggers
      }
      popState = popState.copy(
        anchorPopTriggers = nextAnchors,
        reactivePopTriggers = nextReactives,
      )
      delay(105L)
    }
    popState = popState.copy(cascadeFinishedToken = popState.cascadeFinishedToken + 1)
  }

  LaunchedEffect(content.draftId, content.propagationPopEvent?.token) {
    val propEvent = content.propagationPopEvent ?: return@LaunchedEffect
    if (propEvent.token <= lastHandledPropagationToken) return@LaunchedEffect
    lastHandledPropagationToken = propEvent.token
    withFrameNanos { }

    val visibleKeys = listState.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key }
    for (setId in propEvent.orderedSetIds) {
      if ("set_$setId" !in visibleKeys) continue
      val popAnchor = setId in propEvent.anchorSetIds
      val popReactive = setId in propEvent.reactiveSetIds
      if (!popAnchor && !popReactive) continue
      val nextAnchors = if (popAnchor) {
        popState.anchorPopTriggers + (setId to ((popState.anchorPopTriggers[setId] ?: 0) + 1))
      } else {
        popState.anchorPopTriggers
      }
      val nextReactives = if (popReactive) {
        popState.reactivePopTriggers + (setId to ((popState.reactivePopTriggers[setId] ?: 0) + 1))
      } else {
        popState.reactivePopTriggers
      }
      popState = popState.copy(
        anchorPopTriggers = nextAnchors,
        reactivePopTriggers = nextReactives,
      )
      delay(105L)
    }
  }

  return popState
}

/**
 * Keeps the newly promoted `CURRENT` planned set at the exact viewport Y offset occupied by
 * the just-completed set, waiting 1 composition frame for `COMPLETED` / RIR layout changes.
 */
@Composable
internal fun rememberNextSetAutoScroll(
  content: ActiveWorkoutSuccessContent,
  state: ActiveWorkoutUiState,
  listState: LazyListState,
) {
  val currentState by rememberUpdatedState(state)
  var lastCurrentSetOffsetPx by remember(content.draftId) { mutableIntStateOf(0) }
  var prevNextSetId by remember(content.draftId) { mutableStateOf(content.nextUncompletedSetId) }
  var prevCompletedCount by remember(content.draftId) { mutableIntStateOf(content.completedSetRowsCount) }

  LaunchedEffect(listState, content.draftId, content.nextUncompletedSetId) {
    val activeId = content.nextUncompletedSetId ?: return@LaunchedEffect
    snapshotFlow {
      listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "set_$activeId" }?.offset
    }.collect { offset ->
      if (offset != null) {
        lastCurrentSetOffsetPx = offset
      }
    }
  }

  LaunchedEffect(content.draftId, content.nextUncompletedSetId, content.completedSetRowsCount) {
    val newNextId = content.nextUncompletedSetId
    val completedIncreased = content.completedSetRowsCount > prevCompletedCount
    val nextChanged = newNextId != prevNextSetId
    prevNextSetId = newNextId
    prevCompletedCount = content.completedSetRowsCount

    if (nextChanged && completedIncreased && newNextId != null) {
      val savedOffsetPx = lastCurrentSetOffsetPx
      withFrameNanos { }
      val newIndex = computeFlatListKeys(currentState).indexOf("set_$newNextId")
      if (newIndex >= 0 && !listState.isScrollInProgress) {
        listState.animateScrollToItem(index = newIndex, scrollOffset = -savedOffsetPx)
      }
    }
  }
}

private class AboveStartTooltipPositionProvider(
  private val marginPx: Int,
  private val gapPx: Int,
) : PopupPositionProvider {
  override fun calculatePosition(
    anchorBounds: IntRect,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
    popupContentSize: IntSize,
  ): IntOffset {
    val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
    val x = anchorBounds.left.coerceIn(marginPx, maxX)
    val aboveY = anchorBounds.top - popupContentSize.height - gapPx
    val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
    val y = if (aboveY >= marginPx) {
      aboveY
    } else {
      (anchorBounds.bottom + gapPx).coerceAtMost(maxY)
    }
    return IntOffset(x, y)
  }
}

/** Floating dismissible Tier-0 baseline hint anchored above Set 1's load cell post-cascade. */
@Composable
internal fun Tier0BaselineTooltipPopup(
  draftExerciseId: String,
  onDismiss: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val density = LocalDensity.current
  val positionProvider = remember(density) {
    with(density) { AboveStartTooltipPositionProvider(12.dp.roundToPx(), 4.dp.roundToPx()) }
  }
  Popup(
    popupPositionProvider = positionProvider,
    onDismissRequest = onDismiss,
    properties = PopupProperties(focusable = false, dismissOnBackPress = true, dismissOnClickOutside = true),
  ) {
    Column(horizontalAlignment = Alignment.Start) {
      Surface(
        shape = RoundedCornerShape(GitGoodRadii.md),
        color = colors.elevated,
        border = BorderStroke(1.dp, colors.xpSoftBorder),
        shadowElevation = 8.dp,
        modifier = Modifier
          .widthIn(max = 264.dp)
          .testTag("workout_tier0_tooltip_$draftExerciseId"),
      ) {
        Row(
          modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = "Needs a baseline — log Set 1 to calibrate",
            style = typography.labelSm,
            color = colors.xpHi,
            modifier = Modifier.weight(1f, fill = false),
          )
          CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
            Surface(
              onClick = onDismiss,
              shape = RoundedCornerShape(GitGoodRadii.xs),
              color = colors.interactive,
              modifier = Modifier
                .size(22.dp)
                .testTag("workout_tier0_tooltip_dismiss_$draftExerciseId"),
            ) {
              Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                GitGoodIcon(GitGoodIconType.CLOSE, "Dismiss baseline hint", tint = colors.xpHi, size = 12.dp)
              }
            }
          }
        }
      }
      val bubbleFill = colors.elevated
      val caretBorder = colors.xpSoftBorder
      Canvas(
        modifier = Modifier
          .padding(start = 18.dp)
          .size(width = 12.dp, height = 6.dp),
      ) {
        val fillPath = Path().apply {
          moveTo(0f, 0f)
          lineTo(size.width, 0f)
          lineTo(size.width / 2f, size.height)
          close()
        }
        drawPath(fillPath, color = bubbleFill)
        val borderPath = Path().apply {
          moveTo(0f, 0f)
          lineTo(size.width / 2f, size.height)
          lineTo(size.width, 0f)
        }
        drawPath(borderPath, color = caretBorder, style = Stroke(width = 1.dp.toPx()))
      }
    }
  }
}
