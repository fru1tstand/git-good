package me.fru1t.gitgood.feature.history.feed

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

private val BUBBLE_MONTH_FORMATTER: DateTimeFormatter =
  DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
private const val SCRUBBER_IDLE_HIDE_MS = 1_500L

/**
 * Google Photos-style right-edge draggable & tappable month scrubber with auto-fading thumb
 * and floating `"Nov 2026"` callout pill during active drags.
 */
@Composable
internal fun HistoryCalendarTimelineScrubber(
  months: List<CalendarMonthUi>,
  listState: LazyListState,
  modifier: Modifier = Modifier,
) {
  val isScrollable = months.size > 1 && (listState.canScrollForward || listState.canScrollBackward)
  if (!isScrollable) return

  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val coroutineScope = rememberCoroutineScope()

  val monthHeaderIndices = remember(months) {
    var running = 0
    months.map { month ->
      val index = running
      running += 1 + month.weeks.size
      index
    }
  }
  val latestHeaderIndices by rememberUpdatedState(monthHeaderIndices)
  val latestMonthsSize by rememberUpdatedState(months.size)

  var isDragging by remember { mutableStateOf(false) }
  var scrubbedIndex by remember { mutableIntStateOf(0) }
  val visibleMonthIndex by remember(monthHeaderIndices) {
    derivedStateOf {
      val firstVisible = listState.firstVisibleItemIndex
      monthHeaderIndices.indexOfLast { it <= firstVisible }.coerceAtLeast(0)
    }
  }
  val activeMonthIndex = (if (isDragging) scrubbedIndex else visibleMonthIndex)
    .coerceIn(0, months.lastIndex)

  var showScrubber by remember { mutableStateOf(false) }
  LaunchedEffect(listState.isScrollInProgress, isDragging) {
    if (listState.isScrollInProgress || isDragging) {
      showScrubber = true
    } else if (showScrubber) {
      delay(SCRUBBER_IDLE_HIDE_MS)
      showScrubber = false
    }
  }

  val scrubberAlpha by animateFloatAsState(
    targetValue = if (showScrubber) 1f else 0f,
    animationSpec = tween(durationMillis = 220),
    label = "calendar_scrubber_alpha",
  )

  BoxWithConstraints(
    modifier = modifier
      .fillMaxWidth()
      .fillMaxHeight()
      .padding(vertical = 8.dp),
  ) {
    val thumbHeightDp = 34.dp
    val trackHeightPx = (constraints.maxHeight - with(androidx.compose.ui.platform.LocalDensity.current) {
      thumbHeightDp.toPx()
    }).coerceAtLeast(1f)
    val fraction = if (months.size <= 1) 0f else activeMonthIndex.toFloat() / (months.size - 1).toFloat()
    val thumbOffsetYPx = (fraction * trackHeightPx).roundToInt()

    Box(
      modifier = Modifier
        .align(Alignment.CenterEnd)
        .width(36.dp)
        .fillMaxHeight()
        .systemGestureExclusion()
        .testTag("history_calendar_timeline_scrubber")
        .pointerInput(months.size) {
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            isDragging = true
            val jumpToY: (Float) -> Unit = { y ->
              val count = latestMonthsSize
              if (count > 0) {
                val frac = (y / size.height.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                val targetIdx = (frac * (count - 1)).roundToInt().coerceIn(0, count - 1)
                scrubbedIndex = targetIdx
                val itemIndex = latestHeaderIndices.getOrNull(targetIdx) ?: 0
                coroutineScope.launch { listState.scrollToItem(itemIndex) }
              }
            }
            jumpToY(down.position.y)
            down.consume()
            do {
              val event = awaitPointerEvent()
              val active = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
              if (active != null && active.pressed) {
                jumpToY(active.position.y)
                active.consume()
              }
            } while (event.changes.any { it.pressed })
            isDragging = false
          }
        },
    )

    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier
        .align(Alignment.TopEnd)
        .offset { IntOffset(x = 0, y = thumbOffsetYPx) }
        .padding(end = 4.dp)
        .graphicsLayer { alpha = scrubberAlpha },
    ) {
      if (isDragging) {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.full),
          color = colors.elevated,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          shadowElevation = 4.dp,
          modifier = Modifier.testTag("history_calendar_timeline_bubble"),
        ) {
          Text(
            text = BUBBLE_MONTH_FORMATTER.format(months[activeMonthIndex].yearMonth),
            style = typography.monoLabelSm,
            color = colors.inkPrimary,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      Surface(
        shape = RoundedCornerShape(GitGoodRadii.full),
        color = colors.elevated,
        border = BorderStroke(1.5.dp, colors.xpHi),
        shadowElevation = 3.dp,
        modifier = Modifier
          .width(16.dp)
          .height(thumbHeightDp)
          .testTag("history_calendar_timeline_thumb"),
      ) {
        Column(
          verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
          horizontalAlignment = Alignment.CenterHorizontally,
          modifier = Modifier.padding(horizontal = 3.dp),
        ) {
          repeat(3) {
            Box(
              modifier = Modifier
                .width(8.dp)
                .height(1.5.dp)
                .background(colors.xpHi),
            )
          }
        }
      }
    }
  }
}
