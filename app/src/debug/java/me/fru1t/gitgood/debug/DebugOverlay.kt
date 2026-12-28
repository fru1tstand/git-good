package me.fru1t.gitgood.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodSpacing
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/**
 * Lightweight collapsed pill / expandable card for Time-Machine date and queued workout replay,
 * plus an independent auto-evicting transient event banner strip.
 */
@Composable
internal fun DebugOverlay(
  pinnedDate: LocalDate?,
  queueState: DebugQueueUiState,
  events: List<DebugOverlayEvent>,
  onSimulateNextSet: () -> Unit,
  onSimulateNextWorkout: () -> Unit,
  onClearClock: () -> Unit,
  onDismissAndClear: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  var expanded by remember { mutableStateOf(false) }

  val pillLabel = buildString {
    if (pinnedDate != null) append("TM ").append(pinnedDate)
    if (queueState.isLoaded) {
      if (isNotEmpty()) append(" · ")
      append(queueState.remainingCount).append(" left")
    }
    if (isEmpty() && events.isNotEmpty()) append("DBG")
  }

  Box(modifier = modifier) {
    Column(
      modifier = Modifier
        .align(Alignment.TopEnd)
        .padding(top = 48.dp, end = GitGoodSpacing.xs),
      horizontalAlignment = Alignment.End,
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      if (!expanded) {
        if (pillLabel.isNotEmpty()) {
          Row(
            modifier = Modifier
              .clip(RoundedCornerShape(GitGoodRadii.full))
              .background(colors.elevated.copy(alpha = 0.94f))
              .border(1.dp, colors.resume.copy(alpha = 0.65f), RoundedCornerShape(GitGoodRadii.full))
              .clickable { expanded = true }
              .padding(horizontal = GitGoodSpacing.sm, vertical = 6.dp)
              .testTag("debug_overlay_pill"),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = pillLabel,
              color = colors.resumeHi,
              fontSize = 11.sp,
              fontWeight = FontWeight.SemiBold,
              fontFamily = FontFamily.Monospace,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        if (events.isNotEmpty()) {
          DebugEventBannerStrip(events = events, modifier = Modifier.testTag("debug_overlay_event_banner"))
        }
      } else {
        Column(
          modifier = Modifier
            .widthIn(min = 220.dp, max = 280.dp)
            .clip(RoundedCornerShape(GitGoodRadii.md))
            .background(colors.card.copy(alpha = 0.97f))
            .border(1.dp, colors.borderStrong, RoundedCornerShape(GitGoodRadii.md))
            .padding(GitGoodSpacing.sm)
            .testTag("debug_overlay_card"),
          verticalArrangement = Arrangement.spacedBy(GitGoodSpacing.xs),
        ) {
          DebugCardHeader(onCollapse = { expanded = false })
          if (pinnedDate != null) {
            Text(text = "Pinned date: $pinnedDate", color = colors.xpHi, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
          }
          if (queueState.isLoaded) {
            DebugQueueSection(queueState, onSimulateNextSet, onSimulateNextWorkout)
          }
          if (events.isNotEmpty()) {
            DebugEventList(events = events)
          }
          Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GitGoodSpacing.xs)) {
            if (pinnedDate != null) {
              DebugPillButton("Clear Clock", enabled = !queueState.isBusy, accent = false, onClick = onClearClock, modifier = Modifier.weight(1f))
            }
            DebugPillButton(
              label = "Dismiss",
              enabled = !queueState.isBusy,
              accent = false,
              onClick = { expanded = false; onDismissAndClear() },
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
    }
  }
}

@Composable
private fun DebugCardHeader(onCollapse: () -> Unit) {
  val colors = GitGoodTheme.colors
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = "TIME MACHINE",
      color = colors.resumeHi,
      fontSize = 10.sp,
      fontWeight = FontWeight.Bold,
      fontFamily = FontFamily.Monospace,
    )
    Text(
      text = "HIDE",
      color = colors.inkSecondary,
      fontSize = 10.sp,
      fontFamily = FontFamily.Monospace,
      modifier = Modifier
        .clickable(onClick = onCollapse)
        .padding(horizontal = 4.dp, vertical = 2.dp),
    )
  }
}

@Composable
private fun DebugQueueSection(
  queueState: DebugQueueUiState,
  onSimulateNextSet: () -> Unit,
  onSimulateNextWorkout: () -> Unit,
) {
  val colors = GitGoodTheme.colors
  Text(
    text = "Queue: ${queueState.completedCount}/${queueState.totalCount} (${queueState.remainingCount} remaining)",
    color = colors.inkPrimary,
    fontSize = 12.sp,
    fontFamily = FontFamily.Monospace,
  )
  queueState.nextSetLabel?.let { next ->
    Text(text = "Next: $next", color = colors.inkSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
  }
  Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(GitGoodSpacing.xs)) {
    DebugPillButton("Next Set", enabled = !queueState.isBusy && queueState.remainingCount > 0, accent = true, onClick = onSimulateNextSet, modifier = Modifier.weight(1f))
    DebugPillButton("Next Workout", enabled = !queueState.isBusy && queueState.remainingCount > 0, accent = false, onClick = onSimulateNextWorkout, modifier = Modifier.weight(1f))
  }
  queueState.lastMessage?.takeIf { it.isNotBlank() }?.let { stepMsg ->
    Text(text = stepMsg, color = colors.inkMuted, fontSize = 10.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
  }
}

@Composable
private fun DebugEventBannerStrip(
  events: List<DebugOverlayEvent>,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val latest = events.last()
  val bg = if (latest.isWarning) colors.destructiveSoftFill else colors.card.copy(alpha = 0.95f)
  val border = if (latest.isWarning) colors.destructiveSoftBorder else colors.xpSoftBorder
  val fg = if (latest.isWarning) colors.destructive else colors.inkPrimary
  Column(
    modifier = modifier
      .widthIn(min = 160.dp, max = 280.dp)
      .clip(RoundedCornerShape(GitGoodRadii.sm))
      .background(bg)
      .border(1.dp, border, RoundedCornerShape(GitGoodRadii.sm))
      .padding(horizontal = GitGoodSpacing.xs, vertical = 6.dp),
    verticalArrangement = Arrangement.spacedBy(2.dp),
  ) {
    Text(
      text = latest.message,
      color = fg,
      fontSize = 10.sp,
      fontFamily = FontFamily.Monospace,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun DebugEventList(events: List<DebugOverlayEvent>) {
  val colors = GitGoodTheme.colors
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    events.forEach { event ->
      Text(
        text = event.message,
        color = if (event.isWarning) colors.destructive else colors.inkSecondary,
        fontSize = 10.sp,
        fontFamily = FontFamily.Monospace,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun DebugPillButton(
  label: String,
  enabled: Boolean,
  accent: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val bg = if (accent) colors.resumeSoftFill else colors.elevated
  val border = if (accent) colors.resumeSoftBorder else colors.borderStrong
  val fg = when {
    !enabled -> colors.inkMuted
    accent -> colors.resumeHi
    else -> colors.inkPrimary
  }
  Box(
    modifier = modifier
      .clip(RoundedCornerShape(GitGoodRadii.xs))
      .background(bg)
      .border(1.dp, border, RoundedCornerShape(GitGoodRadii.xs))
      .clickable(enabled = enabled, onClick = onClick)
      .padding(horizontal = GitGoodSpacing.xs, vertical = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = fg,
      fontSize = 11.sp,
      fontWeight = FontWeight.Medium,
      fontFamily = FontFamily.Monospace,
      maxLines = 1,
    )
  }
}
