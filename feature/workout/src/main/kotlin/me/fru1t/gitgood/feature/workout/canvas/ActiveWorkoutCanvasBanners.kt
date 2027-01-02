package me.fru1t.gitgood.feature.workout.canvas

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Subtle top eyebrow distinguishing `Draft · <Title>` (before Set 1) from `Active Workout · <Title>`. */
@Composable
fun CanvasSessionEyebrow(
  title: String,
  isDraftStaging: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("workout_session_eyebrow"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.weight(1f),
      ) {
        val dotAlpha = rememberLiveDotAlpha(isLive = !isDraftStaging)
        Box(
          modifier = Modifier
            .size(8.dp)
            .graphicsLayer { alpha = dotAlpha.value }
            .clip(CircleShape)
            .background(if (isDraftStaging) colors.xp else colors.commit)
            .testTag("workout_eyebrow_status_dot"),
        )
        Text(
          text = if (isDraftStaging) "Draft · $title" else "Active Workout · $title",
          style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
          color = colors.inkSecondary,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.testTag("workout_eyebrow_title"),
        )
      }
      Text(
        text = if (isDraftStaging) "Timer starts on Set 1" else "Hold header to reorder",
        style = typography.monoLabelSm.copy(fontSize = 11.sp),
        color = colors.inkMuted,
        modifier = Modifier.testTag("workout_eyebrow_hint"),
      )
    }
    HorizontalDivider(color = colors.border.copy(alpha = 0.65f))
  }
}

/** Compact per-exercise missing-bodyweight banner rendered under bodyweight-relative exercises. */
@Composable
fun MissingBodyweightBanner(
  onLogBodyweight: () -> Unit,
  modifier: Modifier = Modifier,
  tag: String = "workout_missing_bw_banner",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    onClick = onLogBodyweight,
    containerColor = colors.legendarySoftFill,
    borderColor = colors.legendarySoftBorder,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    modifier = modifier.fillMaxWidth().testTag(tag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Bodyweight missing — showing added load",
        style = typography.labelSm,
        color = colors.legendaryHi,
        modifier = Modifier.weight(1f).padding(end = 8.dp),
      )
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = onLogBodyweight,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.legendarySoftBorder),
          modifier = Modifier.testTag("workout_log_bw_button"),
        ) {
          Text(
            text = "Log BW",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.legendaryHi,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}

/** Inline prompt shown beneath an exercise whose default/override station was removed. */
@Composable
fun StationDefaultRemovedBanner(
  onPickStation: () -> Unit,
  modifier: Modifier = Modifier,
  tag: String = "workout_station_prompt_banner",
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  ObsidianCard(
    onClick = onPickStation,
    containerColor = colors.legendarySoftFill,
    borderColor = colors.legendarySoftBorder,
    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
    modifier = modifier.fillMaxWidth().testTag(tag),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      GitGoodIcon(
        icon = GitGoodIconType.WARNING,
        contentDescription = null,
        tint = colors.legendaryHi,
        size = 15.dp,
      )
      Text(
        text = "Default station removed — Pick station",
        style = typography.labelSm,
        color = colors.legendaryHi,
        modifier = Modifier.weight(1f),
      )
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        Surface(
          onClick = onPickStation,
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.interactive,
          border = BorderStroke(1.dp, colors.legendarySoftBorder),
          modifier = Modifier.testTag("${tag}_button"),
        ) {
          Text(
            text = "Pick station",
            style = typography.labelSm.copy(fontWeight = FontWeight.Bold),
            color = colors.legendaryHi,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }
  }
}

/** Renders a subtle uppercase block header divider (`COMPLETED · N`). */
@Composable
fun SectionBlockLabel(
  text: String,
  tag: String,
  modifier: Modifier = Modifier,
  accentColor: Color = GitGoodTheme.colors.inkSecondary,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = text,
      style = GitGoodTheme.typography.monoMicro,
      color = accentColor,
      modifier = Modifier.testTag(tag),
    )
    HorizontalDivider(
      modifier = Modifier.weight(1f),
      color = GitGoodTheme.colors.border,
    )
  }
}

/** Reorder hint banner displayed at the top of the workout list while dragging a section or slot. */
@Composable
internal fun SectionDragHintBanner(modifier: Modifier = Modifier) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  Surface(
    shape = RoundedCornerShape(GitGoodRadii.md),
    color = colors.xpSoftFill,
    border = BorderStroke(1.dp, colors.xpSoftBorder),
    modifier = modifier.fillMaxWidth().testTag("workout_section_drag_hint"),
  ) {
    Text(
      text = "Drag card up or down · Release to drop into slot",
      style = typography.monoLabelSm.copy(fontWeight = FontWeight.Bold),
      color = colors.xpHi,
      textAlign = TextAlign.Center,
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
    )
  }
}
