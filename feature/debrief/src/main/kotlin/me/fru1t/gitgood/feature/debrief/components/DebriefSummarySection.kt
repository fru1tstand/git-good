package me.fru1t.gitgood.feature.debrief.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import me.fru1t.gitgood.core.contracts.debrief.TemplateCompletionResult
import me.fru1t.gitgood.feature.debrief.contract.DebriefContent
import me.fru1t.gitgood.feature.debrief.contract.DebriefUiEvent
import me.fru1t.gitgood.feature.debrief.mapper.DebriefUiMapper

/** Finalized summary receipt, segment switcher, muscle loads, workout diff, and sub-region shift. */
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

    if (content.muscleLoadPercents.isNotEmpty() ||
      content.systemicRatioLabel != null ||
      content.capacityHighMuscles.isNotEmpty()
    ) {
      MuscleCapacityCard(
        systemicRatioLabel = content.systemicRatioLabel,
        capacityHighLabels = content.capacityHighMuscles.map {
          it to DebriefUiMapper.muscleLabel(it)
        },
        muscleLoads = content.muscleLoadPercents,
        onTapMuscle = { onEvent(DebriefUiEvent.TapMuscleRow(it)) },
      )
    }

    content.workoutDiff?.let { diff ->
      WorkoutDiffCard(
        diff = diff,
        onTapExercise = { ex ->
          onEvent(DebriefUiEvent.TapExerciseRow(ex.primaryMuscle, ex.exerciseId))
        },
        onTapMuscle = { m -> onEvent(DebriefUiEvent.TapMuscleRow(m)) },
      )
    }

    content.subRegionShift?.let { shift ->
      SubRegionShiftCard(shift = shift)
    }
  }
}

@Composable
private fun SummaryMetaCard(content: DebriefContent) {
  Surface(
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_summary_header"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "${content.localDateLabel} • ${DebriefUiMapper.originLabel(content.originType)}")
      content.workoutTemplateName?.let { Text(text = "Template: $it") }
      Text(
        text = "Duration: ${content.elapsedDurationLabel} • " +
          "Working sets: ${content.workingSetsCount} • Reps: ${content.totalCompletedReps}",
      )
      if (content.segmentDisplayNumber > 1) {
        Text(
          text = "Same-Day Appended Segment #${content.segmentDisplayNumber} of ${content.totalSegmentsInCommit}",
          modifier = Modifier.testTag("debrief_appended_segment_badge"),
        )
      }
      if (content.isReadOnlyHistory) {
        Text(
          text = "History Replay (Read-Only XP)",
          modifier = Modifier.testTag("debrief_history_readonly_badge"),
        )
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
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_segment_switcher"),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Text(text = "Same-Day Segments (${segmentIds.size})")
    FlowRow(
      horizontalArrangement = Arrangement.spacedBy(6.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      segmentIds.forEachIndexed { idx, segId ->
        val isCurrent = segId == content.segmentId
        val tag = "debrief_segment_tab_$segId"
        if (isCurrent) {
          Button(onClick = {}, modifier = Modifier.testTag(tag)) {
            Text(text = "Segment ${idx + 1}")
          }
        } else {
          OutlinedButton(
            onClick = { onSelectSegment(segId) },
            modifier = Modifier.testTag(tag),
          ) {
            Text(text = "Segment ${idx + 1}")
          }
        }
      }
    }
  }
}

@Composable
private fun ZeroRepReceiptCard() {
  Surface(
    tonalElevation = 2.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_zero_rep_receipt"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(text = "Zero-Rep Commit Receipt")
      Text(text = "0 Stimulus • 0 XP • No Streak Credit • No Template Completion")
    }
  }
}

@Composable
private fun TemplateCompletionCard(result: TemplateCompletionResult) {
  Surface(
    tonalElevation = 1.dp,
    modifier = Modifier
      .fillMaxWidth()
      .testTag("debrief_template_completion_card"),
  ) {
    Column(
      modifier = Modifier.padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "Template: ${result.templateName} — " +
          DebriefUiMapper.completionStatusLabel(result.status),
      )
      result.cycleId?.let {
        val intactLabel = when (result.cycleSequenceIntact) {
          true -> "Sequence Intact"
          false -> "Sequence Broken"
          null -> "Cycle Tracked"
        }
        val closedLabel = if (result.cycleClosed) "Cycle Complete" else "Cycle In Progress"
        Text(text = "Branch Cycle: $closedLabel • $intactLabel")
      }
      if (result.cycleCompletionBonusAwarded) {
        Text(text = "Cycle Completion Bonus Awarded")
      }
    }
  }
}
