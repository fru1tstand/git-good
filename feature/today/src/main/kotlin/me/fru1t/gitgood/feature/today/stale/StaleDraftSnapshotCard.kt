package me.fru1t.gitgood.feature.today.stale

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

@Composable
internal fun FastForwardSnapshotCard(content: StaleDraftContent) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("stale_draft_snapshot_card"),
    containerColor = colors.card,
    borderColor = colors.xpSoftBorder,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(16.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            text = "» STALE DRAFT · >18H INACTIVE",
            style = typography.monoLabelSm,
            color = colors.xp,
          )
          Text(
            text = content.templateName ?: "Standalone / Blank Slate Workout",
            style = typography.titleLg,
            color = colors.inkPrimary,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.testTag("stale_draft_template_name"),
          )
          Text(
            text = content.originLocalDateLabel,
            style = typography.monoLabelSm,
            color = colors.inkSecondary,
            modifier = Modifier.testTag("stale_draft_origin_date"),
          )
        }

        Surface(
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.canvas,
          border = BorderStroke(1.dp, colors.borderStrong),
          modifier = Modifier.testTag("stale_draft_halted_badge"),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            GitGoodIcon(
              icon = GitGoodIconType.PAUSE,
              contentDescription = null,
              tint = colors.inkSecondary,
              size = 12.dp,
            )
            Text(
              text = "HALTED",
              style = typography.monoLabelSm,
              color = colors.inkSecondary,
            )
          }
        }
      }

      Row(
        modifier = Modifier
          .fillMaxWidth()
          .testTag("stale_draft_set_counts"),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        SnapshotCountTile(
          label = "✓ LOGGED",
          count = content.loggedSetsCount,
          sublabel = if (content.loggedExerciseCount > 0) "${content.loggedExerciseCount} ex" else "sets",
          accent = colors.commitHi,
          borderColor = colors.commitSoftBorder,
          modifier = Modifier.weight(1f),
        )
        SnapshotCountTile(
          label = "○ UNFINISHED",
          count = content.unloggedSetsCount,
          sublabel = if (content.unloggedExerciseCount > 0) "${content.unloggedExerciseCount} ex" else "sets",
          accent = colors.xp,
          borderColor = colors.xpSoftBorder,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun SnapshotCountTile(
  label: String,
  count: Int,
  sublabel: String,
  accent: Color,
  borderColor: Color,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = modifier,
    containerColor = colors.canvas,
    borderColor = borderColor,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(text = label, style = typography.monoLabelSm, color = accent)
      Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        Text(text = "$count", style = typography.monoDisplayLg, color = colors.inkPrimary)
        Text(
          text = sublabel,
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
          modifier = Modifier.padding(bottom = 3.dp),
        )
      }
    }
  }
}
