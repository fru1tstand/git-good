package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import me.fru1t.gitgood.core.contracts.workout.ActiveDraftSetItem
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Immutable
internal data class SetPopTriggerState(
  val anchorPopTriggers: Map<String, Int> = emptyMap(),
  val reactivePopTriggers: Map<String, Int> = emptyMap(),
  val completePopTriggers: Map<String, Int> = emptyMap(),
  val pendingWaveRevealSetIds: Set<String> = emptySet(),
  val preLockDisplaySets: Map<String, ActiveDraftSetItem> = emptyMap(),
  val isAwaitingCascadeStart: Boolean = false,
  val cascadeFinishedToken: Int = 0,
)

private class UnlockedSetsSnapshotHolder(var sets: Map<String, ActiveDraftSetItem>)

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
  val unlockedSnapshot = remember(content.draftId) {
    UnlockedSetsSnapshotHolder(
      content.sections.flatMap { it.plannedSets }.associateBy { it.setId },
    )
  }

  SideEffect {
    if (!content.isEffortLocked) {
      unlockedSnapshot.sets = content.sections
        .flatMap { it.plannedSets }
        .associateBy { it.setId }
    }
  }

  LaunchedEffect(content.draftId, content.isEffortLocked) {
    if (!content.isEffortLocked) {
      popState = popState.copy(
        pendingWaveRevealSetIds = emptySet(),
        preLockDisplaySets = emptyMap(),
        isAwaitingCascadeStart = false,
      )
    }
  }

  LaunchedEffect(content.draftId, content.effortCascadeToken, content.isEffortLocked) {
    if (content.effortCascadeToken <= lastHandledToken || !content.isEffortLocked) return@LaunchedEffect
    lastHandledToken = content.effortCascadeToken
    val snapshot = currentContent
    val visibleKeys = listState.layoutInfo.visibleItemsInfo.mapTo(HashSet()) { it.key }
    val visiblePlanned = snapshot.sections
      .flatMap { it.plannedSets }
      .filter { "set_${it.setId}" in visibleKeys }

    if (visiblePlanned.isEmpty()) {
      popState = popState.copy(
        pendingWaveRevealSetIds = emptySet(),
        preLockDisplaySets = emptyMap(),
        cascadeFinishedToken = popState.cascadeFinishedToken + 1,
      )
      return@LaunchedEffect
    }

    popState = popState.copy(
      pendingWaveRevealSetIds = visiblePlanned.mapTo(HashSet()) { it.setId },
      preLockDisplaySets = unlockedSnapshot.sets,
    )
    withFrameNanos { }

    for (set in visiblePlanned) {
      val prev = unlockedSnapshot.sets[set.setId]
      val isWorking = !set.attributes.warmup
      val popAnchor = isWorking && !set.isAnchorPinned && (prev == null || set.plannedAnchor != prev.plannedAnchor)
      val popReactive = isWorking && !set.isReactivePinned
      val setId = set.setId
      popState = popState.copy(
        anchorPopTriggers = if (popAnchor) {
          popState.anchorPopTriggers + (setId to ((popState.anchorPopTriggers[setId] ?: 0) + 1))
        } else {
          popState.anchorPopTriggers
        },
        reactivePopTriggers = if (popReactive) {
          popState.reactivePopTriggers + (setId to ((popState.reactivePopTriggers[setId] ?: 0) + 1))
        } else {
          popState.reactivePopTriggers
        },
        completePopTriggers = popState.completePopTriggers +
          (setId to ((popState.completePopTriggers[setId] ?: 0) + 1)),
        pendingWaveRevealSetIds = popState.pendingWaveRevealSetIds - setId,
      )
      delay(105L)
    }
    popState = popState.copy(
      pendingWaveRevealSetIds = emptySet(),
      preLockDisplaySets = emptyMap(),
      cascadeFinishedToken = popState.cascadeFinishedToken + 1,
    )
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

  val isAwaitingCascadeStart = content.isEffortLocked && content.effortCascadeToken > lastHandledToken
  return if (isAwaitingCascadeStart) {
    popState.copy(
      isAwaitingCascadeStart = true,
      preLockDisplaySets = unlockedSnapshot.sets,
    )
  } else {
    popState
  }
}

private class TrackedAnchorOffset(var setId: String?, var offsetPx: Int = 0)

/** Keeps newly promoted `CURRENT` planned set at the exact viewport Y of the prior set. */
@Composable
internal fun rememberNextSetAutoScroll(
  content: ActiveWorkoutSuccessContent,
  state: ActiveWorkoutUiState,
  listState: LazyListState,
) {
  val currentState by rememberUpdatedState(state)
  val currentNextId by rememberUpdatedState(content.nextUncompletedSetId)
  val trackedAnchor = remember(content.draftId) { TrackedAnchorOffset(content.nextUncompletedSetId) }
  var prevNextSetId by remember(content.draftId) { mutableStateOf(content.nextUncompletedSetId) }
  var prevCompletedCount by remember(content.draftId) { mutableIntStateOf(content.completedSetRowsCount) }

  LaunchedEffect(listState, content.draftId) {
    snapshotFlow {
      val id = currentNextId
      id to id?.let { target -> listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "set_$target" }?.offset }
    }.collect { (id, offset) ->
      if (id != null && offset != null && id == trackedAnchor.setId) trackedAnchor.offsetPx = offset
    }
  }

  LaunchedEffect(content.draftId, content.nextUncompletedSetId, content.completedSetRowsCount) {
    val newNextId = content.nextUncompletedSetId
    val completedIncreased = content.completedSetRowsCount > prevCompletedCount
    val nextChanged = newNextId != prevNextSetId
    prevNextSetId = newNextId
    prevCompletedCount = content.completedSetRowsCount
    val savedOffsetPx = trackedAnchor.offsetPx
    if (nextChanged && completedIncreased && newNextId != null) {
      withFrameNanos { }
      val newIndex = computeFlatListKeys(currentState).indexOf("set_$newNextId")
      if (newIndex >= 0 && !listState.isScrollInProgress) {
        listState.animateScrollToItem(index = newIndex, scrollOffset = -savedOffsetPx)
      }
    } else if (nextChanged) {
      withFrameNanos { }
    }
    trackedAnchor.setId = newNextId
    trackedAnchor.offsetPx = newNextId?.let { id ->
      listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "set_$id" }?.offset
    } ?: 0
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
    with(density) { AboveAnchorTooltipPositionProvider(12.dp.roundToPx(), 4.dp.roundToPx()) }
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
      TooltipDownCaret(modifier = Modifier.padding(start = 18.dp))
    }
  }
}
