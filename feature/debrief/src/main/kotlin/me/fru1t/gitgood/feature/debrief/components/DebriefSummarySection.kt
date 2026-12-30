package me.fru1t.gitgood.feature.debrief.components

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
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.TemplateCompletionResult
import me.fru1t.gitgood.core.model.TemplateCompletionStatus
import me.fru1t.gitgood.core.ui.components.GitGoodIcon
import me.fru1t.gitgood.core.ui.components.GitGoodIconType
import me.fru1t.gitgood.core.ui.components.ObsidianCard
import me.fru1t.gitgood.core.ui.theme.GitGoodRadii
import me.fru1t.gitgood.core.ui.theme.GitGoodTheme
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Finalized summary receipt, segment switcher, zero-rep notice, and template completion card. */
@Composable
internal fun DebriefSummarySection(
  content: DebriefContent,
  onEvent: (DebriefUiEvent) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier
      .fillMaxWidth()
      .testTag("debrief_summary_section"),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    SummaryMetaCard(content = content)

    if (content.totalSegmentsInCommit > 1) {
      SegmentSwitcherRow(
        content = content,
        onSelectSegment = { onEvent(DebriefUiEvent.SelectSegment(it)) },
      )
    }

    if (content.isSoleZeroRepCommit) {
      ZeroRepReceiptCard()
    }

    content.templateCompletion?.let { tpl ->
      TemplateCompletionCard(result = tpl)
    }
  }
}

@Composable
private fun SummaryMetaCard(content: DebriefContent) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isRough = content.isSoleZeroRepCommit

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_summary_header"),
    containerColor = if (isRough) colors.roughDaySurface else colors.card,
    borderColor = if (isRough) colors.roughDayBorder.copy(alpha = 0.5f) else colors.border,
    cornerRadius = GitGoodRadii.lg,
    contentPadding = PaddingValues(14.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "${content.localDateLabel} · ${DebriefUiMapper.originLabel(content.originType)}",
          style = typography.labelSm,
          color = colors.inkPrimary,
        )
        content.workoutTemplateName?.let { template ->
          Text(
            text = template,
            style = typography.monoMicro,
            color = colors.xpHi,
          )
        }
      }

      Text(
        text = "Elapsed ${content.elapsedDurationLabel} · ${content.workingSetsCount} sets · ${content.totalCompletedReps} reps",
        style = typography.monoLabelSm,
        color = colors.inkSecondary,
      )

      if (content.segmentDisplayNumber > 1) {
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = colors.xpSoftFill,
          border = BorderStroke(1.dp, colors.xpSoftBorder),
          modifier = Modifier.testTag("debrief_appended_segment_badge"),
        ) {
          Text(
            text = "Same-Day Appended Segment #${content.segmentDisplayNumber} of ${content.totalSegmentsInCommit}",
            style = typography.monoMicro,
            color = colors.xpHi,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
          )
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SegmentSwitcherRow(
  content: DebriefContent,
  onSelectSegment: (String) -> Unit,
) {
  val segmentIds = content.availableSegmentIds
  if (segmentIds.size <= 1) return
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_segment_switcher"),
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = "SAME-DAY SEGMENTS (${segmentIds.size})",
        style = typography.monoMicro,
        color = colors.inkMuted,
      )
      CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          segmentIds.forEachIndexed { idx, segId ->
            val isCurrent = segId == content.segmentId
            Surface(
              onClick = { if (!isCurrent) onSelectSegment(segId) },
              shape = RoundedCornerShape(GitGoodRadii.full),
              color = if (isCurrent) colors.xp else colors.interactive,
              border = BorderStroke(1.dp, if (isCurrent) colors.xp else colors.border),
              modifier = Modifier.testTag("debrief_segment_tab_$segId"),
            ) {
              Text(
                text = "Segment ${idx + 1}",
                style = typography.monoLabelSm,
                color = if (isCurrent) colors.inkInverse else colors.inkSecondary,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun ZeroRepReceiptCard() {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_zero_rep_receipt"),
    containerColor = colors.roughDaySurface,
    borderColor = colors.roughDayBorder.copy(alpha = 0.55f),
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        GitGoodIcon(
          icon = GitGoodIconType.SENTIMENT_DRAINED,
          contentDescription = null,
          tint = colors.roughDayInk,
          size = 14.dp,
        )
        Text(
          text = "Zero-Rep Commit Receipt",
          style = typography.labelSm,
          color = colors.roughDayInk,
        )
      }
      Text(
        text = "0 Stimulus · 0 XP · No Streak Credit · No Template Completion",
        style = typography.monoMicro,
        color = colors.inkSecondary,
      )
    }
  }
}

@Composable
private fun TemplateCompletionCard(result: TemplateCompletionResult) {
  val colors = GitGoodTheme.colors
  val typography = GitGoodTheme.typography
  val isComplete = result.status == TemplateCompletionStatus.COMPLETE

  ObsidianCard(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_template_completion_card"),
    borderColor = if (isComplete) colors.commitSoftBorder else colors.border,
    cornerRadius = GitGoodRadii.md,
    contentPadding = PaddingValues(12.dp),
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = result.templateName,
          style = typography.labelSm,
          color = colors.inkPrimary,
        )
        Surface(
          shape = RoundedCornerShape(GitGoodRadii.xs),
          color = if (isComplete) colors.commitSoftFill else colors.roughDaySurface,
          border = BorderStroke(
            1.dp,
            if (isComplete) colors.commitSoftBorder else colors.roughDayBorder.copy(alpha = 0.45f),
          ),
        ) {
          Text(
            text = DebriefUiMapper.completionStatusLabel(result.status),
            style = typography.monoMicro,
            color = if (isComplete) colors.commitHi else colors.roughDayInk,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
          )
        }
      }

      result.cycleId?.let {
        val intactLabel = when (result.cycleSequenceIntact) {
          true -> "Sequence Intact"
          false -> "Sequence Broken"
          null -> "Cycle Tracked"
        }
        val closedLabel = if (result.cycleClosed) "Cycle Complete" else "Cycle In Progress"
        Text(
          text = "Branch Cycle: $closedLabel · $intactLabel",
          style = typography.monoMicro,
          color = colors.inkSecondary,
        )
      }

      if (result.cycleCompletionBonusAwarded) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(5.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          GitGoodIcon(
            icon = GitGoodIconType.STAR,
            contentDescription = null,
            tint = colors.legendaryHi,
            size = 12.dp,
          )
          Text(
            text = "Cycle Completion Bonus Awarded",
            style = typography.monoLabelSm,
            color = colors.legendaryHi,
          )
        }
      }
    }
  }
}
