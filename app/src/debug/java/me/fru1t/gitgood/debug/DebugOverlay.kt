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
 * Lightweight collapsed pill / expandable card for Time-Machine date and queued workout replay.
 * Uses distinct `debug_overlay_*` test tags so it does not interfere with feedback overlays.
 */
@Composable
internal fun DebugOverlay(
  pinnedDate: LocalDate?,
  queueState: DebugQueueUiState,
  statusBanner: String?,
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
    if (isEmpty() && !statusBanner.isNullOrBlank()) {
      append("DBG")
    }
  }

  Box(modifier = modifier) {
    if (!expanded) {
      Row(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(top = 48.dp, end = GitGoodSpacing.xs)
          .clip(RoundedCornerShape(GitGoodRadii.full))
          .background(colors.elevated.copy(alpha = 0.94f))
          .border(1.dp, colors.resume.copy(alpha = 0.65f), RoundedCornerShape(GitGoodRadii.full))
          .clickable { expanded = true }
          .padding(horizontal = GitGoodSpacing.sm, vertical = 6.dp)
          .testTag("debug_overlay_pill"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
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
    } else {
      Column(
        modifier = Modifier
          .align(Alignment.TopEnd)
          .padding(top = 48.dp, end = GitGoodSpacing.xs)
          .widthIn(min = 220.dp, max = 280.dp)
          .clip(RoundedCornerShape(GitGoodRadii.md))
          .background(colors.card.copy(alpha = 0.97f))
          .border(1.dp, colors.borderStrong, RoundedCornerShape(GitGoodRadii.md))
          .padding(GitGoodSpacing.sm)
          .testTag("debug_overlay_card"),
        verticalArrangement = Arrangement.spacedBy(GitGoodSpacing.xs),
      ) {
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
              .clickable { expanded = false }
              .padding(horizontal = 4.dp, vertical = 2.dp),
          )
        }

        if (pinnedDate != null) {
          Text(
            text = "Pinned date: $pinnedDate",
            color = colors.xpHi,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
          )
        }

        if (queueState.isLoaded) {
          Text(
            text = "Queue: ${queueState.completedCount}/${queueState.totalCount} (${queueState.remainingCount} remaining)",
            color = colors.inkPrimary,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
          )
          queueState.nextSetLabel?.let { next ->
            Text(
              text = "Next: $next",
              color = colors.inkSecondary,
              fontSize = 11.sp,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GitGoodSpacing.xs),
          ) {
            DebugPillButton(
              label = "Next Set",
              enabled = !queueState.isBusy && queueState.remainingCount > 0,
              accent = true,
              onClick = onSimulateNextSet,
              modifier = Modifier.weight(1f),
            )
            DebugPillButton(
              label = "Next Workout",
              enabled = !queueState.isBusy && queueState.remainingCount > 0,
              accent = false,
              onClick = onSimulateNextWorkout,
              modifier = Modifier.weight(1f),
            )
          }
        }

        val infoText = queueState.lastMessage ?: statusBanner
        if (!infoText.isNullOrBlank()) {
          Text(
            text = infoText,
            color = colors.inkMuted,
            fontSize = 10.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(GitGoodSpacing.xs),
        ) {
          if (pinnedDate != null) {
            DebugPillButton(
              label = "Clear Clock",
              enabled = !queueState.isBusy,
              accent = false,
              onClick = onClearClock,
              modifier = Modifier.weight(1f),
            )
          }
          DebugPillButton(
            label = "Dismiss",
            enabled = !queueState.isBusy,
            accent = false,
            onClick = {
              expanded = false
              onDismissAndClear()
            },
            modifier = Modifier.weight(1f),
          )
        }
      }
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
