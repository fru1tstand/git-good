package me.fru1t.gitgood.feature.history.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.util.Locale
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.ui.components.MuscleIcon
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.components.displayName
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme

/** Obsidian Forge read-only workout segment card for `View 22` (`CommitDetail`). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommitSegmentReadCard(
  segment: CommitSegmentDisplayUi,
  modifier: Modifier = Modifier,
) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    containerColor = colors.card,
    borderColor = colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
    modifier = modifier
      .fillMaxWidth()
      .testTag("commit_segment_${segment.segmentId}"),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Text(
            text = "Segment ${segment.segmentNumber} of ${segment.totalSegments} · ${segment.originType.name}",
            style = typography.monoMicro,
            color = colors.xpHi,
            modifier = Modifier.testTag("commit_segment_header_${segment.segmentId}"),
          )
          val titleLine = segment.templateName ?: segment.branchName ?: "Logged Workout"
          Text(
            text = titleLine,
            style = typography.titleMd.copy(fontWeight = FontWeight.Bold),
            color = colors.inkPrimary,
          )
          val subLine = buildList {
            if (segment.templateName != null && segment.branchName != null) add(segment.branchName)
            add(segment.durationLabel)
            add("${segment.totalSetsCount} sets")
          }.joinToString(" · ")
          Text(text = subLine, style = typography.monoLabelSm, color = colors.inkSecondary)
        }
        SetStatusTagPill(
          label = "Effort ${EffortLevelSpec.resolve(segment.effortSlider).label}",
          accent = colors.xpHi,
        )
      }

      FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        segment.sentiment?.let { sentiment ->
          SetStatusTagPill(label = "Mood: ${sentiment.name}", accent = colors.commitHi)
        }
        SetStatusTagPill(
          label = "Template: ${segment.templateCompletionStatus.name}",
          accent = colors.inkSecondary,
        )
        segment.systemicLoadLabel?.let { sys ->
          SetStatusTagPill(label = "Systemic $sys", accent = colors.inkSecondary)
        }
      }

      if (!segment.debriefNote.isNullOrBlank()) {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.sm),
          color = colors.canvas,
          border = BorderStroke(1.dp, colors.border),
          modifier = Modifier
            .fillMaxWidth()
            .testTag("commit_segment_debrief_note_${segment.segmentId}"),
        ) {
          Text(
            text = segment.debriefNote,
            style = typography.bodyMd,
            color = colors.inkSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          )
        }
      }

      if (segment.muscleLoads.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          segment.muscleLoads.forEach { load ->
            val accent = if (load.isCapacityHigh) colors.legendaryHi else colors.xp
            Surface(
              shape = RoundedCornerShape(GitGoodRadii.sm),
              color = if (load.isCapacityHigh) colors.legendarySoftFill else colors.xpSoftFill,
              border = BorderStroke(
                1.dp,
                if (load.isCapacityHigh) colors.legendarySoftBorder else colors.xpSoftBorder,
              ),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                MuscleIcon(muscle = load.muscleId, tint = accent, size = 14.dp)
                val high = if (load.isCapacityHigh) " · Cap High" else ""
                Text(
                  text = "${load.muscleId.displayName} ${String.format(Locale.US, "%.1f", load.sessionLoad)}$high",
                  style = typography.monoMicro,
                  color = accent,
                )
              }
            }
          }
        }
      } else if (segment.muscleLoadLabels.isNotEmpty()) {
        Text(
          text = "Loads: ${segment.muscleLoadLabels.joinToString(", ")}",
          style = typography.monoLabelSm,
          color = colors.inkSecondary,
        )
      }

      HorizontalDivider(color = colors.border)

      segment.sections.forEach { section ->
        section.exercises.forEach { ex ->
          CommitExerciseReadBlock(
            exercise = ex,
            isSupersetGroup = section.isSupersetGroup,
          )
        }
      }
    }
  }
}
