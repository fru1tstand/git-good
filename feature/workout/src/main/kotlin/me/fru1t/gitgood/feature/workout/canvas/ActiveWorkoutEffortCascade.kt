package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Immutable
internal data class SetPopTriggerState(
  val anchorPopTriggers: Map<String, Int> = emptyMap(),
  val reactivePopTriggers: Map<String, Int> = emptyMap(),
)

@Composable
internal fun rememberEffortCascadeController(
  content: ActiveWorkoutSuccessContent,
  state: ActiveWorkoutUiState,
  listState: LazyListState,
): SetPopTriggerState {
  val currentContent by rememberUpdatedState(content)
  val currentState by rememberUpdatedState(state)

  var popState by remember(content.draftId) { mutableStateOf(SetPopTriggerState()) }
  var lastHandledToken by remember(content.draftId) { mutableIntStateOf(content.effortCascadeToken) }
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
    val allPlanned = snapshot.sections.flatMap { it.plannedSets }
    val changedTargets = allPlanned.mapNotNull { set ->
      val prev = lastUnlockedMetrics[set.setId]
      val popAnchor = !set.isAnchorPinned && (prev == null || set.plannedAnchor != prev.first)
      val popReactive = !set.isReactivePinned && (prev == null || set.plannedReactive != prev.second)
      if (popAnchor || popReactive) Triple(set.setId, popAnchor, popReactive) else null
    }
    val effectiveTargets = changedTargets.ifEmpty {
      allPlanned.mapNotNull { set ->
        val popAnchor = !set.isAnchorPinned
        val popReactive = !set.isReactivePinned
        if (popAnchor || popReactive) Triple(set.setId, popAnchor, popReactive) else null
      }
    }

    val flatKeys = computeFlatListKeys(currentState)
    for ((setId, popAnchor, popReactive) in effectiveTargets) {
      if (listState.isScrollInProgress) return@LaunchedEffect
      val idx = flatKeys.indexOf("set_$setId")
      if (idx >= 0) {
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == "set_$setId" }
        val isComfortablyVisible = visible != null &&
          visible.offset >= 0 &&
          (visible.offset + visible.size) <= listState.layoutInfo.viewportEndOffset
        if (!isComfortablyVisible) {
          listState.animateScrollToItem(idx, scrollOffset = -120)
        }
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
        popState = SetPopTriggerState(
          anchorPopTriggers = nextAnchors,
          reactivePopTriggers = nextReactives,
        )
        delay(150L)
      }
    }
    if (!listState.isScrollInProgress) {
      listState.animateScrollToItem(0)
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

/** Compact dismissible Tier-0 baseline hint rendered inside Set 1's item column. */
@Composable
internal fun Tier0BaselineTooltipBanner(
  draftExerciseId: String,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.sm),
    color = colors.xpSoftFill,
    border = BorderStroke(1.dp, colors.xpSoftBorder),
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_tier0_tooltip_$draftExerciseId"),
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Needs a baseline — log Set 1 to calibrate",
        style = typography.labelSm,
        color = colors.xpHi,
        modifier = Modifier.weight(1f),
      )
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = onDismiss,
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.interactive,
          modifier = Modifier
            .size(24.dp)
            .testTag("workout_tier0_tooltip_dismiss_$draftExerciseId"),
        ) {
          Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.CLOSE,
              contentDescription = "Dismiss baseline hint",
              tint = colors.xpHi,
              size = 13.dp,
            )
          }
        }
      }
    }
  }
}
