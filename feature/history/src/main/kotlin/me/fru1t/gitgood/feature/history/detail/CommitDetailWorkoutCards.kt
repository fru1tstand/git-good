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
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.model.EffortLevelSpec
import me.fru1t.gitgood.core.model.OriginType
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.ui.components.MuscleSetChips
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.components.SetStatusTagPill
import me.fru1t.gitgood.core.ui.formatOriginLabel
import me.fru1t.gitgood.core.ui.formatWorkoutFallbackTitle
import me.fru1t.gitgood.core.ui.formatWorkoutSentimentLabel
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
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          if (segment.totalSegments > 1) {
            Text(
              text = "Workout ${segment.segmentNumber} of ${segment.totalSegments}",
              style = typography.monoMicro,
              color = colors.xpHi,
              modifier = Modifier.testTag("commit_segment_header_${segment.segmentId}"),
            )
          }
          val titleLine = formatWorkoutFallbackTitle(
            templateName = segment.templateName,
            aiPrompt = null,
            primaryMuscles = segment.muscleSetCounts.map { it.muscle },
          )
          Text(
            text = titleLine,
            style = typography.titleMd,
            color = colors.inkPrimary,
          )
          val subLine = buildList {
            segment.branchName?.let { add(it) }
            add(segment.durationLabel)
            add("${segment.totalSetsCount} sets")
          }.joinToString(" · ")
          Text(text = subLine, style = typography.monoLabelSm, color = colors.inkSecondary)
        }
        SetStatusTagPill(
          label = "Target: ${EffortLevelSpec.resolve(segment.effortSlider).label}",
          accent = colors.xpHi,
        )
      }

      val showOriginBadge = segment.originType != OriginType.TEMPLATE || segment.templateName == null
      val showCompletionPill = segment.templateCompletionStatus != TemplateCompletionStatus.NOT_APPLICABLE
      if (showOriginBadge || segment.sentiment != null || showCompletionPill) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (showOriginBadge) {
            SetStatusTagPill(
              label = formatOriginLabel(segment.originType),
              accent = colors.inkSecondary,
            )
          }
          segment.sentiment?.let { sentiment ->
            SetStatusTagPill(
              label = "Felt: ${formatWorkoutSentimentLabel(sentiment)}",
              accent = colors.commitHi,
            )
          }
          when (segment.templateCompletionStatus) {
            TemplateCompletionStatus.COMPLETE -> SetStatusTagPill(
              label = "Template Complete",
              accent = colors.commitHi,
            )
            TemplateCompletionStatus.INCOMPLETE -> SetStatusTagPill(
              label = "Partial Template",
              accent = colors.legendaryHi,
            )
            TemplateCompletionStatus.NOT_APPLICABLE -> Unit
          }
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

      if (segment.muscleSetCounts.isNotEmpty()) {
        MuscleSetChips(
          counts = segment.muscleSetCounts,
          prMuscles = segment.prMuscles,
          peakMuscles = segment.peakMuscles,
          useTintedDefaultChips = true,
          tagPrefix = "commit_segment_${segment.segmentId}_muscle",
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
